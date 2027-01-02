package com.xeno.mupa.data.playlists

import com.xeno.mupa.data.readOrKeepBroken
import com.xeno.mupa.data.trySaveWhole
import kotlinx.coroutines.flow.distinctUntilChanged
import android.content.Context
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.genre.GenreStore
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.ui.undo.MupaUndo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Playlist yang menyusun dirinya sendiri dari riwayat putar, favorit, dan unduhan. Semuanya dihitung di HP, di latar,
 * dan hanya selama ada layar yang membutuhkannya.
 */
@Singleton
class SmartPlaylistRepository @Inject constructor(
    @ApplicationContext appContext: Context,
    private val stats: ListeningStatsRepository,
    private val favorites: FavoritesRepository,
    private val downloads: OfflineDownloadRepository,
) {
    private val file = File(appContext.filesDir, "mupa_smart_playlists.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    private val _custom = MutableStateFlow(read())
    val custom: StateFlow<List<SmartPlaylist>> = _custom.asStateFlow()

    // Statistik terbit juga tiap beberapa detik mendengarkan; yang penting di sini hanya lagu yang baru diputar.
    private val playsChanged = stats.stats.map { it.totalPlays to it.historyPlays }.distinctUntilChanged()

    /** Nama playlist bawaan dikosongkan; layar yang mengisinya sesuai bahasa. Yang tidak berisi lagu tidak disertakan. */
    @OptIn(FlowPreview::class)
    val playlists: StateFlow<List<MupaUserPlaylist>> =
        combine(playsChanged, favorites.favorites, downloads.offlineTracks, GenreStore.revision, _custom) { _, _, _, _, custom -> custom }
            .debounce(SETTLE_MS)
            .map { build(it) }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private fun songs(nowMs: Long) =
        SmartPlaylistEngine.library(stats.exportPlayEventsForBackup(), favorites.favorites.value, downloads.offlineTracks.value, nowMs)

    private fun build(custom: List<SmartPlaylist>): List<MupaUserPlaylist> {
        val now = System.currentTimeMillis()
        val songs = songs(now)
        fun ready(id: String, tracks: List<Track>) = playlist(id, "", tracks).takeIf { tracks.isNotEmpty() }
        return custom.map { playlist(it.id, it.name, SmartPlaylistEngine.matching(songs, it.rules, now)) } + listOfNotNull(
            ready(SMART_MOST_PLAYED_ID, SmartPlaylistEngine.mostPlayed(songs)),
            ready(SMART_FORGOTTEN_ID, SmartPlaylistEngine.forgotten(songs, now)),
            ready(SMART_NEW_FAVORITES_ID, SmartPlaylistEngine.newFavorites(songs)),
            ready(SMART_NOT_DOWNLOADED_ID, SmartPlaylistEngine.notDownloaded(songs)),
        )
    }

    private fun playlist(id: String, name: String, tracks: List<Track>) =
        MupaUserPlaylist(id, name, AudioSourceType.STREAMING, createdAtEpochMs = 0L, tracks = tracks)

    suspend fun count(rules: List<SmartRule>): Int = withContext(Dispatchers.Default) {
        val now = System.currentTimeMillis()
        SmartPlaylistEngine.matching(songs(now), rules, now).size
    }

    /** [id] null berarti playlist baru. */
    fun save(id: String?, name: String, rules: List<SmartRule>) {
        val saved = SmartPlaylist(id ?: "${SMART_PLAYLIST_PREFIX}c_${UUID.randomUUID().toString().take(8)}", name.trim(), rules)
        if (!saved.isValid) return
        change { list -> if (list.any { it.id == saved.id }) list.map { if (it.id == saved.id) saved else it } else listOf(saved) + list }
    }

    fun delete(id: String) {
        val index = _custom.value.indexOfFirst { it.id == id }
        val removed = _custom.value.getOrNull(index) ?: return
        change { it - removed }
        MupaUndo.offer(mupaText("Playlist ${removed.name} dihapus", "${removed.name} deleted", "已删除 ${removed.name}")) {
            change { list -> list.putBack(index, removed) { it.id } }
        }
    }

    /** Yang ada di cadangan menimpa versi lama dengan ID sama; yang lain tetap. */
    fun restore(incoming: List<SmartPlaylist>) {
        if (incoming.isEmpty()) return
        val ids = incoming.mapTo(HashSet()) { it.id }
        change { list -> incoming + list.filterNot { it.id in ids } }
    }

    private fun change(edit: (List<SmartPlaylist>) -> List<SmartPlaylist>) {
        _custom.update(edit)
        scope.launch(writer) {
            // Membaca nilai terbaru, jadi urutan penulisan tidak berpengaruh.
            trySaveWhole(file) { json.encodeToString(_custom.value) }
        }
    }

    private fun read(): List<SmartPlaylist> {
        var saved = emptyList<SmartPlaylist>()
        readOrKeepBroken(file) {
            saved = json.decodeFromString<List<SmartPlaylist>>(file.readText()).filter { it.isValid }
        }
        return saved
    }

    private companion object {
        const val SETTLE_MS = 300L
    }
}
