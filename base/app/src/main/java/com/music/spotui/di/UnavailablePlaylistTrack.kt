package com.music.spotui.di

import com.music.spotui.data.entity.SongsModel
import com.music.spotui.data.offline.OfflineSongKey
import com.music.spotui.extensions.Extensions

/**
 * Finds the next playlist row that Spotify or an installed audio extension can play.
 * Spotify market availability alone does not rule out an extension source.
 */
internal object UnavailablePlaylistTrack {
    fun next(trackId: String, songs: List<SongsModel>): SongsModel? {
        val picked = songs.firstOrNull { it.spotifyTrackId == trackId } ?: return null
        val at = songs.indexOf(picked)
        return (songs.drop(at + 1) + songs.take(at)).firstOrNull { candidate ->
            candidate.spotifyTrackId.isNotBlank() &&
                (candidate.playable || Extensions.hasAudioSource(OfflineSongKey.of(candidate)))
        }
    }
}
