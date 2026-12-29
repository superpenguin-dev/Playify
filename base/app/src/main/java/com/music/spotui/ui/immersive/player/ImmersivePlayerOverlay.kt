/*
 * Adapted from BitChord (https://github.com/kushagrasinghx/BitChord), GPL-3.0-or-later,
 * app/src/main/java/com/music/bitchord/ui/player/PlayerSheetMotion.kt and
 * sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/PlayerDock.kt at edc1e6f.
 * Modified for Myspoti, 2026-10.
 *
 * Changes: only the sheet's motion is kept: it opens and closes on one critically damped spring
 * (stiffness 195) and a pull down carries the finger's speed into it. The Material sheet window,
 * the window animations and the cover docking into the mini player are left out.
 *
 * Revera: the sheet no longer slides over the mini player. One expansion fraction
 * (PlayerMorphState) morphs the capsule's own rectangle into the whole window — position, size
 * and corner radius — while the capsule's contents crossfade into the player's and the page
 * behind dims a little. Dragging the capsule up, pulling the player down, tapping, the back
 * button and navigation all drive that same fraction.
 */
package com.music.spotui.ui.immersive.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.immersive.shell.LocalImmersiveBackdrop
import com.music.spotui.ui.immersive.shell.LocalImmersiveFrostPage
import com.music.spotui.ui.immersive.shell.backdrop.backdrops.LocalBackdropSourceAlpha
import com.music.spotui.ui.immersive.shell.backdrop.backdrops.layerBackdrop
import com.music.spotui.ui.immersive.shell.rememberImmersiveBackdrop
import com.music.spotui.ui.navigation.LocalPageSettled
import com.music.spotui.ui.navigation.PlayerMorphGeometry
import com.music.spotui.ui.navigation.PlayerSheet
import com.music.spotui.ui.navigation.playerMorphSpec
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** The capsule's corner radius, flattening to square as it becomes the window. */
private val MINI_RADIUS = 28.dp

/**
 * The Immersive look's player, grown out of the mini player capsule: driven by [PlayerSheet]
 * (`open`, `show()`, `close()`) and its morph fraction, it expands from the capsule's rectangle
 * to the whole window on a spring, follows a pull down and shrinks back into the capsule with
 * the finger's speed, and closes on the back button and on any navigation. A podcast episode
 * gets [ImmersivePodcastPlayer].
 */
@Composable
fun ImmersivePlayerOverlay(navController: NavController) {
    // Any navigation from the player (album, artist, playlist…) lands on that page.
    LaunchedEffect(navController) {
        navController.currentBackStackEntryFlow.drop(1).collect { PlayerSheet.close() }
    }
    val open = PlayerSheet.open.value
    val morph = PlayerSheet.morph
    val scope = rememberCoroutineScope()
    val reduce = com.music.spotui.ui.look.rememberReduceMotion()
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    val settled = remember { mutableStateOf(false) }

    // The page under the player gives up the keyboard's focus: a search field kept it, and its
    // cursor handle, drawn by the system in a window of its own, stayed over the player.
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(open) {
        if (open) {
            focusManager.clearFocus(force = true)
            settled.value = false
            val velocity = morph.releaseVelocity
            morph.releaseVelocity = 0f
            morph.fraction.animateTo(1f, playerMorphSpec(reduce), initialVelocity = velocity)
            settled.value = true
        } else if (morph.fraction.value > 0f && morph.held == null) {
            settled.value = false
            val velocity = morph.releaseVelocity
            morph.releaseVelocity = 0f
            morph.fraction.animateTo(0f, playerMorphSpec(reduce), initialVelocity = velocity)
        }
    }
    val fraction = morph.current
    if (!open && fraction <= 0.001f && morph.held == null) return
    BackHandler(enabled = open) { PlayerSheet.close() }
    // Compose's clickable asks the view for the system "click" sound on every tap; the Classic player
    // is silent, so the window's sound effects are off while this player is up (haptics are separate).
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        val was = view.isSoundEffectsEnabled
        view.isSoundEffectsEnabled = false
        onDispose { view.isSoundEffectsEnabled = was }
    }

    val sheetDrag = remember(reduce) {
        object : PlayerSheetDrag {
            override fun drag(delta: Float) {
                if (!PlayerSheet.open.value) return
                if (morph.held == null) morph.beginDrag(morph.travelPx)
                morph.dragDelta(delta)
            }

            override fun release(velocity: Float) {
                if (morph.held == null) return
                val (target, at) = morph.release(velocity)
                scope.launch {
                    morph.fraction.snapTo(at)
                    morph.clearHeld()
                    if (target == 0f) {
                        // The finger's own speed goes into the spring back into the capsule.
                        PlayerSheet.close()
                    } else {
                        morph.fraction.animateTo(
                            1f,
                            playerMorphSpec(reduce),
                            initialVelocity = morph.releaseVelocity,
                        )
                        morph.releaseVelocity = 0f
                        settled.value = true
                    }
                }
            }
        }
    }

    if (windowSize == IntSize.Zero) {
        Box(Modifier.fillMaxSize().onSizeChanged { windowSize = it })
        return
    }
    val density = LocalDensity.current
    val windowW = windowSize.width.toFloat()
    val windowH = windowSize.height.toFloat()
    // Where the capsule sits; before it has ever been laid out, a capsule-shaped guess at the
    // bottom, so an open from a deep link still grows from roughly the right place.
    val mini = morph.miniBounds ?: PlayerMorphGeometry.RectPx(
        left = with(density) { 14.dp.toPx() },
        top = windowH * 0.85f,
        width = (windowW - with(density) { 28.dp.toPx() }).coerceAtLeast(0f),
        height = with(density) { 56.dp.toPx() },
    )
    val rect = PlayerMorphGeometry.rect(mini, windowW, windowH, fraction)
    val radius = with(density) {
        PlayerMorphGeometry.cornerRadiusPx(MINI_RADIUS.toPx(), fraction).toDp()
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged { windowSize = it }
            // While the morph runs, nothing behind it may take a touch.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        // The page behind dims as the capsule takes over the window.
        val scrim = PlayerMorphGeometry.scrimAlpha(fraction)
        if (scrim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim)))
        Box(
            Modifier
                .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .clip(RoundedCornerShape(radius))
                // The capsule's own fill, growing with the container: without it nothing was
                // visible until the player's contents faded in mid-window, so the morph read
                // as starting in the middle instead of at the capsule.
                .background(
                    com.music.spotui.ui.immersive.Immersive.Page.copy(
                        alpha = PlayerMorphGeometry.surfaceAlpha(fraction),
                    ),
                )
                // Nothing under the player may take a touch the player leaves alone.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            // The glass sheets opened from the player (sound quality, devices…) sample the player, not
            // the page under it: the player records itself and stands in for the page recording.
            // Nothing recorded while neither Liquid Glass nor the recorded frost reads it.
            val outerGlass = LocalImmersiveBackdrop.current
            val outerFrost = LocalImmersiveFrostPage.current
            val playerPage = if (outerGlass != null || outerFrost != null) rememberImmersiveBackdrop() else null
            CompositionLocalProvider(
                LocalPageSettled provides settled,
                LocalPlayerSheetDrag provides sheetDrag,
                LocalImmersiveBackdrop provides outerGlass?.let { playerPage },
                LocalImmersiveFrostPage provides outerFrost?.let { playerPage },
                // The glass sees the player as strongly as the morph has brought it in.
                LocalBackdropSourceAlpha provides { PlayerMorphGeometry.contentAlpha(morph.current) },
            ) {
                // The player is laid out at the window's size throughout, anchored to the
                // capsule's bottom edge: it rises with the growing container (controls first,
                // cover revealed as there is room), its contents crossfading in over the
                // capsule's. One composition the whole way, so Canvas and motion artwork
                // never restart.
                Box(
                    Modifier
                        .offset {
                            IntOffset(
                                -rect.left.roundToInt(),
                                (PlayerMorphGeometry.contentTopPx(mini, windowH, fraction) - rect.top).roundToInt(),
                            )
                        }
                        .requiredSize(with(density) { windowW.toDp() }, with(density) { windowH.toDp() })
                        .graphicsLayer {
                            alpha = PlayerMorphGeometry.contentAlpha(fraction)
                            val s = 0.99f + 0.01f * fraction
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .then(if (playerPage != null) Modifier.layerBackdrop(playerPage) else Modifier),
                ) {
                    // A podcast episode gets the podcast player (15 s skips, speed); everything else the music one.
                    if (SongPlayer.isEpisode) {
                        ImmersivePodcastPlayer(navController)
                    } else {
                        val bridge = rememberImmersivePlayer(navController)
                        ImmersivePlayer(bridge.state, bridge.actions, navController = navController)
                    }
                }
            }
        }
    }
}
