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
        fun cachedPage(imageUrl: String): Color? = colors["4|$imageUrl"]
        // The uniform light frame some covers carry (Heroes & Villains), as a
        // fraction of the side, so the card can crop it away instead of
        // showing the motif tiny inside a second white frame.
        private val borderInsets = java.util.Collections.synchronizedMap(mutableMapOf<String, Float>())
        fun cachedBorderInset(imageUrl: String): Float? = borderInsets[imageUrl]

        /**
         * The inset of a uniform light frame around a cover, as a fraction of
         * the side (0 = none). [light] marks the near-white, near-neutral
         * pixels of a small square sample. A frame is only a frame when all
         * four sides start with solid light runs of a similar depth: a white
         * backdrop the motif reaches into (Bad, Lust for Life) breaks the
         * runs and stays uncropped.
         */
        internal fun lightBorderInset(light: List<List<Boolean>>): Float {
            val n = light.size
            if (n < 16 || light.any { it.size != n }) return 0f
            fun rowRun(fromTop: Boolean): Int {
                var run = 0
                while (run < n / 3) {
                    val row = light[if (fromTop) run else n - 1 - run]
                    if (row.count { it } < n * 0.97f) break
                    run++
                }
                return run
            }
            fun colRun(fromLeft: Boolean): Int {
                var run = 0
                while (run < n / 3) {
                    val col = if (fromLeft) run else n - 1 - run
                    if (light.count { it[col] } < n * 0.97f) break
                    run++
                }
                return run
            }
            val runs = listOf(rowRun(true), rowRun(false), colRun(true), colRun(false))
            val inset = runs.min()
            // A real frame is a few percent deep on every side and roughly
            // even; a sliver on one side is the artwork, not a frame.
            if (inset < n * 0.04f || runs.max() > inset * 1.8f + 2) return 0f
            return (inset.toFloat() / n).coerceAtMost(0.22f)
        }

        /** [lightBorderInset] of a decoded cover, sampled on a 64×64 grid. */
        internal fun lightBorderInset(bitmap: Bitmap): Float {
            val n = 64
            val small = Bitmap.createScaledBitmap(bitmap, n, n, true)
            val pixels = IntArray(n * n)
            small.getPixels(pixels, 0, n, 0, 0, n, n)
            if (small !== bitmap) small.recycle()
            val light = List(n) { y ->
                List(n) { x ->
                    val c = Color(pixels[y * n + x] or (0xFF shl 24))
                    val (_, s, l) = hslOf(c)
                    l >= 0.90f && s <= 0.14f
                }
            }
            return lightBorderInset(light)
        }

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
         * palette swatches (colour to population) by area, the way Apple picks
         * a cover's dominant background. Saturation must not outvote area: a
         * score that rewarded it painted Bad's page the red of its small
         * lettering, and a muted olive shadow swatch won Off the Wall over
         * its brick wall. So swatches are clustered first — light neutrals
         * summed together (a white backdrop split over several pale swatches
         * still counts as one), chromatic swatches by a 35-degree hue window
         * (brick, skin and shadow browns are one warm family) — and the
         * largest family wins. A chromatic family only carries the page when
         * it covers a real part of the artwork next to the neutrals, so an
         * accent (lettering, a logo) never colours the whole page.
         */
        internal fun pageTintFromSwatches(swatches: List<Pair<Color, Int>>): Color? {
            val total = swatches.sumOf { it.second }.toFloat()
            if (total <= 0f) return null
            fun average(group: List<Pair<Color, Int>>): Color {
                val pop = group.sumOf { it.second }.toFloat()
                return Color(
                    group.sumOf { (it.first.red * it.second).toDouble() }.toFloat() / pop,
                    group.sumOf { (it.first.green * it.second).toDouble() }.toFloat() / pop,
                    group.sumOf { (it.first.blue * it.second).toDouble() }.toFloat() / pop,
                )
            }
            fun share(group: List<Pair<Color, Int>>) = group.sumOf { it.second } / total
            // Cream counts as light too: at that lightness even a beige has
            // a fair HSL saturation, so the saturation cap stays generous;
            // pale greys count at a lower lightness when they are near-neutral.
            val light = swatches.filter {
                val (_, s, l) = hslOf(it.first)
                (l >= 0.80f && s <= 0.45f) || (l >= 0.70f && s <= 0.18f)
            }
            val neutral = swatches.filter { val (_, s, l) = hslOf(it.first); s < 0.12f || l < 0.10f }
            // The largest chromatic hue family: every swatch as the start of
            // a 35-degree window (duplicated past 360 for the wrap), summed
            // by population. Area decides, saturation only gates membership.
            val chromatic = swatches
                .map { Triple(it.first, it.second, hslOf(it.first)) }
                .filter { it.third.second >= 0.12f && it.third.third in 0.10f..0.82f }
                .sortedBy { it.third.first }
            var family: List<Pair<Color, Int>> = emptyList()
            for (start in chromatic.indices) {
                val window = chromatic.indices.mapNotNull { offset ->
                    val swatch = chromatic[(start + offset) % chromatic.size]
                    val hue = swatch.third.first + if (start + offset >= chromatic.size) 360f else 0f
                    if (hue - chromatic[start].third.first <= 35f) swatch.first to swatch.second else null
                }
                if (window.sumOf { it.second } > family.sumOf { it.second }) family = window
            }
            // A mostly light cover takes the light card variant, unless a
            // chromatic family clearly outweighs the light area (a bright
            // sky over green meadows stays a green page).
            if (share(light) >= 0.16f && share(light) >= share(family) * 0.75f) return average(light)
            if (share(family) >= 0.16f && share(family) >= share(neutral) * 0.55f) return average(family)
            // No family carries the page (a black-and-white cover with a
            // coloured accent): the dominant neutral does.
            if (light.isNotEmpty() && share(light) >= share(neutral) * 0.6f) return average(light)
            return neutral.maxByOrNull { it.second }?.first
                ?: swatches.maxByOrNull { it.second }?.first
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
        val key = "4|$imageUrl"
        colors[key]?.let { onColorExtracted(it); return }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    borderInsets[imageUrl] = lightBorderInset(resource)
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

    /** The cover's light-frame inset ([lightBorderInset]), for the card crop. */
    fun extractBorderInset(context: Context, imageUrl: String, onInset: (Float) -> Unit) {
        borderInsets[imageUrl]?.let { onInset(it); return }
        Glide.with(context)
            .asBitmap()
            .load(imageUrl)
            .override(COVER_DECODE_PX, COVER_DECODE_PX)
            .disallowHardwareConfig()
            .into(object : CustomTarget<Bitmap>() {
                override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                    val inset = lightBorderInset(resource)
                    borderInsets[imageUrl] = inset; onInset(inset)
                }

                override fun onLoadCleared(placeholder: Drawable?) {}
                override fun onLoadFailed(errorDrawable: Drawable?) { onInset(0f) }
            })
    }
}