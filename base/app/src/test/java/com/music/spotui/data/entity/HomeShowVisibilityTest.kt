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

    @Test fun musicFirstHomeKeepsOnePodcastRowAndPlaylistAlbumLead() {
        val song = HomeItem.Song(SongsModel(id = 1, title = "Song", album = "", singer = "S", coverUri = "", url = "spotify:track:1"))
        val album = HomeItem.Album(name = "Album", imageUrl = "", subtitle = "")
        val playlist = HomeItem.Playlist(name = "Playlist", imageUrl = "", subtitle = "")
        val episode = show("episode")
        val podcast = show("show")
        val book = show("audiobook")
        val feed = listOf(
            HomeSection("", listOf(playlist, episode)),
            HomeSection("More like this", listOf(song, episode)),
            HomeSection("Jump back in", listOf(album, playlist, song, podcast)),
            HomeSection("Books", listOf(book)),
        )
        val result = feed.musicFirstHome("Podcasts")
        // Shortcuts stay first and music-only; the lead cards are playlists/albums only.
        assertEquals(listOf(playlist), result[0].items)
        assertEquals("Jump back in", result[1].title)
        assertEquals(listOf(album, playlist), result[1].items)
        // Exactly one podcast row, no audiobooks anywhere.
        assertEquals(1, result.count { s -> s.items.any { it is HomeItem.Show } })
        assertEquals(listOf(episode, podcast), result[2].items)
        assertEquals("Podcasts", result[2].title)
        // The song shelves survive below as normal music shelves.
        assertEquals(listOf(song), result.first { it.title == "More like this" }.items)
        assertEquals(listOf(song), result.last().items)
    }
}
