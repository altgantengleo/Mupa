package com.xeno.mupa.data.playlists

import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.core.designsystem.theme.mupaText
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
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
    val isPinned: Boolean = false,
    val customCoverPath: String? = null,
    val tracks: List<StoredTrackRecord> = emptyList(),
)

@Serializable
private data class StoredSavedCollectionRecord(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String? = null,
    val collectionType: String = "Album",
    val releaseYear: String? = null,
    val savedAtEpochMs: Long = 0L,
    val isPinned: Boolean = false,
    val tracks: List<StoredTrackRecord> = emptyList(),
)

@Immutable
data class MupaUserPlaylist(
    val id: String,
    val name: String,
    val sourceType: AudioSourceType,
    val createdAtEpochMs: Long,
    val tracks: List<Track>,
    val isPinned: Boolean = false,
    val customCoverPath: String? = null,
)

@Immutable
data class MupaSavedCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String? = null,
    val collectionType: String = "Album",
    val releaseYear: String? = null,
    val savedAtEpochMs: Long = 0L,
    val isPinned: Boolean = false,
    val tracks: List<Track> = emptyList(),
) {
    val isPublicPlaylist: Boolean get() = collectionType.equals("Playlist", ignoreCase = true)
}

/**
 * Penyimpanan Playlist Pengguna lengkap dengan daftar lagu per playlist (Awan & Lokal).
 * Disimpan atomik di JSON (`mupa_user_playlists.json`) & reaktif via StateFlow.
 */
@Singleton
class UserPlaylistStore @Inject constructor(
    @ApplicationContext private val appContext: Context,
) {
    private val storeFile = File(appContext.filesDir, "mupa_user_playlists.json")
    private val collectionsFile = File(appContext.filesDir, "mupa_saved_collections.json")
    private val coversDir = File(appContext.filesDir, "playlist_covers").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    // Serialisasi penulisan disk 1-per-1 agar mutasi cepat/impor massal tidak pernah merusak file .tmp
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val lock = Any()

    private val _playlists = MutableStateFlow<List<MupaUserPlaylist>>(emptyList())
    val playlists: StateFlow<List<MupaUserPlaylist>> = _playlists.asStateFlow()

    private val _savedCollections = MutableStateFlow<List<MupaSavedCollection>>(emptyList())
    val savedCollections: StateFlow<List<MupaSavedCollection>> = _savedCollections.asStateFlow()

    init {
        loadFromDisk()
        loadSavedCollectionsFromDisk()
    }

    fun createPlaylist(name: String, source: AudioSourceType): MupaUserPlaylist? {
        return createPlaylistWithTracks(name = name, source = source, tracks = emptyList())
    }

    /** v5.7.0: Buat playlist sekaligus dengan daftar lagu (1 tulis atomik, bebas duplikat ID). */
    fun createPlaylistWithTracks(
        name: String,
        source: AudioSourceType,
        tracks: List<Track>,
    ): MupaUserPlaylist? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val uniqueTracks = tracks.distinctBy { it.id }
        val created = MupaUserPlaylist(
            id = "pl_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            sourceType = source,
            createdAtEpochMs = System.currentTimeMillis(),
            tracks = uniqueTracks,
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
        val playlist = _playlists.value.firstOrNull { it.id == playlistId } ?: return
        val index = playlist.tracks.indexOfFirst { it.id == trackId }
        if (index < 0) return
        val removed = playlist.tracks[index]
        updateTracks(playlistId) { tracks -> tracks.filterNot { it.id == trackId } }
        MupaUndo.offer(
            mupaText("Dihapus dari ${playlist.name}", "Removed from ${playlist.name}", "已从 ${playlist.name} 中移除"),
        ) {
            updateTracks(playlistId) { tracks ->
                if (tracks.any { it.id == trackId }) tracks
                else tracks.toMutableList().apply { add(index.coerceAtMost(size), removed) }
            }
        }
    }

    private fun updateTracks(playlistId: String, change: (List<Track>) -> List<Track>) {
        synchronized(lock) {
            val updated = _playlists.value.map { if (it.id == playlistId) it.copy(tracks = change(it.tracks)) else it }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    /** Mupa v3.7.0: Ubah nama playlist pengguna. */
    fun renamePlaylist(playlistId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        synchronized(lock) {
            val updated = _playlists.value.map { pl ->
                if (pl.id == playlistId) pl.copy(name = trimmed) else pl
            }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    /** Mupa v3.7.0: Geser urutan lagu dalam playlist (Editor Playlist Pro). */
    fun moveTrackInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        synchronized(lock) {
            val updated = _playlists.value.map { pl ->
                if (pl.id != playlistId) return@map pl
                if (fromIndex !in pl.tracks.indices || toIndex !in pl.tracks.indices || fromIndex == toIndex) {
                    return@map pl
                }
                val mutable = pl.tracks.toMutableList()
                val item = mutable.removeAt(fromIndex)
                mutable.add(toIndex, item)
                pl.copy(tracks = mutable)
            }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    /** Mupa v3.7.0: Pin / Unpin playlist pribadi ke puncak Pustaka (maks 4 pin total). */
    fun togglePinPlaylist(playlistId: String) {
        synchronized(lock) {
            val currentPinnedCount = _playlists.value.count { it.isPinned } + _savedCollections.value.count { it.isPinned }
            val updated = _playlists.value.map { pl ->
                if (pl.id != playlistId) {
                    pl
                } else if (!pl.isPinned && currentPinnedCount >= MAX_PINNED_ITEMS) {
                    pl
                } else {
                    pl.copy(isPinned = !pl.isPinned)
                }
            }
            _playlists.value = updated
            persistLocked(updated)
        }
    }

    /** Mupa v3.7.0: Pasang sampul custom HD dari galeri untuk playlist pribadi. */
    fun setPlaylistCustomCover(playlistId: String, uri: Uri) {
        ioScope.launch {
            val savedPath = runCatching {
                val raw = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                val outFile = File(coversDir, "pl_${playlistId.replace(Regex("[^A-Za-z0-9_]"), "_")}.jpg")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                var sample = 1
                while (maxDim / (sample * 2) >= 1024) sample *= 2
                val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: return@runCatching null
                try {
                    outFile.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                } finally {
                    bmp.recycle()
                }
                outFile.absolutePath
            }.getOrNull() ?: return@launch

            synchronized(lock) {
                val updated = _playlists.value.map { pl ->
                    if (pl.id == playlistId) pl.copy(customCoverPath = savedPath) else pl
                }
                _playlists.value = updated
                persistLocked(updated)
            }
        }
    }

    /**
     * Mupa v3.7.0 (Pilar 1): Simpan / Batal Simpan Album, EP, Single, atau Playlist Publik ke Pustaka.
     * Mengembalikan true bila kini tersimpan.
     */
    fun toggleSaveCollection(
        id: String,
        title: String,
        subtitle: String,
        artworkUrl: String?,
        collectionType: String,
        releaseYear: String?,
        tracks: List<Track>,
    ): Boolean {
        synchronized(lock) {
            val exists = _savedCollections.value.any { it.id == id }
            val updated = if (exists) {
                _savedCollections.value.filterNot { it.id == id }
            } else {
                val item = MupaSavedCollection(
                    id = id,
                    title = title.trim().ifEmpty { "Koleksi" },
                    subtitle = subtitle.trim(),
                    artworkUrl = artworkUrl,
                    collectionType = collectionType.ifBlank { "Album" },
                    releaseYear = releaseYear,
                    savedAtEpochMs = System.currentTimeMillis(),
                    isPinned = false,
                    tracks = tracks.distinctBy { it.id },
                )
                listOf(item) + _savedCollections.value
            }
            _savedCollections.value = updated
            persistCollectionsLocked(updated)
            return !exists
        }
    }

    fun togglePinCollection(collectionId: String) {
        synchronized(lock) {
            val currentPinnedCount = _playlists.value.count { it.isPinned } + _savedCollections.value.count { it.isPinned }
            val updated = _savedCollections.value.map { col ->
                if (col.id != collectionId) {
                    col
                } else if (!col.isPinned && currentPinnedCount >= MAX_PINNED_ITEMS) {
                    col
                } else {
                    col.copy(isPinned = !col.isPinned)
                }
            }
            _savedCollections.value = updated
            persistCollectionsLocked(updated)
        }
    }

    fun removeSavedCollection(collectionId: String) {
        synchronized(lock) {
            val updated = _savedCollections.value.filterNot { it.id == collectionId }
            _savedCollections.value = updated
            persistCollectionsLocked(updated)
        }
    }

    fun cloneCollectionToUserPlaylist(collection: MupaSavedCollection): MupaUserPlaylist =
        upsertImportedPlaylist(
            name = collection.title,
            tracks = collection.tracks,
            source = AudioSourceType.STREAMING,
        )

    fun restoreSavedCollectionsFromBackup(incoming: List<MupaSavedCollection>) {
        if (incoming.isEmpty()) return
        synchronized(lock) {
            val existingById = _savedCollections.value.associateBy { it.id }
            val merged = LinkedHashMap<String, MupaSavedCollection>()
            incoming.forEach { merged[it.id] = it }
            existingById.forEach { (id, item) -> merged.putIfAbsent(id, item) }
            val updated = merged.values.sortedByDescending { it.savedAtEpochMs }
            _savedCollections.value = updated
            persistCollectionsLocked(updated)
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
                val mergedById = LinkedHashMap<String, Track>(existing.tracks.size + uniqueIncoming.size)
                existing.tracks.forEach { mergedById[it.id] = it }
                uniqueIncoming.forEach { inc ->
                    val prev = mergedById[inc.id]
                    if (prev == null) {
                        mergedById[inc.id] = inc
                    } else if (
                        com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(prev.artworkUrl) &&
                        !com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(inc.artworkUrl)
                    ) {
                        mergedById[inc.id] = prev.copy(artworkUrl = inc.artworkUrl)
                    }
                }
                existing.copy(tracks = mergedById.values.toList())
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

    /**
     * v7.0.0 Artwork Self-Healing:
     * Perbarui artworkUrl yang kosong atau menunjuk ke file lokal mati di seluruh playlist & koleksi tersimpan.
     */
    fun updateTrackArtworks(resolvedById: Map<String, String>): Int {
        if (resolvedById.isEmpty()) return 0
        var healedCount = 0
        synchronized(lock) {
            var playlistsChanged = false
            val updatedPlaylists = _playlists.value.map { pl ->
                var plChanged = false
                val cleanedCustomCover = pl.customCoverPath?.takeIf { File(it).exists() }
                if (cleanedCustomCover != pl.customCoverPath) {
                    plChanged = true
                }
                val newTracks = pl.tracks.map { tr ->
                    val replacement = resolvedById[tr.id]
                    if (replacement != null &&
                        com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(tr.artworkUrl)
                    ) {
                        plChanged = true
                        healedCount++
                        tr.copy(artworkUrl = replacement)
                    } else {
                        tr
                    }
                }
                if (plChanged) {
                    playlistsChanged = true
                    pl.copy(tracks = newTracks, customCoverPath = cleanedCustomCover)
                } else {
                    pl
                }
            }
            if (playlistsChanged) {
                _playlists.value = updatedPlaylists
                persistLocked(updatedPlaylists)
            }

            var collectionsChanged = false
            val updatedCollections = _savedCollections.value.map { col ->
                var colChanged = false
                val newTracks = col.tracks.map { tr ->
                    val replacement = resolvedById[tr.id]
                    if (replacement != null &&
                        com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(tr.artworkUrl)
                    ) {
                        colChanged = true
                        healedCount++
                        tr.copy(artworkUrl = replacement)
                    } else {
                        tr
                    }
                }
                val newColCover = if (com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(col.artworkUrl)) {
                    newTracks.firstNotNullOfOrNull { tr ->
                        tr.artworkUrl?.takeUnless { com.xeno.mupa.data.offline.OfflineDownloadRepository.isLocalFilePathMissing(it) }
                    } ?: col.artworkUrl
                } else {
                    col.artworkUrl
                }
                if (newColCover != col.artworkUrl) colChanged = true
                if (colChanged) {
                    collectionsChanged = true
                    col.copy(artworkUrl = newColCover, tracks = newTracks)
                } else {
                    col
                }
            }
            if (collectionsChanged) {
                _savedCollections.value = updatedCollections
                persistCollectionsLocked(updatedCollections)
            }
        }
        return healedCount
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
                    isPinned = rec.isPinned,
                    customCoverPath = rec.customCoverPath,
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
                isPinned = pl.isPinned,
                customCoverPath = pl.customCoverPath,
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

    private fun loadSavedCollectionsFromDisk() {
        runCatching {
            if (!collectionsFile.exists()) return
            val records = json.decodeFromString<List<StoredSavedCollectionRecord>>(collectionsFile.readText())
            val mapped = records.map { rec ->
                MupaSavedCollection(
                    id = rec.id,
                    title = rec.title,
                    subtitle = rec.subtitle,
                    artworkUrl = rec.artworkUrl,
                    collectionType = rec.collectionType,
                    releaseYear = rec.releaseYear,
                    savedAtEpochMs = rec.savedAtEpochMs,
                    isPinned = rec.isPinned,
                    tracks = rec.tracks.map { t ->
                        Track(
                            id = t.id,
                            title = t.title,
                            artistName = t.artistName,
                            albumTitle = t.albumTitle,
                            durationMs = t.durationMs,
                            artworkUrl = t.artworkUrl,
                            sourceType = runCatching { AudioSourceType.valueOf(t.sourceType) }
                                .getOrDefault(AudioSourceType.STREAMING),
                        )
                    },
                )
            }
            synchronized(lock) {
                _savedCollections.value = mapped
            }
        }
    }

    private fun persistCollectionsLocked(list: List<MupaSavedCollection>) {
        val records = list.map { col ->
            StoredSavedCollectionRecord(
                id = col.id,
                title = col.title,
                subtitle = col.subtitle,
                artworkUrl = col.artworkUrl,
                collectionType = col.collectionType,
                releaseYear = col.releaseYear,
                savedAtEpochMs = col.savedAtEpochMs,
                isPinned = col.isPinned,
                tracks = col.tracks.map { t ->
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
                val tmp = File(collectionsFile.parentFile, "${collectionsFile.name}.tmp")
                tmp.writeText(json.encodeToString(records))
                if (!tmp.renameTo(collectionsFile)) {
                    collectionsFile.writeText(json.encodeToString(records))
                    tmp.delete()
                }
            }
        }
    }

    companion object {
        const val MAX_PINNED_ITEMS = 4
    }
}
