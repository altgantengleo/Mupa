package com.xeno.mupa.data.auth

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class YouTubeSyncSummary(
    val likedAdded: Int,
    val playlistsSynced: Int,
    val playlistTracksAdded: Int,
) {
    fun formatLabel(): String = buildString {
        append("$likedAdded favorit baru")
        if (playlistsSynced > 0) {
            append(" · $playlistsSynced playlist ($playlistTracksAdded lagu)")
        }
    }
}

/**
 * Sinkronisasi Playlist & Lagu Disukai YouTube Music (v5.3.0 — 100% Pure Kotlin, 0 MB bloat):
 * - Idempoten & aman: menggabungkan Lagu Disukai YTM ke Favorit Mupa tanpa menghapus favorit lokal lama,
 *   serta mengimpor Playlist YTM ke `UserPlaylistStore` tanpa membuat duplikat.
 */
@Singleton
class MupaYouTubeSyncRepository @Inject constructor(
    private val innerTubeProvider: InnerTubeProvider,
    private val favoritesRepository: FavoritesRepository,
    private val userPlaylistStore: UserPlaylistStore,
) {
    init {
        activeInstance = this
    }

    suspend fun syncLibraryFromYouTubeMusic(): Result<YouTubeSyncSummary> = withContext(Dispatchers.IO) {
        if (!InnerTubeAuthConfig.hasValidAuth()) {
            return@withContext Result.failure(IllegalStateException("Silakan masuk ke akun YouTube Music dulu."))
        }

        val likedSongs = innerTubeProvider.fetchAuthenticatedLikedSongs(limit = 80).getOrDefault(emptyList())
        var likedAdded = 0
        for (track in likedSongs) {
            if (!favoritesRepository.isFavorite(track.id)) {
                favoritesRepository.toggleFavorite(track)
                likedAdded++
            }
        }

        val remotePlaylists = innerTubeProvider.fetchAuthenticatedPlaylists(limit = 20).getOrDefault(emptyList())
            .filter { pl ->
                val lower = pl.title.trim().lowercase()
                lower.isNotEmpty() && lower != "liked music" && lower != "lagu yang disukai" && lower != "episodes for later"
            }

        var playlistsSynced = 0
        var playlistTracksAdded = 0
        for (remote in remotePlaylists) {
            val tracks = innerTubeProvider.getPublicPlaylistTracks(remote.id).getOrDefault(emptyList())
            if (tracks.isEmpty()) continue

            val existing = userPlaylistStore.playlists.value.firstOrNull { pl ->
                pl.name.equals(remote.title.trim(), ignoreCase = true) &&
                    pl.sourceType == AudioSourceType.STREAMING
            }
            val targetPl = existing ?: userPlaylistStore.createPlaylist(remote.title.trim(), AudioSourceType.STREAMING)
                ?: continue

            val beforeCount = targetPl.tracks.size
            val existingIds = targetPl.tracks.mapTo(HashSet()) { it.id }
            var addedForPl = 0
            for (t in tracks) {
                if (t.id !in existingIds) {
                    userPlaylistStore.addTrackToPlaylist(targetPl.id, t)
                    existingIds.add(t.id)
                    addedForPl++
                }
            }
            if (addedForPl > 0 || beforeCount > 0) {
                playlistsSynced++
                playlistTracksAdded += addedForPl
            }
        }

        Result.success(
            YouTubeSyncSummary(
                likedAdded = likedAdded,
                playlistsSynced = playlistsSynced,
                playlistTracksAdded = playlistTracksAdded,
            ),
        )
    }

    companion object {
        @Volatile
        var activeInstance: MupaYouTubeSyncRepository? = null
            private set

        internal fun filterSyncablePlaylistTitles(titles: List<String>): List<String> =
            titles.map { it.trim() }.filter { t ->
                val lower = t.lowercase()
                lower.isNotEmpty() && lower != "liked music" && lower != "lagu yang disukai" && lower != "episodes for later"
            }
    }
}
