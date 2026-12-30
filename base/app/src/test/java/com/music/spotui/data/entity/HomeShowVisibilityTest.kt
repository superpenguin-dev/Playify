package com.music.spotui.data.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeShowVisibilityTest {
    private fun show(kind: String) = HomeItem.Show(kind, kind, "", "", kind in setOf("chapter", "episode"), "spotify:$kind:id")

    @Test fun independentSwitchesRemoveEmptyShelves() {
        val podcast = show("show")
        val episode = show("episode")
        val book = show("audiobook")
        val chapter = show("chapter")
        val music = HomeItem.Album(name = "Music", imageUrl = "", subtitle = "")
        val feed = listOf(HomeSection("Mixed", listOf(podcast, episode, book, chapter, music)), HomeSection("Books", listOf(book)))
        assertEquals(listOf(HomeSection("Mixed", listOf(podcast, episode, music))), feed.filterHomeShows(false, true))
        assertEquals(listOf(HomeSection("Mixed", listOf(book, chapter, music)), HomeSection("Books", listOf(book))), feed.filterHomeShows(true, false))
        assertEquals(listOf(HomeSection("Mixed", listOf(music))), feed.filterHomeShows(true, true))
        assertEquals(feed, feed.filterHomeShows(false, false))
    }

    @Test fun musicFirstHomeOrderIsRecentShortcutsPodcastsTopSongsTopAlbums() {
        val song = HomeItem.Song(SongsModel(id = 1, title = "Song", album = "", singer = "S", coverUri = "", url = "spotify:track:1"))
        val episodeSong = HomeItem.Song(SongsModel(id = 2, title = "Folge 1", album = "", singer = "Show", coverUri = "", url = "episode:abc"))
        val album = HomeItem.Album(name = "Album", imageUrl = "", subtitle = "")
        val playlist = HomeItem.Playlist(name = "Playlist", imageUrl = "", subtitle = "")
        val episode = show("episode")
        val podcast = show("show")
        val book = show("audiobook")
        val feed = listOf(
            HomeSection("Podcasts", listOf(podcast, episode)),
            HomeSection("", listOf(playlist, episodeSong, album)),
            HomeSection("More like this", listOf(song, episode)),
            HomeSection("Jump back in", listOf(album, playlist, song, podcast)),
            HomeSection("Books", listOf(book)),
        )
        val result = feed.musicFirstHome("Podcasts", "Zuletzt gehört", "Top-Songs", "Top-Alben")
        // Shortcuts (music only, no episode songs), then big recent album/playlist cards.
        assertEquals(listOf(playlist, album), result[0].items)
        assertEquals("Zuletzt gehört", result[0 + 1].title)
        assertEquals(listOf(album, playlist), result[1].items)
        // Exactly one small podcast row after the lead, no audiobooks anywhere.
        assertEquals(1, result.count { s -> s.title == "Podcasts" })
        assertEquals(listOf(podcast, episode, episodeSong), result[2].items)
        // Then top songs, top albums, and the page ends.
        assertEquals(listOf("Top-Songs", "Top-Alben"), result.drop(3).map { it.title })
        assertEquals(listOf(song), result[3].items)
        assertEquals(listOf(album), result[4].items)
        assertEquals(5, result.size)
    }

    @Test fun musicFirstHomeLeadFallsBackToShortcutContexts() {
        val playlist = HomeItem.Playlist(name = "Playlist", imageUrl = "", subtitle = "")
        val podcast = show("show")
        val feed = listOf(HomeSection("Podcasts", listOf(podcast)), HomeSection("", listOf(playlist)))
        val result = feed.musicFirstHome("Podcasts", "Zuletzt gehört", "Top-Songs", "Top-Alben")
        assertEquals(listOf("", "Zuletzt gehört", "Podcasts"), result.map { it.title })
        assertEquals(listOf(playlist), result[1].items)
    }
}
