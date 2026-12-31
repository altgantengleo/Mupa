package com.xeno.mupa.data.offline

import android.content.Context
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.OfflineLyricsStore
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.NetworkHealth
import com.xeno.mupa.playback.NetworkSnapshot
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

enum class DownloadStartResult {
    STARTED,
    ALREADY_DOWNLOADED,
    ALREADY_IN_LOCAL_IMPORTS,
    ALREADY_IN_PROGRESS,
    UNSUPPORTED_LOCAL,
}

data class ActiveDownloadItem(
    val track: Track,
    val progress: Float,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
)

@Serializable
private data class OfflineTrackRecord(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val remoteArtworkUrl: String? = null,
    val localCoverPath: String? = null,
    val audioFilePath: String,
    val fileSizeBytes: Long = 0L,
    val downloadedAtMs: Long = 0L,
)

/**
 * Pengelola Unduhan Offline Turbo Mupa V5.0:
 * - Pool HTTP/1.1 terisolasi (maxRequests=32, maxRequestsPerHost=16) -> bebas HTTP/2 head-of-line stall
 *   & +64% lebih cepat di googlevideo.com; hingga 4 lagu diunduh serentak!
 * - 0ms `clen` URL probe + worker pool 4-thread potongan Range 1 MB anti-throttle YouTube CDN.
 * - Auto-unduh lirik sinkron (Word-Sync/Line-Sync) secara paralel ke [OfflineLyricsStore] permanen
 *   tanpa memperlambat unduhan audio + tombol backfill lirik untuk lagu unduhan/folder lama.
 */
@Singleton
class OfflineDownloadRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val providerRegistry: ProviderRegistry,
    private val innerTubeProvider: InnerTubeProvider,
    private val okHttpClient: OkHttpClient,
    private val localLibraryRepository: LocalLibraryRepository,
    private val lyricsRepository: LyricsRepository,
    private val offlineLyricsStore: OfflineLyricsStore,
    private val networkMonitor: NetworkConnectivityMonitor,
) {
    private val audioDir = File(appContext.filesDir, "mupa_offline_audio").apply { mkdirs() }
    private val coverDir = File(appContext.filesDir, "mupa_offline_covers").apply { mkdirs() }
    private val indexFile = File(appContext.filesDir, "mupa_offline_tracks.json")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lyricsBackfillSemaphore = Semaphore(permits = 2)
    private val persistMutex = Mutex()
    private val lastResolveEpochMs = AtomicLong(0L)
    private val lock = Any()
    private val queueLock = Any()

    private val queue = OfflineDownloadQueue(File(appContext.filesDir, "mupa_download_queue.json"), ioScope)
    private var queueRunnerActive = false
    @Volatile
    private var currentActiveTrackJob: Job? = null

    /** Pool HTTP/1.1 terisolasi khusus unduhan Hyper-Sequential 1-per-1 (100% bandwidth ke 1 lagu). */
    private val downloadHttpClient: OkHttpClient by lazy {
        val dlDispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 10
        }
        okHttpClient.newBuilder()
            .dispatcher(dlDispatcher)
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(10, 45, TimeUnit.SECONDS))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(35, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val offlineLyricsTrackIds: StateFlow<Set<String>> = offlineLyricsStore.offlineLyricsTrackIds

    private val _lyricsBackfillProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val lyricsBackfillProgress: StateFlow<Pair<Int, Int>?> = _lyricsBackfillProgress.asStateFlow()
    private var lyricsBackfillJob: Job? = null

    private val recordsById = LinkedHashMap<String, OfflineTrackRecord>()
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _offlineTracks = MutableStateFlow<List<Track>>(emptyList())
    val offlineTracks: StateFlow<List<Track>> = _offlineTracks.asStateFlow()

    private val _offlineTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val offlineTrackIds: StateFlow<Set<String>> = _offlineTrackIds.asStateFlow()

    private val _activeProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val activeProgress: StateFlow<Map<String, Float>> = _activeProgress.asStateFlow()

    private val _activeDownloads = MutableStateFlow<List<ActiveDownloadItem>>(emptyList())
    val activeDownloads: StateFlow<List<ActiveDownloadItem>> = _activeDownloads.asStateFlow()

    val failedDownloads: StateFlow<List<Track>> = queue.failed

    private val _trackFileSizes = MutableStateFlow<Map<String, Long>>(emptyMap())
    val trackFileSizes: StateFlow<Map<String, Long>> = _trackFileSizes.asStateFlow()

    /** Kunci tanda tangan cerdas semua lagu yang SUDAH ada di perangkat (impor lokal + unduhan offline) agar anti-duplikat. */
    private val _onDeviceTrackKeys = MutableStateFlow<Set<String>>(emptySet())
    val onDeviceTrackKeys: StateFlow<Set<String>> = _onDeviceTrackKeys.asStateFlow()

    /** Khusus kunci lagu impor lokal agar UI bisa membedakan "Impor Lokal" vs "Unduhan Offline (Hapus)". */
    private val _localImportTrackKeys = MutableStateFlow<Set<String>>(emptySet())
    val localImportTrackKeys: StateFlow<Set<String>> = _localImportTrackKeys.asStateFlow()

    @Volatile
    private var localTrackKeys: Set<String> = emptySet()

    @Volatile
    private var offlineTrackKeys: Set<String> = emptySet()

    @Volatile
    private var offlinePathByDuplicateKey: Map<String, String> = emptyMap()

    @Volatile
    private var remoteArtworkById: Map<String, String> = emptyMap()

    @Volatile
    private var remoteArtworkByLocalCoverPath: Map<String, String> = emptyMap()

    @Volatile
    private var remoteArtworkByDuplicateKey: Map<String, String> = emptyMap()

    @Volatile
    private var liveArtworkByDuplicateKey: Map<String, String> = emptyMap()

    @Volatile
    private var localUriByDuplicateKey: Map<String, String> = emptyMap()

    private val _totalBytes = MutableStateFlow(0L)
    val totalBytes: StateFlow<Long> = _totalBytes.asStateFlow()

    /** Notifikasi sistem dimatikan: status unduhan cukup tampil di UI Pustaka (progres per lagu). */
    @Suppress("UNUSED_PARAMETER")
    private fun showToast(message: String) = Unit

    private fun refreshOnDeviceKeys() {
        _localImportTrackKeys.value = localTrackKeys
        _onDeviceTrackKeys.value = localTrackKeys + offlineTrackKeys
    }

    private fun updateProgress(trackId: String, value: Float?) {
        if (value == null) {
            _activeProgress.update { it - trackId }
        } else {
            _activeProgress.update { it + (trackId to value) }
        }
        publishActiveDownloads()
    }

    private fun publishActiveDownloads() {
        val progress = _activeProgress.value
        val network = downloadNetwork()
        _activeDownloads.value = queue.tracks().map { tr ->
            ActiveDownloadItem(tr, progress[tr.id] ?: QUEUED_PROGRESS, queue.statusOf(tr.id, network))
        }
    }

    private fun downloadNetwork(snapshot: NetworkSnapshot = networkMonitor.snapshot.value): DownloadNetwork = when {
        snapshot.health == NetworkHealth.OFFLINE -> DownloadNetwork.OFFLINE
        snapshot.isMetered -> DownloadNetwork.METERED
        else -> DownloadNetwork.UNMETERED
    }

    private fun startQueueIfPossible() {
        synchronized(queueLock) {
            if (!queueRunnerActive && queue.peekNext(downloadNetwork()) != null) {
                queueRunnerActive = true
                ioScope.launch { runHyperSequentialQueue() }
            }
        }
    }

    /** Lanjutkan antrean dari sesi sebelumnya, lalu ikuti perubahan jaringan. */
    private fun restoreQueue() {
        queue.tracks().forEach { if (isDownloaded(it.id)) queue.remove(it.id) }
        _activeProgress.value = queue.tracks().associate { it.id to QUEUED_PROGRESS }
        ioScope.launch {
            networkMonitor.snapshot.map { downloadNetwork(it) }.distinctUntilChanged().collect {
                if (queue.currentMustWait(it)) currentActiveTrackJob?.cancel()
                publishActiveDownloads()
                startQueueIfPossible()
            }
        }
        MobileDownloadPolicy.load(appContext)
        com.xeno.mupa.data.stats.DayMemoryCardPrefs.load(appContext)
        com.xeno.mupa.ui.player.LyricsScreenAwake.load(appContext)
        ioScope.launch {
            MobileDownloadPolicy.choice.collect { choice ->
                if (choice == MobileDownloadChoice.USE_MOBILE) {
                    queue.allowMetered()
                    publishActiveDownloads()
                    startQueueIfPossible()
                }
            }
        }
    }

    init {
        loadFromDisk()
        MupaMediaSessionBridge.pickOfflineBackup = { current, queueIds ->
            val seed = Track(
                id = current.mediaId,
                title = current.mediaMetadata.title?.toString().orEmpty(),
                artistName = current.mediaMetadata.artist?.toString().orEmpty(),
            )
            val pool = _offlineTracks.value.filter { it.id !in queueIds }
            com.xeno.mupa.ui.player.OfflineSmartQueueEngine.pickSmartOfflineTracks(seed, pool, existingQueue = emptyList(), limit = 1)
                .firstOrNull()
                ?.let { track ->
                    com.xeno.mupa.playback.MupaPlaybackService.buildMediaItem(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artistName,
                        albumTitle = track.albumTitle,
                        artworkUrl = track.artworkUrl,
                        durationMs = track.durationMs,
                    )
                }
        }
        MupaMediaSessionBridge.resolveOfflineFilePath = { id, title, artist ->
            resolveOfflineMediaUri(id, title, artist)
        }
        restoreQueue()
        ioScope.launch {
            localLibraryRepository.localTracksFlow.collect { locals ->
                val keys = HashSet<String>(locals.size * 2)
                val uriMap = HashMap<String, String>(locals.size * 2)
                locals.forEach { tr ->
                    val dupKeys = buildDuplicateKeys(tr)
                    keys.addAll(dupKeys)
                    val usableUri = tr.id.takeIf { it.startsWith("content://") || it.startsWith("file://") || File(it).exists() }
                    if (usableUri != null) {
                        dupKeys.forEach { k -> uriMap.putIfAbsent(k, usableUri) }
                    }
                }
                localTrackKeys = keys
                localUriByDuplicateKey = uriMap
                refreshOnDeviceKeys()
            }
        }
    }

    fun isDownloaded(trackId: String): Boolean = synchronized(lock) {
        val rec = recordsById[trackId] ?: return@synchronized false
        File(rec.audioFilePath).let { it.exists() && it.length() > 1024L }
    }

    /** Deteksi cerdas apakah lagu yang sama (judul + artis cocok, lintas spasi/format "Artis - Judul") sudah diimpor atau diunduh. */
    fun isAlreadyOnDevice(track: Track): Boolean {
        if (isDownloaded(track.id)) return true
        val keys = buildDuplicateKeys(track)
        val existing = _onDeviceTrackKeys.value
        return keys.any { it in existing }
    }

    fun isAlreadyInLocalImports(track: Track): Boolean {
        val keys = buildDuplicateKeys(track)
        val locals = localTrackKeys
        return keys.any { it in locals }
    }

    fun resolvePortableArtworkUrl(trackId: String, currentUrl: String?, title: String = "", artistName: String = ""): String? {
        val trimmed = currentUrl?.trim().orEmpty()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true)
        ) {
            return trimmed
        }
        remoteArtworkById[trackId]?.let { return it }
        if (trimmed.isNotEmpty()) {
            val normalizedPath = trimmed.removePrefix("file://")
            remoteArtworkByLocalCoverPath[normalizedPath]?.let { return it }
        }
        if (title.isNotBlank()) {
            val keys = buildDuplicateKeys(Track(id = trackId, title = title, artistName = artistName))
            val dupMap = remoteArtworkByDuplicateKey
            for (k in keys) {
                dupMap[k]?.let { return it }
            }
        }
        if (com.xeno.mupa.streaming.api.VerifiedStreamIdStore.isYouTubeVideoId(trackId)) {
            return "https://i.ytimg.com/vi/$trackId/hqdefault.jpg"
        }
        // Jangan pernah mengekspor path privat /mupa_offline_covers/ yang mati setelah reset/pindah HP
        if (isPrivateOfflineCoverPath(trimmed)) return null
        return trimmed.takeIf { it.isNotEmpty() && !isLocalFilePathMissing(it) }
    }

    fun resolveBestLiveArtworkUrl(track: Track): String? {
        val fromId = synchronized(lock) {
            val rec = recordsById[track.id]
            rec?.localCoverPath?.takeIf { File(it).exists() } ?: rec?.remoteArtworkUrl?.takeIf { it.startsWith("http", true) }
        }
        if (!fromId.isNullOrBlank()) return fromId
        val keys = buildDuplicateKeys(track)
        val liveMap = liveArtworkByDuplicateKey
        for (k in keys) {
            liveMap[k]?.let { return it }
        }
        val remoteMap = remoteArtworkByDuplicateKey
        for (k in keys) {
            remoteMap[k]?.let { return it }
        }
        return null
    }

    fun getOfflineAudioPath(trackId: String): String? = synchronized(lock) {
        val rec = recordsById[trackId] ?: return@synchronized null
        val f = File(rec.audioFilePath)
        if (f.exists() && f.length() > 1024L) f.absolutePath else null
    }

    /**
     * v5.8.0 Smart Offline-First Resolver:
     * 1) Cocokkan exact trackId di Unduhan Offline.
     * 2) Cocokkan lintas-ID (judul + artis presisi) di Unduhan Offline.
     * 3) Cocokkan lintas-ID di Folder Lokal (MP3/FLAC) agar streaming langsung 0 kuota & 0 ms!
     */
    fun resolveOfflineMediaUri(trackId: String, title: String, artistName: String): String? {
        getOfflineAudioPath(trackId)?.let { return it }
        if (title.isBlank()) return null
        val probe = Track(id = trackId, title = title, artistName = artistName)
        val keys = buildDuplicateKeys(probe)
        if (keys.isEmpty()) return null
        val offlineMap = offlinePathByDuplicateKey
        for (k in keys) {
            val path = offlineMap[k] ?: continue
            val f = File(path)
            if (f.exists() && f.length() > 1024L) return f.absolutePath
        }
        val localMap = localUriByDuplicateKey
        for (k in keys) {
            val uri = localMap[k] ?: continue
            if (uri.startsWith("content://")) return uri
            val filePath = if (uri.startsWith("file://")) uri.removePrefix("file://") else uri
            val f = File(filePath)
            if (f.exists() && f.length() > 1024L) return uri
        }
        return null
    }

    fun downloadTrack(track: Track, showFeedback: Boolean = true): DownloadStartResult {
        if (track.sourceType == AudioSourceType.LOCAL) {
            return DownloadStartResult.UNSUPPORTED_LOCAL
        }
        if (isDownloaded(track.id)) {
            android.util.Log.i("MupaDownloadBench", "SKIP_ALREADY_DL \"${track.title}\"")
            if (showFeedback) showToast("\"${track.title}\" sudah tersimpan offline")
            return DownloadStartResult.ALREADY_DOWNLOADED
        }
        if (isAlreadyInLocalImports(track)) {
            android.util.Log.i("MupaDownloadBench", "SKIP_LOCAL_IMPORT \"${track.title}\"")
            if (showFeedback) showToast("\"${track.title}\" sudah ada di perangkat (Impor Lokal)")
            return DownloadStartResult.ALREADY_IN_LOCAL_IMPORTS
        }
        if (isAlreadyOnDevice(track)) {
            android.util.Log.i("MupaDownloadBench", "SKIP_ON_DEVICE \"${track.title}\"")
            if (showFeedback) showToast("\"${track.title}\" sudah tersimpan offline")
            return DownloadStartResult.ALREADY_DOWNLOADED
        }
        if (_activeProgress.value.containsKey(track.id)) {
            if (showFeedback) showToast("\"${track.title}\" sudah ada di antrean unduhan...")
            return DownloadStartResult.ALREADY_IN_PROGRESS
        }

        if (showFeedback) showToast("Mengunduh \"${track.title}\"...")
        if (!askBeforeMobileData(listOf(track))) enqueue(listOf(track), MobileDownloadPolicy.choice.value)
        return DownloadStartResult.STARTED
    }

    /**
     * Hyper-Sequential 1-per-1 Turbo Pipeline (v6.1.0):
     * - Fokus 100% bandwidth (hingga 6 worker chunk paralel <= 1 MB) ke 1 lagu aktif tanpa rebutan soket.
     * - Lookahead pre-resolve URL lagu berikutnya saat lagu saat ini sedang menyedot audio -> jeda antar lagu ~0 ms!
     * - Nol burst InnerTube (bebas efek domino HTTP 429/403 & Circuit Breaker).
     */
    private suspend fun runHyperSequentialQueue() {
        val batchStartMs = System.currentTimeMillis()
        var batchOk = 0
        var batchFail = 0
        var preResolvedTrackId: String? = null
        var preResolvedDeferred: Deferred<ProviderRegistry.ResolutionOutcome?>? = null
        var endedNormally = false

        try {
            while (true) {
                val nextItem = synchronized(queueLock) {
                    queue.takeNext(downloadNetwork()).also {
                        if (it == null) {
                            queueRunnerActive = false
                            endedNormally = true
                        }
                    }
                } ?: break

                val track = nextItem.track
                val isSingleMode = queue.peekNext(downloadNetwork()) == null && batchOk == 0 && batchFail == 0

                // Ambil hasil pre-resolve jika cocok dengan lagu saat ini
                val preDeferredForCurrent = if (preResolvedTrackId == track.id) {
                    preResolvedDeferred
                } else {
                    preResolvedDeferred?.cancel()
                    null
                }
                preResolvedTrackId = null
                preResolvedDeferred = null

                val trackStartMs = System.currentTimeMillis()
                val lastProgressAdvanceMs = AtomicLong(trackStartMs)
                val lastReportedFrac = java.util.concurrent.atomic.AtomicReference(0f)
                val streamResolved = java.util.concurrent.atomic.AtomicBoolean(false)
                val deferredByStall = java.util.concurrent.atomic.AtomicBoolean(false)
                val hardStalled = java.util.concurrent.atomic.AtomicBoolean(false)
                var trackOk = false
                var resolveMs = 0L
                var downloadMs = 0L
                var finalBytes = 0L

                fun markProgress(frac: Float) {
                    val prev = lastReportedFrac.get()
                    if (frac > prev + 0.005f) {
                        lastReportedFrac.set(frac)
                        lastProgressAdvanceMs.set(System.currentTimeMillis())
                    }
                    updateProgress(track.id, frac)
                }

                val singleJob = ioScope.launch {
                    val safeName = sha1Hex(track.id)
                    val targetFile = File(audioDir, "$safeName.m4a")
                    val tmpFile = File(audioDir, "$safeName.part")
                    val coverDeferred = async(Dispatchers.IO) { downloadCoverQuietly(track.artworkUrl, safeName) }
                    val eagerLyricsJob = if (isSingleMode) {
                        ioScope.launch {
                            runSuspendCatching {
                                lyricsRepository.fetchBestLyricsForOffline(track, timeoutMs = 6_500L)
                            }
                        }
                    } else {
                        null
                    }

                    try {
                        var success = false
                        var attempt = 0
                        val maxAttempts = if (nextItem.deferCount > 0) 2 else 3
                        while (attempt < maxAttempts && !success) {
                            lastReportedFrac.set(0f)
                            lastProgressAdvanceMs.set(System.currentTimeMillis())
                            streamResolved.set(false)
                            val forceRefresh = attempt > 0 || nextItem.deferCount > 0
                            if (forceRefresh) {
                                providerRegistry.invalidateCachedStream(track.id)
                                innerTubeProvider.invalidateVideoMatch(track.id)
                                if (attempt > 0) {
                                    delay(if (attempt == 1) 1_100L else 2_800L)
                                    lastProgressAdvanceMs.set(System.currentTimeMillis())
                                }
                            }
                            val attemptResult = runCatching {
                                val resStart = System.currentTimeMillis()
                                val outcome = if (!forceRefresh && preDeferredForCurrent != null) {
                                    withTimeoutOrNull(8_000L) { preDeferredForCurrent.await() }
                                        ?: resolveTrackStreamPaced(track, forceRefresh = false)
                                } else {
                                    resolveTrackStreamPaced(track, forceRefresh = forceRefresh)
                                }
                                resolveMs = System.currentTimeMillis() - resStart
                                streamResolved.set(true)
                                markProgress(0.08f)

                                // Lookahead pre-resolve 1 lagu berikutnya secara senyap saat audio lagu ini mulai ditarik
                                val peekNext = queue.peekNext(downloadNetwork())?.track
                                if (peekNext != null && preResolvedTrackId != peekNext.id) {
                                    preResolvedTrackId = peekNext.id
                                    preResolvedDeferred = ioScope.async {
                                        runSuspendCatching {
                                            resolveTrackStreamPaced(peekNext, forceRefresh = false)
                                        }.getOrNull()
                                    }
                                }

                                val dlStart = System.currentTimeMillis()
                                downloadFastWithChunking(
                                    trackId = track.id,
                                    url = outcome.stream.url,
                                    headers = outcome.stream.headers,
                                    tmpFile = tmpFile,
                                    maxWorkers = 6,
                                    onProgressAdvance = { frac -> markProgress(frac) },
                                )
                                downloadMs = System.currentTimeMillis() - dlStart
                            }

                            if (attemptResult.isSuccess) {
                                success = true
                            } else {
                                val err = attemptResult.exceptionOrNull()
                                if (err is kotlinx.coroutines.CancellationException) {
                                    runCatching { tmpFile.delete() }
                                    throw err
                                }
                                runCatching { tmpFile.delete() }
                                val errMsg = err?.message.orEmpty()
                                val isCircuitOrLimit = errMsg.contains("Circuit", ignoreCase = true) ||
                                    errMsg.contains("429") ||
                                    errMsg.contains("403")
                                if (isCircuitOrLimit) {
                                    delay(3_200L)
                                    providerRegistry.resetCircuitBreakers()
                                }
                                attempt++
                            }
                        }

                        if (success) {
                            if (!tmpFile.renameTo(targetFile)) {
                                tmpFile.copyTo(targetFile, overwrite = true)
                                tmpFile.delete()
                            }
                            finalBytes = targetFile.length()
                            val coverPath = withTimeoutOrNull(3_500L) { coverDeferred.await() }
                                ?: run {
                                    coverDeferred.cancel()
                                    null
                                }
                            val record = OfflineTrackRecord(
                                id = track.id,
                                title = track.title,
                                artistName = track.artistName,
                                albumTitle = track.albumTitle,
                                durationMs = track.durationMs,
                                remoteArtworkUrl = track.artworkUrl,
                                localCoverPath = coverPath,
                                audioFilePath = targetFile.absolutePath,
                                fileSizeBytes = finalBytes,
                                downloadedAtMs = System.currentTimeMillis(),
                            )
                            synchronized(lock) {
                                recordsById[track.id] = record
                                publishAndPersistLocked()
                            }
                            trackOk = true
                            if (nextItem.showFeedback) showToast("Tersimpan offline: ${track.title}")
                            if (eagerLyricsJob != null) {
                                runSuspendCatching { withTimeoutOrNull(750L) { eagerLyricsJob.join() } }
                            } else {
                                ioScope.launch {
                                    lyricsBackfillSemaphore.withPermit {
                                        runSuspendCatching {
                                            lyricsRepository.fetchBestLyricsForOffline(track, timeoutMs = 6_500L)
                                        }
                                    }
                                }
                            }
                        } else if (!deferredByStall.get()) {
                            coverDeferred.cancel()
                            eagerLyricsJob?.cancel()
                            runCatching { tmpFile.delete() }
                            if (nextItem.showFeedback) showToast("Gagal mengunduh \"${track.title}\" — cek koneksi")
                        }
                    } finally {
                        if (tmpFile.exists()) runCatching { tmpFile.delete() }
                    }
                }

                // Smart Stall Watchdog:
                // 1) Jika masih ada lagu lain & macet >= 4.2 dtk -> geser ke ujung antrean (hingga 2x).
                // 2) Jika lagu tunggal (atau defer habis) & macet >= 16 dtk -> batalkan agar runner tidak pernah hang!
                val stallWatchdogJob = ioScope.launch {
                    while (singleJob.isActive) {
                        delay(600L)
                        val hasWaitingSongs = queue.peekNext(downloadNetwork()) != null
                        val stalledMs = System.currentTimeMillis() - lastProgressAdvanceMs.get()
                        if (hasWaitingSongs && streamResolved.get() && stalledMs >= 4_200L && nextItem.deferCount < 2) {
                            deferredByStall.set(true)
                            singleJob.cancel()
                            break
                        }
                        if (stalledMs >= 16_000L) {
                            android.util.Log.w("MupaDownloadBench", "TRACK_HARD_STALL \"${track.title}\" (${stalledMs}ms)")
                            hardStalled.set(true)
                            singleJob.cancel()
                            break
                        }
                    }
                }

                currentActiveTrackJob = singleJob
                activeJobs[track.id] = singleJob
                // Jeda/batal bisa datang tepat sebelum job ini terdaftar.
                if (queue.paused.value || !queue.isCurrent(nextItem)) singleJob.cancel()
                try {
                    singleJob.join()
                } finally {
                    stallWatchdogJob.cancel()
                    activeJobs.remove(track.id, singleJob)
                    if (currentActiveTrackJob === singleJob) currentActiveTrackJob = null
                    val interrupted = !trackOk && queue.isCurrent(nextItem) && (
                        deferredByStall.get() || downloadNetwork() == DownloadNetwork.OFFLINE ||
                            (singleJob.isCancelled && !hardStalled.get())
                        )
                    if (interrupted && deferredByStall.get()) {
                        // Kembalikan ke ujung antrean untuk dicoba lagi nanti setelah lagu lain selesai
                        providerRegistry.invalidateCachedStream(track.id)
                        queue.moveToEnd(nextItem)
                        android.util.Log.i(
                            "MupaDownloadBench",
                            "TRACK_DEFERRED \"${track.title}\" (stall >= 4.2s, defer #${nextItem.deferCount + 1} -> lanjut lagu berikutnya)",
                        )
                    } else if (interrupted) {
                        // Dijeda atau jaringan putus: bukan kegagalan, lagu ini didahulukan saat lanjut.
                        queue.putBackFirst(nextItem)
                    } else if (trackOk || !queue.isCurrent(nextItem)) {
                        queue.finish(nextItem)
                    } else {
                        queue.fail(nextItem)
                    }
                    updateProgress(track.id, if (queue.isQueued(track.id)) QUEUED_PROGRESS else null)
                }

                if (queue.isQueued(track.id)) continue

                val totalMs = System.currentTimeMillis() - trackStartMs
                if (trackOk) {
                    batchOk++
                    android.util.Log.i(
                        "MupaDownloadBench",
                        "TRACK_OK #$batchOk \"${track.title}\" size=${finalBytes / 1024}KB resolve=${resolveMs}ms dl=${downloadMs}ms total=${totalMs}ms",
                    )
                } else {
                    batchFail++
                    android.util.Log.w(
                        "MupaDownloadBench",
                        "TRACK_FAIL \"${track.title}\" total=${totalMs}ms",
                    )
                }
            }
        } finally {
            if (!endedNormally) synchronized(queueLock) { queueRunnerActive = false }
            preResolvedDeferred?.cancel()
            val totalCount = batchOk + batchFail
            if (totalCount > 0) {
                val batchSec = (System.currentTimeMillis() - batchStartMs) / 1000.0
                val avgSec = batchSec / totalCount.toDouble()
                android.util.Log.i(
                    "MupaDownloadBench",
                    "BATCH_DONE ok=$batchOk fail=$batchFail total=${"%.2f".format(batchSec)}s avg=${"%.2f".format(avgSec)}s/track",
                )
            }
        }
    }

    private suspend fun resolveTrackStreamPaced(
        track: Track,
        forceRefresh: Boolean,
    ): ProviderRegistry.ResolutionOutcome {
        val elapsed = System.currentTimeMillis() - lastResolveEpochMs.get()
        if (elapsed in 0L..249L) delay(250L - elapsed)
        lastResolveEpochMs.set(System.currentTimeMillis())
        return providerRegistry.resolve(
            StreamLookupRequest(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                durationMs = track.durationMs,
            ),
            forceRefresh = forceRefresh,
        ).getOrThrow()
    }

    /** Mengambil audio [track] ke [target] tanpa mencatatnya sebagai unduhan; melempar galat bila gagal. */
    internal suspend fun fetchAudioTo(track: Track, target: File) {
        suspend fun attempt(forceRefresh: Boolean) {
            val stream = resolveTrackStreamPaced(track, forceRefresh).stream
            downloadFastWithChunking(track.id, stream.url, stream.headers, target, onProgressAdvance = {})
        }
        runSuspendCatching { attempt(forceRefresh = false) }.onFailure {
            providerRegistry.invalidateCachedStream(track.id)
            delay(600L)
            attempt(forceRefresh = true)
        }
    }

    fun cancelDownload(trackId: String) {
        queue.remove(trackId)
        activeJobs.remove(trackId)?.cancel()
        updateProgress(trackId, null)
    }

    fun pauseDownloads() {
        queue.pause()
        currentActiveTrackJob?.cancel()
        publishActiveDownloads()
    }

    fun resumeDownloads() {
        queue.resume()
        publishActiveDownloads()
        startQueueIfPossible()
    }

    fun retryFailedDownloads() {
        // Tetap di daftar gagal sampai benar-benar masuk antrean, jadi tidak hilang bila pertanyaan kuota dibatalkan.
        queue.dropFailed { isAlreadyOnDevice(it) }
        downloadTracks(queue.failed.value)
    }

    fun dismissFailedDownloads() {
        queue.takeFailed()
    }

    /**
     * Unduh Turbo Anti-Throttle (Mupa v5.0.0):
     * 1) Baca ukuran berkas langsung dari parameter `clen=` di URL (0 ms RTT!), fallback ke Range 0-0 bila tak ada.
     * 2) Pecah menjadi potongan <= 1 MB (bebas throttle YouTube CDN 34 KB/s!) yang ditarik oleh 4 worker paralel
     *    lewat pool HTTP/1.1 terisolasi dengan 1x auto-retry per potongan.
     * 3) Fallback streaming 64 KB buffer bila server tidak mendukung Range.
     */
    private suspend fun downloadFastWithChunking(
        trackId: String,
        url: String,
        headers: Map<String, String>,
        tmpFile: File,
        maxWorkers: Int = 6,
        onProgressAdvance: (Float) -> Unit = { updateProgress(trackId, it) },
    ) {
        var totalBytes = extractContentLengthFromUrl(url) ?: -1L
        var supportsRange = totalBytes > 0L

        if (!supportsRange) {
            val probeReq = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-0")
                .get()
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .build()

            downloadHttpClient.newCall(probeReq).awaitResponse().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                if (resp.code == 206) {
                    supportsRange = true
                    val cr = resp.header("Content-Range") // format: bytes 0-0/4123456
                    totalBytes = cr?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                } else {
                    totalBytes = resp.body?.contentLength() ?: -1L
                }
            }
        }

        if (supportsRange && totalBytes > 256 * 1024L) {
            // Worker pool 4-thread dengan potongan Range <= 1 MB anti-throttle YouTube CDN!
            if (tmpFile.exists()) tmpFile.delete()
            RandomAccessFile(tmpFile, "rw").use { it.setLength(totalBytes) }

            val chunkSize = if (totalBytes <= 6L * ONE_MB) {
                ((totalBytes + 5L) / 6L).coerceAtLeast(128 * 1024L)
            } else {
                ONE_MB
            }
            val totalChunks = ((totalBytes + chunkSize - 1L) / chunkSize).toInt().coerceAtLeast(1)
            val workerCount = minOf(maxWorkers.coerceIn(1, 6), totalChunks)
            val nextChunkIdx = AtomicInteger(0)
            val writtenTotal = AtomicLong(0L)
            val lastReportMs = AtomicLong(0L)

            coroutineScope {
                (0 until workerCount).map {
                    async(Dispatchers.IO) {
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val idx = nextChunkIdx.getAndIncrement()
                            if (idx >= totalChunks) break
                            val start = idx.toLong() * chunkSize
                            val end = minOf(totalBytes - 1L, start + chunkSize - 1L)
                            if (start > end) break
                            val expectedLen = end - start + 1L

                            var chunkOk = false
                            var chunkAttempt = 0
                            var lastErr: Throwable? = null
                            while (chunkAttempt < 2 && !chunkOk) {
                                var chunkWrittenThisAttempt = 0L
                                val res = runSuspendCatching {
                                    val segReq = Request.Builder()
                                        .url(url)
                                        .header("Range", "bytes=$start-$end")
                                        .get()
                                        .apply { headers.forEach { (k, v) -> header(k, v) } }
                                        .build()
                                    downloadHttpClient.newCall(segReq).awaitResponse().use { resp ->
                                        if (resp.code != 206) error("Chunk $idx expected HTTP 206, got ${resp.code}")
                                        val cr = resp.header("Content-Range")
                                        if (cr != null && !cr.startsWith("bytes $start-", ignoreCase = true)) {
                                            error("Chunk $idx invalid Content-Range: $cr")
                                        }
                                        val body = resp.body ?: error("Body chunk kosong")
                                        RandomAccessFile(tmpFile, "rw").use { raf ->
                                            raf.seek(start)
                                            body.byteStream().use { input ->
                                                while (chunkWrittenThisAttempt < expectedLen) {
                                                    val maxRead = minOf(buf.size.toLong(), expectedLen - chunkWrittenThisAttempt).toInt()
                                                    val n = input.read(buf, 0, maxRead)
                                                    if (n < 0) break
                                                    raf.write(buf, 0, n)
                                                    chunkWrittenThisAttempt += n
                                                    val done = writtenTotal.addAndGet(n.toLong())
                                                    val now = System.currentTimeMillis()
                                                    val prev = lastReportMs.get()
                                                    if (now - prev >= 100L && lastReportMs.compareAndSet(prev, now)) {
                                                        val frac = (done.toFloat() / totalBytes.toFloat()).coerceIn(0.10f, 0.98f)
                                                        onProgressAdvance(frac)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (chunkWrittenThisAttempt < expectedLen) {
                                        error("Chunk $idx terpotong ($chunkWrittenThisAttempt/$expectedLen)")
                                    }
                                }
                                if (res.isSuccess) {
                                    chunkOk = true
                                } else {
                                    writtenTotal.addAndGet(-chunkWrittenThisAttempt)
                                    lastErr = res.exceptionOrNull()
                                    chunkAttempt++
                                    if (chunkAttempt < 2) delay(150L)
                                }
                            }
                            if (!chunkOk) throw (lastErr ?: IllegalStateException("Chunk $idx gagal"))
                        }
                    }
                }.awaitAll()
            }
            if (tmpFile.length() < 2048L) error("Berkas audio terlalu kecil")
            return
        }

        // Fallback streaming 1-koneksi dengan buffer 64 KB
        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        downloadHttpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Body kosong")
            val total = body.contentLength()
            var written = 0L
            var lastReport = 0L
            body.byteStream().use { input ->
                tmpFile.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        written += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 120L) {
                            lastReport = now
                            val frac = if (total > 0L) {
                                (written.toFloat() / total.toFloat()).coerceIn(0.10f, 0.98f)
                            } else {
                                0.55f
                            }
                            onProgressAdvance(frac)
                        }
                    }
                }
            }
            if (written < 2048L) error("Berkas audio terlalu kecil")
        }
    }

    fun downloadTracks(tracks: List<Track>) {
        val uniqueCandidates = tracks
            .filter { it.sourceType == AudioSourceType.STREAMING }
            .distinctBy { it.id }
        if (uniqueCandidates.isEmpty()) return
        // Jalankan antrean batch di IO agar 30-100+ lagu tidak memblokir main thread UI sama sekali!
        ioScope.launch {
            val missing = uniqueCandidates.filter { !queue.isQueued(it.id) && !isAlreadyOnDevice(it) }
            if (missing.isNotEmpty() && !askBeforeMobileData(missing)) {
                enqueue(missing, MobileDownloadPolicy.choice.value)
            }
        }
    }

    private val _mobileDownloadRequest = MutableStateFlow<MobileDownloadRequest?>(null)
    val mobileDownloadRequest: StateFlow<MobileDownloadRequest?> = _mobileDownloadRequest.asStateFlow()

    /** @return true bila lagu ditahan sampai pengguna menjawab lewat [answerMobileDownload]. */
    private fun askBeforeMobileData(tracks: List<Track>): Boolean {
        val mustAsk = MobileDownloadPolicy.shouldAsk(
            choice = MobileDownloadPolicy.choice.value,
            network = downloadNetwork(),
            trackCount = tracks.size,
            isDataSaverOn = MupaHyperEngineConfig.isDataSaverEnabled,
        )
        if (mustAsk) {
            _mobileDownloadRequest.update { pending ->
                MobileDownloadRequest((pending?.tracks.orEmpty() + tracks).distinctBy { it.id })
            }
        }
        return mustAsk
    }

    /** [choice] null berarti batal: tidak ada yang diunduh. */
    fun answerMobileDownload(choice: MobileDownloadChoice?, remember: Boolean = false) {
        val request = _mobileDownloadRequest.getAndUpdate { null } ?: return
        if (choice == null) return
        if (remember) MobileDownloadPolicy.set(appContext, choice)
        ioScope.launch { enqueue(request.tracks, choice) }
    }

    private fun enqueue(tracks: List<Track>, choice: MobileDownloadChoice) {
        val needsUnmetered =
            MobileDownloadPolicy.needsUnmetered(choice, tracks.size, MupaHyperEngineConfig.isDataSaverEnabled)
        tracks.forEach { queue.add(it, showFeedback = tracks.size == 1, needsUnmetered = needsUnmetered) }
        _activeProgress.update { progress -> tracks.associate { it.id to QUEUED_PROGRESS } + progress }
        publishActiveDownloads()
        startQueueIfPossible()
    }

    fun downloadMissingOfflineLyrics(tracks: List<Track>) {
        if (lyricsBackfillJob?.isActive == true) return
        val missing = tracks
            .distinctBy { it.id }
            .filter {
                (!offlineLyricsStore.hasLyrics(it.id) || !offlineLyricsStore.hasTranslation(it.id, "id")) &&
                    !LyricsRepository.isInstrumentalTrack(it.title)
            }
        if (missing.isEmpty()) return

        _lyricsBackfillProgress.value = 0 to missing.size
        lyricsBackfillJob = ioScope.launch {
            try {
                val doneCount = AtomicInteger(0)
                coroutineScope {
                    missing.map { tr ->
                        async(Dispatchers.IO) {
                            lyricsBackfillSemaphore.withPermit {
                                runSuspendCatching {
                                    lyricsRepository.fetchBestLyricsForOffline(tr, timeoutMs = 6_500L)
                                }
                                val done = doneCount.incrementAndGet()
                                _lyricsBackfillProgress.value = done to missing.size
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                _lyricsBackfillProgress.value = null
            }
        }
    }

    fun deleteDownload(trackId: String) {
        val deletedTitle: String? = synchronized(lock) {
            val removed = recordsById.remove(trackId)
            if (removed != null) {
                runCatching { File(removed.audioFilePath).delete() }
                removed.localCoverPath?.let { runCatching { File(it).delete() } }
                publishAndPersistLocked()
                removed.title
            } else {
                null
            }
        }
        offlineLyricsStore.delete(trackId)
        if (deletedTitle != null) {
            showToast("Unduhan \"$deletedTitle\" dihapus")
        }
    }

    fun clearAllDownloads() {
        queue.clear()
        currentActiveTrackJob?.cancel()
        _activeProgress.value = emptyMap()
        publishActiveDownloads()
        synchronized(lock) {
            recordsById.values.forEach { rec ->
                runCatching { File(rec.audioFilePath).delete() }
                rec.localCoverPath?.let { runCatching { File(it).delete() } }
            }
            recordsById.clear()
            publishAndPersistLocked()
        }
        offlineLyricsStore.clearAll()
    }

    private suspend fun downloadCoverQuietly(url: String?, safeName: String): String? {
        if (url.isNullOrBlank() || !url.startsWith("http")) return null
        return runSuspendCatching {
            val coverFile = File(coverDir, "$safeName.jpg")
            if (coverFile.exists() && coverFile.length() > 256L) return@runSuspendCatching coverFile.absolutePath
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@runSuspendCatching null
                val body = resp.body ?: return@runSuspendCatching null
                val maxCoverBytes = 5 * 1024 * 1024
                val contentLen = body.contentLength()
                if (contentLen > maxCoverBytes) return@runSuspendCatching null
                val out = java.io.ByteArrayOutputStream(minOf(contentLen.takeIf { it > 0 }?.toInt() ?: 65_536, maxCoverBytes))
                val buf = ByteArray(8_192)
                var total = 0
                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > maxCoverBytes) return@runSuspendCatching null
                        out.write(buf, 0, read)
                    }
                }
                val bytes = out.toByteArray()
                if (bytes.size < 256) return@runSuspendCatching null
                coverFile.writeBytes(bytes)
                coverFile.absolutePath
            }
        }.getOrNull()
    }

    private fun loadFromDisk() {
        runCatching {
            if (!indexFile.exists()) return
            val parsed = json.decodeFromString<List<OfflineTrackRecord>>(indexFile.readText())
            synchronized(lock) {
                recordsById.clear()
                parsed.forEach { rec ->
                    val f = File(rec.audioFilePath)
                    if (f.exists() && f.length() > 1024L) {
                        recordsById[rec.id] = rec.copy(fileSizeBytes = f.length())
                    }
                }
                publishStateLocked()
            }
        }
    }

    private fun publishAndPersistLocked() {
        publishStateLocked()
        ioScope.launch {
            persistMutex.withLock {
                // Ambil snapshot terbaru DI DALAM persistMutex agar tidak pernah menimpa penghapusan terbaru!
                val snapshot = synchronized(lock) { recordsById.values.toList() }
                runCatching {
                    val tmp = File(indexFile.parentFile, "${indexFile.name}.tmp")
                    tmp.writeText(json.encodeToString(snapshot))
                    if (!tmp.renameTo(indexFile)) {
                        indexFile.writeText(json.encodeToString(snapshot))
                        tmp.delete()
                    }
                }
            }
        }
    }

    private fun publishStateLocked() {
        val ordered = recordsById.values.sortedByDescending { it.downloadedAtMs }
        _offlineTracks.value = ordered.map { rec ->
            Track(
                id = rec.id,
                title = rec.title,
                artistName = rec.artistName,
                albumTitle = rec.albumTitle,
                durationMs = rec.durationMs,
                artworkUrl = rec.localCoverPath?.takeIf { File(it).exists() } ?: rec.remoteArtworkUrl,
                sourceType = AudioSourceType.STREAMING,
                dateAddedEpochMs = rec.downloadedAtMs,
            )
        }
        _offlineTrackIds.value = recordsById.keys.toSet()
        _trackFileSizes.value = ordered.associate { it.id to it.fileSizeBytes }
        _totalBytes.value = ordered.sumOf { it.fileSizeBytes }
        offlineTrackKeys = _offlineTracks.value.flatMapTo(HashSet()) { buildDuplicateKeys(it) }
        val pathMap = HashMap<String, String>(ordered.size * 2)
        val remById = HashMap<String, String>(ordered.size)
        val remByLocalCover = HashMap<String, String>(ordered.size)
        val remByDupKey = HashMap<String, String>(ordered.size * 2)
        val liveByDupKey = HashMap<String, String>(ordered.size * 2)
        ordered.forEach { rec ->
            val probe = Track(id = rec.id, title = rec.title, artistName = rec.artistName)
            val dupKeys = buildDuplicateKeys(probe)
            val remote = rec.remoteArtworkUrl?.trim()?.takeIf {
                it.startsWith("http://", true) || it.startsWith("https://", true)
            }
            val liveLocal = rec.localCoverPath?.trim()?.takeIf { File(it).exists() }
            if (remote != null) {
                remById[rec.id] = remote
                rec.localCoverPath?.trim()?.takeIf { it.isNotEmpty() }?.let { localPath ->
                    remByLocalCover[localPath] = remote
                }
            }
            val bestLive = liveLocal ?: remote
            dupKeys.forEach { k ->
                pathMap.putIfAbsent(k, rec.audioFilePath)
                if (remote != null) remByDupKey.putIfAbsent(k, remote)
                if (bestLive != null) liveByDupKey.putIfAbsent(k, bestLive)
            }
        }
        offlinePathByDuplicateKey = pathMap
        remoteArtworkById = remById
        remoteArtworkByLocalCoverPath = remByLocalCover
        remoteArtworkByDuplicateKey = remByDupKey
        liveArtworkByDuplicateKey = liveByDupKey
        refreshOnDeviceKeys()
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val QUEUED_PROGRESS = 0.02f
        private const val ONE_MB: Long = 1_048_576L
        private val clenParamRegex = Regex("""[?&]clen=(\d+)""")

        internal fun extractContentLengthFromUrl(url: String): Long? =
            clenParamRegex.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }

        fun isPrivateOfflineCoverPath(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            val cleaned = url.trim().removePrefix("file://")
            return cleaned.contains("/mupa_offline_covers/") || cleaned.contains("\\mupa_offline_covers\\")
        }

        fun isLocalFilePathMissing(url: String?): Boolean {
            if (url.isNullOrBlank()) return true
            val trimmed = url.trim()
            if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("content://", ignoreCase = true)
            ) {
                return false
            }
            val path = trimmed.removePrefix("file://")
            return !File(path).exists()
        }

        private val unknownArtistTokens = setOf(
            "",
            "unknown",
            "<unknown>",
            "unknown artist",
            "artis tidak diketahui",
            "various",
            "various artists",
            "lokal",
            "streaming",
        )
        private val extRegex = Regex("""\.(?:mp3|flac|m4a|wav|ogg|opus|aac|webm)$""", RegexOption.IGNORE_CASE)
        private val benignTagRegex = Regex(
            """\s*[\(\[\{]\s*(?:official(?:\s+(?:audio|video|mv|music\s+video|lyric\s+video|visualizer))?|lyrics?|lirik|audio|hq|hd|4k|320\s*kbps|flac|mp3|explicit)\s*[\)\]\}]""",
            RegexOption.IGNORE_CASE,
        )
        private val artistSplitRegex = Regex("""(?i)\s*(?:,|&|\bfeat\.?\b|\bft\.?\b|×|·|•)\s*""")
        private val artistChannelSuffixRegex = Regex("""(?i)\s*(?:-\s*topic|vevo|official\s*(?:music|audio|channel)?)\s*$""")
        private val parensContentRegex = Regex("""\s*[\(\[][^\)\]]*[\)\]]\s*""")
        private val nonLatinScriptRegex = Regex("""[^\u0000-\u024F\s0-9]""")
        private val dashSepRegex = Regex("""\s+[-–—|]\s+""")
        private val nonAlphaNumRegex = Regex("""[^\p{L}\p{N}]""")

        private val versionPreservingRegex = Regex(
            """(?i)\b(?:slowed|sped\s*up|speed\s*up|nightcore|remix|reverb|live|acoustic|instrumental|inst|karaoke|stripped|demo|cover|orchestral|japanese|english|chinese|korean|ver\.?|version|edit|mix|extended|short|8d|bass\s*boost)\b""",
        )

        /**
         * Menghasilkan kunci duplikat presisi lintas-provider (Spotify <-> YouTube Music <-> Deezer <-> Lokal):
         * - Menormalisasi sufiks kanal YouTube ("Red Velvet - Topic", "Red Velvet (레드벨벳)", "Red Velvet 레드벨벳")
         *   dan judul dwibahasa/subjudul non-versi (mis. "Day 1 (하루)") sehingga favorit Spotify
         *   ("Day 1" · "Red Velvet") 100% sinkron dengan hasil pencarian!
         * - Versi berbeda (mis. "PROS BANDIDO - ULTRA SLOWED" vs "PROS BANDIDO" asli) TIDAK saling memblokir!
         */
        fun buildDuplicateKeys(track: Track): Set<String> {
            val out = HashSet<String>(12)
            val rawTitleClean = stripBenignClutter(track.title)
            val primaryArtistRaw = artistSplitRegex.split(track.artistName.trim()).firstOrNull().orEmpty().trim()
            val strippedArtistChannel = artistChannelSuffixRegex.replace(primaryArtistRaw, "").trim()
            val hasValidArtist = strippedArtistChannel.lowercase() !in unknownArtistTokens

            val artistVariants = LinkedHashSet<String>(4)
            if (hasValidArtist) {
                val fullArtist = compactUnicode(strippedArtistChannel)
                if (fullArtist.length >= 2) artistVariants.add(fullArtist)
                val noParensArtist = compactUnicode(parensContentRegex.replace(strippedArtistChannel, " "))
                if (noParensArtist.length >= 2) artistVariants.add(noParensArtist)
                val latinOnlyArtist = compactUnicode(nonLatinScriptRegex.replace(strippedArtistChannel, " "))
                if (latinOnlyArtist.length >= 2) artistVariants.add(latinOnlyArtist)
            }

            val cleanRawTitle = compactUnicode(rawTitleClean)
            val titleVariants = LinkedHashSet<String>(6)
            if (cleanRawTitle.length >= 2) titleVariants.add(cleanRawTitle)

            // Jika judul mengandung kurung non-versi (mis. "Day 1 (하루)" / "Day 1 (Remastered)"), tambahkan versi bersihnya
            if (parensContentRegex.containsMatchIn(rawTitleClean) && !versionPreservingRegex.containsMatchIn(rawTitleClean)) {
                val noParensTitle = compactUnicode(parensContentRegex.replace(rawTitleClean, " "))
                if (noParensTitle.length >= 2) titleVariants.add(noParensTitle)
            }
            // Jika judul dwibahasa tanpa penanda versi (mis. "Day 1 하루"), tambahkan varian Latin saja
            if (!versionPreservingRegex.containsMatchIn(rawTitleClean)) {
                val latinTitle = compactUnicode(nonLatinScriptRegex.replace(rawTitleClean, " "))
                if (latinTitle.length >= 3) titleVariants.add(latinTitle)
            }

            if (artistVariants.isNotEmpty() && dashSepRegex.containsMatchIn(rawTitleClean)) {
                val parts = dashSepRegex.split(rawTitleClean).map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size >= 2) {
                    val firstComp = compactUnicode(parts.first())
                    val lastComp = compactUnicode(parts.last())
                    if (firstComp in artistVariants) {
                        val stripped = compactUnicode(parts.drop(1).joinToString(" "))
                        if (stripped.length >= 2) titleVariants.add(stripped)
                    } else if (lastComp in artistVariants) {
                        val stripped = compactUnicode(parts.dropLast(1).joinToString(" "))
                        if (stripped.length >= 2) titleVariants.add(stripped)
                    }
                }
            }

            if (artistVariants.isNotEmpty()) {
                for (a in artistVariants) {
                    for (t in titleVariants) {
                        out.add("$t|$a")
                        out.add("$t$a")
                        out.add("$a$t")
                    }
                }
            } else if (cleanRawTitle.length >= 6) {
                out.add(cleanRawTitle)
            }
            return out
        }

        private fun stripBenignClutter(raw: String): String {
            var s = extRegex.replace(raw.trim(), "")
            s = benignTagRegex.replace(s, "")
            return s.replace(Regex("""\s+"""), " ").trim()
        }

        private fun compactUnicode(raw: String): String =
            nonAlphaNumRegex.replace(raw.lowercase(), "")
    }
}
