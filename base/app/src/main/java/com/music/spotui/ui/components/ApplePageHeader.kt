package com.music.spotui.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myspoti.engine.R
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.music.spotui.data.entity.ContextPageModel

/**
 * The album / playlist page header in the style of Apple Music's redesigned pages
 * (iOS 26.4): the cover fills the top of the screen edge to edge and fades into a
 * background colour taken from the cover itself, the title, artist and meta line sit
 * centred on that fade, and below them a glass shuffle button, a large Play pill and
 * a glass "+" (save) button. A very light cover does not crop well full-bleed, so it
 * sits as a centred card on a light wash of its own colour instead, with dark text,
 * and the page darkens again under it for the track list.
 *
 * An album's Apple motion artwork (tall variant) plays in the header when the
 * cover-animation setting is on, reusing the player's lookup; [motionPlaying] pauses
 * it once the header has scrolled away.
 */

/**
 * The page colour under the header: the cover's colour, dark enough for white
 * text. Darkened in HSL, not lerped towards black, so the hue stays the
 * cover's (brick red stays warm, it does not go muddy) and a washed-out tint
 * gets some of its saturation back.
 */
internal fun applePageBackground(tint: Color): Color {
    val (h, s, l) = com.music.spotui.di.Palette.hslOf(tint)
    // Only a clearly chromatic tint gets saturation back. Boosting a muted
    // one turned Off the Wall's brownish shadow tone into vivid olive.
    val sat = if (s < 0.20f) s else maxOf(s, 0.36f)
    var lightness = l.coerceIn(0.16f, 0.42f)
    var out = com.music.spotui.di.Palette.colorFromHsl(h, sat, lightness)
    while (out.luminance() > 0.16f && lightness > 0.08f) {
        lightness -= 0.03f
        out = com.music.spotui.di.Palette.colorFromHsl(h, sat, lightness)
    }
    return out
}

/** A light cover is shown as a card on a light wash rather than cropped full-bleed. */
internal fun applePageIsLight(tint: Color): Boolean = tint.luminance() > 0.45f

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
internal fun ApplePageHeader(
    p: ContextPageModel,
    tint: Color,
    motionPlaying: Boolean,
    isThisContext: Boolean,
    playing: Boolean,
    shuffled: Boolean,
    saved: Boolean,
    canSave: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onToggleSaved: () -> Unit,
    onOwnerClick: () -> Unit,
    /** The owner line (collaborative faces and the like); null: the plain owner name. */
    ownerLine: (@Composable (Color) -> Unit)? = null,
    /** The page's other actions (download, share, smart shuffle, move), as glass circles. */
    extraActions: @Composable RowScope.() -> Unit = {},
    /** False on a single episode's page, where there is nothing to shuffle. */
    showShuffle: Boolean = true,
) {
    val pageBg = applePageBackground(tint)
    val light = applePageIsLight(tint) && p.coverUri.isNotBlank()
    val headerBg = if (light) lerp(tint, Color.White, 0.55f) else pageBg
    val fg = if (light) Color(0xFF111111) else Color.White
    val fgMuted = fg.copy(alpha = 0.65f)
    val motion = if (p.type == "album") rememberAppleMotionArtwork(p.ownerName, p.name) else null
    // Not composed while the header is covered or scrolled away: its player
    // would hold a hardware decoder the player's Canvas then cannot get.
    val motionUrl = motion?.url(tall = true)?.takeIf { motionPlaying }

    Column(Modifier.fillMaxWidth().background(headerBg)) {
        if (light) {
            // The card variant: the whole cover, centred, on its light wash.
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(top = 56.dp, bottom = 8.dp),
            ) {
                // Nearly the full width, narrow margins only: at 62% the
                // card (and the motif in it) looked tiny (Thriller, reported).
                val side = minOf(maxWidth * 0.86f, 460.dp)
                // A cover with its own uniform light frame (Heroes &
                // Villains) is zoomed past that frame, so the motif fills
                // the card instead of sitting small inside a second frame.
                val context = LocalContext.current
                var frameInset by remember(p.coverUri) {
                    mutableStateOf(com.music.spotui.di.Palette.cachedBorderInset(p.coverUri) ?: 0f)
                }
                LaunchedEffect(p.coverUri) {
                    if (p.coverUri.isNotBlank()) {
                        com.music.spotui.di.Palette().extractBorderInset(context, p.coverUri) { frameInset = it }
                    }
                }
                val frameZoom = if (frameInset > 0f) 1f / (1f - 2f * frameInset) else 1f
                Box(Modifier.size(side).shadow(18.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
                    GlideImage(
                        model = p.coverUri,
                        contentDescription = "",
                        contentScale = ContentScale.Crop,
                        failure = com.bumptech.glide.integration.compose.placeholder(R.drawable.placeholder),
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = frameZoom
                            scaleY = frameZoom
                        },
                    )
                    // The square variant fits the square card exactly; the tall
                    // one would crop the motif top and bottom.
                    val cardMotion = (motion?.url(tall = false) ?: motionUrl)?.takeIf { motionPlaying }
                    if (cardMotion != null) MotionArtworkVideo(
                        cardMotion, playing = motionPlaying,
                        modifier = Modifier.fillMaxSize(), fallbackUrl = motionUrl,
                    )
                }
            }
        } else {
            // Full-bleed: the cover (or its motion artwork) fills the top of the
            // screen and fades into the page colour the title sits on.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val headerWidth = maxWidth
                val coverHeight = minOf(headerWidth * 1.22f, 620.dp)
                // Clipped: the video is taller than the header (3:4 against
                // 1.22) and its surface used to spill a strip of artwork over
                // the buttons below. Cover and video anchor at the top, as on
                // Apple Music, so the motif is not centre-cropped and the
                // switch from still to motion does not jump.
                Box(Modifier.fillMaxWidth().height(coverHeight).clip(RectangleShape)) {
                    GlideImage(
                        model = p.coverUri,
                        contentDescription = "",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        failure = com.bumptech.glide.integration.compose.placeholder(R.drawable.placeholder),
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (motionUrl != null) MotionArtworkVideo(
                        motionUrl, playing = motionPlaying,
                        // At its own 3:4 from the top; the header clips the rest.
                        modifier = Modifier.align(Alignment.TopCenter)
                            .fillMaxWidth().height(headerWidth * 4f / 3f),
                        fallbackUrl = motion?.url(tall = false),
                    )
                    // A shade under the status bar and the back button, then the
                    // long fade into the page colour.
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.28f),
                                0.18f to Color.Transparent,
                                0.45f to Color.Transparent,
                                0.78f to pageBg.copy(alpha = 0.88f),
                                0.92f to pageBg,
                                1f to pageBg,
                            ),
                        ),
                    )
                    ApplePageTitles(p, fg, fgMuted, onOwnerClick, ownerLine, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        if (light) ApplePageTitles(p, fg, fgMuted, onOwnerClick, ownerLine, Modifier.fillMaxWidth())
        // Shuffle, Play, save: the three controls of the redesigned page. A
        // show keeps them even with no episodes loaded yet, so Follow (the
        // "+") is never missing.
        if (p.tracks.isNotEmpty() || p.type == "show" || p.type == "episode") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                if (showShuffle) GlassCircle(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.immersive_shell_shuffle),
                    fg = if (shuffled) pageAccentOn(fg) else fg,
                    light = light,
                    onClick = onShuffle,
                ) else Spacer(Modifier.width(48.dp))
                Spacer(Modifier.width(18.dp))
                val thisPlaying = isThisContext && playing
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .widthIn(min = 168.dp)
                        .height(52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(if (light) Color.Black else Color.White)
                        .clickable(onClick = onPlay)
                        .padding(horizontal = 28.dp),
                ) {
                    Icon(
                        if (thisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (light) Color.White else Color.Black,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(if (thisPlaying) R.string.immersive_detail_pause else R.string.immersive_shell_play),
                        color = if (light) Color.White else Color.Black,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(18.dp))
                if (canSave) GlassCircle(
                    icon = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(if (saved) R.string.immersive_detail_unsave else R.string.immersive_detail_save),
                    fg = fg,
                    light = light,
                    onClick = onToggleSaved,
                ) else Spacer(Modifier.width(48.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            ) { extraActions() }
        }
        if (p.description.isNotBlank()) {
            var expanded by remember(p.uri) { mutableStateOf(false) }
            Text(
                text = rememberLinkedText(p.description, fg),
                color = fgMuted,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            )
            if (!expanded) Text(
                stringResource(R.string.immersive_detail_more).uppercase(),
                color = fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.End)
                    .clickable { expanded = true }
                    .padding(end = 20.dp, bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        // The light card page darkens into the track list's colour.
        if (light) Box(
            Modifier.fillMaxWidth().height(36.dp)
                .background(Brush.verticalGradient(listOf(headerBg, pageBg))),
        )
    }
}

/** The shuffle glyph lit in the accent, readable on both header variants. */
private fun pageAccentOn(fg: Color): Color =
    if (fg == Color.White) Color(0xFF30D158) else Color(0xFF248A3D)

@Composable
private fun GlassCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    fg: Color,
    light: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (light) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(24.dp))
    }
}

/** Title, artist and meta line, centred as on the redesigned page. */
@Composable
private fun ApplePageTitles(
    p: ContextPageModel,
    fg: Color,
    fgMuted: Color,
    onOwnerClick: () -> Unit,
    ownerLine: (@Composable (Color) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 24.dp, vertical = 4.dp),
    ) {
        val albumLogo = if (p.type == "album") rememberPageArtwork(
            app.myspoti.extensions.Artwork.ALBUM_LOGO, p.uri, p.name, p.ownerName,
        ) else null
        PageArtworkTitle(albumLogo, p.name) {
            Text(
                p.name,
                color = fg,
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontFamily = if (p.type == "album") {
                    com.music.spotui.data.preferences.HeaderFontPref.family(
                        com.music.spotui.data.preferences.HeaderFontPref.Kind.ALBUM,
                    )
                } else null,
            )
        }
        if (ownerLine != null) {
            Spacer(Modifier.height(3.dp))
            ownerLine(fg)
        } else if (p.ownerName.isNotBlank()) {
            Text(
                p.ownerName,
                color = fg.copy(alpha = 0.9f),
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(onClick = onOwnerClick).padding(top = 3.dp),
            )
        }
        if (p.metaLine.isNotBlank() || p.explicit) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            ) {
                if (p.explicit && p.type == "album") {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(fgMuted)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text("E", color = if (fg == Color.White) Color.Black else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    p.metaLine,
                    color = fgMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
