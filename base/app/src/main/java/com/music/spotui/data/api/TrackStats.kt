/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.api

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import com.music.spotui.di.Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

/** A song's tempo and key: [key] is Spotify's pitch class (0 = C … 11 = B, -1 unknown), [mode] 1 = major, 0 = minor. */
data class TrackStats(val bpm: Double, val key: Int, val mode: Int) {
    /** Camelot code for DJ mixing ("8A", "11B"), null when the key is unknown. */
    val camelot: String? get() = camelotOf(key, mode)

    /** "128 BPM · 8A · A minor", parts dropped when unknown; empty when nothing is known. */
    fun label(): String = listOfNotNull(
        bpm.takeIf { it > 0 }?.let { "${it.roundToInt()} BPM" },
        camelot,
        keyName(key, mode),
    ).joinToString(" · ")

    /** Sort position on the Camelot wheel (number, then A before B); unknown keys last. */
    val keyOrder: Int get() = camelot?.let { it.dropLast(1).toInt() * 2 + if (it.endsWith("B")) 1 else 0 } ?: Int.MAX_VALUE

    companion object {
        private val NAMES = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
        // Camelot numbers by pitch class: major (B) C=8B … and minor (A) A=8A …
        private val MAJOR = intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)
        private val MINOR = intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)

        fun camelotOf(key: Int, mode: Int): String? =
            if (key in 0..11) "${(if (mode == 1) MAJOR else MINOR)[key]}${if (mode == 1) "B" else "A"}" else null

        fun keyName(key: Int, mode: Int): String? =
            if (key in 0..11) "${NAMES[key]} ${if (mode == 1) "major" else "minor"}" else null

        /** One entry of Spotify's audio-features answer, or null when it carries nothing usable. */
        fun parse(entry: JsonObject?): TrackStats? {
            entry ?: return null
            val bpm = entry["tempo"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            val key = entry["key"]?.jsonPrimitive?.intOrNull ?: -1
            val mode = entry["mode"]?.jsonPrimitive?.intOrNull ?: 1
            return if (bpm > 0 || key in 0..11) TrackStats(bpm, key, mode) else null
        }
    }
}

/**
 * BPM/key per Spotify track, from Spotify's audio-features endpoint over the app's signed-in
 * session (the same route ArtistGenres uses), batched 100 ids at a time and kept on the phone.
 * Songs Spotify has no features for (local/extension songs, episodes, a refused request) simply
 * show nothing; a refusal is remembered for the session so rows do not ask again and again.
 */
object TrackStatsStore {
    private const val PREFS = "track_stats"
    private const val API = "https://api.spotify.com/v1/audio-features"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val known = mutableStateMapOf<String, TrackStats>()
    private val missing = mutableSetOf<String>()
    private val pending = LinkedHashSet<String>()
    private var scheduled = false

    /** Bumped whenever new stats land, so a BPM/key sort re-runs. */
    val version = mutableIntStateOf(0)

    /** The stats already known for [id] (reading this recomposes when they arrive), else null. */
    fun peek(id: String): TrackStats? {
        if (id.isBlank()) return null
        known[id]?.let { return it }
        if (id in missing) return null
        val saved = Graph.app.getSharedPreferences(PREFS, 0).getString(id, null) ?: return null
        val parts = saved.split("|")
        val stats = TrackStats(parts.getOrNull(0)?.toDoubleOrNull() ?: 0.0,
            parts.getOrNull(1)?.toIntOrNull() ?: -1, parts.getOrNull(2)?.toIntOrNull() ?: 1)
        known[id] = stats
        return stats
    }

    /** Ask for the stats of [ids] (rows ask one by one; requests are grouped for a moment). */
    fun ensure(ids: Collection<String>) {
        synchronized(pending) {
            val fresh = ids.filter { it.matches(Regex("[A-Za-z0-9]{22}")) && it !in missing && peek(it) == null }
            if (fresh.isEmpty()) return
            pending += fresh
            if (scheduled) return
            scheduled = true
        }
        scope.launch {
            delay(200)
            val batch = synchronized(pending) { pending.toList().also { pending.clear(); scheduled = false } }
            batch.chunked(100).forEach { fetch(it) }
        }
    }

    private suspend fun fetch(ids: List<String>) {
        val answer = runCatching {
            app.myspoti.host.android.MyspotiRuntime.spotify.raw.get("$API?ids=${ids.joinToString(",")}")
        }.getOrNull() as? JsonObject
        val features = (answer?.get("audio_features") as? JsonArray).orEmpty()
        val editor = Graph.app.getSharedPreferences(PREFS, 0).edit()
        var landed = false
        ids.forEachIndexed { i, id ->
            val entry = features.getOrNull(i) as? JsonObject
            val stats = TrackStats.parse(entry)
            if (stats != null) {
                known[id] = stats
                editor.putString(id, "${stats.bpm}|${stats.key}|${stats.mode}")
                landed = true
            } else synchronized(pending) { missing += id }
        }
        editor.apply()
        if (landed) version.intValue++
    }
}
