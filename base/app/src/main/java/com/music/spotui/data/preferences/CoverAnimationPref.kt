package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private fun prefs(c: Context) = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

/**
 * Animated album cover (Settings > Display): Apple's real motion artwork for the album
 * playing, when it has one; otherwise the still cover. Separate from [ArtworkLoopPref]
 * (Spotify Canvas), so turning it off keeps Canvas videos. Until it is set on its own it
 * follows the old combined switch.
 */
object CoverAnimationPref {
    private const val KEY = "player_cover_animation"
    var on by androidx.compose.runtime.mutableStateOf(
        prefs(com.music.spotui.di.Graph.app).let { store ->
            if (store.contains(KEY)) store.getBoolean(KEY, true)
            else store.getBoolean("artwork_loop", true)
        }
    )
        private set
    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean(KEY, value).apply()
    }
}
