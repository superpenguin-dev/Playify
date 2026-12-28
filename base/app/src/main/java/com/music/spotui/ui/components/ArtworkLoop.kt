package com.music.spotui.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun artworkLoopScale(ms: Long): Float =
    (1.02 - 0.02 * cos((ms % 12000L) * (2 * PI / 12000))).toFloat()

/** A small, seamless drift keeps the original album cover moving without replacing it. */
internal fun artworkLoopPanX(ms: Long): Float =
    (sin((ms % 18000L) * (2 * PI / 18000)) * 0.008).toFloat()

internal fun artworkLoopPanY(ms: Long): Float =
    (sin((ms % 18000L) * (2 * PI / 18000) + PI / 2) * 0.008).toFloat()

@Composable
internal fun Modifier.artworkLoop(visibleAndPlaying: Boolean): Modifier {
    if (!visibleAndPlaying || !com.music.spotui.data.preferences.ArtworkLoopPref.on || com.music.spotui.ui.look.rememberReduceMotion()) return this
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    if (energy.policy.lowPower) return this
    val clock = rememberFrameClock(true, 24)
    return clipToBounds().graphicsLayer {
        val ms = clock.value / 1_000_000L
        val scale = artworkLoopScale(ms)
        scaleX = scale
        scaleY = scale
        translationX = size.width * artworkLoopPanX(ms)
        translationY = size.height * artworkLoopPanY(ms)
    }
}
