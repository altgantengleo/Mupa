package com.xeno.mupa.data.playlists

import android.content.Context
import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class StoredTrackRecord(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
)

@Serializable
private data class StoredPlaylistRecord(
    val id: String,
    val name: String,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val createdAtEpochMs: Long = 0L,
    val tracks: List<StoredTrackRecord> = emptyList(),
)

@Immutable
data class MupaUserPlaylist(
    val id: String,
    val name: String,
    val sourceType: AudioSourceType,
    val createdAtEpochMs: Long,
    val tracks: List<Track>,
)

/**
 * Penyimpanan Playlist Pengguna lengkap dengan daftar lagu per playlist (Awan & Lokal).
 * Disimpan atomik di JSON (`mupa_user_playlists.json`) & reaktif via StateFlow.
 */
@Singleton
class UserPlaylistStore @Inject constructor(
    @ApplicationContext appContext: Context,
) {
    private val storeFile = File(appContext.filesDir, "mupa_user_playlists.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val _playlists = MutableStateFlow<List<MupaUserPlaylist>>(emptyList())
    val playlists: StateFlow<List<MupaUserPlaylist>> = _playlists.asStateFlow()

    init {
        loadFromDisk()
    }

    fun createPlaylist(name: String, source: AudioSourceType): MupaUserPlaylist? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val created = MupaUserPlaylist(
            id = "pl_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            sourceType = source,
            createdAtEpochMs = System.currentTimeMillis(),
            tracks = emptyList(),
        )
        synchronized(lock) {
            val updated = listOf(created) + _playlists.value
            _playlists.value = updated
            persistLocked(updated)
        }
        return created
    }

    fun deletePlaylist(playlistId: String) {
        synchronized(lock) {
            val updated = _playlists.value.filterNot { it.id == playlistId }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        synchronized(lock) {
            val updated = _playlists.value.map { pl ->
                if (pl.id != playlistId) {
                    pl
                } else if (pl.tracks.any { it.id == track.id }) {
                    pl
                } else {
                    pl.copy(tracks = pl.tracks + track)
                }
            }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        synchronized(lock) {
            val updated = _playlists.value.map { pl ->
                if (pl.id != playlistId) pl else pl.copy(tracks = pl.tracks.filterNot { it.id == trackId })
            }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    /**
     * Simpan atau perbarui playlist hasil impor (mis. dari Spotify) secara atomik tanpa duplikasi lagu.
     */
    fun upsertImportedPlaylist(
        name: String,
        tracks: List<Track>,
        source: AudioSourceType = AudioSourceType.STREAMING,
    ): MupaUserPlaylist {
        val trimmed = name.trim().ifEmpty { "Playlist Impor" }
        val uniqueIncoming = tracks.distinctBy { it.id }
        synchronized(lock) {
            val existing = _playlists.value.firstOrNull {
                it.sourceType == source && it.name.equals(trimmed, ignoreCase = true)
            }
            val result = if (existing != null) {
                val mergedTracks = (existing.tracks + uniqueIncoming).distinctBy { it.id }
                existing.copy(tracks = mergedTracks)
            } else {
                MupaUserPlaylist(
                    id = "pl_sp_${UUID.randomUUID().toString().take(8)}",
                    name = trimmed,
                    sourceType = source,
                    createdAtEpochMs = System.currentTimeMillis(),
                    tracks = uniqueIncoming,
                )
            }
            val updated = if (existing != null) {
                _playlists.value.map { if (it.id == existing.id) result else it }
            } else {
                listOf(result) + _playlists.value
            }
            _playlists.value = updated
            persistLocked(updated)
            return result
        }
    }

    fun ensureLegacyPlaylistsImported(legacyNamesAndIds: List<Triple<String, String, AudioSourceType>>) {
        if (legacyNamesAndIds.isEmpty()) return
        synchronized(lock) {
            val current = _playlists.value.toMutableList()
            val existingIds = current.mapTo(HashSet()) { it.id }
            var changed = false
            for ((id, name, source) in legacyNamesAndIds) {
                if (id !in existingIds && name.isNotBlank()) {
                    current.add(
                        MupaUserPlaylist(
                            id = id,
                            name = name,
                            sourceType = source,
                            createdAtEpochMs = System.currentTimeMillis(),
                            tracks = emptyList(),
                        ),
                    )
                    existingIds.add(id)
                    changed = true
                }
            }
            if (changed) {
                _playlists.value = current.toList()
                persistLocked(current)
            }
        }
    }

    private fun loadFromDisk() {
        runCatching {
            if (!storeFile.exists()) return
            val records = json.decodeFromString<List<StoredPlaylistRecord>>(storeFile.readText())
            val mapped = records.map { rec ->
                val src = runCatching { AudioSourceType.valueOf(rec.sourceType) }
                    .getOrDefault(AudioSourceType.STREAMING)
                MupaUserPlaylist(
                    id = rec.id,
                    name = rec.name,
                    sourceType = src,
                    createdAtEpochMs = rec.createdAtEpochMs,
                    tracks = rec.tracks.map { t ->
                        Track(
                            id = t.id,
                            title = t.title,
                            artistName = t.artistName,
                            albumTitle = t.albumTitle,
                            durationMs = t.durationMs,
                            artworkUrl = t.artworkUrl,
                            sourceType = runCatching { AudioSourceType.valueOf(t.sourceType) }
                                .getOrDefault(src),
                        )
                    },
                )
            }
            synchronized(lock) {
                _playlists.value = mapped
            }
        }
    }

    private fun persistLocked(list: List<MupaUserPlaylist>) {
        val records = list.map { pl ->
            StoredPlaylistRecord(
                id = pl.id,
                name = pl.name,
                sourceType = pl.sourceType.name,
                createdAtEpochMs = pl.createdAtEpochMs,
                tracks = pl.tracks.map { t ->
                    StoredTrackRecord(
                        id = t.id,
                        title = t.title,
                        artistName = t.artistName,
                        albumTitle = t.albumTitle,
                        durationMs = t.durationMs,
                        artworkUrl = t.artworkUrl,
                        sourceType = t.sourceType.name,
                    )
                },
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
