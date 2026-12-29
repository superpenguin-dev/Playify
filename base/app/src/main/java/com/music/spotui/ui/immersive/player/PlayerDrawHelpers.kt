package com.music.spotui.ui.immersive.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate

/**
 * Paints a horizontal sheen band without rebuilding its brush every frame: [brush] spans
 * `0..bandWidth` and is translated to [startX], while the area outside the band is filled flat
 * with [baseColor].
 */
internal fun DrawScope.drawSweepBand(
    brush: Brush,
    baseColor: Color,
    startX: Float,
    bandWidth: Float,
    blendMode: BlendMode = DrawScope.DefaultBlendMode,
) {
    val width = size.width
    val endX = startX + bandWidth
    if (startX > 0f) {
        drawRect(baseColor, topLeft = Offset.Zero, size = Size(minOf(startX, width), size.height), blendMode = blendMode)
    }
    if (endX > 0f && startX < width) {
        translate(left = startX) {
            drawRect(brush, topLeft = Offset.Zero, size = Size(bandWidth, size.height), blendMode = blendMode)
        }
    }
    if (endX < width) {
        val rightStart = maxOf(endX, 0f)
        drawRect(baseColor, topLeft = Offset(rightStart, 0f), size = Size(width - rightStart, size.height), blendMode = blendMode)
    }
}

/** Reuses the hero cover's bottom fade brush while its geometry and fade share stay the same. */
internal class HeroFadeBrushCache {
    private var lastStartY = Float.NaN
    private var lastEndY = Float.NaN
    private var lastFadeShare = Float.NaN
    private var cached: Brush? = null

    fun get(startY: Float, endY: Float, fadeShare: Float): Brush {
        val current = cached
        if (current != null && lastStartY == startY && lastEndY == endY && lastFadeShare == fadeShare) {
            return current
        }
        // Smoothstep-shaped stops: a straight linear fade shows a visible edge where it
        // starts and where it ends; easing both ends melts the cover into the backdrop.
        return Brush.verticalGradient(
            0.00f to Color.Black,
            0.30f to Color.Black.copy(alpha = 1f - 0.16f * fadeShare),
            0.55f to Color.Black.copy(alpha = 1f - 0.50f * fadeShare),
            0.80f to Color.Black.copy(alpha = 1f - 0.84f * fadeShare),
            1.00f to Color.Black.copy(alpha = 1f - fadeShare),
            startY = startY,
            endY = endY,
        ).also {
            lastStartY = startY
            lastEndY = endY
            lastFadeShare = fadeShare
            cached = it
        }
    }
}

/** Scrims that melt the full-screen cover into the backdrop and keep the controls readable. */
internal val CanvasShade = Brush.verticalGradient(
    listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.8f)),
)

internal val TopHeroScrim = Brush.verticalGradient(
    0.00f to Color.Black.copy(alpha = 0.34f),
    0.45f to Color.Black.copy(alpha = 0.16f),
    0.75f to Color.Black.copy(alpha = 0.05f),
    1.00f to Color.Transparent,
)

internal val BottomHeroScrim = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.45f to Color.Black.copy(alpha = 0.18f),
    0.75f to Color.Black.copy(alpha = 0.38f),
    1.00f to Color.Black.copy(alpha = 0.58f),
)

internal val PortraitBackdropShade = Brush.verticalGradient(
    0.00f to Color.Transparent,
    0.42f to Color.Black.copy(alpha = 0.14f),
    0.72f to Color.Black.copy(alpha = 0.22f),
    1.00f to Color.Black.copy(alpha = 0.16f),
)

