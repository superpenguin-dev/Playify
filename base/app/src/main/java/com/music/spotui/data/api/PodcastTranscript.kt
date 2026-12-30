package com.music.spotui.data.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** One timed line of a podcast transcript; [speaker] when Spotify names who is talking. */
data class TranscriptLine(
    val startMs: Long,
    val text: String,
    val speaker: String? = null,
)

/**
 * Spotify's own read-along transcript for a podcast episode, from the same
 * unofficial spclient route the official app uses
 * (`transcript-read-along/v2/episode/{id}`, the podcast counterpart of
 * color-lyrics for tracks). It rides the app's signed-in Spotify session, so
 * no extra sign-in is needed. Not every episode has one: Spotify answers 404
 * then, which is cached as "none" for the process; a network or auth failure
 * is not cached, so the next open tries again.
 */
object PodcastTranscript {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<TranscriptLine>>()
    private val none = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** The episode's transcript lines, or null when Spotify has none (or could not be asked). */
    suspend fun fetch(episodeUri: String): List<TranscriptLine>? {
        val id = episodeId(episodeUri) ?: return null
        cache[id]?.let { return it }
        if (id in none) return null
        val answer = runCatching {
            app.myspoti.host.android.MyspotiRuntime.spotify.raw.get(
                "https://spclient.wg.spotify.com/transcript-read-along/v2/episode/$id?format=json&market=from_token",
            )
        }.getOrElse { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            return null
        }
        val lines = answer?.let(::parse)
        if (lines.isNullOrEmpty()) {
            // A 404 (answer == null) or an empty transcript is a real "none";
            // anything else already returned above without caching.
            none += id
            return null
        }
        cache[id] = lines
        return lines
    }

    /** The bare episode id out of a `spotify:episode:…` uri (or an id already bare), else null. */
    internal fun episodeId(uri: String): String? {
        val id = uri.substringAfterLast(':').substringBefore('?').trim()
        return id.takeIf { it.matches(Regex("[A-Za-z0-9]{22}")) }
    }

    /**
     * The read-along JSON: `{ "timeSyncedStatus": "SYLLABLE_SYNCED", "section": [
     * { "startMs": …, "text": { "sentence": { "text": "…" } } }, … ] }`. Title
     * sections carry `text.title` instead of a sentence and are kept as their own
     * line when they have a start time. Speaker names, when present, sit in a
     * `speaker` field on the section or its sentence. Parsed defensively: the
     * endpoint is undocumented and fields move.
     */
    internal fun parse(root: JsonElement): List<TranscriptLine> {
        val sections = (root as? JsonObject)?.get("section") as? JsonArray ?: return emptyList()
        val lines = sections.mapNotNull { section ->
            val obj = section as? JsonObject ?: return@mapNotNull null
            val startMs = obj.long("startMs") ?: obj.long("startTimeMs") ?: return@mapNotNull null
            val text = obj.obj("text") ?: return@mapNotNull null
            val sentence = text.obj("sentence")
            val spoken = sentence?.str("text") ?: text.obj("title")?.str("text") ?: text.str("text")
            val clean = spoken?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (clean.isEmpty()) return@mapNotNull null
            val speaker = obj.str("speaker") ?: sentence?.str("speaker") ?: text.str("speaker")
            TranscriptLine(startMs, clean, speaker?.trim()?.ifEmpty { null })
        }
        return lines.sortedBy { it.startMs }
    }

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.str(key: String): String? =
        (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? {
        val prim = this[key]?.jsonPrimitive ?: return null
        return prim.longOrNull ?: prim.contentOrNull?.toLongOrNull()
    }
}
