package com.music.spotui.ui.immersive.podcast

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.ContextPageModel
import com.music.spotui.data.entity.SongsModel
import com.music.spotui.di.Haptics
import com.music.spotui.di.Palette
import com.music.spotui.di.SongPlayer
import com.music.spotui.data.preferences.EpisodeFilter
import com.music.spotui.ui.components.EpisodeOptionsSheet
import com.music.spotui.ui.components.ApplePageHeader
import com.music.spotui.ui.components.applePageBackground
import com.music.spotui.ui.components.episodeFilterLabel
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.components.ImmersiveMessageState
import com.music.spotui.ui.immersive.components.immersiveClickable
import com.music.spotui.ui.immersive.components.immersiveSongListSkeleton
import com.music.spotui.ui.immersive.screens.ImmersiveChip
import com.music.spotui.ui.immersive.screens.ImmersiveChipRow
import com.music.spotui.ui.immersive.shell.ImmersiveTopBar
import com.music.spotui.ui.immersive.shell.immersiveHazeSource
import com.music.spotui.ui.navigation.episodeRoute
import com.music.spotui.ui.viewmodel.ShowViewModel

/**
 * A show (or audiobook) page in the Immersive look, redesigned like the album
 * pages: the cover full-bleed (or as a card when it is very light) fading into
 * its own colour, centred name and byline, shuffle / Play pill / Follow ("+"),
 * the description, then Episodes (or Chapters) and About as pills, the sort
 * order, and the episodes on the page colour. Same [ShowViewModel] and actions
 * as the Classic show page.
 */
@Composable
fun ImmersiveShowScreen(navController: NavController, showId: String, showName: String = "") {
    val vm: ShowViewModel = viewModel()
    val context = LocalContext.current
    LaunchedEffect(showId) { vm.loadShow(showId) }

    val pageState by vm.page.collectAsState()
    val page = (pageState as? Response.Success)?.data
    val show = page?.show
    val audiobook = page?.audiobook == true
    val items = page?.items.orEmpty()
    val displayName = show?.name?.takeIf { it.isNotBlank() } ?: showName
    val cover = page?.coverUri.orEmpty()

    var tab by remember { mutableStateOf(0) }
    var oldestFirst by remember { mutableStateOf(false) }
    var menuSong by remember { mutableStateOf<SongsModel?>(null) }
    val np by SongPlayer.nowPlaying
    val listState = rememberLazyListState()

    // The colour the whole page sits on, from the cover, as on album pages.
    var tintTarget by remember { mutableStateOf(Palette.cachedPage(cover) ?: Color(0xFF3A3A3A)) }
    LaunchedEffect(cover) {
        if (cover.isNotBlank()) Palette().extractPageColorFromCoverUrl(context, cover) { tintTarget = it }
    }
    val tint by animateColorAsState(tintTarget, tween(350), label = "show tint")
    val pageBg = applePageBackground(tint)
    val contextUri = page?.contextUri?.ifBlank { null } ?: "spotify:show:$showId"
    val isThisShow = np.contextUri == contextUri

    fun playAt(index: Int) {
        val song = items.getOrNull(index) ?: return
        vm.updateQueue(items)
        SongPlayer.playSong(song.url, context, contextUri = page?.contextUri?.ifBlank { null } ?: "spotify:show:$showId")
        vm.updateSongState(song.coverUri, song.title, song.singer, true, song.id, index, song.album)
    }

    val filter = vm.filter.value
    val rows by remember(items, oldestFirst, filter) {
        derivedStateOf { filter.apply(if (oldestFirst) items.reversed() else items) { vm.isFinished(it) } }
    }

    menuSong?.let { sel ->
        EpisodeOptionsSheet(
            song = sel,
            finished = vm.isFinished(sel),
            onPlay = {
                val index = items.indexOfFirst { it.url == sel.url }
                if (index >= 0) playAt(index)
            },
            onMarkFinished = { vm.setFinished(sel, it) },
            onOpen = { navController.navigate(episodeRoute(sel.url, sel.title)) },
            onDismiss = { menuSong = null },
        )
    }

    ImmersiveOverscrollHost {
        Box(Modifier.fillMaxSize().background(pageBg)) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = Immersive.BottomChrome),
                modifier = Modifier.fillMaxSize().background(pageBg).immersiveHazeSource(),
            ) {
                item(key = "header") {
                    val authors = show?.authors.orEmpty().joinToString(", ")
                    val byline = when {
                        authors.isNotBlank() -> stringResource(R.string.show_authors, authors)
                        show != null && show.publisher.isNotBlank() -> show.publisher
                        else -> ""
                    }
                    val rating = show?.rating ?: 0.0
                    ApplePageHeader(
                        p = ContextPageModel(
                            uri = contextUri,
                            type = "show",
                            name = displayName,
                            coverUri = cover,
                            description = show?.description.orEmpty(),
                            ownerName = byline,
                            metaLine = if (rating > 0.0) {
                                "★ " + String.format(java.util.Locale.getDefault(), "%.1f", rating)
                            } else "",
                            tracks = items,
                        ),
                        tint = tint,
                        motionPlaying = false,
                        isThisContext = isThisShow,
                        playing = SongPlayer.isPlaying(),
                        shuffled = false,
                        saved = vm.following.value,
                        canSave = true,
                        onPlay = {
                            when {
                                isThisShow && SongPlayer.isPlaying() -> SongPlayer.pause()
                                isThisShow -> SongPlayer.play()
                                rows.isNotEmpty() -> playAt(items.indexOfFirst { it.url == rows.first().url })
                            }
                        },
                        onShuffle = {
                            if (rows.isNotEmpty()) playAt(items.indexOfFirst { it.url == rows.random().url })
                        },
                        onToggleSaved = {
                            val on = !vm.following.value
                            Haptics.toggle(on)
                            vm.setFollow(showId, on)
                        },
                        onOwnerClick = {},
                    )
                }
                item(key = "tabs") {
                    ImmersiveChipRow {
                        ImmersiveChip(
                            label = stringResource(if (audiobook) R.string.show_tab_chapters else R.string.show_tab_episodes),
                            selected = tab == 0,
                            onClick = { tab = 0 },
                        )
                        ImmersiveChip(stringResource(R.string.show_tab_about), selected = tab == 1, onClick = { tab = 1 })
                    }
                }
                if (tab == 0 && items.isNotEmpty()) item(key = "sort") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Immersive.Gutter),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .immersiveClickable(onClick = { oldestFirst = !oldestFirst }, pressedScale = 0.96f)
                                .padding(vertical = 12.dp),
                        ) {
                            Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = Immersive.Accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    when {
                                        audiobook && oldestFirst -> R.string.show_sort_chapters_oldest
                                        audiobook -> R.string.show_sort_chapters_newest
                                        oldestFirst -> R.string.show_sort_oldest
                                        else -> R.string.show_sort_newest
                                    },
                                ),
                                style = Immersive.Subhead.copy(color = Immersive.Accent, fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = stringResource(episodeFilterLabel(filter)),
                            style = Immersive.Subhead.copy(
                                color = if (filter == EpisodeFilter.ALL) Immersive.TextSecondary else Immersive.Accent,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            modifier = Modifier
                                .immersiveClickable(onClick = { vm.setFilter(showId, filter.next()) }, pressedScale = 0.96f)
                                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp),
                        )
                    }
                }
                if (tab == 0 && items.isNotEmpty() && rows.isEmpty()) item(key = "all-played") {
                    ImmersiveMessageState(stringResource(R.string.show_filter_all_played))
                }
                if (pageState is Response.Loading && page == null) immersiveSongListSkeleton(count = 5, keyPrefix = "skeleton:show", alpha = 0.5f)
                if (pageState is Response.Error && items.isEmpty()) item(key = "error") {
                    ImmersiveMessageState((pageState as Response.Error).error)
                }
                if (tab == 1) item(key = "about") { About(show) }
                if (tab == 0 && page != null && items.isEmpty() && pageState !is Response.Loading) item(key = "empty") {
                    ImmersiveMessageState(stringResource(R.string.show_empty))
                }
                if (tab == 0) items(rows, key = { it.url }) { ep ->
                    ImmersiveEpisodeRow(
                        episode = ep,
                        playing = np.uri == "spotify:${ep.url}" && SongPlayer.isPlaying(),
                        finished = vm.isFinished(ep),
                        isNew = vm.isNew(ep),
                        onPlay = {
                            val index = items.indexOfFirst { it.url == ep.url }
                            if (index >= 0) playAt(index)
                        },
                        onOpen = { navController.navigate(episodeRoute(ep.url, ep.title)) },
                        onMenu = { menuSong = ep },
                        modifier = rowPlacement(),
                    )
                }
            }
            ImmersiveTopBar(
                title = displayName,
                collapse = rememberHeaderCollapse(listState),
                onBack = { navController.navigateUp() },
            )
        }
    }
}

@Composable
private fun About(show: com.music.spotui.data.entity.PodcastModel?) {
    val authors = show?.authors.orEmpty().joinToString(", ")
    val narrators = show?.narrators.orEmpty().joinToString(", ")
    Column(Modifier.fillMaxWidth().padding(horizontal = Immersive.Gutter, vertical = 8.dp)) {
        if (authors.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.show_authors, authors), style = Immersive.Subhead)
        }
        if (narrators.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.show_narrators, narrators), style = Immersive.Subhead)
        }
    }
}
