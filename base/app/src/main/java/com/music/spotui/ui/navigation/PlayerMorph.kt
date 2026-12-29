/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The mini player becoming the full player: one expansion fraction (0 = the capsule as it sits
 * over the tab bar, 1 = the whole window) drives the container's rectangle, its corner radius,
 * the crossfade between the capsule's contents and the player's, and the dimming of the page
 * behind. A finger drags the fraction directly (the container's top edge follows the finger);
 * letting go snaps to the nearer end, a fast fling deciding on its own. The same state serves
 * the pull up on the capsule, the pull down on the full player, taps, the back button and
 * navigation closes, so the player always grows out of, and shrinks back into, the capsule
 * instead of sliding over it as a separate sheet.
 */
object PlayerMorphGeometry {
    /** A rectangle in window pixels. */
    data class RectPx(val left: Float, val top: Float, val width: Float, val height: Float)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** The container at [fraction]: the capsule's rectangle grown to the whole window. */
    fun rect(mini: RectPx, windowWidth: Float, windowHeight: Float, fraction: Float): RectPx {
        val f = fraction.coerceIn(0f, 1f)
        return RectPx(
            left = lerp(mini.left, 0f, f),
            top = lerp(mini.top, 0f, f),
            width = lerp(mini.width, windowWidth, f),
            height = lerp(mini.height, windowHeight, f),
        )
    }

    /** The capsule's radius flattening to square as it becomes the window. */
    fun cornerRadiusPx(miniRadiusPx: Float, fraction: Float): Float =
        miniRadiusPx * (1f - fraction.coerceIn(0f, 1f))

    /**
     * The fraction after dragging [dyPx] from [start] (down is positive, so pulling up grows):
     * the container's top edge travels [travelPx] between the capsule and the window top, and
     * the finger moves it one to one.
     */
    fun fractionAfterDrag(start: Float, dyPx: Float, travelPx: Float): Float =
        (start - dyPx / travelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)

    /**
     * Where a released drag settles: a fling faster than [FLING_VELOCITY] decides either way,
     * otherwise the player opens once it has been pulled a good third of the way.
     */
    fun snapTarget(fraction: Float, velocityYPxPerSec: Float): Float = when {
        velocityYPxPerSec <= -FLING_VELOCITY -> 1f
        velocityYPxPerSec >= FLING_VELOCITY -> 0f
        fraction >= OPEN_THRESHOLD -> 1f
        else -> 0f
    }

    /**
     * The full player's contents fade in late: the container is anchored at the capsule and
     * reveals the player as it grows, so the contents must not be fully there while the
     * container's top edge is still in the lower half of the window — that read as the player
     * appearing in the middle of the screen instead of growing out of the capsule.
     */
    fun contentAlpha(fraction: Float): Float = ((fraction - 0.28f) / 0.52f).coerceIn(0f, 1f)

    /** The capsule's contents stay while the container is still capsule-shaped, then hand over. */
    fun miniAlpha(fraction: Float): Float = 1f - ((fraction - 0.12f) / 0.30f).coerceIn(0f, 1f)

    /**
     * The growing container's own fill. Without it the morph was invisible until the player's
     * contents faded in mid-window; with it the capsule visibly grows from where it sits,
     * taking over as the capsule's glass contents fade.
     */
    fun surfaceAlpha(fraction: Float): Float = ((fraction - 0.04f) / 0.26f).coerceIn(0f, 1f)

    /**
     * Where the window-sized player content's top sits in the window at [fraction]: anchored
     * to the capsule's bottom edge at 0 (the controls end where the capsule ends, the cover
     * still clipped above), settling to the window top at 1. The content rises with the
     * container instead of being revealed in place.
     */
    fun contentTopPx(mini: RectPx, windowHeight: Float, fraction: Float): Float =
        lerp(mini.top + mini.height - windowHeight, 0f, fraction.coerceIn(0f, 1f))

    /** The page behind dims a little as the player takes over, and no more than that. */
    fun scrimAlpha(fraction: Float): Float = 0.28f * fraction.coerceIn(0f, 1f)

    const val FLING_VELOCITY = 1_000f
    const val OPEN_THRESHOLD = 0.35f
}

/** The morph's settle spring: the sheet's soft, critically damped landing, on the fraction. */
fun playerMorphSpec(reduceMotion: Boolean): AnimationSpec<Float> =
    if (reduceMotion) snap()
    else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 150f, visibilityThreshold = 0.001f)

/**
 * The shared morph state, owned by [PlayerSheet]: the animated fraction, the finger's hold on
 * it while dragging, and where the capsule currently sits in the window.
 */
class PlayerMorphState {
    /** The settled/animating fraction; while [held] is set, the finger's value wins. */
    val fraction = Animatable(0f)

    /** The fraction under the finger, or null when no finger holds the player. */
    var held by mutableStateOf<Float?>(null)
        private set

    /** The capsule's rectangle in the window, recorded by the mini player as it is laid out. */
    var miniBounds by mutableStateOf<PlayerMorphGeometry.RectPx?>(null)

    /** Fraction velocity (per second) a release handed to the settle spring. */
    var releaseVelocity = 0f

    private var dragStart = 0f
    private var dragTravel = 1f
    private var dragDy = 0f

    /** The fraction to draw now. Read in composition: it follows both the spring and the finger. */
    val current: Float get() = held ?: fraction.value

    /** How far the container's top edge travels between the capsule and the window top. */
    val travelPx: Float get() = (miniBounds?.top ?: 0f).takeIf { it > 1f } ?: dragTravel

    /** The finger takes hold: [travelPx] is the top edge's full travel, for one-to-one dragging. */
    fun beginDrag(travelPx: Float) {
        dragStart = current
        dragTravel = travelPx.coerceAtLeast(1f)
        dragDy = 0f
        held = dragStart
    }

    /** The finger moved [deltaPx] since the last event (down positive). */
    fun dragDelta(deltaPx: Float) {
        if (held == null) return
        dragDy += deltaPx
        held = PlayerMorphGeometry.fractionAfterDrag(dragStart, dragDy, dragTravel)
    }

    /**
     * The finger lets go at [velocityYPxPerSec]: returns the fraction to settle to and the
     * fraction it was released at, and records the release velocity for the spring. The caller
     * snaps [fraction] to the released value, clears the hold with [clearHeld], then either
     * animates [fraction] itself or flips [PlayerSheet.open] and lets the overlay animate.
     */
    fun release(velocityYPxPerSec: Float): Pair<Float, Float> {
        val at = current
        releaseVelocity = -velocityYPxPerSec / dragTravel.coerceAtLeast(1f)
        return PlayerMorphGeometry.snapTarget(at, velocityYPxPerSec) to at
    }

    fun clearHeld() {
        held = null
    }
}
