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
 * Forgotten library entries: saved albums/playlists not heard for a long time.
 * [lastPlayedMs] is the listening history (uri to last-played epoch ms): entries
 * played within [FORGOTTEN_AFTER_MS] are not forgotten, the rest sort by last
 * played, oldest first. Entries the history does not know at all were not heard
 * in its whole window, so they lead, oldest added first. Without any history
 * this falls back to oldest added first.
 */
fun List<LibraryEntry>.forgotten(
    recentUris: Set<String>,
    lastPlayedMs: Map<String, Long> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    limit: Int = 12,
): List<HomeItem> =
    filter { !it.isFolder && it.uri.isNotBlank() && it.uri !in recentUris }
        .filter { (lastPlayedMs[it.uri] ?: 0L) <= nowMs - FORGOTTEN_AFTER_MS }
        .sortedWith(
            compareBy<LibraryEntry> { it.uri in lastPlayedMs }
                .thenBy { lastPlayedMs[it.uri] ?: 0L }
                .thenBy { it.addedAt.isBlank() }
                .thenBy { it.addedAt },
        )
        .take(limit)
        .map { entry ->
            val id = entry.uri.substringAfterLast(':')
            if (entry.isPlaylist) HomeItem.Playlist(name = entry.name, imageUrl = entry.coverUri, subtitle = entry.subtitle, id = id)
            else HomeItem.Album(id = id, name = entry.name, imageUrl = entry.coverUri, subtitle = entry.subtitle, artists = entry.artists)
        }

/** Heard within this window is not "forgotten" yet: 30 days. */
private const val FORGOTTEN_AFTER_MS = 30L * 24 * 60 * 60 * 1000

/** A release counts as new for this long after its release date: 90 days. */
private const val NEW_RELEASE_WINDOW_MS = 90L * 24 * 60 * 60 * 1000

/**
 * New releases as home cards: only albums whose release date is inside the
 * last 90 days (a week of announced future releases is allowed). An album
 * without a readable date, or an old one the feed still surfaces (Thriller),
 * is not a new release and stays out. Newest first.
 */
fun List<AlbumsModel>.asDiscoverCards(nowMs: Long = System.currentTimeMillis()): List<HomeItem.Album> =
    mapNotNull { album -> releaseMs(album.time)?.let { album to it } }
        .filter { (_, at) -> at >= nowMs - NEW_RELEASE_WINDOW_MS && at <= nowMs + 7L * 24 * 60 * 60 * 1000 }
        .sortedByDescending { it.second }
        .map { it.first }
        .distinctBy { it.spotifyId.ifBlank { it.name.lowercase() } }.take(20).map {
            HomeItem.Album(id = it.spotifyId, name = it.name, imageUrl = it.coverUri, subtitle = it.artists, artists = it.artists)
        }

/** Epoch ms of a release date ("2026-10-31" or an ISO date-time); null when unreadable. */
private fun releaseMs(time: String): Long? {
    val day = time.take(10)
    if (day.length != 10 || day[4] != '-' || day[7] != '-') return null
    return runCatching {
        java.time.LocalDate.parse(day).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    }.getOrNull()
}
