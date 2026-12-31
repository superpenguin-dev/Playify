package com.music.spotui.ui.components

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.bumptech.glide.Glide
import com.bumptech.glide.RequestBuilder
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.music.spotui.ui.look.rememberReduceMotion

/**
 * A cover that never flickers on a track change: the previous bitmap stays on screen until the
 * next one has actually loaded, then the new one crossfades over it. GlideImage with a loading
 * placeholder flashed grey/black for a frame or two whenever the model changed — worst when the
 * same artwork came back under a different URL (the swipe's neighbour cover handing over to the
 * player's own), which is exactly what a skip does.
 */
@Composable
fun SmoothCoverImage(
    url: String?,
    modifier: Modifier = Modifier,
    decodePx: Int = 640,
    fadeMs: Int = 240,
    transform: (RequestBuilder<Bitmap>) -> RequestBuilder<Bitmap> = { it },
) {
    val context = LocalContext.current
    val reduceMotion = rememberReduceMotion()
    var shown by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }
    var previous by remember { mutableStateOf<Bitmap?>(null) }
    val fade = remember { Animatable(1f) }
    // Targets kept alive while their bitmap is on screen; Glide may recycle a cleared target's.
    val targets = remember { mutableListOf<CustomTarget<Bitmap>>() }

    DisposableEffect(url, decodePx) {
        val clean = url?.takeIf { it.isNotBlank() }
        if (clean == null || clean == shown?.first) {
            return@DisposableEffect onDispose { }
        }
        var alive = true
        val target = object : CustomTarget<Bitmap>() {
            override fun onResourceReady(resource: Bitmap, transition: Transition<in Bitmap>?) {
                if (!alive || shown?.first == clean) return
                previous = shown?.second
                shown = clean to resource
            }
            override fun onLoadCleared(placeholder: Drawable?) = Unit
        }
        targets += target
        transform(Glide.with(context.applicationContext).asBitmap().load(clean).override(decodePx, decodePx))
            .into(target)
        onDispose {
            alive = false
            // Only the targets whose bitmap left the screen are cleared, and only once the
            // crossfade over them is done; the fade effect below trims the list.
            if (targets.size > 3) {
                val stale = targets.dropLast(3)
                targets.removeAll(stale)
                stale.forEach { Glide.with(context.applicationContext).clear(it) }
            }
        }
    }
    LaunchedEffect(shown?.first) {
        if (previous == null || reduceMotion) {
            fade.snapTo(1f)
        } else {
            fade.snapTo(0f)
            fade.animateTo(1f, tween(fadeMs, easing = FastOutSlowInEasing))
            previous = null
        }
    }
    DisposableEffect(Unit) {
        onDispose { targets.forEach { Glide.with(context.applicationContext).clear(it) } }
    }

    Box(modifier) {
        previous?.let { bmp ->
            Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        shown?.second?.let { bmp ->
            Image(
                bmp.asImageBitmap(), null,
                Modifier.fillMaxSize().graphicsLayer { alpha = fade.value },
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** Warm Glide's memory cache for a neighbour cover at the player's decode size, so a skip
 *  (button or swipe) shows it whole instead of sliding a placeholder in. */
@Composable
fun PreloadNeighborCovers(vararg urls: String?) {
    val context = LocalContext.current
    val key = urls.filterNotNull().joinToString("|")
    LaunchedEffect(key) {
        urls.forEach { url ->
            if (!url.isNullOrBlank()) {
                Glide.with(context.applicationContext).asBitmap().load(url).preload(640, 640)
            }
        }
    }
}
