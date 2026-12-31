package com.xeno.mupa.ui.player

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Pilihan "Layar menyala saat lirik terbuka". */
object LyricsScreenAwake {
    private const val PREFS_NAME = "mupa_lyrics_awake"
    private const val KEY_ENABLED = "enabled"

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun load(context: Context) {
        _enabled.value = prefs(context).getBoolean(KEY_ENABLED, true)
    }

    fun set(context: Context, value: Boolean) {
        _enabled.value = value
        prefs(context).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}

/** Menahan layar tetap menyala selama [isReading]: lirik terlihat dan lagunya berjalan. */
@Composable
internal fun KeepScreenOnForLyrics(isReading: Boolean) {
    val enabled by LyricsScreenAwake.enabled.collectAsStateWithLifecycle()
    val view = LocalView.current
    if (isReading && enabled) {
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
    }
}
