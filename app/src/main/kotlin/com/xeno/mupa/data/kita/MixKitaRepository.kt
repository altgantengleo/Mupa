package com.xeno.mupa.data.kita

import android.content.Context
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Membuat kode sendiri, mencocokkannya dengan kode teman, dan menyimpan hasilnya di HP. */
@Singleton
class MixKitaRepository internal constructor(
    private val file: File,
    private val name: suspend () -> String,
    private val plays: () -> List<BackupPlayEventRecord>,
    private val skipped: () -> Set<String>,
    private val search: suspend (String) -> List<Track>,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        preferences: PreferencesRepository,
        stats: ListeningStatsRepository,
        catalog: MultiProviderCatalogAggregator,
    ) : this(
        file = File(context.filesDir, "mupa_mix_kita.json"),
        name = { preferences.userPreferences.first().profileDisplayName },
        plays = stats::exportPlayEventsForBackup,
        skipped = { stats.stats.value.tasteProfile.skippedTrackIds },
        search = { catalog.searchTracksMerged(it, limit = 8).getOrDefault(emptyList()) },
    )

    sealed interface Result {
        class Ready(val mix: MixKita) : Result
        data object NotACode : Result
        data object OwnCode : Result
        data object NoHistory : Result

        /** Lagu teman tidak ditemukan, biasanya karena tidak ada internet. */
        data object NotFound : Result
    }

    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val _mixes = MutableStateFlow<List<MixKita>>(emptyList())
    val mixes: StateFlow<List<MixKita>> = _mixes

    suspend fun load() = withContext(Dispatchers.IO) {
        lock.withLock { if (_mixes.value.isEmpty()) _mixes.value = read() }
    }

    /** Teks untuk kode QR; null bila riwayatnya belum cukup. */
    suspend fun myCode(): String? = withContext(Dispatchers.Default) { mine()?.card?.encode() }

    suspend fun mixWith(code: String): Result = withContext(Dispatchers.Default) {
        val theirs = TasteCard.decode(code) ?: return@withContext Result.NotACode
        val mine = mine() ?: return@withContext Result.NoHistory
        if (theirs.songs == mine.card.songs) return@withContext Result.OwnCode
        val slots = MixKitaMaker.order(mine.card, theirs)
        val gate = Semaphore(PARALLEL)
        val tracks = coroutineScope {
            slots.map { slot ->
                async(Dispatchers.IO) { mine.tracks[slot.song.key] ?: gate.withPermit { find(slot.song) } }
            }.awaitAll()
        }
        val songs = slots.zip(tracks).mapNotNull { (slot, track) -> track?.let { KitaSong(it, slot.owner) } }.distinctBy { it.track.id }
        if (songs.none { it.owner != SongOwner.MINE }) return@withContext Result.NotFound
        val shared = MixKitaMaker.sharedArtistKeys(mine.card, theirs)
        val names = (mine.card.songs.map { it.artist } + mine.card.otherArtists)
            .distinctBy { CardSong("", it).artistKey }.filter { CardSong("", it).artistKey in shared }
        val mix = MixKita(theirs.name.ifEmpty { DEFAULT_NAME }, MixKitaMaker.percent(mine.card, theirs), names, songs, now())
        save(mix)
        Result.Ready(mix)
    }

    suspend fun remove(mix: MixKita) = withContext(Dispatchers.IO) { change { all -> all.filterNot { it.id == mix.id } } }

    private suspend fun save(mix: MixKita) = withContext(Dispatchers.IO) {
        change { all -> (listOf(mix) + all.filterNot { it.id == mix.id }).take(MAX_SAVED) }
    }

    private suspend fun change(how: (List<MixKita>) -> List<MixKita>) = lock.withLock {
        val next = how(_mixes.value.ifEmpty { read() })
        _mixes.value = next
        write(next)
    }

    private suspend fun mine() = MixKitaMaker.myCard(name(), plays(), skipped(), now())

    private suspend fun find(song: CardSong): Track? = runSuspendCatching {
        withTimeoutOrNull(SEARCH_MS) { MixKitaMaker.pick(song, search("${song.title} ${song.artist}")) }
    }.getOrNull()

    @Serializable
    private data class SavedSong(
        val id: String,
        val title: String,
        val artist: String,
        val album: String? = null,
        val durationMs: Long = 0L,
        val artwork: String? = null,
        val owner: String,
    )

    @Serializable
    private data class SavedMix(val friend: String, val percent: Int, val artists: List<String> = emptyList(), val songs: List<SavedSong>, val at: Long = 0L)

    private fun read(): List<MixKita> = runCatching {
        if (!file.exists()) return emptyList()
        json.decodeFromString<List<SavedMix>>(file.readText()).map { m ->
            MixKita(m.friend, m.percent, m.artists, m.songs.map { KitaSong(Track(it.id, it.title, it.artist, it.album, it.durationMs, it.artwork), SongOwner.valueOf(it.owner)) }, m.at)
        }
    }.getOrDefault(emptyList())

    private fun write(mixes: List<MixKita>) {
        quietly {
            val saved = mixes.map { m ->
                SavedMix(m.friend, m.percent, m.sharedArtists, m.songs.map { (t, owner) -> SavedSong(t.id, t.title, t.artistName, t.albumTitle, t.durationMs, t.artworkUrl, owner.name) }, m.createdAtMs)
            }
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(saved))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val PARALLEL = 5
        const val SEARCH_MS = 7_000L
        const val MAX_SAVED = 6
        const val DEFAULT_NAME = "Teman"
    }
}
