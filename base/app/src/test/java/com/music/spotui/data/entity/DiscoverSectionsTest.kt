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
        val now = java.time.LocalDate.of(2026, 12, 30).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val album = AlbumsModel(id = 1, artists = "A", coverUri = "c", name = "New", time = "2026-12-20", spotifyId = "x")
        val cards = listOf(album, album).asDiscoverCards(now)
        assertEquals(1, cards.size)
        assertEquals("x", cards[0].id)
        assertEquals("A", cards[0].artists)
    }

    @Test fun oldAlbumsAreNotNewReleases() {
        val now = java.time.LocalDate.of(2026, 12, 30).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val thriller = AlbumsModel(id = 1, artists = "Michael Jackson", coverUri = "c", name = "Thriller", time = "1982-11-30", spotifyId = "t")
        val undated = AlbumsModel(id = 2, artists = "A", coverUri = "c", name = "Undated", time = "", spotifyId = "u")
        val fresh = AlbumsModel(id = 3, artists = "B", coverUri = "c", name = "Fresh", time = "2026-11-01", spotifyId = "f")
        assertEquals(listOf("Fresh"), listOf(thriller, undated, fresh).asDiscoverCards(now).map { it.name })
    }

    @Test fun forgottenSortByLastPlayedAndSkipRecentlyPlayed() {
        fun entry(name: String, uri: String) =
            LibraryEntry(spotifyId = uri.substringAfterLast(':'), name = name, subtitle = "", coverUri = "", isPlaylist = false, uri = uri)
        val day = 24L * 60 * 60 * 1000
        val now = 1_000 * day
        val history = mapOf(
            "spotify:album:recent" to now - 2 * day,
            "spotify:album:old" to now - 200 * day,
            "spotify:album:older" to now - 400 * day,
        )
        val entries = listOf(
            entry("Recent", "spotify:album:recent"),
            entry("Old", "spotify:album:old"),
            entry("Older", "spotify:album:older"),
            entry("NeverInHistory", "spotify:album:never"),
        )
        val result = entries.forgotten(emptySet(), history, now)
        assertEquals(listOf("NeverInHistory", "Older", "Old"), result.map { it.name })
    }
}
