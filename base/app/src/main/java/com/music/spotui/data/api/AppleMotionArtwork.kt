package com.music.spotui.data.api

import java.net.URLEncoder
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/** Apple's animated album artwork ("motion artwork"): HLS streams, square and tall (3:4). */
data class MotionArtwork(val squareUrl: String?, val tallUrl: String?) {
    fun url(tall: Boolean): String? = if (tall) tallUrl ?: squareUrl else squareUrl ?: tallUrl
}

/**
 * Looks up the real animated album cover Apple Music shows, instead of animating the still
 * cover. This is not part of Apple's official API: the album is found through the public
 * iTunes search, then the anonymous web-player token is read from the music.apple.com bundle
 * and the catalog is asked for the album's `editorialVideo`. It can break whenever Apple
 * changes the web player, so every failure (and every album without motion artwork) simply
 * falls back to the still cover. Results, including "none", are cached per album.
 */
object AppleMotionArtwork {
    private val http by lazy {
        OkHttpClient.Builder().callTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build()
    }
    private val cache = ConcurrentHashMap<String, MotionArtwork>()
    private val NONE = MotionArtwork(null, null)
    @Volatile private var token: String? = null
    @Volatile private var tokenExpirySec: Long = 0L

    /** The motion artwork for [artist] / [album], or null when there is none (or lookup failed). */
    suspend fun lookup(artist: String, album: String): MotionArtwork? {
        val cleanArtist = artist.substringBefore(',').substringBefore('&').trim()
        val cleanAlbum = album.trim()
        if (cleanArtist.isBlank() || cleanAlbum.isBlank()) return null
        val key = normalizeAppleName(cleanArtist) + "|" + normalizeAppleName(cleanAlbum)
        // ConcurrentHashMap holds no nulls: NONE stands for "looked up, there is none".
        cache[key]?.let { return it.takeIf { art -> art !== NONE } }
        val found = withContext(Dispatchers.IO) { runCatching { fetch(cleanArtist, cleanAlbum) }.getOrNull() }
        if (cache.size > 200) cache.clear()
        cache[key] = found ?: NONE
        return found
    }

    private fun fetch(artist: String, album: String): MotionArtwork? {
        val storefront = storefront()
        val id = albumId(artist, album, storefront) ?: albumId(artist, album, "us") ?: return null
        val bearer = webToken() ?: return null
        for (front in listOf(storefront, "us").distinct()) {
            val body = get(
                "https://amp-api.music.apple.com/v1/catalog/$front/albums/$id?extend=editorialVideo",
                mapOf("Authorization" to "Bearer $bearer", "Origin" to "https://music.apple.com"),
            ) ?: continue
            parseEditorialVideo(body)?.let { return it }
            // A known album without editorialVideo in the first storefront is still worth one
            // try in the US catalog, where motion artwork usually appears first.
            if (front == "us") return null
        }
        return null
    }

    private fun albumId(artist: String, album: String, country: String): Long? {
        val term = URLEncoder.encode("$artist $album", "UTF-8")
        val body = get("https://itunes.apple.com/search?term=$term&entity=album&limit=10&country=$country")
            ?: return null
        return pickAppleAlbumId(parseAlbumCandidates(body), artist, album)
    }

    /** The anonymous web-player JWT from the music.apple.com bundle, cached until it expires. */
    @Synchronized
    private fun webToken(): String? {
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

    private fun storefront(): String =
        Locale.getDefault().country.lowercase(Locale.ROOT).takeIf { it.length == 2 } ?: "us"

    private fun get(url: String, headers: Map<String, String> = emptyMap()): String? {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        return http.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }
}

/** One iTunes search result, as far as matching needs it. */
internal data class AppleAlbumCandidate(val id: Long, val artist: String, val album: String)

internal fun parseAlbumCandidates(body: String): List<AppleAlbumCandidate> {
    val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
    return (0 until results.length()).mapNotNull { i ->
        val r = results.optJSONObject(i) ?: return@mapNotNull null
        val id = r.optLong("collectionId", 0L)
        if (id == 0L) null else AppleAlbumCandidate(id, r.optString("artistName"), r.optString("collectionName"))
    }
}

/**
 * The best candidate for [artist] / [album]: the album name must match (ignoring edition
 * suffixes like "(Deluxe)") and the artist must share a name word, so a same-titled album by
 * someone else never lends its motion artwork.
 */
internal fun pickAppleAlbumId(candidates: List<AppleAlbumCandidate>, artist: String, album: String): Long? {
    val wantAlbum = normalizeAppleName(album)
    val wantArtist = normalizeAppleName(artist).split(' ').filter { it.length > 2 }.toSet()
    return candidates
        .map { c ->
            val albumScore = when {
                normalizeAppleName(c.album) == wantAlbum -> 2
                stripEdition(c.album) == stripEdition(album) -> 1
                else -> 0
            }
            val artistHit = normalizeAppleName(c.artist).split(' ').any { it in wantArtist }
            Triple(c, albumScore, artistHit)
        }
        .filter { it.second > 0 && it.third }
        .maxByOrNull { it.second }
        ?.first?.id
}

/** Lowercase, no accents or punctuation: "Beyoncé — Renaissance!" -> "beyonce renaissance". */
internal fun normalizeAppleName(name: String): String =
    Normalizer.normalize(name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

private fun stripEdition(album: String): String =
    normalizeAppleName(album.substringBefore('(').substringBefore('['))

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
