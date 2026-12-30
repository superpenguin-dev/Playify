package com.music.spotui.data.entity

import org.junit.Assert.assertEquals
import org.junit.Test

class DiscoverSectionsTest {
    private fun playlist(name: String, id: String) = HomeItem.Playlist(name = name, imageUrl = "", subtitle = "", id = id)

    @Test fun mixesComeFromMixNamesAndMixShelves() {
        val deinMix = playlist("Dein Mix 1", "1")
        val eighties = playlist("80s Mix", "2")
        val radar = playlist("Release Radar", "3")
        val own = playlist("MICHAELLLL", "4")
        val shelfOnly = playlist("Chill Vibes", "5")
        val feed = listOf(
            HomeSection("Your top mixes", listOf(deinMix, shelfOnly)),
            HomeSection("Jump back in", listOf(eighties, own, radar)),
            HomeSection("More", listOf(deinMix)),
        )
        assertEquals(listOf(deinMix, shelfOnly, eighties, radar), feed.discoverMixes())
    }

    @Test fun forgottenAreOldestLibraryEntriesNotRecentlyHeard() {
        fun entry(name: String, uri: String, added: String, playlist: Boolean = false) =
            LibraryEntry(spotifyId = uri.substringAfterLast(':'), name = name, subtitle = "", coverUri = "",
                isPlaylist = playlist, uri = uri, addedAt = added)
        val recent = entry("Recent", "spotify:album:r", "2020-01-01")
        val old = entry("Old", "spotify:album:o", "2021-01-01")
        val older = entry("Older", "spotify:playlist:p", "2019-01-01", playlist = true)
        val undated = entry("Undated", "spotify:album:u", "")
        val result = listOf(recent, old, undated, older).forgotten(setOf("spotify:album:r"))
        assertEquals(listOf("Older", "Old", "Undated"), result.map { it.name })
    }

    @Test fun newReleasesBecomeAlbumCards() {
        val album = AlbumsModel(id = 1, artists = "A", coverUri = "c", name = "New", time = "", spotifyId = "x")
        val cards = listOf(album, album).asDiscoverCards()
        assertEquals(1, cards.size)
        assertEquals("x", cards[0].id)
        assertEquals("A", cards[0].artists)
    }
}
