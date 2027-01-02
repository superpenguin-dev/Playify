/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private fun prefs(c: Context) = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

/**
 * Anonymous mode: while on, Spotify is not played at all — songs come only from
 * extensions, downloads or local files, extension plays are not counted on the
 * account (no listen sync, no silent mirror), and a song no extension has is
 * not played instead of falling back to Spotify. So Spotify and friends see
 * nothing of it. Recent searches and the last session are not saved either.
 * Spotify's private session cannot be set from here (the web player reports it
 * unsupported), which is why anonymous playback avoids Spotify entirely.
 */
object AnonymousPref {
    private const val KEY = "anonymous_mode"
    var on by androidx.compose.runtime.mutableStateOf(prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, false))
        private set
    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean(KEY, value).apply()
        if (value) {
            // A running count/mirror ends now, not at the next song.
            com.music.spotui.extensions.Extensions.mirrorReset("anonymous mode")
            com.music.spotui.di.AccountSync.listen.refresh()
        }
    }
}
