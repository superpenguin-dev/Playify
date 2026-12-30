package com.music.spotui.di

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition

/**
 * Side of the cover decode for colours and the mesh gradient. Glide keys its decodes on the size,
 * so one size means the cover is decoded once for both.
 */
const val COVER_DECODE_PX = 128

class Palette {
    companion object {
        /** The tint when a cover gives none (none loaded). */
        val NEUTRAL = Color(0xFF2A2A2A)
        // Cover colours already computed (process-wide): a screen opening on a known
        // cover gets its colour in the first frame instead of popping in afterwards.
        private val colors = java.util.Collections.synchronizedMap(object : java.util.LinkedHashMap<String, Color>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?) = size > 200
        })
        fun cachedSecond(imageUrl: String): Color? = colors["2|$imageUrl"]
        fun cachedFirst(imageUrl: String): Color? = colors["1|$imageUrl"]
        fun cachedPage(imageUrl: String): Color? = colors["3|$imageUrl"]

        /** Hue (degrees), saturation and lightness of a colour, each saturation/lightness 0..1. */
        internal fun hslOf(c: Color): Triple<Float, Float, Float> {
            val max = maxOf(c.red, c.green, c.blue)
            val min = minOf(c.red, c.green, c.blue)
            val l = (max + min) / 2f
            val d = max - min
            if (d < 0.0001f) return Triple(0f, 0f, l)
            val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
            val h = when (max) {
                c.red -> 60f * (((c.green - c.blue) / d) % 6f)
                c.green -> 60f * ((c.blue - c.red) / d + 2f)
                else -> 60f * ((c.red - c.green) / d + 4f)
            }
            return Triple((h + 360f) % 360f, s, l)
        }

        /** The colour of a hue/saturation/lightness triple; inverse of [hslOf]. */
        internal fun colorFromHsl(h: Float, s: Float, l: Float): Color {
            val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
            val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
            val m = l - c / 2f
            val (r, g, b) = when {
                h < 60f -> Triple(c, x, 0f)
                h < 120f -> Triple(x, c, 0f)
                h < 180f -> Triple(0f, c, x)
                h < 240f -> Triple(0f, x, c)
                h < 300f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            return Color(r + m, g + m, b + m)
        }

        /**
         * The colour an album / playlist page sits on, picked from the cover's
         * palette swatches (colour to population). Not the muted swatch: that
         * target happily returned a grey-olive shadow tone for a white cover
         * (Bad) and a sliver of teal spine for a brick-red one (Off the Wall).
         * A cover that is mostly near-white returns that light colour, so the
         * page takes its light card variant; otherwise the winner is a
         * saturated colour that actually covers a good part of the artwork,
         * so its hue is recognisably the cover's.
         */
        internal fun pageTintFromSwatches(swatches: List<Pair<Color, Int>>): Color? {
            val total = swatches.sumOf { it.second }.toFloat()
            if (total <= 0f) return null
            // Cream counts as light too: at that lightness even a beige has
            // a fair HSL saturation, so the saturation cap stays generous.
            val light = swatches.filter { val (_, s, l) = hslOf(it.first); l >= 0.82f && s <= 0.55f }
            if (light.sumOf { it.second } / total >= 0.28f) {
                val pop = light.sumOf { it.second }.toFloat()
                return Color(
                    light.sumOf { (it.first.red * it.second).toDouble() }.toFloat() / pop,
                    light.sumOf { (it.first.green * it.second).toDouble() }.toFloat() / pop,
                    light.sumOf { (it.first.blue * it.second).toDouble() }.toFloat() / pop,
                )
            }
            fun score(c: Color, population: Int): Float {
                val (_, s, l) = hslOf(c)
                // Mid lightness carries a page; near-black and near-white do not,
                // and a grey only wins when the cover has no colour at all.
                val lightnessFit = 1f - kotlin.math.abs(l - 0.42f) / 0.58f
                return kotlin.math.sqrt(population / total) *
                    (0.15f + s) * lightnessFit.coerceAtLeast(0.1f)
            }
            return swatches.maxByOrNull { score(it.first, it.second) }?.first
        }

        /**
         * The first colour carries white text and icons (the mini player, the player's gradient). A
         * cover with no dark swatch gave its dominant colour, a pale yellow or pink the white text
         * vanished on: darkened, same hue, until white reads on it.
         */
        internal fun readableUnderWhite(c: Color): Color {
            var out = c
            var t = 0f
            while (out.luminance() > MAX_TINT_LUMINANCE && t < 0.8f) {
                t += 0.05f
                out = androidx.compose.ui.graphics.lerp(c, Color.Black, t)
            }
            return out
        }

        /** White on a colour of this luminance has a contrast ratio of about 5.5:1. */
        private const val MAX_TINT_LUMINANCE = 0.14f
    }

    fun extractFirstColorFromImageUrl(context: Context, imageUrl: String, onColorExtracted: (Color) -> Unit) {
        val key = "1|$imageUrl"
        colors[key]?.let { onColorExtracted(it); return }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    Palette.from(resource).generate { palette ->
                        val dominantColor = palette?.let { it.darkVibrantSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                        dominantColor?.let {
                            val argbColor = readableUnderWhite(Color(it or (0xFF shl 24)))
                            colors[key] = argbColor; onColorExtracted(argbColor)
                        }
                        val secondKey = "2|$imageUrl"
                        val secondRgb = palette?.let { it.mutedSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                        if (secondRgb != null) {
                            synchronized(colors) {
                                if (!colors.containsKey(secondKey)) colors[secondKey] = Color(secondRgb or (0xFF shl 24))
                            }
                        }
                    }
                }

                override fun onLoadCleared(placeholder: Drawable?) {}

                // No cover (failed load): a neutral tint, never the song before's.
                override fun onLoadFailed(errorDrawable: Drawable?) { onColorExtracted(NEUTRAL) }
            })
    }
    fun extractSecondColorFromCoverUrl(context: Context, imageUrl: String, onColorExtracted: (Color) -> Unit) {
        val key = "2|$imageUrl"
        colors[key]?.let { onColorExtracted(it); return }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    // Let Palette downscale off the main thread and recycle its temporary bitmap.
                    Palette
                        .from(resource)
                        .resizeBitmapArea(50 * 50)
                        .generate { palette ->
                            val lightVibrantColor = palette?.let { it.mutedSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                            lightVibrantColor?.let {
                                val argbColor = Color(it or (0xFF shl 24))
                                colors[key] = argbColor; onColorExtracted(argbColor)
                            }
                            val firstKey = "1|$imageUrl"
                            val firstRgb = palette?.let { it.darkVibrantSwatch ?: it.darkMutedSwatch ?: it.dominantSwatch ?: it.vibrantSwatch }?.rgb
                            if (firstRgb != null) {
                                synchronized(colors) {
                                    if (!colors.containsKey(firstKey)) colors[firstKey] = readableUnderWhite(Color(firstRgb or (0xFF shl 24)))
                                }
                            }
                        }
                }

                override fun onLoadCleared(placeholder: Drawable?) {}

                // No cover (failed load): a neutral tint, never the song before's.
                override fun onLoadFailed(errorDrawable: Drawable?) { onColorExtracted(NEUTRAL) }
            })
    }

    /**
     * The album / playlist page colour: [pageTintFromSwatches] over the whole
     * cover's swatches, cached under its own key so a muted second colour
     * cached earlier cannot leak onto the page.
     */
    fun extractPageColorFromCoverUrl(context: Context, imageUrl: String, onColorExtracted: (Color) -> Unit) {
        val key = "3|$imageUrl"
        colors[key]?.let { onColorExtracted(it); return }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    Palette.from(resource).resizeBitmapArea(50 * 50).generate { palette ->
                        val swatches = palette?.swatches.orEmpty()
                            .map { Color(it.rgb or (0xFF shl 24)) to it.population }
                        val tint = pageTintFromSwatches(swatches)
                        if (tint != null) {
                            colors[key] = tint; onColorExtracted(tint)
                        } else onColorExtracted(NEUTRAL)
                    }
                }

                override fun onLoadCleared(placeholder: Drawable?) {}

                override fun onLoadFailed(errorDrawable: Drawable?) { onColorExtracted(NEUTRAL) }
            })
    }
}