package com.xeno.mupa.streaming.api

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track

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
        get() = this is Network || this is RateLimited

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
)

interface StreamingAudioProvider {
    val providerId: String
    val priority: Int
    val supportsDirectTrackId: Boolean

    suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream>
}

interface StreamingCatalogProvider {
    val providerId: String
    val catalogPriority: Int get() = 20
    suspend fun searchTracks(query: String, limit: Int = 20): Result<List<Track>>
    suspend fun searchArtists(query: String, limit: Int = 16): Result<List<Artist>>
    suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>>
    suspend fun getTrendingArtists(limit: Int = 24): Result<List<Artist>> = Result.success(emptyList())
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
 * Cache thread-safe lintas modul (v4.1.0 — `:streaming:aggregator` <-> `:streaming:innertube`):
 * Menyimpan pemetaan terverifikasi `catalogTrackId (dz_/it_/au_) -> youtubeVideoId (11 char)` yang
 * sudah ditemukan saat pencarian / merge katalog sehingga pemutaran berlangsung 0ms re-search & 0% salah lagu.
 */
object VerifiedStreamIdStore {
    private val map = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val ytIdRegex = Regex("""^[A-Za-z0-9_-]{11}$""")

    fun isYouTubeVideoId(id: String): Boolean = ytIdRegex.matches(id)

    fun get(catalogTrackId: String): String? = map[catalogTrackId]

    fun put(catalogTrackId: String, videoId: String) {
        if (catalogTrackId.isBlank() || !isYouTubeVideoId(videoId)) return
        if (map.size > 2_000) map.clear()
        map[catalogTrackId] = videoId
    }

    fun remove(catalogTrackId: String) {
        map.remove(catalogTrackId)
    }

    fun clear() {
        map.clear()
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
