package com.music.spotui.ui.immersive.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.myspoti.engine.R
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.components.ImmersiveSongRow

/** Other releases of the top song (another cover, long version, remix...): the search hits
 *  with the same base title and artist, expandable under the top result, Apify style. */
internal fun otherReleasesOf(top: SongsModel, songs: List<SongsModel>): List<SongsModel> {
    val base = baseTitle(top.title)
    val artist = top.singer.substringBefore(",").trim().lowercase()
    if (base.isBlank() || artist.isBlank()) return emptyList()
    return songs.filter { song ->
        val singer = song.singer.substringBefore(",").trim().lowercase()
        baseTitle(song.title) == base &&
            (singer == artist || singer.startsWith(artist) || artist.startsWith(singer)) &&
            song.spotifyTrackId != top.spotifyTrackId
    }.distinctBy { it.spotifyTrackId.ifBlank { it.id.toString() } }
}

/** Title without version suffixes: "Song (Remix)", "Song - Long Version" and "Song" share a base. */
private fun baseTitle(title: String): String =
    title.lowercase()
        .substringBefore("(")
        .substringBefore(" - ")
        .replace(Regex("[^\\p{L}\\p{N} ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

@Composable
internal fun OtherReleases(
    releases: List<SongsModel>,
    currentSongId: Int,
    playing: Boolean,
    onSong: (SongsModel) -> Unit,
    onSongMore: (SongsModel) -> Unit,
) {
    if (releases.isEmpty()) return
    var expanded by rememberSaveable(releases.first().id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Immersive.Gutter).padding(bottom = 8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = stringResource(R.string.search_other_releases),
                style = Immersive.Headline,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    if (expanded) R.string.search_show_less else R.string.search_show_all,
                ),
                style = Immersive.Subhead.copy(color = Immersive.Accent),
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = Immersive.Accent,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column {
                releases.forEach { song ->
                    val current = song.id == currentSongId
                    ImmersiveSongRow(
                        song = song,
                        playing = current && playing,
                        current = current,
                        onClick = { onSong(song) },
                        onMore = { onSongMore(song) },
                        modifier = Modifier.background(Immersive.Page),
                        showAlbum = true,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
