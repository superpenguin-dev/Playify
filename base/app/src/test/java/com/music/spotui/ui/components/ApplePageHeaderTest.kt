package com.music.spotui.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApplePageHeaderTest {
    @Test fun pageBackgroundCarriesWhiteText() {
        // Saturated cover colours (Taylor green, Kanye orange, a pale pink) all
        // darken until white track titles read on them.
        for (tint in listOf(Color(0xFF2E7D5B), Color(0xFFF07818), Color(0xFFF2C4CE), Color.White)) {
            assertTrue(applePageBackground(tint).luminance() <= 0.17f)
        }
    }

    @Test fun pageBackgroundKeepsTheHue() {
        val bg = applePageBackground(Color(0xFFF07818))
        assertTrue(bg.red > bg.green && bg.green > bg.blue)
    }

    @Test fun lightCoversGetTheCard() {
        assertTrue(applePageIsLight(Color(0xFFF5EFE0)))
        assertFalse(applePageIsLight(Color(0xFF123A5C)))
        assertFalse(applePageIsLight(Color(0xFF2E7D5B)))
    }
}
