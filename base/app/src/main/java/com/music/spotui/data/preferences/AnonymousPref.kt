/* SPDX-License-Identifier: GPL-3.0-only */
package com.music.spotui.data.preferences

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

private fun prefs(c: Context) = c.getSharedPreferences("settings_prefs", Context.MODE_PRIVATE)

/**
 * Anonymous mode: while on, the app keeps no local trace of what plays — recent
 * searches are neither saved nor shown and the resumable last session is not
 * written. Spotify itself still sees the streams (its private session is not
 * available to the web player), so friend activity cannot be hidden from here.
 */
object AnonymousPref {
    private const val KEY = "anonymous_mode"
    var on by androidx.compose.runtime.mutableStateOf(prefs(com.music.spotui.di.Graph.app).getBoolean(KEY, false))
        private set
    fun set(c: Context, value: Boolean) {
        on = value
        prefs(c).edit().putBoolean(KEY, value).apply()
    }
}
