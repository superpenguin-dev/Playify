package com.music.spotui.data.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackStatsTest {
    @Test fun camelotCodes() {
        assertEquals("8A", TrackStats(128.0, 9, 0).camelot) // A minor
        assertEquals("8B", TrackStats(128.0, 0, 1).camelot) // C major
        assertEquals("11B", TrackStats(128.0, 9, 1).camelot) // A major
        assertEquals("12A", TrackStats(128.0, 1, 0).camelot) // C# minor
        assertNull(TrackStats(128.0, -1, 1).camelot)
    }

    @Test fun labelAndKeyOrder() {
        assertEquals("128 BPM · 8A · A minor", TrackStats(128.4, 9, 0).label())
        assertEquals("8B · C major", TrackStats(0.0, 0, 1).label())
        assertEquals("", TrackStats(0.0, -1, 1).label())
        // Camelot wheel order: 8A before 8B before 9A; unknown last.
        val order = listOf(TrackStats(0.0, 4, 0), TrackStats(0.0, -1, 1), TrackStats(0.0, 0, 1), TrackStats(0.0, 9, 0))
            .sortedBy { it.keyOrder }.map { it.camelot }
        assertEquals(listOf("8A", "8B", "9A", null), order)
    }

    @Test fun parsesAudioFeatures() {
        val entry = Json.parseToJsonElement("""{"tempo":122.03,"key":9,"mode":0}""") as JsonObject
        assertEquals(TrackStats(122.03, 9, 0), TrackStats.parse(entry))
        assertNull(TrackStats.parse(null))
        val empty = Json.parseToJsonElement("""{"tempo":0,"key":-1,"mode":1}""") as JsonObject
        assertNull(TrackStats.parse(empty))
    }
}
