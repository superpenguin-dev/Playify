package com.music.spotui.data.api

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * An album's editorial description, as Apple Music shows it on the album page
 * (`editorialNotes.standard`, falling back to `short`, in the device storefront's
 * language when Apple has it). Spotify carries no album description, so this reuses
 * the motion-artwork lookup's unofficial web-player catalog: same anonymous token,
 * same ranked candidate matching, so a same-titled album by someone else never lends
 * its text. Not every album has editorial notes; those simply show no description.
 * Found text is cached per album, "none" only when the lookup actually completed.
 */
object AppleAlbumDescription {
    private val cache = ConcurrentHashMap<String, String>()
    private const val NONE = "\u0000none"

    /** The description for [artist] / [album], or "" when Apple has none (or lookup failed). */
    suspend fun lookup(artist: String, album: String): String {
        val cleanArtist = artist.substringBefore(",").trim()
        val cleanAlbum = album.trim()
        if (cleanArtist.isBlank() || cleanAlbum.isBlank()) return ""
        val key = AppleMotionArtwork.languageTag() + "|" + normalizeAppleName(cleanArtist) + "|" + normalizeAppleName(cleanAlbum)
        cache[key]?.let { return it.takeIf { text -> text !== NONE }.orEmpty() }
        val (text, conclusive) = withContext(Dispatchers.IO) {
            runCatching { fetch(cleanArtist, cleanAlbum) }.getOrDefault("" to false)
        }
        if (cache.size > 200) cache.clear()
        if (text.isNotBlank()) cache[key] = text else if (conclusive) cache[key] = NONE
        return text
    }

    private fun fetch(artist: String, album: String): Pair<String, Boolean> {
        val bearer = AppleMotionArtwork.webToken() ?: return "" to false
        // Device storefront in the app's language first, US English as the fallback,
        // so descriptions follow the chosen language wherever Apple has them.
        val fronts = listOf(
            AppleMotionArtwork.storefront() to AppleMotionArtwork.languageTag(),
            "us" to "en-US",
        ).distinct()
        var searched = false
        var failed = false
        val candidates = mutableListOf<AppleAlbumCandidate>()
        for ((front, lang) in fronts) {
            val found = AppleMotionArtwork.catalogSearch(artist, album, front, bearer, lang)
            if (found == null) failed = true else { searched = true; candidates += found }
        }
        if (!searched) return "" to false
        val ranked = rankAppleCandidates(candidates.distinctBy { it.id }, artist, album).take(6)
        // The catalog search already carries the notes; only ask for the album itself
        // when the search result came without them.
        ranked.firstOrNull { it.description.isNotBlank() }?.let { return it.description to true }
        for (candidate in ranked) {
            for ((front, lang) in fronts) {
                val body = AppleMotionArtwork.get(
                    "https://amp-api.music.apple.com/v1/catalog/$front/albums/${candidate.id}?l=$lang",
                    mapOf("Authorization" to "Bearer $bearer", "Origin" to "https://music.apple.com"),
                )
                if (body == null) { failed = true; continue }
                parseEditorialNotes(body).takeIf { it.isNotBlank() }?.let { return it to true }
            }
        }
        return "" to !failed
    }
}

/** The editorial notes out of an amp-api album response, long form first. */
internal fun parseEditorialNotes(body: String): String {
    val attributes = JSONObject(body).optJSONArray("data")?.optJSONObject(0)
        ?.optJSONObject("attributes") ?: return ""
    return editorialNotesText(attributes.optJSONObject("editorialNotes"))
}

/** `standard` (the full text) before `short` (the one-liner), cleaned for display. */
internal fun editorialNotesText(notes: JSONObject?): String {
    if (notes == null) return ""
    return cleanAppleDescription(notes.optString("standard"))
        .ifBlank { cleanAppleDescription(notes.optString("short")) }
}

/** Apple notes may carry light markup; the page shows plain text. */
internal fun cleanAppleDescription(raw: String): String = raw
    .replace(Regex("(?i)<br\\s*/?>"), "\n")
    .replace(Regex("(?i)</p>"), "\n\n")
    .replace(Regex("<[^>]+>"), "")
    .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
    .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
    .replace(Regex("[ \\t]+"), " ")
    .replace(Regex("\\n{3,}"), "\n\n")
    .trim()
