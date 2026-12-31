package com.music.spotui.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.music.spotui.data.preferences.MixingAnimationPref
import com.music.spotui.ui.look.rememberReduceMotion

/**
 * Apple Music's "Mixing" track-change feel, on top of the flicker fix's crossfade: the incoming
 * cover settles from a slight overscale with a small slide, the credits slide/fade in with it,
 * and while a real mix is heard (AutoMix or a crossfade overlap) the cover stays grown a
 * little — in Apple's video the sleeve is visibly larger during "Mixing" and relaxes after.
 * Read the values in a layer block; nothing recomposes per frame.
 */
@Stable
class MixingTransition internal constructor() {
    /** 0 at the track change, 1 settled. */
    internal val change = Animatable(1f)
    /** 0 no mix heard, 1 fully in the mix. */
    internal val mix = Animatable(0f)

    fun coverScale(): Float = mixingCoverScale(change.value, mix.value)
    fun coverSlideFrac(): Float = mixingCoverSlide(change.value)
    fun titleSlideFrac(): Float = mixingTitleSlide(change.value)
    fun titleAlpha(): Float = mixingTitleAlpha(change.value)
    fun mixingAmount(): Float = mix.value
}

/** Overscale settle on a change plus the grown sleeve while mixing; 1 at rest. */
internal fun mixingCoverScale(change: Float, mix: Float): Float {
    val c = change.coerceIn(0f, 1f)
    val m = mix.coerceIn(0f, 1f)
    return 1f + 0.035f * (1f - c) * (1f - c) + 0.045f * m
}

/** The cover drifts in from the right a touch (fraction of its width); 0 settled. */
internal fun mixingCoverSlide(change: Float): Float {
    val c = change.coerceIn(0f, 1f)
    return 0.03f * (1f - c) * (1f - c)
}

/** Credits follow the cover's slide, a little further (fraction of the row width). */
internal fun mixingTitleSlide(change: Float): Float {
    val c = change.coerceIn(0f, 1f)
    return 0.05f * (1f - c) * (1f - c)
}

/** Credits dip to invisible mid-change (where the words swap) and back; no hard pop. */
internal fun mixingTitleAlpha(change: Float): Float {
    val c = change.coerceIn(0f, 1f)
    return kotlin.math.abs(1f - 2f * c).let { it * it * (3f - 2f * it) }
}

/**
 * The transition for the song shown: [songKey] changing (skip button, swipe landing, auto
 * advance, a mix handing over) plays the settle; [mixing] being heard grows the sleeve and
 * holds it until the mix is over. Reduce motion or the setting off: a still state at rest,
 * so callers can apply it unconditionally.
 */
@Composable
fun rememberMixingTransition(songKey: String, mixing: Boolean): MixingTransition {
    val reduceMotion = rememberReduceMotion()
    val on = MixingAnimationPref.on && !reduceMotion
    val transition = remember { MixingTransition() }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(songKey, on) {
        if (first) { first = false; return@LaunchedEffect }
        if (!on || songKey.isBlank()) { transition.change.snapTo(1f); return@LaunchedEffect }
        transition.change.snapTo(0f)
        transition.change.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(mixing, on) {
        val target = if (on && mixing) 1f else 0f
        if (transition.mix.value != target) {
            transition.mix.animateTo(target, tween(600, easing = FastOutSlowInEasing))
        }
    }
    return transition
}
