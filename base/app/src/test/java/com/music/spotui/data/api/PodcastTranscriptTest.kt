package com.music.spotui.data.api

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastTranscriptTest {
    @Test fun parsesSyncedSections() {
        val json = Json.parseToJsonElement(
            """
            {"timeSyncedStatus":"SYLLABLE_SYNCED","section":[
              {"startMs":1200,"text":{"sentence":{"text":"Hello  and welcome."}}},
              {"startMs":"5400","speaker":"Host","text":{"sentence":{"text":"Today we talk."}}},
              {"startMs":9000,"text":{"title":{"text":"Chapter one"}}},
              {"text":{"sentence":{"text":"No time, skipped."}}},
              {"startMs":11000,"text":{"sentence":{"text":"  "}}}
            ]}
            """.trimIndent(),
        )
        val lines = PodcastTranscript.parse(json)
        assertEquals(3, lines.size)
        assertEquals(TranscriptLine(1200, "Hello and welcome."), lines[0])
        assertEquals(TranscriptLine(5400, "Today we talk.", "Host"), lines[1])
        assertEquals(TranscriptLine(9000, "Chapter one"), lines[2])
    }

    @Test fun emptyAndForeignShapesGiveNoLines() {
        assertTrue(PodcastTranscript.parse(Json.parseToJsonElement("{}")).isEmpty())
        assertTrue(PodcastTranscript.parse(Json.parseToJsonElement("""{"section":[]}""")).isEmpty())
    }

    @Test fun episodeIdFromUri() {
        assertEquals("4rOoJ6Egrf8K2IrywzwOMk", PodcastTranscript.episodeId("spotify:episode:4rOoJ6Egrf8K2IrywzwOMk"))
        assertEquals("4rOoJ6Egrf8K2IrywzwOMk", PodcastTranscript.episodeId("4rOoJ6Egrf8K2IrywzwOMk"))
        assertNull(PodcastTranscript.episodeId("spotify:track:4rOoJ6Egrf8K2IrywzwOM"))
        assertNull(PodcastTranscript.episodeId("ytmusic:episode:abc"))
    }
}
