package com.xeno.mupa.data.favorites

import android.content.Context
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.local.LocalLibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class FavoriteTrackRecord(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val addedAtEpochMs: Long = 0L,
)

/**
 * Penyimpanan Favorit terpadu & persisten untuk mode Awan (Streaming) maupun Lokal (Ponsel).
 * - Tersimpan atomik di JSON (`mupa_favorites.json`) dan tersinkron dua arah dengan Room `local_tracks`.
 * - Reaktif via StateFlow sehingga tombol hati di Now Playing, Dynamic Island, Pustaka -> Favorit,
 *   dan statistik Akun selalu sinkron seketika tanpa restart.
 */
@Singleton
class FavoritesRepository @Inject constructor(
    @ApplicationContext appContext: Context,
    private val localLibraryRepository: LocalLibraryRepository,
) {
    private val storeFile = File(appContext.filesDir, "mupa_favorites.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _favorites = MutableStateFlow<List<Track>>(emptyList())
    val favorites: StateFlow<List<Track>> = _favorites.asStateFlow()

    val favoriteIds: StateFlow<Set<String>> = MutableStateFlow<Set<String>>(emptySet()).also { idsFlow ->
        ioScope.launch {
            _favorites.collect { list ->
                idsFlow.value = list.mapTo(HashSet(list.size)) { it.id }
            }
        }
    }

    fun favoritesForSource(source: AudioSourceType): Flow<List<Track>> =
        _favorites.map { list -> list.filter { it.sourceType == source } }

    init {
        loadFromDisk()
        // Gabungkan lagu lokal yang sudah pernah ditandai favorit di Room
        ioScope.launch {
            localLibraryRepository.localTracksFlow.collect { localTracks ->
                val roomFavLocals = localTracks.filter { it.isFavorite }
                if (roomFavLocals.isEmpty()) return@collect
                synchronized(lock) {
                    val current = _favorites.value.toMutableList()
                    val existingIds = current.mapTo(HashSet()) { it.id }
                    var changed = false
                    for (t in roomFavLocals) {
                        if (t.id !in existingIds) {
                            current.add(0, t.copy(isFavorite = true))
                            existingIds.add(t.id)
                            changed = true
                        }
                    }
                    if (changed) {
                        _favorites.value = current
                        persistLocked(current)
                    }
                }
            }
        }
    }

    fun isFavorite(trackId: String): Boolean =
        _favorites.value.any { it.id == trackId }

    fun toggleFavorite(track: Track): Boolean {
        val nowFavorite: Boolean
        val updatedList: List<Track>
        synchronized(lock) {
            val current = _favorites.value.toMutableList()
            val existingIdx = current.indexOfFirst { it.id == track.id }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
                nowFavorite = false
            } else {
                val now = System.currentTimeMillis()
                current.add(
                    0,
                    track.copy(
                        isFavorite = true,
                        dateAddedEpochMs = track.dateAddedEpochMs.takeIf { it > 0L } ?: now,
                    ),
                )
                nowFavorite = true
            }
            updatedList = current.toList()
            _favorites.value = updatedList
            persistLocked(updatedList)
        }

        if (track.sourceType == AudioSourceType.LOCAL) {
            ioScope.launch {
                localLibraryRepository.setFavorite(track.id, nowFavorite)
            }
        }
        return nowFavorite
    }

    fun toggleFavoriteById(trackId: String, fallbackTrack: Track? = null): Boolean {
        val existing = _favorites.value.firstOrNull { it.id == trackId } ?: fallbackTrack
        if (existing != null) {
            return toggleFavorite(existing)
        }
        ioScope.launch {
            localLibraryRepository.toggleFavorite(trackId)
        }
        return false
    }

    /**
     * Tambahkan banyak lagu sekaligus ke daftar Favorit Mupa tanpa duplikasi (mis. dari Lagu Disukai Spotify).
     */
    fun addFavoritesBatch(tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            val current = _favorites.value.toMutableList()
            val existingIds = current.mapTo(HashSet()) { it.id }
            val now = System.currentTimeMillis()
            // Pertahankan urutan asli dengan menyisipkan lagu baru di atas secara terurut
            val fresh = mutableListOf<Track>()
            for (t in tracks) {
                if (t.id !in existingIds) {
                    existingIds.add(t.id)
                    fresh += t.copy(
                        isFavorite = true,
                        dateAddedEpochMs = t.dateAddedEpochMs.takeIf { it > 0L } ?: now,
                    )
                    added++
                }
            }
            if (fresh.isNotEmpty()) {
                val updated = fresh + current
                _favorites.value = updated
                persistLocked(updated)
            }
        }
        return added
    }

    private fun loadFromDisk() {
        runCatching {
            if (!storeFile.exists()) return
            val records = json.decodeFromString<List<FavoriteTrackRecord>>(storeFile.readText())
            val tracks = records.map { rec ->
                Track(
                    id = rec.id,
                    title = rec.title,
                    artistName = rec.artistName,
                    albumTitle = rec.albumTitle,
                    durationMs = rec.durationMs,
                    artworkUrl = rec.artworkUrl,
                    sourceType = runCatching { AudioSourceType.valueOf(rec.sourceType) }
                        .getOrDefault(AudioSourceType.STREAMING),
                    isFavorite = true,
                    dateAddedEpochMs = rec.addedAtEpochMs,
                )
            }
            synchronized(lock) {
                _favorites.value = tracks
            }
        }
    }

    private fun persistLocked(tracks: List<Track>) {
        val records = tracks.map { t ->
            FavoriteTrackRecord(
                id = t.id,
                title = t.title,
                artistName = t.artistName,
                albumTitle = t.albumTitle,
                durationMs = t.durationMs,
                artworkUrl = t.artworkUrl,
                sourceType = t.sourceType.name,
                addedAtEpochMs = t.dateAddedEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            )
        }
        ioScope.launch {
            runCatching {
                val tmp = File(storeFile.parentFile, "${storeFile.name}.tmp")
                tmp.writeText(json.encodeToString(records))
                if (!tmp.renameTo(storeFile)) {
                    storeFile.writeText(json.encodeToString(records))
                    tmp.delete()
                }
            }
        }
    }
}
