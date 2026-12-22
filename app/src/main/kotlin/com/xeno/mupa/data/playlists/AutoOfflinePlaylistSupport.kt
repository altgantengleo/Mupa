package com.xeno.mupa.data.playlists

import android.content.Context
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

const val AUTO_OFFLINE_FAVORITES_ID = "offline_auto_favorites"
const val AUTO_OFFLINE_RECENT_ID = "offline_auto_recent_downloads"

fun isAutoOfflinePlaylistId(id: String): Boolean =
    id == AUTO_OFFLINE_FAVORITES_ID || id == AUTO_OFFLINE_RECENT_ID

/**
 * Preferensi reaktif 0ms untuk Playlist Otomatis Offline (`Favorit Offline` & `Unduhan Terbaru`).
 * Default ON agar lagu favorit yang diunduh langsung muncul di Playlist Offline & Beranda Offline.
 */
object AutoOfflinePlaylistPrefs {
    private const val PREFS_NAME = "mupa_auto_offline_playlists"
    private const val KEY_ENABLED = "auto_offline_playlists_enabled"

    @Volatile
    private var loaded: Boolean = false

    private val _enabledFlow = MutableStateFlow(true)
    val enabledFlow: StateFlow<Boolean> = _enabledFlow.asStateFlow()

    val isEnabled: Boolean get() = _enabledFlow.value

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val appCtx = context.applicationContext ?: context
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _enabledFlow.value = prefs.getBoolean(KEY_ENABLED, true)
            loaded = true
        }
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext ?: context
        loaded = true
        _enabledFlow.value = enabled
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }
}

/**
 * Membangun playlist otomatis virtual (tanpa menulis JSON tambahan ke disk):
 * 1. `Favorit Offline`: seluruh lagu unduhan yang juga termasuk Favorit (cocok exact ID maupun lintas-ID kanonik).
 * 2. `Unduhan Terbaru`: hingga 40 lagu unduhan terbaru yang siap diputar tanpa internet.
 */
fun buildAutoOfflinePlaylists(
    offlineTracks: List<Track>,
    favoriteTrackIds: Set<String>,
    favoriteCanonicalKeys: Set<String> = emptySet(),
    favoritesLabel: String = "Favorit Offline",
    recentLabel: String = "Unduhan Terbaru",
): List<MupaUserPlaylist> {
    if (offlineTracks.isEmpty()) return emptyList()
    val uniqueOffline = offlineTracks.distinctBy { it.id }

    val favoriteDownloads = uniqueOffline.filter { track ->
        track.isFavorite ||
            track.id in favoriteTrackIds ||
            (favoriteCanonicalKeys.isNotEmpty() && SmartQueueFilter.canonicalTrackKey(track) in favoriteCanonicalKeys)
    }

    return buildList {
        if (favoriteDownloads.isNotEmpty()) {
            add(
                MupaUserPlaylist(
                    id = AUTO_OFFLINE_FAVORITES_ID,
                    name = favoritesLabel,
                    sourceType = AudioSourceType.LOCAL,
                    createdAtEpochMs = 0L,
                    tracks = favoriteDownloads,
                    isPinned = true,
                ),
            )
        }
        add(
            MupaUserPlaylist(
                id = AUTO_OFFLINE_RECENT_ID,
                name = recentLabel,
                sourceType = AudioSourceType.LOCAL,
                createdAtEpochMs = 0L,
                tracks = uniqueOffline.take(40),
                isPinned = false,
            ),
        )
    }
}
