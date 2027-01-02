package com.xeno.mupa.playback

import androidx.annotation.DrawableRes
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

data class PlaybackServiceConfig(
    @DrawableRes val notificationSmallIconRes: Int,
    @DrawableRes val favoriteOffIconRes: Int = notificationSmallIconRes,
    @DrawableRes val favoriteOnIconRes: Int = notificationSmallIconRes,
    @DrawableRes val shuffleOffIconRes: Int = notificationSmallIconRes,
    @DrawableRes val shuffleOnIconRes: Int = notificationSmallIconRes,
    val audioCacheMaxBytes: Long = DEFAULT_AUDIO_CACHE_BYTES,
) {
    companion object {
        /** Default 500 MB (Default D3 di docs/QUESTIONS.md). */
        const val DEFAULT_AUDIO_CACHE_BYTES: Long = 500L * 1024L * 1024L
    }
}

/** Kondisi pemulihan stream milik [MupaPlaybackService] yang ditampilkan pemutar (v8.4.0). */
enum class MupaStreamIssue {
    NONE,

    /** Percobaan ulang cepat sedang berjalan. */
    RETRYING,

    /** Jaringan mati atau sinyal tidak merespons; lagu lanjut sendiri saat pulih. */
    WAITING_FOR_NETWORK,

    /** Internet putus dan lagu yang ada di HP sedang diputar sebagai gantinya. */
    PLAYING_FROM_PHONE,

    /** Lagu sebelumnya tidak ditemukan dan baru saja dilewati. */
    SKIPPED_MISSING,

    /** Sudah menyerah karena jaringan. */
    FAILED_NETWORK,

    /** Sudah menyerah karena sumber lagunya. */
    FAILED_SOURCE,
    ;

    val isPending: Boolean get() = this == RETRYING || this == WAITING_FOR_NETWORK
    val isFailed: Boolean get() = this == FAILED_NETWORK || this == FAILED_SOURCE
}

/**
 * Jembatan sinkronisasi ringan antara MupaPlayerViewModel dan MupaPlaybackService
 * agar tombol Favorit & Acak di Dynamic Island / HyperIsland / Notifikasi Media selalu tersinkron live.
 */
object MupaMediaSessionBridge {
    @Volatile
    var isCurrentFavorite: Boolean = false
        private set

    @Volatile
    var isShuffleEnabled: Boolean = false
        private set

    @Volatile
    var onToggleFavoriteCommand: (() -> Unit)? = null

    @Volatile
    var onToggleShuffleCommand: (() -> Unit)? = null

    @Volatile
    var onPlayPauseCommand: (() -> Unit)? = null

    @Volatile
    var onSkipNextCommand: (() -> Unit)? = null

    @Volatile
    var onSkipPreviousCommand: (() -> Unit)? = null

    @Volatile
    var onCycleRepeatCommand: (() -> Unit)? = null

    /** Direct in-process fast-path untuk Speed & Pitch Studio (0ms tanpa antrean Binder IPC MediaController). */
    @Volatile
    var onApplyPlaybackParameters: ((speed: Float, pitch: Float) -> Unit)? = null

    /** Metrik stream ExoPlayer terbaru untuk Stats for Nerds (v3.8.0). */
    data class StreamAudioStats(
        val mediaId: String = "",
        val mimeType: String = "",
        val codecs: String = "",
        val bitrateBps: Int = -1,
        val sampleRateHz: Int = -1,
        val channelCount: Int = -1,
        val pcmEncoding: Int = -1,
        val decoderName: String = "",
    )

    @Volatile
    var latestAudioStats: StreamAudioStats = StreamAudioStats()

    /** Audio lagu yang sudah ada di HP (path, file://, atau content://). `anyLength`: versi yang panjangnya berbeda juga boleh. */
    @Volatile
    var findOnDevice: ((track: Track, anyLength: Boolean) -> String?)? = null

    /** Callback saat ExoPlayer menemui HTTP 403/410 agar InnerTube memverifikasi ulang profil klien. */
    @Volatile
    var onStreamForbidden: (() -> Unit)? = null

    /** Callback saat stream stall/macet agar InnerTube merotasi profil klien ke edge CDN baru (v4.8.0). */
    @Volatile
    var onRotateStreamProfile: (() -> Unit)? = null

    /** Status foreground UI (v5.4.0) untuk Game-Safe Buffer & ambang Stall Watchdog adaptif. */
    @Volatile
    var isAppForeground: Boolean = true

    /** Label transport streaming aktif untuk diagnostik. */
    @Volatile
    var streamingTransportLabel: String = "HTTP/2 (OkHttp)"

    /** Label ReplayGain 2.0 aktif pada lagu saat ini (v5.6.0) untuk DNA Lagu & diagnostik. */
    @Volatile
    var latestReplayGainLabel: String = "Netral (0 dB)"

    /** Callback invalidasi cache URL stream saat ganti jaringan / ganti region. */
    @Volatile
    var onInvalidateStreamUrlCache: (() -> Unit)? = null

    private val _streamIssue = MutableStateFlow(MupaStreamIssue.NONE)
    val streamIssue: StateFlow<MupaStreamIssue> = _streamIssue.asStateFlow()

    /** Lagu sudah berbunyi lagi: status mencoba ulang atau gagal tidak berlaku, pesan lagu cadangan tetap tampil. */
    internal fun clearStreamIssueOnceReady() {
        _streamIssue.update { if (it.isPending || it.isFailed) MupaStreamIssue.NONE else it }
    }

    internal fun publishStreamIssue(issue: MupaStreamIssue) {
        _streamIssue.value = issue
    }

    /** Lagu cadangan dari unduhan saat tak ada lagu antrean yang tersedia tanpa internet. */
    @Volatile
    var pickOfflineBackup: ((current: androidx.media3.common.MediaItem, queueIds: Set<String>) -> androidx.media3.common.MediaItem?)? = null

    /** Tombol "Batal" pada pesan musik dari HP: kembali menunggu lagu aslinya. */
    @Volatile
    var onDeclineOfflineBackup: (() -> Unit)? = null

    private val queueEditedByService = java.util.concurrent.atomic.AtomicBoolean(false)

    internal fun markQueueEditedByService() = queueEditedByService.set(true)

    /** True satu kali setelah layanan sendiri mengubah susunan antrean, supaya layar menyalinnya. */
    fun consumeQueueEditedByService(): Boolean = queueEditedByService.getAndSet(false)

    /** Tombol "Coba lagi": layanan memuat ulang lagu aktif dari posisi terakhir (v8.4.0). */
    @Volatile
    var onRetryPlayback: (() -> Unit)? = null

    fun dispatchRetryPlayback(): Boolean {
        val handler = onRetryPlayback ?: return false
        handler.invoke()
        return true
    }

    @Volatile
    private var onSessionLayoutRefresh: (() -> Unit)? = null

    fun attachSessionRefresher(refresher: (() -> Unit)?) {
        onSessionLayoutRefresh = refresher
    }

    fun updateState(isFavorite: Boolean, isShuffle: Boolean) {
        val changed = (isCurrentFavorite != isFavorite) || (isShuffleEnabled != isShuffle)
        isCurrentFavorite = isFavorite
        isShuffleEnabled = isShuffle
        if (changed) {
            onSessionLayoutRefresh?.invoke()
        }
    }

    fun dispatchToggleFavorite() {
        val handler = onToggleFavoriteCommand
        if (handler != null) {
            handler.invoke()
        } else {
            isCurrentFavorite = !isCurrentFavorite
            onSessionLayoutRefresh?.invoke()
        }
    }

    fun dispatchToggleShuffle() {
        val handler = onToggleShuffleCommand
        if (handler != null) {
            handler.invoke()
        } else {
            isShuffleEnabled = !isShuffleEnabled
            onSessionLayoutRefresh?.invoke()
        }
    }

    fun dispatchPlayPause(): Boolean {
        val handler = onPlayPauseCommand ?: return false
        handler.invoke()
        return true
    }

    fun dispatchSkipNext(): Boolean {
        val handler = onSkipNextCommand ?: return false
        handler.invoke()
        return true
    }

    fun dispatchSkipPrevious(): Boolean {
        val handler = onSkipPreviousCommand ?: return false
        handler.invoke()
        return true
    }

    fun dispatchCycleRepeat(): Boolean {
        val handler = onCycleRepeatCommand ?: return false
        handler.invoke()
        return true
    }

    fun dispatchPlaybackParameters(speed: Float, pitch: Float): Boolean {
        val handler = onApplyPlaybackParameters ?: return false
        handler.invoke(speed, pitch)
        return true
    }
}

@Serializable
data class PersistedQueueItem(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val mediaUri: String? = null,
)

@Serializable
data class PersistedQueueSource(
    val kind: String = "LOCAL",
    val id: String = "",
    val title: String = "Pustaka Lokal",
    val subtitle: String = "",
    val isAlbum: Boolean = false,
) {
    fun toDomain(): QueueSource = when (kind) {
        "RADIO" -> QueueSource.Radio(seedTrackId = id, seedTitle = title, seedArtist = subtitle)
        "ARTIST" -> QueueSource.Artist(artistId = id, artistName = title)
        "PLAYLIST_OR_ALBUM" -> QueueSource.PlaylistOrAlbum(collectionId = id, title = title, isAlbum = isAlbum)
        "MIX_MUPA" -> QueueSource.MixMupa(label = title.ifBlank { "Mix Mupa" })
        else -> QueueSource.Local(label = title.ifBlank { "Pustaka Lokal" })
    }

    companion object {
        fun fromDomain(source: QueueSource): PersistedQueueSource = when (source) {
            is QueueSource.Radio -> PersistedQueueSource("RADIO", source.seedTrackId, source.seedTitle, source.seedArtist)
            is QueueSource.Artist -> PersistedQueueSource("ARTIST", source.artistId, source.artistName)
            is QueueSource.PlaylistOrAlbum -> PersistedQueueSource("PLAYLIST_OR_ALBUM", source.collectionId, source.title, isAlbum = source.isAlbum)
            is QueueSource.MixMupa -> PersistedQueueSource("MIX_MUPA", "", source.label)
            is QueueSource.Local -> PersistedQueueSource("LOCAL", "", source.label)
        }
    }
}

@Serializable
data class PersistedQueueSnapshot(
    val items: List<PersistedQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val savedAtEpochMs: Long = 0L,
    val source: PersistedQueueSource = PersistedQueueSource(),
    val continuationToken: String? = null,
    val radioPlaylistId: String? = null,
    val isInfinite: Boolean = false,
    val isShuffleEnabled: Boolean = false,
    val shuffleSeed: Long = 0L,
    val repeatMode: String = "OFF",
    val originalOrderIds: List<String> = emptyList(),
    val recentTrackIds: List<String> = emptyList(),
)

/**
 * Penyimpanan antrean putar dalam format JSON ringan (Fase 2T: menyertakan QueueSource,
 * continuation token, status shuffle/seed, dan 20 lagu terakhir agar pulih utuh setelah app ditutup).
 */
class QueuePersistenceStore(
    private val file: File,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val ioLock = Any()

    fun save(
        tracks: List<Track>,
        currentIndex: Int,
        positionMs: Long,
        mediaUrisByTrackId: Map<String, String> = emptyMap(),
        source: QueueSource = QueueSource.Local(),
        continuationToken: String? = null,
        radioPlaylistId: String? = null,
        isShuffleEnabled: Boolean = false,
        shuffleSeed: Long = 0L,
        repeatMode: String = "OFF",
        originalOrderIds: List<String> = emptyList(),
        recentTrackIds: List<String> = emptyList(),
    ) {
        val snapshot = PersistedQueueSnapshot(
            items = tracks.map { it.toPersisted(mediaUrisByTrackId[it.id]) },
            currentIndex = currentIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)),
            positionMs = positionMs.coerceAtLeast(0L),
            savedAtEpochMs = System.currentTimeMillis(),
            source = PersistedQueueSource.fromDomain(source),
            continuationToken = continuationToken,
            radioPlaylistId = radioPlaylistId,
            isInfinite = source.isInfinite,
            isShuffleEnabled = isShuffleEnabled,
            shuffleSeed = shuffleSeed,
            repeatMode = repeatMode,
            originalOrderIds = originalOrderIds,
            recentTrackIds = recentTrackIds.takeLast(20),
        )
        write(snapshot)
    }

    /** Memperbarui lagu dan detik terakhir saja; sumber, acak, dan ulang tetap seperti yang disimpan layar aplikasi. */
    fun savePlace(queue: List<Track>, currentIndex: Int, positionMs: Long) = synchronized(ioLock) {
        if (queue.isEmpty()) return@synchronized
        val saved = load() ?: PersistedQueueSnapshot()
        val known = saved.items.associateBy { it.id }
        // Antrean dari tempat lain (misalnya mobil) bukan lanjutan radio atau playlist yang tersimpan.
        val base = if (queue.all { it.id in known }) saved else PersistedQueueSnapshot(repeatMode = saved.repeatMode)
        write(
            base.copy(
                items = queue.map { known[it.id] ?: it.toPersisted() },
                currentIndex = currentIndex.coerceIn(queue.indices),
                positionMs = positionMs.coerceAtLeast(0L),
                savedAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun Track.toPersisted(mediaUri: String? = null) = PersistedQueueItem(
        id = id,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        sourceType = sourceType.name,
        mediaUri = mediaUri,
    )

    private fun write(snapshot: PersistedQueueSnapshot) {
        val encoded = runCatching { json.encodeToString(snapshot) }.getOrNull() ?: return
        synchronized(ioLock) {
            quietly {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "${file.name}.tmp")
                try {
                    java.io.FileOutputStream(tmp).use { fos ->
                        fos.write(encoded.toByteArray(Charsets.UTF_8))
                        fos.flush()
                        quietly { fos.fd.sync() }
                    }
                    if (!tmp.renameTo(file)) {
                        try {
                            java.nio.file.Files.move(
                                tmp.toPath(),
                                file.toPath(),
                                java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            )
                        } catch (_: Exception) {
                            tmp.copyTo(file, overwrite = true)
                        }
                    }
                } finally {
                    if (tmp.exists()) quietly { tmp.delete() }
                }
            }
        }
    }

    fun load(): PersistedQueueSnapshot? = synchronized(ioLock) {
        if (!file.exists()) return@synchronized null
        runCatching {
            json.decodeFromString<PersistedQueueSnapshot>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun clear() = synchronized(ioLock) {
        runCatching { if (file.exists()) file.delete() }
    }
}
