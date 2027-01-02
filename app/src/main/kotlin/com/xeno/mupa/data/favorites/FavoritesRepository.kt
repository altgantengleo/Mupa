package com.xeno.mupa.data.favorites

import com.xeno.mupa.core.model.storedAlbumTitle
import com.xeno.mupa.data.readOrKeepBroken
import com.xeno.mupa.data.trySaveWhole
import com.xeno.mupa.ui.undo.MupaUndo
import com.xeno.mupa.core.designsystem.theme.mupaText
import android.content.Context
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SongIndex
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
import kotlinx.coroutines.flow.first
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
 * Daftar Favorit untuk mode Awan dan Ponsel, tersimpan di `mupa_favorites.json`.
 *
 * Lagu yang sama bisa datang dari katalog lain dengan ID lain, jadi hati di semua layar ditentukan oleh [favoriteSongs].
 * Tanda favorit di pustaka HP (Room) hanya mengikuti daftar ini.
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

    private val _favoriteSongs = MutableStateFlow(SongIndex.EMPTY)
    val favoriteSongs: StateFlow<SongIndex> = _favoriteSongs.asStateFlow()

    /** [favorites] terakhir, supaya yang mendengarkannya sudah bisa bertanya ke [isTrackFavorited]. */
    private fun publishLocked(list: List<Track>) {
        val songs = SongIndex(list)
        _favoriteSongs.value = songs
        _favoriteIds.value = list.mapTo(HashSet(list.size)) { it.id }
        _favorites.value = list
        ioScope.launch { songs.prepare() }
    }

    fun favoritesForSource(source: AudioSourceType): Flow<List<Track>> =
        _favorites.map { list -> list.filter { it.sourceType == source } }

    init {
        loadFromDisk()
        // Tanda lama yang hanya ada di pustaka HP. Sesudah ini semua perubahan lewat kelas ini, jadi cukup dibaca sekali.
        localLibraryRepository?.let { library ->
            ioScope.launch { addFavoritesBatch(library.localTracksFlow.first().filter { it.isFavorite }) }
        }
    }

    fun isFavorite(trackId: String): Boolean = trackId in _favoriteIds.value

    fun isTrackFavorited(track: Track): Boolean = track in _favoriteSongs.value

    /** Hati menyala karena salinan mana pun, jadi satu ketukan mematikan semuanya; Urungkan mengembalikan semuanya. */
    fun toggleFavorite(track: Track): Boolean {
        val copies = synchronized(lock) {
            _favoriteSongs.value.findAll(track).mapTo(HashSet()) { it.id }.also { copies ->
                if (copies.isEmpty()) saveLocked(listOf(track.asFavorite(System.currentTimeMillis())) + _favorites.value)
            }
        }
        if (copies.isEmpty()) syncPhoneLibrary(listOf(track), favorite = true) else removeFavoritesBatch(copies)
        return copies.isEmpty()
    }

    /** Hapus persis lagu dengan ID ini. */
    fun removeFavoritesBatch(trackIds: Set<String>): Int {
        if (trackIds.isEmpty()) return 0
        val (removed, kept) = synchronized(lock) {
            val (removed, kept) = _favorites.value.withIndex().partition { it.value.id in trackIds }
            if (removed.isNotEmpty()) saveLocked(kept.map { it.value })
            removed to kept.mapTo(HashSet()) { it.value.id }
        }
        if (removed.isEmpty()) return 0
        syncPhoneLibrary(removed.map { it.value }, favorite = false)
        offerUndo(removed, kept)
        return removed.size
    }

    private fun offerUndo(removed: List<IndexedValue<Track>>, keptIds: Set<String>) {
        val n = removed.size
        val message = if (n == 1) {
            mupaText("Dihapus dari Favorit", "Removed from Favorites", "已从收藏中移除")
        } else {
            mupaText("$n lagu dihapus dari Favorit", "$n songs removed from Favorites", "已从收藏中移除 $n 首歌曲")
        }
        MupaUndo.offer(message) { restore(removed, keptIds) }
    }

    /** Kembalikan ke urutan semula. Lagu yang sementara itu sudah difavoritkan lagi dibiarkan. */
    private fun restore(removed: List<IndexedValue<Track>>, keptIds: Set<String>) {
        val back = synchronized(lock) {
            val list = _favorites.value.toMutableList()
            val addedSince = SongIndex(list.filter { it.id !in keptIds })
            removed.filter { it.value !in addedSince }.also { back ->
                back.forEach { (index, track) -> list.add(index.coerceAtMost(list.size), track) }
                if (back.isNotEmpty()) saveLocked(list)
            }
        }
        syncPhoneLibrary(back.map { it.value }, favorite = true)
    }

    private fun syncPhoneLibrary(tracks: List<Track>, favorite: Boolean) {
        val library = localLibraryRepository ?: return
        if (tracks.isEmpty()) return
        ioScope.launch {
            val files = tracks.filter { it.sourceType == AudioSourceType.LOCAL }.mapTo(HashSet()) { it.id }
            if (!favorite) {
                // Salinan lain di HP yang masih bertanda akan menyalakan hatinya lagi.
                val removed = SongIndex(tracks)
                library.getFavoriteTracks().filter { it.id !in _favoriteIds.value && it in removed }.mapTo(files) { it.id }
            }
            library.setFavorite(files, favorite)
        }
    }

    /**
     * Tambahkan di atas dengan urutan tetap. Lagu yang sudah ada dari sumber yang sama dilewati; file di HP dan lagu
     * internet dihitung terpisah karena tampil di daftar Favorit yang berbeda.
     */
    fun addFavoritesBatch(tracks: List<Track>): Int {
        if (tracks.isEmpty()) return 0
        val fresh = synchronized(lock) {
            val current = _favorites.value
            val ids = HashSet(_favoriteIds.value)
            val known = current.groupBy { it.sourceType }.mapValuesTo(HashMap()) { SongIndex(it.value) }
            val now = System.currentTimeMillis()
            tracks.filter { ids.add(it.id) && known.getOrPut(it.sourceType) { SongIndex() }.addIfNew(it) }
                .map { it.asFavorite(now) }
                .also { if (it.isNotEmpty()) saveLocked(it + current) }
        }
        syncPhoneLibrary(fresh, favorite = true)
        return fresh.size
    }

    private fun Track.asFavorite(now: Long): Track =
        copy(isFavorite = true, dateAddedEpochMs = dateAddedEpochMs.takeIf { it > 0L } ?: now)

    /** Ubah seluruh daftar sekaligus, lalu tunggu sampai tersimpan. */
    suspend fun rewrite(change: (List<Track>) -> List<Track>) {
        synchronized(lock) {
            val updated = change(_favorites.value)
            if (updated != _favorites.value) saveLocked(updated)
        }
        ioScope.launch {}.join()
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
                saveLocked(updated)
            }
        }
        return healedCount
    }

    private fun loadFromDisk() {
        readOrKeepBroken(storeFile) {
            val records = json.decodeFromString<List<FavoriteTrackRecord>>(storeFile.readText())
            val tracks = records.distinctBy { it.id }.map { rec ->
                Track(
                    id = rec.id,
                    title = rec.title,
                    artistName = rec.artistName,
                    albumTitle = rec.albumTitle.storedAlbumTitle(),
                    durationMs = rec.durationMs,
                    artworkUrl = rec.artworkUrl,
                    sourceType = runCatching { AudioSourceType.valueOf(rec.sourceType) }.getOrDefault(AudioSourceType.STREAMING),
                    isFavorite = true,
                    dateAddedEpochMs = rec.addedAtEpochMs,
                )
            }
            synchronized(lock) { publishLocked(tracks) }
        }
    }

    private fun saveLocked(tracks: List<Track>) {
        publishLocked(tracks)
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
            trySaveWhole(storeFile) { json.encodeToString(records) }
        }
    }
}
