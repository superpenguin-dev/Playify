package com.music.spotui.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.myspoti.engine.R
import com.music.spotui.data.api.AppleMotionArtwork
import com.music.spotui.data.api.MotionArtwork
import com.music.spotui.di.SongPlayer

/**
 * Apple's motion artwork for the album playing, when the cover-animation setting is on and
 * motion is allowed; null while looking, when the album has none, or when it is off (the
 * still cover then simply stays). Spotify Canvas keeps its own place behind the player;
 * this replaces only the cover itself.
 */
@Composable
internal fun rememberAppleMotionArtwork(artist: String, album: String): MotionArtwork? {
    val reduceMotion = com.music.spotui.ui.look.rememberReduceMotion()
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    // Screenshot tests draw with made-up data and no network; a real lookup there composed
    // the video view and crashed the capture in TextureView.draw.
    val inScreenshotTest = android.os.Build.FINGERPRINT == "robolectric"
    val enabled = com.music.spotui.data.preferences.CoverAnimationPref.on && !inScreenshotTest &&
        !reduceMotion && !energy.policy.saverEnabled && !com.music.spotui.data.DataSaver.active
    var artwork by remember(artist, album) { mutableStateOf<MotionArtwork?>(null) }
    LaunchedEffect(artist, album, enabled) {
        artwork = if (enabled) AppleMotionArtwork.lookup(artist, album) else null
    }
    return artwork.takeIf { enabled }
}

/**
 * The motion artwork clip over the still cover: muted, looping, on its own player (the
 * shared Canvas player keeps the Canvas), fading in on its first frame and pausing with
 * the song, the panel, or the app leaving the screen.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun MotionArtworkVideo(url: String, playing: Boolean, modifier: Modifier = Modifier, fallbackUrl: String? = null) {
    val context = LocalContext.current
    val energy by app.myspoti.power.EnergySettings.state.collectAsStateWithLifecycle()
    var framed by remember(url) { mutableStateOf(false) }
    var currentUrl by remember(url) { mutableStateOf(url) }
    var retried by remember(url) { mutableStateOf(false) }
    val exo = remember(url) {
        val cached = androidx.media3.datasource.cache.CacheDataSource.Factory()
            .setCache(SongPlayer.mediaCache(context.applicationContext))
            .setUpstreamDataSourceFactory(androidx.media3.datasource.DefaultHttpDataSource.Factory())
        androidx.media3.exoplayer.ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(cached))
            .build().apply {
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL
                volume = 0f
                playWhenReady = false
                addListener(object : androidx.media3.common.Player.Listener {
                    override fun onRenderedFirstFrame() { framed = true }
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        // A stream error used to leave the still cover up for good: retry
                        // once, then fall back to the other variant (square <-> tall).
                        framed = false
                        val next = if (!retried) currentUrl else fallbackUrl?.takeIf { it != currentUrl }
                        retried = true
                        if (next != null) {
                            currentUrl = next
                            setMediaItem(androidx.media3.common.MediaItem.fromUri(next))
                            prepare()
                        }
                    }
                })
                setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
                prepare()
            }
    }
    LaunchedEffect(exo, energy.policy.videoMaxHeight) {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, energy.policy.videoMaxHeight)
            // Apple offers HEVC and H.264 variants; H.264 decodes everywhere.
            .setPreferredVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true)
            .build()
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val requested by rememberUpdatedState(playing)
    LaunchedEffect(exo, playing, lifecycle) {
        exo.playWhenReady = playing && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
    }
    DisposableEffect(exo, lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            exo.playWhenReady = requested && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            exo.release()
        }
    }
    val alpha by animateFloatAsState(if (framed) 1f else 0f, tween(450), label = "motionArtworkFade")
    AndroidView(
        modifier = modifier.graphicsLayer { this.alpha = alpha },
        update = { it.player = exo },
        factory = { ctx ->
            (android.view.LayoutInflater.from(ctx).inflate(R.layout.canvas_player_view, null)
                as androidx.media3.ui.PlayerView).apply {
                setArtworkDisplayMode(androidx.media3.ui.PlayerView.ARTWORK_DISPLAY_MODE_OFF)
                setDefaultArtwork(null)
                player = exo
            }
        },
    )
}
