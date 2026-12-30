package com.music.spotui.data.api

import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * The artist's real logo — the name as a wordmark, as Apple Music's artist pages show it —
 * from the same unofficial web-player catalog [AppleMotionArtwork] uses: the artist is found
 * by name and asked for `editorialArtwork`, whose `musicContentColorLogoTrimmed` is the
 * transparent logo PNG (verified live for Corey Kent, Taylor Swift, Beyoncé, Johnny Swims
 * and Olivia Rodrigo; Michael Jackson, Billie Eilish and The Weeknd have none). The artwork
 * URL template ends in `.jpg`, which flattens the transparency onto the background colour;
 * asking the same template for `.png` keeps the alpha. Artists without a logo, and every
 * lookup failure, fall back to the plain name text. "None" is cached only when the lookup
 * actually completed.
 */
object AppleArtistLogo {
    private val cache = ConcurrentHashMap<String, String>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<String?>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val NONE = ""

    /** The logo image URL for [artist], or null when Apple has none (or lookup failed). */
    suspend fun lookup(artist: String): String? {
        val name = artist.trim()
        if (name.isBlank()) return null
        val key = normalizeAppleName(name)
        cache[key]?.let { return it.takeIf { url -> url != NONE } }
        val deferred = inFlight.computeIfAbsent(key) {
            CompletableDeferred<String?>().also { created ->
                scope.launch {
                    val result = runCatching { fetch(name) }.getOrDefault(null to false)
                    if (cache.size > 200) cache.clear()
                    val found = result.first
                    if (found != null) cache[key] = found
                    else if (result.second) cache[key] = NONE
                    inFlight.remove(key, created)
                    created.complete(result.first)
                }
            }
        }
        return deferred.await()
    }

    /** The logo URL, and whether "none" is certain (search and catalog check completed). */
    private fun fetch(name: String): Pair<String?, Boolean> {
        val bearer = AppleMotionArtwork.webToken() ?: return null to false
        val headers = mapOf("Authorization" to "Bearer $bearer", "Origin" to "https://music.apple.com")
        var searched = false
        var failed = false
        for (front in listOf(AppleMotionArtwork.storefront(), "us").distinct()) {
            val term = URLEncoder.encode(name, "UTF-8")
            val body = AppleMotionArtwork.get(
                "https://amp-api.music.apple.com/v1/catalog/$front/search?term=$term&types=artists&limit=5",
                headers,
            )
            if (body == null) { failed = true; continue }
            searched = true
            val id = pickAppleArtistId(body, name) ?: continue
            val artist = AppleMotionArtwork.get(
                "https://amp-api.music.apple.com/v1/catalog/$front/artists/$id?extend=editorialArtwork",
                headers,
            )
            if (artist == null) { failed = true; continue }
            parseArtistLogoUrl(artist)?.let { return it to true }
            // Found the artist and they carry no logo: that answer is certain.
            return null to true
        }
        return null to (searched && !failed)
    }
}

/** The catalog artist whose name matches [name] (exact after normalising), else null. */
internal fun pickAppleArtistId(body: String, name: String): String? {
    val data = JSONObject(body).optJSONObject("results")?.optJSONObject("artists")
        ?.optJSONArray("data") ?: return null
    val want = normalizeAppleName(name)
    for (i in 0 until data.length()) {
        val artist = data.optJSONObject(i) ?: continue
        val candidate = artist.optJSONObject("attributes")?.optString("name").orEmpty()
        if (normalizeAppleName(candidate) == want) return artist.optString("id").takeIf(String::isNotBlank)
    }
    return null
}

/**
 * The transparent logo PNG out of an amp-api artist response: the trimmed colour logo's
 * artwork template at 800 px wide, `.png` instead of the template's `.jpg` so the alpha
 * survives. Null when the artist has no logo.
 */
internal fun parseArtistLogoUrl(body: String): String? {
    val attributes = JSONObject(body).optJSONArray("data")?.optJSONObject(0)
        ?.optJSONObject("attributes") ?: return null
    val logo = attributes.optJSONObject("editorialArtwork")
        ?.optJSONObject("musicContentColorLogoTrimmed") ?: return null
    val template = logo.optString("url").takeIf(String::isNotBlank) ?: return null
    val width = logo.optInt("width", 0)
    val height = logo.optInt("height", 0)
    val targetWidth = 800
    val targetHeight = if (width > 0 && height > 0) (targetWidth.toLong() * height / width).toInt().coerceAtLeast(1) else targetWidth
    return template
        .replace("{w}", targetWidth.toString())
        .replace("{h}", targetHeight.toString())
        .replace(Regex("""\.jpg$"""), ".png")
}
