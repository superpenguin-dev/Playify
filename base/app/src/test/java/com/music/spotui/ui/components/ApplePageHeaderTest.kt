package com.music.spotui.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.music.spotui.di.Palette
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
        // Brick red stays warm through the darkening, never teal or mud.
        val brick = applePageBackground(Color(0xFFB5503C))
        val (hue, sat, _) = Palette.hslOf(brick)
        assertTrue(hue < 40f && sat >= 0.4f)
    }

    @Test fun lightCoversGetTheCard() {
        assertTrue(applePageIsLight(Color(0xFFF5EFE0)))
        assertFalse(applePageIsLight(Color(0xFF123A5C)))
        assertFalse(applePageIsLight(Color(0xFF2E7D5B)))
    }

    @Test fun whiteCoverPicksTheLightColour() {
        // Bad: a white backdrop, a black jacket, red lettering, skin tones.
        // The muted swatch used to win and paint the page grey-olive.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFFF4F4F2) to 420,
                Color(0xFF17181A) to 350,
                Color(0xFFC1272D) to 80,
                Color(0xFF8A6F5C) to 110,
                Color(0xFF6B6F5E) to 60,
            ),
        )!!
        assertTrue(applePageIsLight(tint))
        // And the page under the card is neutral, not olive.
        val bg = applePageBackground(tint)
        assertTrue(kotlin.math.abs(bg.red - bg.green) < 0.08f)
    }

    @Test fun creamCoverPicksTheLightColour() {
        // Lust for Life: a cream backdrop is light, saturation notwithstanding.
        val tint = Palette.pageTintFromSwatches(
            listOf(Color(0xFFEEE6D6) to 480, Color(0xFF5A6E5A) to 180, Color(0xFF3C322D) to 160),
        )!!
        assertTrue(applePageIsLight(tint))
    }

    @Test fun brickCoverDoesNotPickTheTealSpine() {
        // Off the Wall: brick red, black suit, white shirt, a sliver of teal
        // at the edge. The page must come out warm, not turquoise.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFFB5503C) to 450,
                Color(0xFF14100E) to 300,
                Color(0xFFF2EEE6) to 150,
                Color(0xFF2E7D7B) to 35,
            ),
        )!!
        val (hue, _, _) = Palette.hslOf(tint)
        assertTrue(hue < 40f)
        assertFalse(applePageIsLight(tint))
    }

    @Test fun saturatedCoversKeepTheirColour() {
        // Taylor green and Kanye orange, each with darker and lighter shades.
        val green = Palette.pageTintFromSwatches(
            listOf(Color(0xFF2E7D5B) to 500, Color(0xFF173D2C) to 250, Color(0xFFD9C7A7) to 120),
        )!!
        assertTrue(Palette.hslOf(green).first in 120f..170f)
        val orange = Palette.pageTintFromSwatches(
            listOf(Color(0xFFF07818) to 550, Color(0xFF8A4A12) to 200, Color(0xFFF5EFE0) to 100),
        )!!
        assertTrue(Palette.hslOf(orange).first in 15f..45f)
    }
}
