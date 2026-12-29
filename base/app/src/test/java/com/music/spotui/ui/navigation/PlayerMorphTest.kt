/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerMorphTest {
    private val mini = PlayerMorphGeometry.RectPx(left = 42f, top = 2100f, width = 996f, height = 168f)

    @Test fun rectIsTheCapsuleAtZeroAndTheWindowAtOne() {
        assertEquals(mini, PlayerMorphGeometry.rect(mini, 1080f, 2400f, 0f))
        assertEquals(
            PlayerMorphGeometry.RectPx(0f, 0f, 1080f, 2400f),
            PlayerMorphGeometry.rect(mini, 1080f, 2400f, 1f),
        )
    }

    @Test fun rectInterpolatesAndClamps() {
        val half = PlayerMorphGeometry.rect(mini, 1080f, 2400f, 0.5f)
        assertEquals(21f, half.left, 0.001f)
        assertEquals(1050f, half.top, 0.001f)
        assertEquals(1038f, half.width, 0.001f)
        assertEquals(1284f, half.height, 0.001f)
        assertEquals(mini, PlayerMorphGeometry.rect(mini, 1080f, 2400f, -1f))
        assertEquals(2400f, PlayerMorphGeometry.rect(mini, 1080f, 2400f, 2f).height, 0.001f)
    }

    @Test fun cornerRadiusFlattens() {
        assertEquals(84f, PlayerMorphGeometry.cornerRadiusPx(84f, 0f), 0.001f)
        assertEquals(42f, PlayerMorphGeometry.cornerRadiusPx(84f, 0.5f), 0.001f)
        assertEquals(0f, PlayerMorphGeometry.cornerRadiusPx(84f, 1f), 0.001f)
    }

    @Test fun dragFollowsTheFingerOneToOne() {
        // The top edge travels 2100px; pulling up half of that is half open.
        assertEquals(0.5f, PlayerMorphGeometry.fractionAfterDrag(0f, -1050f, 2100f), 0.001f)
        assertEquals(0.5f, PlayerMorphGeometry.fractionAfterDrag(1f, 1050f, 2100f), 0.001f)
        assertEquals(1f, PlayerMorphGeometry.fractionAfterDrag(0f, -9999f, 2100f), 0.001f)
        assertEquals(0f, PlayerMorphGeometry.fractionAfterDrag(0f, 300f, 2100f), 0.001f)
    }

    @Test fun snapDecidesByFlingThenByDistance() {
        assertEquals(1f, PlayerMorphGeometry.snapTarget(0.1f, -1500f), 0f)
        assertEquals(0f, PlayerMorphGeometry.snapTarget(0.9f, 1500f), 0f)
        assertEquals(1f, PlayerMorphGeometry.snapTarget(0.35f, 0f), 0f)
        assertEquals(0f, PlayerMorphGeometry.snapTarget(0.34f, 0f), 0f)
        assertEquals(1f, PlayerMorphGeometry.snapTarget(0.9f, 200f), 0f)
        assertEquals(0f, PlayerMorphGeometry.snapTarget(0.1f, -200f), 0f)
    }

    @Test fun crossfadeAndScrimStayInRange() {
        assertEquals(0f, PlayerMorphGeometry.contentAlpha(0f), 0.001f)
        assertEquals(1f, PlayerMorphGeometry.contentAlpha(1f), 0.001f)
        assertEquals(1f, PlayerMorphGeometry.miniAlpha(0f), 0.001f)
        assertEquals(0f, PlayerMorphGeometry.miniAlpha(0.5f), 0.001f)
        assertEquals(0f, PlayerMorphGeometry.scrimAlpha(0f), 0.001f)
        assertEquals(0.28f, PlayerMorphGeometry.scrimAlpha(1f), 0.001f)
    }
}
