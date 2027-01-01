package com.xeno.mupa.data.favorites

import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.core.designsystem.theme.mupaText
import android.content.Context
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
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

/**
 * Isi daftar Favorit untuk satu sumber. Lagu yang sama bisa muncul di pustaka dengan ID provider lain dan tetap
 * menampilkan hati, jadi yang dihitung adalah [sourceFavorites], bukan semua lagu yang hatinya menyala.
 */
internal fun favoritesInLibrary(library: List<Track>, sourceFavorites: List<Track>): List<Track> {
    val byId = library.associateBy { it.id }
    return sourceFavorites.distinctBy { it.id }.map { (byId[it.id] ?: it).copy(isFavorite = true) }
}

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
class FavoritesRepository internal constructor(
    private val storeFile: File,
    private val localLibraryRepository: LocalLibraryRepository?,
) {
    @Inject
    constructor(
        @ApplicationContext appContext: Context,
        localLibraryRepository: LocalLibraryRepository,
    ) : this(
        storeFile = File(appContext.filesDir, "mupa_favorites.json"),
        localLibraryRepository = localLibraryRepository,
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val lock = Any()

    private val _favorites = MutableStateFlow<List<Track>>(emptyList())
    val favorites: StateFlow<List<Track>> = _favorites.asStateFlow()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    /**
     * Kunci normalisasi lintas-ID & lintas-sumber (judul + artis) agar lagu favorit lama
     * tetap terdeteksi sebagai favorit di Now Playing, Beranda, Cari, & Antrean meski ID provider berbeda.
     */
    private val _favoriteMatchKeys = MutableStateFlow<Set<String>>(emptySet())
    val favoriteMatchKeys: StateFlow<Set<String>> = _favoriteMatchKeys.asStateFlow()

    private fun publishFavoritesLocked(list: List<Track>) {
        _favorites.value = list
        _favoriteIds.value = list.mapTo(HashSet(list.size)) { it.id }
        val keys = HashSet<String>(list.size * 3)
        for (t in list) {
            keys.addAll(OfflineDownloadRepository.buildDuplicateKeys(t))
        }
        _favoriteMatchKeys.value = keys
    }

    fun favoritesForSource(source: AudioSourceType): Flow<List<Track>> =
        _favorites.map { list -> list.filter { it.sourceType == source } }

    init {
        loadFromDisk()
        // Gabungkan lagu lokal yang sudah pernah ditandai favorit di Room
        localLibraryRepository?.let { localRepo ->
            ioScope.launch {
                localRepo.localTracksFlow.collect { localTracks ->
                    val roomFavLocals = localTracks.filter { it.isFavorite }
                    if (roomFavLocals.isEmpty()) return@collect
                    synchronized(lock) {
                        val current = _favorites.value.toMutableList()
                        val existingIds = current.mapTo(HashSet()) { it.id }
                        val existingLocalKeys = current
                            .filter { it.sourceType == AudioSourceType.LOCAL }
                            .flatMapTo(HashSet()) { OfflineDownloadRepository.buildDuplicateKeys(it) }
                        var changed = false
                        for (t in roomFavLocals) {
                            val dupKeys = OfflineDownloadRepository.buildDuplicateKeys(t)
                            val isDup = t.id in existingIds || dupKeys.any { it in existingLocalKeys }
                            if (!isDup) {
                                current.add(0, t.copy(isFavorite = true))
                                existingIds.add(t.id)
                                existingLocalKeys.addAll(dupKeys)
                                changed = true
                            }
                        }
                        if (changed) {
                            publishFavoritesLocked(current.toList())
                            persistLocked(current)
                        }
                    }
                }
            }
        }
    }

    fun isFavorite(trackId: String): Boolean =
        trackId in _favoriteIds.value

    fun isTrackFavorited(track: Track): Boolean {
        if (track.id in _favoriteIds.value) return true
        val cachedKeys = _favoriteMatchKeys.value
        if (cachedKeys.isEmpty()) return false
        val keys = OfflineDownloadRepository.buildDuplicateKeys(track)
        if (keys.isEmpty()) return false
        return keys.any { it in cachedKeys }
    }

    private fun findDuplicateIndexLocked(list: List<Track>, track: Track): Int {
        val exactIdx = list.indexOfFirst { it.id == track.id }
        if (exactIdx >= 0) return exactIdx
        val targetKeys = OfflineDownloadRepository.buildDuplicateKeys(track)
        if (targetKeys.isEmpty()) return -1
        // Prioritaskan sumber yang sama, lalu cocokkan lintas-sumber agar unfavorite/dedup selalu konsisten
        val sameSourceIdx = list.indexOfFirst { existing ->
            existing.sourceType == track.sourceType &&
                OfflineDownloadRepository.buildDuplicateKeys(existing).any { it in targetKeys }
        }
        if (sameSourceIdx >= 0) return sameSourceIdx
        return list.indexOfFirst { existing ->
            OfflineDownloadRepository.buildDuplicateKeys(existing).any { it in targetKeys }
        }
    }

    fun toggleFavorite(track: Track): Boolean {
        val nowFavorite: Boolean
        val removedTrack: Track?
        val removedAt: Int
        val updatedList: List<Track>
        synchronized(lock) {
            val current = _favorites.value.toMutableList()
            val existingIdx = findDuplicateIndexLocked(current, track)
            removedAt = existingIdx
            if (existingIdx >= 0) {
                removedTrack = current.removeAt(existingIdx)
                nowFavorite = false
            } else {
                removedTrack = null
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
            publishFavoritesLocked(updatedList)
            persistLocked(updatedList)
        }

        if (removedTrack != null) offerUndo(listOf(IndexedValue(removedAt, removedTrack)))
        val syncTarget = removedTrack ?: track
        if (syncTarget.sourceType == AudioSourceType.LOCAL) {
            ioScope.launch {
                localLibraryRepository?.setFavorite(syncTarget.id, nowFavorite)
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
            localLibraryRepository?.toggleFavorite(trackId)
        }
        return false
    }

    /**
     * Hapus banyak lagu favorit sekaligus (v5.8.0 Multi-Unfavorite) + sinkron Room `local_tracks`.
     */
    fun removeFavoritesBatch(trackIds: Set<String>): Int {
        if (trackIds.isEmpty()) return 0
        val removed = mutableListOf<IndexedValue<Track>>()
        synchronized(lock) {
            val current = _favorites.value
            val remaining = ArrayList<Track>(current.size)
            current.forEachIndexed { index, tr ->
                if (tr.id in trackIds) removed += IndexedValue(index, tr) else remaining += tr
            }
            if (removed.isNotEmpty()) {
                publishFavoritesLocked(remaining)
                persistLocked(remaining)
            }
        }
        if (removed.isEmpty()) return 0
        syncLocalFavorites(removed, favorite = false)
        offerUndo(removed)
        return removed.size
    }

    private fun syncLocalFavorites(tracks: List<IndexedValue<Track>>, favorite: Boolean) {
        val ids = tracks.filter { it.value.sourceType == AudioSourceType.LOCAL }.map { it.value.id }
        if (ids.isNotEmpty()) ioScope.launch { ids.forEach { localLibraryRepository?.setFavorite(it, favorite) } }
    }

    private fun offerUndo(removed: List<IndexedValue<Track>>) {
        val n = removed.size
        val message = if (n == 1) {
            mupaText("Dihapus dari Favorit", "Removed from Favorites", "已从收藏中移除")
        } else {
            mupaText("$n lagu dihapus dari Favorit", "$n songs removed from Favorites", "已从收藏中移除 $n 首歌曲")
        }
        MupaUndo.offer(message) { restoreRemoved(removed) }
    }

    /** Kembalikan ke urutan semula. Lagu yang sementara itu sudah difavoritkan lagi dibiarkan. */
    internal fun restoreRemoved(removed: List<IndexedValue<Track>>) {
        val restored = synchronized(lock) {
            val list = _favorites.value.toMutableList()
            val back = removed.sortedBy { it.index }.filter { (index, track) ->
                (findDuplicateIndexLocked(list, track) < 0).also { if (it) list.add(index.coerceAtMost(list.size), track) }
            }
            if (back.isNotEmpty()) {
                publishFavoritesLocked(list.toList())
                persistLocked(list)
            }
            back
        }
        syncLocalFavorites(restored, favorite = true)
    }

    /**
     * Tambahkan banyak lagu sekaligus ke daftar Favorit Mupa tanpa duplikasi (lintas-ID & smart duplicate keys).
     */
    fun addFavoritesBatch(tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        var added = 0
        synchronized(lock) {
            val current = _favorites.value.toMutableList()
            val existingIds = current.mapTo(HashSet()) { it.id }
            val existingKeysBySource = HashMap<AudioSourceType, MutableSet<String>>().apply {
                AudioSourceType.entries.forEach { put(it, HashSet()) }
                current.forEach { tr ->
                    this[tr.sourceType]?.addAll(OfflineDownloadRepository.buildDuplicateKeys(tr))
                }
            }
            val now = System.currentTimeMillis()
            // Pertahankan urutan asli dengan menyisipkan lagu baru di atas secara terurut
            val fresh = mutableListOf<Track>()
            for (t in tracks) {
                val dupKeys = OfflineDownloadRepository.buildDuplicateKeys(t)
                val sourceKeys = existingKeysBySource.getOrPut(t.sourceType) { HashSet() }
                val isDup = t.id in existingIds || (dupKeys.isNotEmpty() && dupKeys.any { it in sourceKeys })
                if (!isDup) {
                    existingIds.add(t.id)
                    sourceKeys.addAll(dupKeys)
                    fresh += t.copy(
                        isFavorite = true,
                        dateAddedEpochMs = t.dateAddedEpochMs.takeIf { it > 0L } ?: now,
                    )
                    added++
                }
            }
            if (fresh.isNotEmpty()) {
                val updated = fresh + current
                publishFavoritesLocked(updated)
                persistLocked(updated)
            }
        }
        return added
    }

    /** v7.0.0 Artwork Self-Healing: perbaiki artworkUrl kosong/mati pada daftar Favorit secara atomik. */
    fun updateTrackArtworks(resolvedById: Map<String, String>): Int {
        if (resolvedById.isEmpty()) return 0
        var healedCount = 0
        synchronized(lock) {
            val current = _favorites.value
            val updated = current.map { tr ->
                val replacement = resolvedById[tr.id]
                if (replacement != null && OfflineDownloadRepository.isLocalFilePathMissing(tr.artworkUrl)) {
                    healedCount++
                    tr.copy(artworkUrl = replacement)
                } else {
                    tr
                }
            }
            if (healedCount > 0) {
                publishFavoritesLocked(updated)
                persistLocked(updated)
            }
        }
        return healedCount
    }

    private fun loadFromDisk() {
        runCatching {
            if (!storeFile.exists()) return
            val records = json.decodeFromString<List<FavoriteTrackRecord>>(storeFile.readText())
            val seenIds = HashSet<String>(records.size)
            val seenKeysBySource = HashMap<AudioSourceType, MutableSet<String>>()
            val deduped = ArrayList<Track>(records.size)
            var hadDuplicates = false
            for (rec in records) {
                val src = runCatching { AudioSourceType.valueOf(rec.sourceType) }
                    .getOrDefault(AudioSourceType.STREAMING)
                val tr = Track(
                    id = rec.id,
                    title = rec.title,
                    artistName = rec.artistName,
                    albumTitle = rec.albumTitle,
                    durationMs = rec.durationMs,
                    artworkUrl = rec.artworkUrl,
                    sourceType = src,
                    isFavorite = true,
                    dateAddedEpochMs = rec.addedAtEpochMs,
                )
                val dupKeys = OfflineDownloadRepository.buildDuplicateKeys(tr)
                val sourceKeys = seenKeysBySource.getOrPut(src) { HashSet() }
                val isDup = tr.id in seenIds || (dupKeys.isNotEmpty() && dupKeys.any { it in sourceKeys })
                if (isDup) {
                    hadDuplicates = true
                } else {
                    seenIds.add(tr.id)
                    sourceKeys.addAll(dupKeys)
                    deduped += tr
                }
            }
            synchronized(lock) {
                publishFavoritesLocked(deduped)
                if (hadDuplicates) {
                    persistLocked(deduped)
                }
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
