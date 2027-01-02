package com.xeno.mupa.data.brain

import android.content.Context
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.stats.TasteProfileSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Facade on-device Mupa Brain (v6.1.0):
 * - Lazy-loaded pada `Dispatchers.Default` (0 ms dampak cold-start).
 * - Persistensi atomik (`.tmp` -> rename) ter-debounce 5 detik pada single-threaded IO dispatcher.
 * - Otomatis backfill 1x dari riwayat `ListeningStatsRepository` + `FavoritesRepository` agar langsung pintar.
 */
@Singleton
class MupaBrainEngine @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val listeningStatsRepository: ListeningStatsRepository,
    private val favoritesRepository: FavoritesRepository,
) {
    companion object {
        private const val FILE_NAME = "mupa_brain_v1.json"
        private const val SAVE_DEBOUNCE_MS = 5_000L
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val ioDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val engineScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val mutex = Mutex()

    private var state = MupaBrainState()
    private var initialized = false
    private var syncedTaste: TasteProfileSnapshot? = null
    private var pendingSaveJob: Job? = null
    private var lastCountedArtist: Pair<String, Long>? = null

    private val _hiddenArtists = MutableStateFlow<Set<String>>(emptySet())
    val hiddenArtists: StateFlow<Set<String>> = _hiddenArtists.asStateFlow()

    private val _blockedArtistLabels = MutableStateFlow<List<String>>(emptyList())
    val blockedArtistLabels: StateFlow<List<String>> = _blockedArtistLabels.asStateFlow()

    private val _dailyMixes = MutableStateFlow<List<MupaDailyMixCluster>>(emptyList())
    val dailyMixes: StateFlow<List<MupaDailyMixCluster>> = _dailyMixes.asStateFlow()

    private val storageFile: File
        get() = File(appContext.filesDir, FILE_NAME)

    suspend fun ensureInitialized() {
        if (initialized) return
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (initialized) return@withLock
                state = loadFromDisk() ?: MupaBrainState()
                if (!state.backfilled) {
                    runInitialBackfillLocked()
                    state.backfilled = true
                    saveToDiskSnapshot(json.encodeToString(state))
                }
                syncGenresLocked()
                initialized = true
                publishDerivedFlowsLocked(System.currentTimeMillis())
            }
        }
    }

    fun onListenSessionAsync(track: Track, playedFraction: Double) {
        engineScope.launch {
            onListenSession(track, playedFraction)
        }
    }

    suspend fun onListenSession(track: Track, playedFraction: Double) {
        if (track.id.isBlank() || track.artistName.isBlank()) return
        ensureInitialized()
        val now = System.currentTimeMillis()
        val sceneTag = genreTagOf(track)
        val signal = MupaBrainSignal(
            trackId = track.id,
            title = track.title,
            artistDisplay = track.artistName,
            artworkUrl = track.artworkUrl,
            genreTag = sceneTag,
            playedFraction = playedFraction.coerceIn(0.0, 1.0),
        )
        mutex.withLock {
            val coArtist = lastCountedArtist
                ?.takeIf { now - it.second < MupaBrainParams.SESSION_GAP_MS && it.first != signal.artistKey }
                ?.first
            val counted = MupaBrainLearner.applySignal(state, signal, now, coArtist)
            if (counted) {
                lastCountedArtist = signal.artistKey to now
            }
            syncGenresLocked()
            publishDerivedFlowsLocked(now)
        }
        scheduleDebouncedSave()
    }

    fun onExplicitFavoriteAsync(track: Track) {
        engineScope.launch {
            if (track.id.isBlank() || track.artistName.isBlank()) return@launch
            ensureInitialized()
            val now = System.currentTimeMillis()
            val sceneTag = genreTagOf(track)
            val signal = MupaBrainSignal(
                trackId = track.id,
                title = track.title,
                artistDisplay = track.artistName,
                artworkUrl = track.artworkUrl,
                genreTag = sceneTag,
                isExplicitFavorite = true,
            )
            mutex.withLock {
                MupaBrainLearner.applySignal(state, signal, now, coArtistKey = null)
                publishDerivedFlowsLocked(now)
            }
            scheduleDebouncedSave()
        }
    }

    /**
     * Mengembalikan true jika artis langsung naik level menjadi blokir permanen (klik ke-2 dalam 7 hari),
     * atau false jika baru masuk cooldown sementara 7 hari.
     */
    suspend fun dislikeArtist(artistName: String): Boolean {
        if (artistName.isBlank()) return false
        ensureInitialized()
        val now = System.currentTimeMillis()
        val escalated = mutex.withLock {
            val res = MupaBrainLearner.applyDislike(state, artistName, now)
            publishDerivedFlowsLocked(now)
            res
        }
        scheduleDebouncedSave()
        return escalated
    }

    suspend fun unblockArtist(artistNameOrKey: String) {
        if (artistNameOrKey.isBlank()) return
        ensureInitialized()
        val now = System.currentTimeMillis()
        mutex.withLock {
            MupaBrainLearner.unblockArtist(state, artistNameOrKey)
            publishDerivedFlowsLocked(now)
        }
        scheduleDebouncedSave()
    }

    suspend fun rerankTracks(
        tracks: List<Track>,
        surface: MupaBrainSurface,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Track> {
        if (tracks.size <= 1) return tracks
        ensureInitialized()
        val candidates = tracks.map { t ->
            MupaRankCandidate(
                trackId = t.id,
                artistDisplay = t.artistName,
                genreTag = genreTagOf(t),
            )
        }
        val order = mutex.withLock {
            syncGenresLocked()
            MupaBrainRanker.rankIndices(state, candidates, surface, nowMs)
        }
        return order.map { tracks[it] }
    }

    fun isArtistHidden(artistName: String): Boolean {
        val key = MupaBrainLearner.normalizeArtistKey(artistName)
        return key.isNotBlank() && key in _hiddenArtists.value
    }

    private fun genreTagOf(track: Track): String? =
        MupaTasteClassifier.classifyScene(track.title, track.artistName, track.albumTitle)
            .takeIf { it != MusicScene.UNKNOWN }?.name

    /**
     * Skor genre selalu diambil dari riwayat asli, jadi bisa turun lagi dan ikut benar begitu genre artis diketahui.
     * Skor lama yang tersimpan (tak dikenal = pop, hanya bisa naik) ikut tergantikan di sini.
     */
    private fun syncGenresLocked() {
        val taste = listeningStatsRepository.stats.value.tasteProfile
        if (taste === syncedTaste || taste.genreAffinity.isEmpty()) return
        syncedTaste = taste
        state.genreAffinity.clear()
        state.genreAffinity.putAll(taste.genreAffinity)
        state.timeBuckets.clear()
        taste.genreTimeBuckets.forEach { (slot, genres) -> state.timeBuckets[slot] = LinkedHashMap(genres) }
        state.trackMeta.entries.forEach { entry ->
            val meta = entry.value
            val tag = MupaTasteClassifier.classifyScene(meta.title, meta.artistDisplay)
                .takeIf { it != MusicScene.UNKNOWN }?.name?.lowercase()
            if (tag != meta.genreTag) entry.setValue(meta.copy(genreTag = tag))
        }
    }

    private fun runInitialBackfillLocked() {
        val now = System.currentTimeMillis()
        val stats = listeningStatsRepository.stats.value
        var prevArtistKey: String? = null
        // Backfill dari recentlyPlayed (urut lama -> baru agar graf co-listening terbentuk natural)
        stats.recentlyPlayed.asReversed().forEachIndexed { idx, track ->
            val ts = now - (stats.recentlyPlayed.size - idx).toLong() * 240_000L
            val sceneTag = genreTagOf(track)
            val sig = MupaBrainSignal(
                trackId = track.id,
                title = track.title,
                artistDisplay = track.artistName,
                artworkUrl = track.artworkUrl,
                genreTag = sceneTag,
                playedFraction = 0.85,
            )
            if (MupaBrainLearner.applySignal(state, sig, ts, prevArtistKey)) {
                prevArtistKey = sig.artistKey
            }
        }
        // Backfill dari favorit user (memberi floor 0.80 tanpa memalsukan play count berlebihan)
        favoritesRepository.favorites.value.take(40).forEach { track ->
            val sceneTag = genreTagOf(track)
            val sig = MupaBrainSignal(
                trackId = track.id,
                title = track.title,
                artistDisplay = track.artistName,
                artworkUrl = track.artworkUrl,
                genreTag = sceneTag,
                isExplicitFavorite = true,
            )
            MupaBrainLearner.applySignal(state, sig, now, coArtistKey = null)
        }
    }

    private fun publishDerivedFlowsLocked(nowMs: Long) {
        _hiddenArtists.value = MupaBrainLearner.hiddenArtistKeys(state, nowMs)
        _blockedArtistLabels.value = state.blockedArtists.map { key ->
            state.artistAffinity[key]?.displayName?.takeIf { it.isNotBlank() } ?: key
        }.sorted()
        _dailyMixes.value = MupaDailyMixGenerator.generate(state, nowMs, maxMixes = 4)
    }

    private fun scheduleDebouncedSave() {
        pendingSaveJob?.cancel()
        pendingSaveJob = engineScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            val payload = mutex.withLock { json.encodeToString(state) }
            saveToDiskSnapshot(payload)
        }
    }

    private fun loadFromDisk(): MupaBrainState? {
        val file = storageFile
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<MupaBrainState>(file.readText())
        }.getOrNull()
    }

    private fun saveToDiskSnapshot(payload: String) {
        quietly {
            val target = storageFile
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(target)) {
                target.writeText(payload)
                tmp.delete()
            }
        }
    }
}
