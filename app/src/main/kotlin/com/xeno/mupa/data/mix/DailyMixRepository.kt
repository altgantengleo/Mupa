package com.xeno.mupa.data.mix

import android.content.Context
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.brain.MupaBrainEngine
import com.xeno.mupa.data.brain.MupaDailyMixCluster
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Membuat mix sekali sehari dan menyimpannya di HP, supaya isinya sama sepanjang hari dan tetap ada tanpa internet. */
@Singleton
class DailyMixRepository internal constructor(
    private val file: File,
    private val clusters: Flow<List<MupaDailyMixCluster>>,
    private val clustersNow: () -> List<MupaDailyMixCluster>,
    hiddenArtists: Flow<Set<String>>,
    private val history: () -> History,
    private val findFresh: suspend (artistNames: List<String>) -> List<Track>,
    private val mayUseNetwork: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val freshDelayMs: Long = 0L,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        brain: MupaBrainEngine,
        stats: ListeningStatsRepository,
        source: StreamingMusicSource,
        network: NetworkConnectivityMonitor,
    ) : this(
        file = File(context.filesDir, "mupa_daily_mixes.json"),
        // Riwayat bisa selesai dimuat sesudah kelompok artis siap, jadi keduanya memicu pembuatan mix.
        clusters = combine(brain.dailyMixes, stats.stats.map { it.historyPlays > 0 }.distinctUntilChanged()) { all, _ -> all },
        clustersNow = { brain.dailyMixes.value },
        hiddenArtists = brain.hiddenArtists,
        history = {
            val taste = stats.stats.value.tasteProfile
            History(stats.exportPlayEventsForBackup(), taste.skippedTrackIds, taste.avoidArtistNamesLower)
        },
        findFresh = source::getFreshTracksAround,
        mayUseNetwork = network::checkCurrentlyOnline,
        // Beri jalan dulu pada Beranda dan lagu pertama.
        freshDelayMs = 8_000L,
    )

    class History(
        val plays: List<BackupPlayEventRecord>,
        val skippedTrackIds: Set<String> = emptySet(),
        val avoidArtists: Set<String> = emptySet(),
    )

    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val searching: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Pencarian yang tidak menemukan apa-apa tidak diulang setiap kali lagu berganti. */
    private val triedAtMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val stored = MutableStateFlow<List<DailyMix>?>(null)

    /** Id mix yang sedang disegarkan. */
    val refreshing = MutableStateFlow<String?>(null)

    @Volatile
    private var openId: String? = null

    /** Artis yang baru disembunyikan langsung hilang dari mix hari ini. */
    val mixes: Flow<List<DailyMix>> = combine(stored, hiddenArtists) { all, hidden ->
        all.orEmpty().mapNotNull { mix ->
            val visible = if (hidden.isEmpty()) mix.tracks else mix.tracks.filterNot { SmartQueueFilter.extractPrimaryArtist(it.artistName) in hidden }
            mix.copy(tracks = visible).takeIf { visible.size >= MIN_TRACKS }
        }
    }

    init {
        scope.launch { clusters.collect { update() } }
    }

    /** Dipanggil saat Beranda tampil lagi: mix hari kemarin diganti, kecuali yang sedang dibuka. */
    fun onHomeShown() {
        scope.launch { update() }
    }

    fun onOpened(id: String) {
        openId = id
        // Mix yang dibuat tanpa internet atau saat Penghemat Data dilengkapi begitu dibuka.
        scope.launch { addFresh(id) }
    }

    fun onClosed() {
        openId = null
        scope.launch { update() }
    }

    fun refresh(id: String) {
        if (!refreshing.compareAndSet(null, id)) return
        scope.launch {
            try {
                val next = lock.withLock {
                    val old = stored.value.orEmpty().firstOrNull { it.id == id } ?: return@launch
                    val others = stored.value.orEmpty().filterNot { it.id == id }
                    val cluster = MupaDailyMixCluster(old.id, old.title, "", old.artistNames, emptyList(), emptyList())
                    Triple(build(cluster, others, old.version + 1), others, keysOf(listOf(old)))
                }
                // Lagu baru yang belum ada di versi sebelumnya didahulukan.
                val fresh = freshFor(next.first).sortedBy { SmartQueueFilter.canonicalTrackKey(it) in next.third }
                lock.withLock {
                    val used = keysOf(next.second)
                    used += keysOf(listOf(next.first))
                    val done = DailyMixMaker.withFresh(next.first, fresh, used, keepOrder = false)
                    if (done.tracks.size >= MIN_TRACKS) replace(done)
                }
            } finally {
                refreshing.value = null
            }
        }
    }

    private suspend fun update() {
        val incomplete = lock.withLock {
            val saved = stored.value ?: load()
            val today = DailyMixMaker.dayOf(now())
            val kept = saved.filter { it.day == today || it.id == openId }.toMutableList()
            val known = saved.mapTo(HashSet()) { it.id }
            clustersNow().forEach { cluster ->
                if (kept.any { it.id == cluster.id }) return@forEach
                val made = build(cluster, kept)
                if (made.tracks.isNotEmpty()) kept += made
            }
            // Kelompok belum siap: mix kemarin lebih baik daripada rak kosong.
            val next = if (kept.isEmpty() && known.isNotEmpty()) saved else kept.sortedBy { it.id }
            if (next != stored.value) {
                stored.value = next
                if (next != saved) save(next)
            }
            next.filter { !it.hasFresh && it.day == today && now() - (triedAtMs[it.id] ?: 0L) > RETRY_MS }.map { it.id }
        }
        if (incomplete.isEmpty() || MupaHyperEngineConfig.effectiveDataSaverEnabled || !mayUseNetwork()) return
        delay(freshDelayMs)
        incomplete.forEach { addFresh(it) }
    }

    private suspend fun addFresh(id: String) {
        val mix = lock.withLock { stored.value.orEmpty().firstOrNull { it.id == id } }?.takeIf { !it.hasFresh } ?: return
        // Pembaruan bisa datang bersamaan; satu pencarian per mix sudah cukup.
        if (!lock.withLock { searching.add(id) }) return
        try {
            if (mayUseNetwork()) triedAtMs[id] = now()
            val fresh = freshFor(mix)
            lock.withLock {
                val all = stored.value.orEmpty()
                val current = all.firstOrNull { it.id == id && it.day == mix.day && it.version == mix.version } ?: return
                replace(DailyMixMaker.withFresh(current, fresh, keysOf(all), keepOrder = id == openId))
            }
        } finally {
            searching -= id
        }
    }

    private suspend fun freshFor(mix: DailyMix): List<Track> {
        if (!mayUseNetwork()) return emptyList()
        // Tiap kali disegarkan, pencarian mulai dari artis lain di kelompok yang sama.
        val names = mix.artistNames.ifEmpty { return emptyList() }
        val seeds = List(names.size) { names[(it + mix.version) % names.size] }
        return try {
            findFresh(seeds)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun build(cluster: MupaDailyMixCluster, others: List<DailyMix>, version: Int = 0): DailyMix {
        val heard = history()
        return DailyMixMaker.fromHistory(cluster, heard.plays, now(), keysOf(others), heard.skippedTrackIds, heard.avoidArtists, version)
    }

    private fun keysOf(mixes: List<DailyMix>): MutableSet<String> =
        mixes.flatMapTo(HashSet()) { mix -> mix.tracks.map { SmartQueueFilter.canonicalTrackKey(it) } }

    private fun replace(mix: DailyMix) {
        val all = stored.value.orEmpty()
        val next = all.map { if (it.id == mix.id) mix else it }
        if (next == all) return
        stored.value = next
        save(next)
    }

    @Serializable
    private data class SavedTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String? = null,
        val durationMs: Long = 0L,
        val artwork: String? = null,
    )

    @Serializable
    private data class SavedMix(
        val id: String,
        val title: String,
        val tracks: List<SavedTrack>,
        val artists: List<String> = emptyList(),
        val reason: String = "",
        val day: Long = 0L,
        val hasFresh: Boolean = false,
        val version: Int = 0,
    )

    private fun load(): List<DailyMix> = runCatching {
        json.decodeFromString<List<SavedMix>>(file.readText()).map { m ->
            DailyMix(
                id = m.id,
                title = m.title,
                tracks = m.tracks.map { Track(it.id, it.title, it.artist, it.album, it.durationMs, it.artwork) },
                artistNames = m.artists,
                reasonArtist = m.reason,
                day = m.day,
                hasFresh = m.hasFresh,
                version = m.version,
            )
        }
    }.getOrDefault(emptyList())

    private fun save(mixes: List<DailyMix>) {
        quietly {
            val saved = mixes.map { m ->
                SavedMix(
                    id = m.id,
                    title = m.title,
                    tracks = m.tracks.map { SavedTrack(it.id, it.title, it.artistName, it.albumTitle, it.durationMs, it.artworkUrl) },
                    artists = m.artistNames,
                    reason = m.reasonArtist,
                    day = m.day,
                    hasFresh = m.hasFresh,
                    version = m.version,
                )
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
        const val MIN_TRACKS = 4
        const val RETRY_MS = 30 * 60_000L
    }
}
