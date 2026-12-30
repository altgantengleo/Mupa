package com.xeno.mupa.streaming.api

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

/** Jam monotonik lintas-JVM (tanpa ketergantungan Android) dalam milidetik untuk budget deadline tunggal. */
fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L

/** Sisa waktu budget (ms) terhadap [deadlineMs] pada jam monotonik. */
fun remainingBudgetMs(deadlineMs: Long, nowMs: Long = monotonicMillis()): Long =
    (deadlineMs - nowMs).coerceAtLeast(0L)

/**
 * Error bertipe untuk seluruh lapisan streaming Mupa agar fallback, retry,
 * dan circuit breaker dapat mengambil keputusan deterministik.
 */
sealed class StreamingError(
    override val message: String,
    override val cause: Throwable? = null,
) : Exception(message, cause) {
    class Network(message: String, cause: Throwable? = null) : StreamingError(message, cause)
    class RateLimited(val retryAfterSeconds: Long? = null, message: String = "Terkena batas permintaan (HTTP 429)") :
        StreamingError(message)
    class GeoBlocked(message: String = "Konten dibatasi di wilayah ini") : StreamingError(message)
    class BotCheck(message: String = "Penyedia meminta verifikasi anti-bot") : StreamingError(message)
    class Unavailable(message: String = "Lagu tidak tersedia di penyedia ini") : StreamingError(message)
    class ParseError(message: String, cause: Throwable? = null) : StreamingError(message, cause)
    class CircuitOpen(val providerId: String) : StreamingError("Circuit breaker terbuka untuk $providerId")
    class Unknown(message: String, cause: Throwable? = null) : StreamingError(message, cause)

    val isRetryable: Boolean
        get() = this is Network

    val tripsCircuitBreaker: Boolean
        get() = this is Network || this is RateLimited || this is BotCheck || this is ParseError
}

enum class AudioQualityPreference {
    LOW,
    MEDIUM,
    HIGH,
}

data class StreamLookupRequest(
    val trackId: String,
    val title: String,
    val artistName: String,
    val durationMs: Long = 0L,
    val quality: AudioQualityPreference = AudioQualityPreference.HIGH,
    /** Byte tempat server menolak (HTTP 403) di tengah lagu; > 0 berarti URL baru harus melayani byte ini. */
    val resumeByteOffset: Long = 0L,
)

interface StreamingAudioProvider {
    val providerId: String
    val priority: Int
    val supportsDirectTrackId: Boolean

    suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream>

    /** Resolusi sadar deadline tunggal (monotonic ms) agar seluruh tahap berbagi 1 budget waktu. */
    suspend fun resolveAudio(
        request: StreamLookupRequest,
        deadlineMs: Long,
    ): Result<ResolvedStream> = resolveAudio(request)
}

/**
 * Ringkasan statistik & biografi resmi halaman artis (v8.3.0 — YouTube Music browse / Deezer).
 */
data class ArtistOverviewStats(
    val monthlyListenersText: String? = null,
    val subscriberCountText: String? = null,
    val biography: String? = null,
    val bannerUrl: String? = null,
)

interface StreamingCatalogProvider {
    val providerId: String
    val catalogPriority: Int get() = 20
    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<Track>>
    suspend fun searchArtists(query: String, limit: Int = 16): Result<List<Artist>>
    suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>>
    suspend fun getTrendingArtists(limit: Int = 24): Result<List<Artist>> = Result.success(emptyList())
    suspend fun getArtistOverview(artistId: String, artistName: String): ArtistOverviewStats? = null
}

/** Alias eksplisit pemisahan kapabilitas Fase 2T. */
typealias CatalogProvider = StreamingCatalogProvider
typealias StreamProvider = StreamingAudioProvider

/**
 * Model ringan rilisan Album/EP/Single lintas modul (v3.6.0 — YouTube Music, Audius, Deezer, iTunes).
 */
data class RemoteAlbumItem(
    val id: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val releaseType: String = "Album",
    val releaseYear: String? = null,
    val trackCount: Int = 0,
)

/**
 * Model ringan Playlist Publik Komunitas (v3.6.0 — Deezer, YouTube Music, Audius).
 */
data class RemotePublicPlaylistItem(
    val id: String,
    val title: String,
    val creatorName: String,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
    val providerId: String = "",
)

/**
 * Kapabilitas opsional penyedia katalog untuk pencarian Album/EP dan Playlist Publik beserta daftar lagunya.
 */
interface ExtendedCollectionCatalogProvider {
    suspend fun searchRemoteAlbums(query: String, limit: Int = 18): Result<List<RemoteAlbumItem>> =
        Result.success(emptyList())

    suspend fun getRemoteAlbumTracks(
        albumId: String,
        fallbackTitle: String = "",
        fallbackArtworkUrl: String? = null,
    ): Result<List<Track>> = Result.success(emptyList())

    suspend fun searchPublicPlaylists(query: String, limit: Int = 14): Result<List<RemotePublicPlaylistItem>> =
        Result.success(emptyList())

    suspend fun getPublicPlaylistTracks(playlistId: String): Result<List<Track>> =
        Result.success(emptyList())

    suspend fun fetchSearchSuggestions(query: String, limit: Int = 6): List<String> =
        emptyList()
}

/**
 * Kontrak persistensi lokal (Room) untuk pemetaan terverifikasi `catalogTrackId -> youtubeVideoId`.
 */
interface VerifiedStreamIdPersistence {
    suspend fun get(trackId: String): String?
    suspend fun put(trackId: String, videoId: String, matchScore: Float)
    suspend fun remove(trackId: String)
    suspend fun prune(maxEntries: Int, maxAgeMs: Long)
}

/**
 * Cache thread-safe lintas modul (v4.1.0 -> v8.2.0 — `:streaming:aggregator` <-> `:streaming:innertube` <-> Room):
 * Menyimpan pemetaan terverifikasi `catalogTrackId (dz_/it_/au_) -> youtubeVideoId (11 char)` di
 * LRU memori terbatas (maks 2.000, evict 25% terlama) + write-through/read-through asinkron ke Room.
 */
object VerifiedStreamIdStore {
    const val MAX_MEMORY_ENTRIES: Int = 2_000
    const val EVICT_BATCH_SIZE: Int = 500
    const val DEFAULT_PERSISTENCE_MAX_ENTRIES: Int = 5_000
    const val DEFAULT_PERSISTENCE_MAX_AGE_MS: Long = 90L * 24L * 60L * 60L * 1_000L

    private val lock = Any()
    private val lru = LinkedHashMap<String, String>(256, 0.75f, true)
    private val pendingRemovals = HashSet<String>()
    private val ytIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeCounter = AtomicInteger(0)

    @Volatile
    private var persistence: VerifiedStreamIdPersistence? = null

    fun isYouTubeVideoId(id: String): Boolean = ytIdRegex.matches(id)

    fun attachPersistence(persistence: VerifiedStreamIdPersistence) {
        this.persistence = persistence
    }

    fun detachPersistence() {
        this.persistence = null
        synchronized(lock) {
            pendingRemovals.clear()
        }
    }

    fun get(catalogTrackId: String): String? {
        if (catalogTrackId.isBlank()) return null
        return synchronized(lock) {
            if (catalogTrackId in pendingRemovals) null else lru[catalogTrackId]
        }
    }

    suspend fun getOrLoad(trackId: String): String? {
        if (trackId.isBlank()) return null
        synchronized(lock) {
            if (trackId in pendingRemovals) return null
            lru[trackId]?.let { return it }
        }
        val store = persistence ?: return null
        val loaded = runSuspendCatching { store.get(trackId) }.getOrNull() ?: return null
        if (!isYouTubeVideoId(loaded)) return null
        synchronized(lock) {
            if (trackId in pendingRemovals) return null
            putInMemoryLocked(trackId, loaded)
        }
        return loaded
    }

    @JvmOverloads
    fun put(catalogTrackId: String, videoId: String, matchScore: Float = 1.0f) {
        if (catalogTrackId.isBlank() || !isYouTubeVideoId(videoId)) return
        synchronized(lock) {
            pendingRemovals.remove(catalogTrackId)
            putInMemoryLocked(catalogTrackId, videoId)
        }
        val store = persistence ?: return
        val shouldPrune = writeCounter.incrementAndGet() % 100 == 0
        writeScope.launch {
            runSuspendCatching {
                store.put(catalogTrackId, videoId, matchScore)
                if (shouldPrune) {
                    store.prune(DEFAULT_PERSISTENCE_MAX_ENTRIES, DEFAULT_PERSISTENCE_MAX_AGE_MS)
                }
            }
        }
    }

    fun invalidate(trackId: String) {
        if (trackId.isBlank()) return
        val store = persistence
        synchronized(lock) {
            lru.remove(trackId)
            if (store != null) pendingRemovals.add(trackId)
        }
        if (store != null) {
            writeScope.launch {
                try {
                    runSuspendCatching { store.remove(trackId) }
                } finally {
                    synchronized(lock) {
                        pendingRemovals.remove(trackId)
                    }
                }
            }
        }
    }

    fun remove(catalogTrackId: String) {
        invalidate(catalogTrackId)
    }

    fun size(): Int = synchronized(lock) { lru.size }

    fun clear() {
        synchronized(lock) {
            lru.clear()
            pendingRemovals.clear()
        }
    }

    suspend fun flushPendingWrites() {
        val jobs = writeScope.coroutineContext[Job]?.children?.toList().orEmpty()
        jobs.forEach { it.join() }
    }

    private fun putInMemoryLocked(catalogTrackId: String, videoId: String) {
        lru[catalogTrackId] = videoId
        if (lru.size > MAX_MEMORY_ENTRIES) {
            val iterator = lru.entries.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < EVICT_BATCH_SIZE) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
    }
}

/**
 * Instrumentasi latensi lokal khusus debug (TIDAK pernah mengirim data ke mana pun).
 * Mencatat time-to-first-result (katalog) dan time-to-audio (resolusi stream) di memori.
 */
object MupaStreamingDiagnostics {
    data class MetricSample(
        val kind: String,
        val label: String,
        val providerId: String,
        val durationMs: Long,
        val fromCache: Boolean,
        val recordedAtMs: Long,
    )

    @Volatile
    var isDebugLoggingEnabled: Boolean = false

    @Volatile
    var logger: ((String) -> Unit)? = null

    /** Hook benchmark jaringan lokal (0-overhead saat null). */
    @Volatile
    var onNetBenchEvent: ((event: String, kv: String) -> Unit)? = null

    /** Penyebab asli per penyedia saat satu lagu gagal diselesaikan (v8.4.0), tanpa judul lagu. */
    @Volatile
    var onResolveFailure: ((summary: String) -> Unit)? = null

    fun emitNetBench(event: String, kv: String) {
        val listener = onNetBenchEvent ?: return
        listener.invoke(event, kv)
    }

    private val lock = Any()
    private val samples = ArrayDeque<MetricSample>(64)

    fun recordFirstResult(label: String, providerId: String, durationMs: Long, fromCache: Boolean = false) {
        record("first_result", label, providerId, durationMs, fromCache)
    }

    fun recordTimeToAudio(label: String, providerId: String, durationMs: Long, fromCache: Boolean = false) {
        record("time_to_audio", label, providerId, durationMs, fromCache)
    }

    private fun record(kind: String, label: String, providerId: String, durationMs: Long, fromCache: Boolean) {
        val sample = MetricSample(
            kind = kind,
            label = label,
            providerId = providerId,
            durationMs = durationMs.coerceAtLeast(0L),
            fromCache = fromCache,
            recordedAtMs = System.currentTimeMillis(),
        )
        synchronized(lock) {
            if (samples.size >= 64) samples.removeFirst()
            samples.addLast(sample)
        }
        if (isDebugLoggingEnabled) {
            logger?.invoke("MupaPerf[$kind] provider=$providerId label=\"$label\" ms=${sample.durationMs} cache=$fromCache")
        }
    }

    fun snapshot(): List<MetricSample> = synchronized(lock) { samples.toList() }

    fun clear() = synchronized(lock) { samples.clear() }
}

data class RadioPage(
    val tracks: List<Track>,
    val continuationToken: String? = null,
    val playlistId: String? = null,
)

interface StreamingRadioProvider {
    val providerId: String
    suspend fun getRadioNext(
        seedTrack: Track,
        continuationToken: String? = null,
        playlistId: String? = null,
    ): Result<RadioPage>

    suspend fun getArtistRadio(
        artistId: String,
        artistName: String,
        continuationToken: String? = null,
    ): Result<RadioPage>
}

interface StreamingLyricsProvider {
    val providerId: String
    suspend fun fetchLyrics(
        title: String,
        artistName: String,
        durationMs: Long,
    ): Result<List<LyricsLine>>
}
