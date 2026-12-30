package com.music.spotui.ui.immersive.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import app.myspoti.engine.R
import com.music.spotui.data.api.Response
import com.music.spotui.data.entity.HomeItem
import com.music.spotui.data.entity.HomeSection
import com.music.spotui.data.entity.asDiscoverCards
import com.music.spotui.data.entity.discoverMixes
import com.music.spotui.data.entity.forgotten
import com.music.spotui.data.entity.recentlyHeardUris
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import com.music.spotui.ui.components.arrivingRow
import com.music.spotui.ui.immersive.Immersive
import com.music.spotui.ui.immersive.components.ImmersiveMessageState
import com.music.spotui.ui.immersive.components.immersiveFeedSkeleton
import com.music.spotui.ui.immersive.shell.ImmersiveFloatingHeader
import com.music.spotui.ui.immersive.shell.immersiveChromeScroll
import com.music.spotui.ui.immersive.shell.immersiveHazeSource
import com.music.spotui.ui.immersive.shell.immersiveHeaderContentPadding
import com.music.spotui.ui.immersive.shell.rememberTopBarCollapse
import com.music.spotui.ui.navigation.TabReselect
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One Discover shelf: a title and its cards. */
data class DiscoverShelf(val titleRes: Int, val items: List<HomeItem>)

/**
 * Discover's data: Spotify's mixes out of the music home feed, forgotten
 * library entries, and new releases, loaded in parallel. Each shelf is
 * optional: a source that fails or is empty simply leaves its shelf out.
 */
class DiscoverViewModel : ViewModel() {
    private val _shelves = MutableStateFlow<Response<List<DiscoverShelf>>>(Response.Loading())
    val shelves: StateFlow<Response<List<DiscoverShelf>>> = _shelves

    init { load() }

    fun retry() = load()

    private fun load() {
        _shelves.value = Response.Loading()
        viewModelScope.launch {
            val feed = async {
                runCatching {
                    Graph.repository.provideHomeFeed("music-chip")
                        .first { it !is Response.Loading }
                }.getOrNull()
            }
            val library = async {
                runCatching {
                    Graph.repository.provideLibrary().first { it !is Response.Loading }
                }.getOrNull()
            }
            val releases = async { runCatching { Graph.api.newReleases() }.getOrDefault(emptyList()) }
            val history = async { runCatching { Graph.api.lastPlayedByUri() }.getOrDefault(emptyMap()) }
            val sections = (feed.await() as? Response.Success)?.data?.sections.orEmpty()
            val entries = (library.await() as? Response.Success)?.data.orEmpty()
            val shelves = listOfNotNull(
                sections.discoverMixes().takeIf { it.isNotEmpty() }
                    ?.let { DiscoverShelf(R.string.discover_mixes, it) },
                entries.forgotten(sections.recentlyHeardUris(), history.await()).takeIf { it.isNotEmpty() }
                    ?.let { DiscoverShelf(R.string.discover_forgotten, it) },
                releases.await().asDiscoverCards().takeIf { it.isNotEmpty() }
                    ?.let { DiscoverShelf(R.string.discover_new, it) },
            )
            _shelves.value = if (shelves.isEmpty()) Response.Error("") else Response.Success(shelves)
        }
    }
}

/**
 * Discover ("Entdecken") in the Immersive look: Spotify's mixes, forgotten
 * library entries and new releases as Apple-style shelves under a large title.
 */
@Composable
fun ImmersiveDiscoverScreen(navController: NavController) {
    val vm: DiscoverViewModel = viewModel()
    val state by vm.shelves.collectAsState()
    var menu by remember { mutableStateOf<HomeItem?>(null) }
    val onMenu = remember { { item: HomeItem -> menu = item } }
    menu?.let { item ->
        com.music.spotui.ui.components.HomeItemMenu(item, navController,
            onDismiss = { menu = null },
            onOpen = { com.music.spotui.ui.components.onHomeItemClick(navController, item) })
    }
    val playingContext = remember {
        derivedStateOf { if (Graph.currentSongState.playingState.value) SongPlayer.nowPlaying.value.contextUri else "" }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) {
        TabReselect.discover.collect {
            if (listState.firstVisibleItemIndex != 0 || listState.firstVisibleItemScrollOffset != 0) {
                listState.animateScrollToItem(0)
            }
        }
    }
    Box(Modifier.fillMaxSize().background(Immersive.PageFill)) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = immersiveHeaderContentPadding(), bottom = Immersive.BottomChrome),
            modifier = Modifier.fillMaxSize().immersiveHazeSource().immersiveChromeScroll(),
        ) {
            when (val s = state) {
                is Response.Success -> s.data.forEachIndexed { index, shelf ->
                    item(key = "discover:$index:${shelf.titleRes}") {
                        Box(arrivingRow()) {
                            ShelfSection(
                                navController,
                                HomeSection(stringResource(shelf.titleRes), shelf.items),
                                playingContext, onMenu, null,
                            )
                        }
                    }
                }
                is Response.Loading -> immersiveFeedSkeleton(firstIsHero = false)
                else -> item(key = "discover:message") {
                    ImmersiveMessageState(
                        message = stringResource(R.string.discover_empty),
                        actionLabel = stringResource(R.string.home_retry),
                        onAction = { vm.retry() },
                    )
                }
            }
        }
        ImmersiveFloatingHeader(
            stringResource(R.string.discover_title),
            collapse = rememberTopBarCollapse(listState, 24.dp),
        ) {}
    }
}
