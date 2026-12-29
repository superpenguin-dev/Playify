package com.music.spotui.ui.components

import org.junit.Assert.*
import org.junit.Test

class ArtworkLoopTest {
    @Test fun coverGentlyZoomsAndReturnsWithoutASeam() {
        assertEquals(1.02f, artworkLoopScale(0L), 0.00001f)
        assertTrue(artworkLoopScale(8000L) in 1.04f..1.06f)
        assertEquals(artworkLoopScale(0L), artworkLoopScale(16000L), 0.00001f)
        assertEquals(artworkLoopScale(1000L), artworkLoopScale(15000L), 0.00001f)
        // Never at or below the still size, so the drift cannot uncover a crop edge.
        for (ms in 0L..16000L step 250L) assertTrue(artworkLoopScale(ms) > 1.01f)
    }

    @Test fun coverDriftsWithinItsCropAndReturnsWithoutASeam() {
        assertTrue(kotlin.math.abs(artworkLoopPanX(6000L)) <= 0.0061f)
        assertTrue(kotlin.math.abs(artworkLoopPanY(6000L)) <= 0.0061f)
        assertEquals(artworkLoopPanX(0L), artworkLoopPanX(24000L), 0.00001f)
        assertEquals(artworkLoopPanY(0L), artworkLoopPanY(24000L), 0.00001f)
        assertEquals(artworkLoopPanX(6000L), artworkLoopPanX(30000L), 0.00001f)
        assertEquals(artworkLoopPanY(6000L), artworkLoopPanY(30000L), 0.00001f)
    }
}
