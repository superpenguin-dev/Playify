package com.music.spotui.ui.immersive.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.spotui.data.api.TranscriptLine
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.immersive.Immersive
import kotlinx.coroutines.delay

/**
 * The episode's read-along transcript in the podcast player, drawn like the
 * music player's lyrics: the line being spoken is lit and kept in view, the
 * rest dimmed, and a tap on a line seeks to it. A speaker name, when Spotify
 * gives one, sits above the line where the speaker changes.
 */
@Composable
fun PodcastTranscriptPanel(lines: List<TranscriptLine>, tint: Color, modifier: Modifier = Modifier) {
    var positionMs by remember { mutableLongStateOf(SongPlayer.getCurrentPosition()) }
    LaunchedEffect(lines) {
        while (true) {
            positionMs = SongPlayer.getCurrentPosition()
            delay(250)
        }
    }
    val current = remember(lines, positionMs) {
        lines.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (!listState.isScrollInProgress && lines.isNotEmpty()) {
            listState.animateScrollToItem(current, scrollOffset = -240)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == current
            val newSpeaker = line.speaker != null && line.speaker != lines.getOrNull(index - 1)?.speaker
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        SongPlayer.seekTo(line.startMs)
                    }
                    .padding(vertical = 6.dp),
            ) {
                if (newSpeaker) {
                    Text(
                        text = line.speaker.orEmpty(),
                        style = Immersive.Caption.copy(fontWeight = FontWeight.Bold),
                        color = tint.copy(alpha = 0.55f),
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                Text(
                    text = line.text,
                    style = Immersive.Title.copy(
                        fontSize = 20.sp,
                        lineHeight = 26.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.W500,
                    ),
                    color = tint.copy(alpha = if (active) 1f else 0.45f),
                )
            }
        }
    }
}
