package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private fun prefs(c: Context) = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

/**
 * Apple Music-style "Mixing" transition (Settings > Display): on a track change the cover
 * crossfades with a slight scale/slide settle, the backdrop colour morphs and the credits
 * slide, and while a real AutoMix/crossfade mix is heard the cover grows a little and a
 * "Mixing" label shows under the seek bar. Off: the plain smooth change from the flicker fix.
 */
object MixingAnimationPref {
    private const val KEY = "player_mixing_animation"
    var on by androidx.compose.runtime.mutableStateOf(
        prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, true)
    )
        private set
    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean(KEY, value).apply()
    }
}
