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
        // Bad: the white backdrop split over several pale swatches, a black
        // jacket, and red lettering that is only an accent. Summed, the
        // light area wins; the red must not colour the whole page (it did,
        // when saturation outvoted area), and neither may a grey-olive.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFFF7F7F5) to 180,
                Color(0xFFE8E6E1) to 90,
                Color(0xFFD8D2CC) to 60,
                Color(0xFF17181A) to 380,
                Color(0xFF2A2B2E) to 120,
                Color(0xFFC1272D) to 70,
                Color(0xFF8A6F5C) to 100,
            ),
        )!!
        assertTrue(applePageIsLight(tint))
        // And the page under the card is neutral, not red or olive.
        val bg = applePageBackground(tint)
        assertTrue(kotlin.math.abs(bg.red - bg.green) < 0.08f)
    }

    @Test fun colouredAccentOnNeutralCoverStaysNeutral() {
        // A black cover with a small saturated logo: the accent is far too
        // small next to the neutrals to carry the page.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFF101012) to 600,
                Color(0xFF3A3A3E) to 200,
                Color(0xFFC1272D) to 80,
                Color(0xFFF2F2F0) to 120,
            ),
        )!!
        assertFalse(applePageIsLight(tint))
        assertTrue(Palette.hslOf(tint).second < 0.12f)
    }

    @Test fun creamCoverPicksTheLightColour() {
        // Lust for Life: a cream backdrop is light, saturation notwithstanding.
        val tint = Palette.pageTintFromSwatches(
            listOf(Color(0xFFEEE6D6) to 480, Color(0xFF5A6E5A) to 180, Color(0xFF3C322D) to 160),
        )!!
        assertTrue(applePageIsLight(tint))
    }

    @Test fun brickCoverDoesNotPickTheTealSpine() {
        // Off the Wall: the brick wall split over several warm tones, black
        // suit, white shirt, an olive shadow tone and a sliver of teal at
        // the edge. The warm family is the largest area, so the page comes
        // out warm red-brown — not turquoise, and not the olive the muted
        // shadow swatch (plus a saturation boost) used to produce.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFFB5503C) to 220,
                Color(0xFF9C4A38) to 140,
                Color(0xFFC47A5E) to 90,
                Color(0xFF14100E) to 300,
                Color(0xFFF2EEE6) to 140,
                Color(0xFF6B6242) to 80,
                Color(0xFF2E7D7B) to 30,
            ),
        )!!
        val (hue, _, _) = Palette.hslOf(tint)
        assertTrue(hue < 40f)
        assertFalse(applePageIsLight(tint))
        val (bgHue, bgSat, _) = Palette.hslOf(applePageBackground(tint))
        assertTrue(bgHue < 40f && bgSat >= 0.3f)
    }

    @Test fun meadowCoverStaysGreenUnderABrightSky() {
        // Hunger Games: green meadows carry the cover, the bright sky and
        // clouds must not pull it into the light card variant.
        val tint = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFF4A6B2F) to 260,
                Color(0xFF6B8F3E) to 180,
                Color(0xFF2E4A22) to 140,
                Color(0xFFBFD3E0) to 150,
                Color(0xFFF2EDE4) to 80,
                Color(0xFF8A7A68) to 120,
                Color(0xFFB03A48) to 70,
            ),
        )!!
        assertTrue(Palette.hslOf(tint).first in 60f..140f)
        assertFalse(applePageIsLight(tint))
    }

    @Test fun whiteFrameIsCroppedFromTheCard() {
        // Heroes & Villains: a wide uniform white frame around a dark motif.
        // The frame is detected so the card can zoom past it; without the
        // crop the motif sat tiny inside a second white frame.
        val n = 64
        val frame = 8
        val grid = List(n) { y -> List(n) { x -> x < frame || x >= n - frame || y < frame || y >= n - frame } }
        val inset = Palette.lightBorderInset(grid)
        assertTrue(inset in 0.10f..0.15f)
    }

    @Test fun whiteBackdropIsNotAFrame() {
        // Bad: white backdrop, but the motif reaches the edges, so no side
        // is a solid light run and nothing is cropped away.
        val n = 64
        val grid = List(n) { y -> List(n) { x -> !(x in 20..44 && y > 8) && !(x > 52 && y in 10..50) } }
        assertTrue(Palette.lightBorderInset(grid) == 0f)
        // A dark cover has no light frame either.
        assertTrue(Palette.lightBorderInset(List(n) { List(n) { false } }) == 0f)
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
        // SZA's ocean: deep blue, foam, skin.
        val blue = Palette.pageTintFromSwatches(
            listOf(
                Color(0xFF0F3A5C) to 520,
                Color(0xFF1D5A7A) to 220,
                Color(0xFFDDE8EC) to 90,
                Color(0xFF8A6F5C) to 90,
            ),
        )!!
        assertTrue(Palette.hslOf(blue).first in 190f..230f)
    }
}
