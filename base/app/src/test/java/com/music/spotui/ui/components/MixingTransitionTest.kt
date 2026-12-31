package com.music.spotui.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MixingTransitionTest {
    @Test fun coverSettlesToRest() {
        assertEquals(1f, mixingCoverScale(1f, 0f), 0.0001f)
        assertTrue(mixingCoverScale(0f, 0f) > 1f) // slight overscale at the change
        assertTrue(mixingCoverScale(0.5f, 0f) < mixingCoverScale(0f, 0f))
        assertEquals(0f, mixingCoverSlide(1f), 0.0001f)
        assertTrue(mixingCoverSlide(0f) > 0f)
    }

    @Test fun coverGrowsWhileMixing() {
        assertTrue(mixingCoverScale(1f, 1f) > mixingCoverScale(1f, 0f))
        assertTrue(mixingCoverScale(1f, 0.5f) > mixingCoverScale(1f, 0f))
        assertTrue(mixingCoverScale(1f, 0.5f) < mixingCoverScale(1f, 1f))
    }

    @Test fun titleDipsWhereWordsSwap() {
        assertEquals(1f, mixingTitleAlpha(0f), 0.0001f)
        assertEquals(0f, mixingTitleAlpha(0.5f), 0.0001f)
        assertEquals(1f, mixingTitleAlpha(1f), 0.0001f)
        assertEquals(0f, mixingTitleSlide(1f), 0.0001f)
        assertTrue(mixingTitleSlide(0f) > mixingCoverSlide(0f))
    }

    @Test fun outOfRangeClamps() {
        assertEquals(mixingCoverScale(1f, 1f), mixingCoverScale(2f, 5f), 0.0001f)
        assertEquals(mixingTitleAlpha(0f), mixingTitleAlpha(-1f), 0.0001f)
    }
}
