package com.music.spotui.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A slow, seamless zoom in and back out. The smallest scale stays above 1 so the drift below
 * never uncovers an edge of the crop.
 */
internal fun artworkLoopScale(ms: Long): Float =
    (1.035 - 0.015 * cos((ms % 16000L) * (2 * PI / 16000))).toFloat()

/** A small, seamless drift keeps the original album cover moving without replacing it. */
internal fun artworkLoopPanX(ms: Long): Float =
    (sin((ms % 24000L) * (2 * PI / 24000)) * 0.006).toFloat()

internal fun artworkLoopPanY(ms: Long): Float =
    (sin((ms % 24000L) * (2 * PI / 24000) + PI / 2) * 0.006).toFloat()

@Composable
internal fun Modifier.artworkLoop(visibleAndPlaying: Boolean): Modifier {
    val reduceMotion = com.music.spotui.ui.look.rememberReduceMotion()
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    val enabled = visibleAndPlaying &&
        com.music.spotui.data.preferences.CoverAnimationPref.on &&
        !reduceMotion &&
        !energy.policy.lowPower
    // The zoom eases in when playback starts and back out when it pauses or the setting is
    // turned off, instead of snapping the cover to its still size.
    val amplitude by animateFloatAsState(
        targetValue = if (enabled) 1f else 0f,
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "artworkLoopAmplitude",
    )
    val clock = rememberFrameClock(enabled || amplitude > 0.001f, 60)
    if (amplitude <= 0.001f) return this
    return clipToBounds().graphicsLayer {
        val ms = clock.value / 1_000_000L
        val scale = 1f + (artworkLoopScale(ms) - 1f) * amplitude
        scaleX = scale
        scaleY = scale
        translationX = size.width * artworkLoopPanX(ms) * amplitude
        translationY = size.height * artworkLoopPanY(ms) * amplitude
    }
}
