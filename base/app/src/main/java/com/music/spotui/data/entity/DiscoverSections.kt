package com.music.spotui.data.entity

/**
 * The Discover page's shelves, built from what the account already gives the app:
 * Spotify's own mixes out of the home feed, library entries not heard in a long
 * time, and new releases. No extra endpoint: the mixes ride the signed-in home
 * feed, so a mix Spotify does not put there cannot be shown here either.
 */

/** Names Spotify gives its personalized mixes, in the languages the feed uses. */
private val MIX_NAME = Regex(
    "(?i)(\\bmix\\b|release radar|discover weekly|dein mix|daily mix|on repeat|repeat rewind|" +
        "time capsule|your top songs|deine top|blend|daylist|smart shuffle)",
)

/** Shelf titles Spotify puts its mixes under ("Your top mixes", "Made for you", …). */
private val MIX_SHELF = Regex("(?i)(mix|made for you|für dich|for you|personaliz|personalisiert)")

/**
 * Spotify's mixes from the home feed: every playlist whose name is a mix name
 * (Dein Mix, 80s Mix, Release Radar, …) plus the playlists of mix shelves,
 * deduplicated, in feed order.
 */
fun List<HomeSection>.discoverMixes(): List<HomeItem.Playlist> {
    val out = LinkedHashMap<String, HomeItem.Playlist>()
    for (section in this) {
        val mixShelf = MIX_SHELF.containsMatchIn(section.title)
        for (item in section.items) {
            if (item !is HomeItem.Playlist) continue
            if (mixShelf || MIX_NAME.containsMatchIn(item.name)) out.putIfAbsent(item.providerUri(), item)
        }
    }
    return out.values.take(20)
}

/** Uris the feed shows as recently played / shortcuts: heard lately, not forgotten. */
fun List<HomeSection>.recentlyHeardUris(): Set<String> {
    val recentWords = listOf("recent", "jump back", "zuletzt", "verlauf", "again", "wieder")
    return filter { it.title.isBlank() || recentWords.any { w -> it.title.contains(w, ignoreCase = true) } }
        .flatMap { it.items }.map { it.providerUri() }.toSet()
}

/**
 * Forgotten library entries: saved albums/playlists that are not in the
 * recently-heard set, oldest added first (the ones longest untouched), as
 * home cards. Entries without an added date keep library order after dated ones.
 */
fun List<LibraryEntry>.forgotten(recentUris: Set<String>, limit: Int = 12): List<HomeItem> =
    filter { !it.isFolder && it.uri.isNotBlank() && it.uri !in recentUris }
        .sortedWith(compareBy({ it.addedAt.isBlank() }, { it.addedAt }))
        .take(limit)
        .map { entry ->
            val id = entry.uri.substringAfterLast(':')
            if (entry.isPlaylist) HomeItem.Playlist(name = entry.name, imageUrl = entry.coverUri, subtitle = entry.subtitle, id = id)
            else HomeItem.Album(id = id, name = entry.name, imageUrl = entry.coverUri, subtitle = entry.subtitle, artists = entry.artists)
        }

/** New releases as home cards. */
fun List<AlbumsModel>.asDiscoverCards(): List<HomeItem.Album> =
    distinctBy { it.spotifyId.ifBlank { it.name.lowercase() } }.take(20).map {
        HomeItem.Album(id = it.spotifyId, name = it.name, imageUrl = it.coverUri, subtitle = it.artists, artists = it.artists)
    }
