package com.music.spotui.data.api

import java.net.URLEncoder
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Apple's animated album artwork ("motion artwork"): HLS streams, square and tall (3:4). */
data class MotionArtwork(val squareUrl: String?, val tallUrl: String?) {
    fun url(tall: Boolean): String? = if (tall) tallUrl ?: squareUrl else squareUrl ?: tallUrl
}

/**
 * Looks up the real animated album cover Apple Music shows, instead of animating the still
 * cover. This is not part of Apple's official API: the anonymous web-player token is read
 * from the music.apple.com bundle, the album is found through the web player's catalog
 * search (the public iTunes search misses many albums entirely — it has no "BRAT" or
 * "Future Nostalgia" album in its first results — so it only backs the catalog search up),
 * and the catalog is asked for the album's `editorialVideo`. Several ranked candidates are
 * tried, because motion artwork often hangs on one edition (original, deluxe, anniversary)
 * and not on the version a name match picks first. It can break whenever Apple changes the
 * web player, so every failure (and every album without motion artwork) simply falls back
 * to the still cover. Found artwork is cached per album; "none" is cached only when the
 * lookup actually completed, never after a network or token failure.
 */
object AppleMotionArtwork {
    private val http by lazy {
        // The web bundle alone is several MB; 15 s was not always enough on mobile data.
        OkHttpClient.Builder().callTimeout(30, java.util.concurrent.TimeUnit.SECONDS).build()
    }
    private val cache = ConcurrentHashMap<String, MotionArtwork>()
    // One shared lookup per album: the mini player warms it and the player asks again;
    // a caller being cancelled (recomposition, track change, a gate flipping) must not
    // cancel the lookup everyone else is waiting for.
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<MotionArtwork?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var lastHttpStatus: Int = 0

    /** Last lookup outcome, shown in Settings so a missing animation can be diagnosed. */
    val diagnostics = androidx.compose.runtime.mutableStateOf("No motion artwork lookup yet.")
    private val NONE = MotionArtwork(null, null)
    @Volatile private var token: String? = null
    @Volatile private var tokenExpirySec: Long = 0L

    /** The motion artwork for [artist] / [album], or null when there is none (or lookup failed). */
    suspend fun lookup(artist: String, album: String): MotionArtwork? {
        val cleanArtist = artist.trim()
        val cleanAlbum = album.trim()
        if (cleanArtist.isBlank() || cleanAlbum.isBlank()) {
            diagnostics.value = motionDiagnosticText(cleanArtist, cleanAlbum, "no album metadata")
            return null
        }
        // v2: the matching changed; entries cached by the old lookup must not stick.
        val key = "v2|" + normalizeAppleName(cleanArtist) + "|" + normalizeAppleName(cleanAlbum)
        // ConcurrentHashMap holds no nulls: NONE stands for "looked up, there is none".
        cache[key]?.let {
            val hit = it.takeIf { art -> art !== NONE }
            diagnostics.value = motionDiagnosticText(cleanArtist, cleanAlbum, if (hit != null) "motion found (cached)" else "no motion artwork (cached)")
            return hit
        }
        val deferred = inFlight.computeIfAbsent(key) {
            CompletableDeferred<MotionArtwork?>().also { created ->
                scope.launch {
                    val result = runCatching { fetchWithRetry(cleanArtist, cleanAlbum) }
                        .getOrDefault(null to false)
                    if (cache.size > 200) cache.clear()
                    // A failed lookup (network, token) is retried next time, not remembered as "none".
                    val art = result.first
                    if (art != null) cache[key] = art
                    else if (result.second) cache[key] = NONE
                    diagnostics.value = motionDiagnosticText(
                        cleanArtist, cleanAlbum,
                        when {
                            result.first != null -> "motion found"
                            result.second -> "no motion artwork"
                            else -> "lookup failed (HTTP $lastHttpStatus), will retry"
                        },
                    )
                    inFlight.remove(key, created)
                    created.complete(result.first)
                }
            }
        }
        return deferred.await()
    }

    /**
     * One retry for transient failures; an auth rejection (the cached web token was
     * rotated early) drops the token first so the retry fetches a fresh one. Without
     * this, one bad moment left the cover still for the rest of the session.
     */
    private suspend fun fetchWithRetry(artist: String, album: String): Pair<MotionArtwork?, Boolean> {
        var result = fetch(artist, album)
        if (result.first == null && !result.second) {
            if (lastHttpStatus == 401 || lastHttpStatus == 403) {
                synchronized(this) { token = null; tokenExpirySec = 0L }
            }
            delay(800)
            result = fetch(artist, album)
        }
        return result
    }

    /**
     * The first ranked candidate that carries motion artwork, and whether "none" is a
     * certain answer (searches and catalog checks completed without an error).
     */
    private fun fetch(artist: String, album: String): Pair<MotionArtwork?, Boolean> {
        val bearer = webToken() ?: return null to false
        val fronts = listOf(storefront(), "us").distinct()
        var searched = false
        var failed = false
        val candidates = mutableListOf<AppleAlbumCandidate>()
        for (front in fronts) {
            val amp = catalogSearch(artist, album, front, bearer)
            if (amp == null) failed = true else { searched = true; candidates += amp }
            val itunes = itunesSearch(artist, album, front)
            if (itunes == null) failed = true else { searched = true; candidates += itunes }
        }
        if (!searched) return null to false
        val ranked = rankAppleCandidates(candidates.distinctBy { it.id }, artist, album).take(6)
        for (candidate in ranked) {
            for (front in fronts) {
                val body = get(
                    "https://amp-api.music.apple.com/v1/catalog/$front/albums/${candidate.id}?extend=editorialVideo",
                    mapOf("Authorization" to "Bearer $bearer", "Origin" to "https://music.apple.com"),
                )
                if (body == null) { failed = true; continue }
                parseEditorialVideo(body)?.let { return it to true }
            }
        }
        return null to !failed
    }

    /** The web player's own catalog search: far better album results than the iTunes search. */
    internal fun catalogSearch(artist: String, album: String, front: String, bearer: String, lang: String? = null): List<AppleAlbumCandidate>? {
        val term = URLEncoder.encode("$artist $album", "UTF-8")
        val locale = lang?.let { "&l=" + URLEncoder.encode(it, "UTF-8") }.orEmpty()
        val body = get(
            "https://amp-api.music.apple.com/v1/catalog/$front/search?term=$term&types=albums&limit=10$locale",
            mapOf("Authorization" to "Bearer $bearer", "Origin" to "https://music.apple.com"),
        ) ?: return null
        return parseCatalogCandidates(body)
    }

    private fun itunesSearch(artist: String, album: String, country: String): List<AppleAlbumCandidate>? {
        val term = URLEncoder.encode("$artist $album", "UTF-8")
        val body = get("https://itunes.apple.com/search?term=$term&entity=album&limit=10&country=$country")
            ?: return null
        return parseAlbumCandidates(body)
    }

    /** The anonymous web-player JWT from the music.apple.com bundle, cached until it expires. */
    @Synchronized
    internal fun webToken(): String? {
        val now = System.currentTimeMillis() / 1000
        token?.takeIf { tokenExpirySec > now + 300 }?.let { return it }
        val page = get("https://music.apple.com/us/browse") ?: return null
        val bundlePath = Regex("""src="(/assets/index[^"]+\.js)"""").find(page)?.groupValues?.get(1) ?: return null
        val bundle = get("https://music.apple.com$bundlePath") ?: return null
        val jwt = pickWebPlayToken(bundle, now) ?: return null
        token = jwt
        tokenExpirySec = jwtExpirySec(jwt) ?: (now + 3600)
        return jwt
    }

    internal fun storefront(): String =
        Locale.getDefault().country.lowercase(Locale.ROOT).takeIf { it.length == 2 } ?: "us"

    /** The app's language (per-app locale first, then the phone's), as a BCP 47 tag. */
    internal fun languageTag(): String =
        androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()
            .takeIf { !it.isEmpty }?.get(0)?.toLanguageTag()
            ?: Locale.getDefault().toLanguageTag().ifBlank { "en-US" }

    internal fun get(url: String, headers: Map<String, String> = emptyMap()): String? {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        return http.newCall(request).execute().use { response ->
            lastHttpStatus = response.code
            if (response.isSuccessful) response.body?.string() else null
        }
    }
}

/** One iTunes search result, as far as matching needs it. */
internal data class AppleAlbumCandidate(val id: Long, val artist: String, val album: String, val description: String = "")

internal fun parseAlbumCandidates(body: String): List<AppleAlbumCandidate> {
    val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
    return (0 until results.length()).mapNotNull { i ->
        val r = results.optJSONObject(i) ?: return@mapNotNull null
        val id = r.optLong("collectionId", 0L)
        if (id == 0L) null else AppleAlbumCandidate(id, r.optString("artistName"), r.optString("collectionName"))
    }
}

/** One catalog-search result, as far as matching needs it. */
internal fun parseCatalogCandidates(body: String): List<AppleAlbumCandidate> {
    val data = JSONObject(body).optJSONObject("results")?.optJSONObject("albums")
        ?.optJSONArray("data") ?: return emptyList()
    return (0 until data.length()).mapNotNull { i ->
        val album = data.optJSONObject(i) ?: return@mapNotNull null
        val id = album.optString("id").toLongOrNull() ?: return@mapNotNull null
        val attributes = album.optJSONObject("attributes") ?: return@mapNotNull null
        AppleAlbumCandidate(id, attributes.optString("artistName"), attributes.optString("name"),
            editorialNotesText(attributes.optJSONObject("editorialNotes")))
    }
}

/**
 * The candidates for [artist] / [album], best first: the album name must match (edition
 * words like "Deluxe" or a "- Single" suffix do not count against it) and the artist must
 * match, so a same-titled album by someone else never lends its motion artwork. The exact
 * edition ranks first, but every plausible edition stays in the list — motion artwork often
 * hangs on only one of them ("Thriller" vs "Thriller 40"), so the caller tries them in
 * order until one carries it.
 */
internal fun rankAppleCandidates(
    candidates: List<AppleAlbumCandidate>,
    artist: String,
    album: String,
): List<AppleAlbumCandidate> =
    candidates
        .mapIndexed { index, c -> Triple(c, appleAlbumScore(c.album, album), index) }
        .filter { it.second > 0 && appleArtistMatches(it.first.artist, artist) }
        .sortedWith(compareByDescending<Triple<AppleAlbumCandidate, Int, Int>> { it.second }.thenBy { it.third })
        .map { it.first }

/** The single best candidate, for callers that only want one. */
internal fun pickAppleAlbumId(candidates: List<AppleAlbumCandidate>, artist: String, album: String): Long? =
    rankAppleCandidates(candidates, artist, album).firstOrNull()?.id

private fun appleAlbumScore(candidate: String, album: String): Int {
    val have = normalizeAppleName(candidate)
    val want = normalizeAppleName(album)
    if (have == want) return 100
    val haveCore = coreAppleAlbum(candidate)
    val wantCore = coreAppleAlbum(album)
    if (haveCore.isEmpty() || wantCore.isEmpty()) return 0
    return when {
        haveCore == wantCore -> 80
        // "Thriller 40" for "Thriller", "…: The Anthology" for the plain title.
        haveCore.startsWith("$wantCore ") || wantCore.startsWith("$haveCore ") -> 50
        wantCore.split(' ').all { it in haveCore.split(' ') } -> 30
        else -> 0
    }
}

private val EDITION_WORDS = setOf(
    "deluxe", "remaster", "remastered", "anniversary", "edition", "version", "explicit",
    "clean", "single", "ep", "expanded", "bonus", "special", "limited", "digital",
)

/** The album name without edition noise: "Thriller (25th Anniversary) [Deluxe]" -> "thriller". */
internal fun coreAppleAlbum(album: String): String =
    normalizeAppleName(album)
        .substringBefore(" feat ").substringBefore(" featuring ")
        .split(' ')
        .filter { it !in EDITION_WORDS && !it.matches(Regex("""\d+(st|nd|rd|th)""")) }
        .joinToString(" ")
        .trim()

/**
 * Same artist, loosely: full-name containment either way ("Tyler, The Creator" credit lines,
 * "Elton John & Dua Lipa"), else a shared name word — two letters count, so "U2" and "NF"
 * match, but filler words ("the", "feat") never decide it alone.
 */
internal fun appleArtistMatches(candidate: String, artist: String): Boolean {
    val have = normalizeAppleName(candidate)
    val want = normalizeAppleName(artist)
    if (have.isEmpty() || want.isEmpty()) return false
    if (have == want || have.contains(want) || want.contains(have)) return true
    val filler = setOf("the", "feat", "featuring", "and", "with")
    val wantWords = want.split(' ').filter { it.length >= 2 && it !in filler }.toSet()
    return have.split(' ').any { it in wantWords }
}

/** Lowercase, no accents or punctuation: "Beyoncé — Renaissance!" -> "beyonce renaissance". */
internal fun normalizeAppleName(name: String): String =
    Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

/** The motion streams out of an amp-api album response, or null when the album has none. */
internal fun parseEditorialVideo(body: String): MotionArtwork? {
    val data = JSONObject(body).optJSONArray("data") ?: return null
    val attributes = data.optJSONObject(0)?.optJSONObject("attributes") ?: return null
    val video = attributes.optJSONObject("editorialVideo") ?: return null
    fun stream(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { video.optJSONObject(it)?.optString("video")?.takeIf(String::isNotBlank) }
    val square = stream("motionDetailSquare", "motionSquareVideo1x1")
    val tall = stream("motionDetailTall", "motionTallVideo3x4")
    return if (square == null && tall == null) null else MotionArtwork(square, tall)
}

/** The still-valid WebPlayKid JWT in the web bundle (it carries several tokens). */
internal fun pickWebPlayToken(bundle: String, nowSec: Long): String? =
    Regex("""eyJ[A-Za-z0-9_-]+\.eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+""").findAll(bundle)
        .map { it.value }
        .firstOrNull { jwt ->
            jwtHeaderKid(jwt) == "WebPlayKid" && (jwtExpirySec(jwt) ?: 0L) > nowSec + 300
        }

internal fun jwtHeaderKid(jwt: String): String? = runCatching {
    JSONObject(String(Base64.getUrlDecoder().decode(jwt.substringBefore('.')), Charsets.UTF_8)).optString("kid")
}.getOrNull()?.takeIf(String::isNotBlank)

internal fun jwtExpirySec(jwt: String): Long? = runCatching {
    JSONObject(String(Base64.getUrlDecoder().decode(jwt.split('.')[1]), Charsets.UTF_8)).optLong("exp")
}.getOrNull()?.takeIf { it > 0 }

/** One line for Settings: which album was looked up last and what came of it. */
internal fun motionDiagnosticText(artist: String, album: String, outcome: String): String =
    "Last motion lookup: ${artist.ifBlank { "?" }} – ${album.ifBlank { "?" }}: $outcome."
