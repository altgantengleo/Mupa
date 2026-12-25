package com.xeno.mupa.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.SettableFuture
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Kebijakan retry ExoPlayer cerdas:
 * - HTTP 401/403/404/410 (URL kadaluwarsa / ganti IP): LANGSUNG berhenti (0 ms!) agar onPlayerError
 *   segera mengambil URL stream baru — BUKAN membeku 18 detik mengulang URL 403 yang sama!
 * - Gangguan jaringan singkat: serap 3x retry cepat (~2.1 detik) sebelum rescue URL baru.
 */
@OptIn(UnstableApi::class)
internal class MupaResilientLoadErrorPolicy : DefaultLoadErrorHandlingPolicy(MIN_RETRY_COUNT) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val ex = loadErrorInfo.exception
        if (ex is ParserException || ex is FileNotFoundException) {
            return C.TIME_UNSET
        }
        val httpErr = generateSequence<Throwable>(ex) { it.cause }
            .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        if (httpErr != null && httpErr.responseCode in NON_RETRYABLE_HTTP_CODES) {
            return C.TIME_UNSET
        }
        val attempt = loadErrorInfo.errorCount.coerceAtLeast(1)
        return (attempt * 350L).coerceAtMost(1_500L)
    }

    companion object {
        private const val MIN_RETRY_COUNT = 3
        private val NON_RETRYABLE_HTTP_CODES = setOf(401, 403, 404, 410, 416)
    }
}

/**
 * BitmapLoader tangguh untuk HyperIsland / MediaNotification (v2.8):
 * - Menyimpan LRU cache 20 sampul terakhir di RAM sehingga saat internet mati sebentar, sampul
 *   TIDAK pernah hilang/kembali ke logo "M".
 * - Tidak men-cache kegagalan, dan menandai `hadRecentFailure` agar saat internet kembali pulih
 *   `MupaPlaybackService` otomatis memuat ulang sampul HD ke HyperIsland!
 */
internal const val MAX_ARTWORK_BITMAP_BYTES = 5 * 1024 * 1024

internal fun readBytesCapped(input: java.io.InputStream, maxBytes: Int = MAX_ARTWORK_BITMAP_BYTES): ByteArray? {
    if (maxBytes <= 0) return null
    val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 16_384))
    val buf = ByteArray(8_192)
    var total = 0
    while (true) {
        val read = input.read(buf)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buf, 0, read)
    }
    return out.toByteArray()
}

@OptIn(UnstableApi::class)
private class MupaResilientBitmapLoader(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
) : BitmapLoader {
    private val cache = object : LruCache<String, Bitmap>(20) {}

    @Volatile
    var hadRecentFailure: Boolean = false
        private set

    fun clearFailureFlag() {
        hadRecentFailure = false
    }

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        if (data.size > MAX_ARTWORK_BITMAP_BYTES) {
            future.setException(IOException("Ukuran bitmap melebihi batas 5 MB"))
            return future
        }
        val job = scope.launch {
            try {
                val bmp = runCatching { decodeScaledBitmap(data, maxDim = 512) }.getOrNull()
                if (bmp != null) future.set(bmp) else future.setException(IOException("Gagal decode bitmap"))
            } finally {
                if (!future.isDone) future.cancel(false)
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, java.util.concurrent.Executor { it.run() })
        return future
    }

    private val diskCoverDir: java.io.File by lazy {
        java.io.File(context.cacheDir, "hyperisland_covers").apply { mkdirs() }
    }

    private fun diskCacheFileFor(key: String): java.io.File {
        val hex = key.hashCode().toUInt().toString(16) + "_" + key.length
        return java.io.File(diskCoverDir, "cov_$hex.jpg")
    }

    private fun readFileCapped(file: java.io.File): ByteArray? {
        if (!file.exists() || !file.isFile) return null
        val len = file.length()
        if (len <= 0L || len > MAX_ARTWORK_BITMAP_BYTES.toLong()) return null
        return file.inputStream().use { readBytesCapped(it, MAX_ARTWORK_BITMAP_BYTES) }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = uri.toString()
        cache.get(key)?.takeIf { !it.isRecycled }?.let { cached ->
            return Futures.immediateFuture(cached)
        }
        val future = SettableFuture.create<Bitmap>()
        val job = scope.launch {
            try {
                val bmp = runSuspendCatching {
                    when (uri.scheme?.lowercase()) {
                        "http", "https" -> {
                            val diskFile = diskCacheFileFor(key)
                            val fromNet = runSuspendCatching {
                                val req = okhttp3.Request.Builder().url(key).get().build()
                                okHttpClient.newCall(req).awaitResponse().use { resp ->
                                    if (!resp.isSuccessful) return@use null
                                    val body = resp.body ?: return@use null
                                    val declaredLen = body.contentLength()
                                    if (declaredLen > MAX_ARTWORK_BITMAP_BYTES.toLong()) return@use null
                                    val bytes = body.byteStream().use { readBytesCapped(it, MAX_ARTWORK_BITMAP_BYTES) }
                                        ?: return@use null
                                    decodeScaledBitmap(bytes, maxDim = 512)?.also { decoded ->
                                        runCatching {
                                            val tmp = java.io.File(diskCoverDir, "${diskFile.name}.${System.nanoTime()}.tmp")
                                            try {
                                                java.io.FileOutputStream(tmp).use { fos ->
                                                    decoded.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                                                }
                                                if (!tmp.renameTo(diskFile)) {
                                                    tmp.copyTo(diskFile, overwrite = true)
                                                }
                                            } finally {
                                                if (tmp.exists()) runCatching { tmp.delete() }
                                            }
                                        }
                                    }
                                }
                            }.getOrNull()
                            fromNet ?: readFileCapped(diskFile)?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        "file" -> uri.path?.let { p ->
                            readFileCapped(java.io.File(p))?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        null, "" -> {
                            // Path file lokal/offline langsung tanpa skema file:// (mis. /data/user/0/.../cover.jpg)
                            readFileCapped(java.io.File(key))?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        "content" -> {
                            val direct = runCatching {
                                context.contentResolver.openInputStream(uri)?.use { ins ->
                                    readBytesCapped(ins, MAX_ARTWORK_BITMAP_BYTES)?.let { bytes ->
                                        decodeScaledBitmap(bytes, maxDim = 512)
                                    }
                                }
                            }.getOrNull()
                            val thumb = direct ?: if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                runCatching {
                                    context.contentResolver.loadThumbnail(uri, android.util.Size(512, 512), null)
                                }.getOrNull()
                            } else {
                                null
                            }
                            thumb ?: runCatching {
                                val retriever = android.media.MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(context, uri)
                                    retriever.embeddedPicture
                                        ?.takeIf { it.size <= MAX_ARTWORK_BITMAP_BYTES }
                                        ?.let { pic -> decodeScaledBitmap(pic, maxDim = 512) }
                                } finally {
                                    runCatching { retriever.release() }
                                }
                            }.getOrNull()
                        }
                        else -> null
                    }
                }.getOrNull()

                if (bmp != null) {
                    cache.put(key, bmp)
                    hadRecentFailure = false
                    future.set(bmp)
                } else {
                    hadRecentFailure = true
                    future.setException(IOException("Gagal memuat sampul HyperIsland: $key"))
                }
            } finally {
                if (!future.isDone) future.cancel(false)
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, java.util.concurrent.Executor { it.run() })
        return future
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxDim * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}

/**
 * Pembungkus DefaultMediaNotificationProvider agar notifikasi MediaStyle tetap diklasifikasi
 * CATEGORY_TRANSPORT + VISIBILITY_PUBLIC + ONGOING saat buffering/menghubungkan ulang,
 * menjaga Xiaomi HyperIsland, Samsung Now Bar, OnePlus Fluid Cloud & Live Updates tetap hidup.
 */
@OptIn(UnstableApi::class)
private class MupaIslandMediaNotificationProvider(
    private val delegate: DefaultMediaNotificationProvider,
    private val shouldKeepIslandAlive: () -> Boolean,
) : MediaNotification.Provider {
    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val base = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            onNotificationChangedCallback,
        )
        val p = mediaSession.player
        val keepAlive = shouldKeepIslandAlive() ||
            p.isPlaying ||
            p.playWhenReady ||
            p.playbackState == Player.STATE_BUFFERING
        base.notification.apply {
            visibility = Notification.VISIBILITY_PUBLIC
            category = Notification.CATEGORY_TRANSPORT
            if (keepAlive) {
                flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
            }
        }
        return base
    }

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)
}

/**
 * Layanan pemutaran latar belakang Mupa berbasis Media3 MediaLibraryService + ExoPlayer.
 * - Menggunakan ic_notification dari PlaybackServiceConfig untuk notifikasi pemutar & HyperIsland/Island OEM.
 * - Tahan putus koneksi singkat (8x load retry + auto-reconnect NetworkCallback langsung di Service).
 * - Mendukung pemutaran streaming via ProviderRegistry (resolusi lazy + cache)
 *   dan pemutaran file lokal Android via content:// URI (Scoped Storage).
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class MupaPlaybackService : MediaLibraryService() {

    @Inject
    lateinit var providerRegistry: ProviderRegistry

    @Inject
    lateinit var audioCache: MupaAudioCache

    @Inject
    lateinit var serviceConfig: PlaybackServiceConfig

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var customAudioProcessors: List<@JvmSuppressWildcards AudioProcessor>

    private var player: ExoPlayer? = null
    private var streamingHttpClient: OkHttpClient? = null
    private var resilientBitmapLoader: MupaResilientBitmapLoader? = null
    private var crossfadeEngine: MupaCrossfadeEngine? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // State pemulihan koneksi & penjaga HyperIsland / Island saat jaringan putus sebentar
    @Volatile
    private var awaitingNetworkRecovery: Boolean = false
    private var recoveryMediaIndex: Int = C.INDEX_UNSET
    private var recoveryMediaId: String? = null
    private var recoveryPositionMs: Long = 0L
    private var lastKnownPositionMs: Long = 0L
    private var serviceRetryAttempts: Int = 0
    private var registeredNetworkCallback: ConnectivityManager.NetworkCallback? = null

    // Anti-Hang Stall Watchdog v2 (v4.8.0):
    // 1. Mendeteksi STATE_BUFFERING macet >= 4.5 dtk tanpa progres buffer.
    // 2. Mendeteksi STATE_READY && playWhenReady dengan currentPosition beku >= 5.5 dtk.
    // 3. Wajib memanggil p.stop() sebelum seekTo/prepare/play (karena prepare() di Media3 NO-OP saat buffering!)
    //    + evict cache parsial korup + rotasi profil InnerTube + evict pool soket mati!
    private val forceRefreshTrackIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val evictCacheBeforeResumeTrackIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val activeStreamRequestsByCacheKey = java.util.concurrent.ConcurrentHashMap<String, StreamLookupRequest>()
    private var stallTrackId: String? = null
    private var stallLastBufferedMs: Long = -1L
    private var stallLastPositionMs: Long = -1L
    private var stallSinceElapsedMs: Long = 0L
    private var stallRescuesForCurrentTrack: Int = 0
    @Volatile
    private var stallRescueInFlight: Boolean = false

    private val stallWatchdogRunnable = object : Runnable {
        override fun run() {
            val active = mediaLibrarySession?.player ?: player ?: return
            val state = active.playbackState
            // v6.3.1 Hotfix Audio Focus: JANGAN pernah menganggap pause sementara dari TikTok/IG/YouTube
            // (TRANSIENT_AUDIO_FOCUS_LOSS) sebagai stall — mencegah watchdog merebut balik AudioFocus!
            val isAudioFocusSuppressed = active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            val isMonitoredState = active.playWhenReady &&
                !isAudioFocusSuppressed &&
                (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
            if (!isMonitoredState) {
                stallSinceElapsedMs = 0L
                return
            }
            val currentItem = active.currentMediaItem
            val scheme = currentItem?.localConfiguration?.uri?.scheme?.lowercase()
            val isStreamingItem = scheme == STREAM_SCHEME || scheme == "http" || scheme == "https"
            if (!isStreamingItem) {
                stallSinceElapsedMs = 0L
                return
            }

            val mediaId = currentItem?.mediaId
            val now = android.os.SystemClock.elapsedRealtime()
            val curPos = active.currentPosition.coerceAtLeast(0L)
            val bufPos = active.bufferedPosition.coerceAtLeast(0L)
            if (curPos > 0L) lastKnownPositionMs = curPos

            val thresholdMs = if (state == Player.STATE_BUFFERING) {
                if (MupaMediaSessionBridge.isAppForeground) STALL_RESCUE_THRESHOLD_MS else BACKGROUND_STALL_RESCUE_THRESHOLD_MS
            } else {
                READY_FREEZE_THRESHOLD_MS
            }

            val madeProgress = when {
                mediaId != stallTrackId -> {
                    stallTrackId = mediaId
                    stallLastBufferedMs = bufPos
                    stallLastPositionMs = curPos
                    stallSinceElapsedMs = now
                    stallRescuesForCurrentTrack = 0
                    true
                }
                state == Player.STATE_READY && curPos > stallLastPositionMs + 150L -> {
                    stallLastPositionMs = curPos
                    stallLastBufferedMs = bufPos
                    stallSinceElapsedMs = now
                    true
                }
                state == Player.STATE_BUFFERING && bufPos > stallLastBufferedMs + 400L -> {
                    stallLastBufferedMs = bufPos
                    stallLastPositionMs = curPos
                    stallSinceElapsedMs = now
                    true
                }
                else -> false
            }

            if (!madeProgress &&
                !stallRescueInFlight &&
                stallSinceElapsedMs > 0L &&
                now - stallSinceElapsedMs >= thresholdMs &&
                isDeviceNetworkAvailable() &&
                stallRescuesForCurrentTrack < MAX_STALL_RESCUES_PER_TRACK
            ) {
                // v5.4.0 + v6.2.0 Smart Stall Recovery:
                // - Bila Cronet QUIC aktif saat macet, langsung aktifkan QUIC Guard (pindah ke OkHttp TCP 5 mnt)!
                // - Bila buffer 0 (edge CDN diam/blackhole), langsung invalidasi URL stream lama di percobaan #1 agar tidak mengulang edge mati!
                stallRescueInFlight = true
                stallRescuesForCurrentTrack += 1
                val isHardRescue = stallRescuesForCurrentTrack >= 2
                val isZeroBufferStall = bufPos <= curPos + 250L
                stallSinceElapsedMs = now
                MupaHyperEngineConfig.recordStallRescue()
                if (MupaCronetEngineHolder.isQuicReady) {
                    MupaCronetEngineHolder.recordCronetFailure("stall_watchdog")
                }
                val idx = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
                val resumePos = maxOf(curPos, lastKnownPositionMs)
                if ((isHardRescue || isZeroBufferStall) && !mediaId.isNullOrBlank()) {
                    forceRefreshTrackIds.add(mediaId)
                }
                serviceScope.launch {
                    try {
                        if (isZeroBufferStall && !isHardRescue && !mediaId.isNullOrBlank()) {
                            runCatching { providerRegistry.invalidateCachedStream(mediaId) }
                            runCatching { MupaMediaSessionBridge.onRotateStreamProfile?.invoke() }
                        }
                        if (isHardRescue) {
                            runCatching { MupaMediaSessionBridge.onClearDnsCache?.invoke() }
                            runCatching { MupaMediaSessionBridge.onRotateStreamProfile?.invoke() }
                            runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                            runCatching { okHttpClient.connectionPool.evictAll() }
                            if (!mediaId.isNullOrBlank()) {
                                runCatching { audioCache.evictTrack(mediaId) }
                                runCatching { providerRegistry.invalidateCachedStream(mediaId) }
                            }
                        }
                    } finally {
                        mainHandler.post {
                            stallRescueInFlight = false
                            val p = mediaLibrarySession?.player ?: player ?: return@post
                            // v6.3.1 Hotfix Audio Focus: batalkan rescue jika user/app lain (TikTok/YouTube) sudah menjeda atau mengambil AudioFocus
                            if (!p.playWhenReady || p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                                stallSinceElapsedMs = 0L
                                return@post
                            }
                            if (p.currentMediaItem?.mediaId != mediaId) return@post
                            if (p.playbackState == Player.STATE_READY && p.isPlaying && p.currentPosition > curPos + 200L) {
                                return@post
                            }
                            val resolvedIdx = if (!mediaId.isNullOrBlank()) {
                                (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == mediaId } ?: -1
                            } else {
                                idx
                            }
                            if (resolvedIdx in 0 until p.mediaItemCount) {
                                // WAJIB p.stop() dulu! Tanpa stop(), prepare() di Media3 adalah NO-OP saat buffering!
                                p.stop()
                                p.seekTo(resolvedIdx, resumePos)
                                p.prepare()
                                p.play()
                            }
                        }
                    }
                }
            }
            mainHandler.postDelayed(this, STALL_POLL_INTERVAL_MS)
        }
    }

    private fun startStallWatchdog() {
        mainHandler.removeCallbacks(stallWatchdogRunnable)
        mainHandler.postDelayed(stallWatchdogRunnable, STALL_POLL_INTERVAL_MS)
    }

    private fun stopStallWatchdog() {
        mainHandler.removeCallbacks(stallWatchdogRunnable)
        stallSinceElapsedMs = 0L
    }

    private val pendingRecoveryRunnable = Runnable {
        performServiceNetworkResume()
    }

    private val serviceRecoveryListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val active = mediaLibrarySession?.player ?: player ?: return
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            if (playbackState == Player.STATE_READY) {
                awaitingNetworkRecovery = false
                serviceRetryAttempts = 0
                stallRescuesForCurrentTrack = 0
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                val pos = active.currentPosition
                if (pos > 0L) lastKnownPositionMs = pos
                if (active.playWhenReady) startStallWatchdog() else stopStallWatchdog()
            } else if (playbackState == Player.STATE_BUFFERING) {
                val pos = active.currentPosition
                if (pos > 0L) lastKnownPositionMs = pos
                if (active.playWhenReady) startStallWatchdog()
            } else {
                stopStallWatchdog()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val active = mediaLibrarySession?.player ?: player
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            // v6.3.1 Hotfix Audio Focus: saat dijeda oleh user, AUDIO_FOCUS_LOSS (TikTok/YouTube/IG),
            // atau AUDIO_BECOMING_NOISY (headset dicabut), segera hentikan auto-resume & stall watchdog!
            if (!playWhenReady) {
                awaitingNetworkRecovery = false
                serviceRetryAttempts = 0
                stopStallWatchdog()
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
            } else {
                val suppressed = active?.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (!suppressed && (active?.playbackState == Player.STATE_BUFFERING || active?.playbackState == Player.STATE_READY)) {
                    startStallWatchdog()
                }
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            val active = mediaLibrarySession?.player ?: player
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                // App lain memegang AudioFocus sementara (mis. TikTok/Reels/Telepon): hentikan watchdog & auto-resume!
                awaitingNetworkRecovery = false
                serviceRetryAttempts = 0
                stopStallWatchdog()
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
            } else if (active?.playWhenReady == true &&
                (active.playbackState == Player.STATE_BUFFERING || active.playbackState == Player.STATE_READY)
            ) {
                startStallWatchdog()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val active = mediaLibrarySession?.player ?: player
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            lastKnownPositionMs = 0L
            stallTrackId = mediaItem?.mediaId
            stallLastBufferedMs = -1L
            stallSinceElapsedMs = 0L
            stallRescuesForCurrentTrack = 0
            if (mediaItem?.mediaId != recoveryMediaId) {
                awaitingNetworkRecovery = false
                serviceRetryAttempts = 0
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val active = mediaLibrarySession?.player ?: player ?: return
            val currentItem = active.currentMediaItem ?: return
            val scheme = currentItem.localConfiguration?.uri?.scheme?.lowercase()
            val isStreamingItem = scheme == STREAM_SCHEME || scheme == "http" || scheme == "https"
            if (!isStreamingItem || !isRecoverableNetworkError(error)) {
                return
            }

            recoveryMediaIndex = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
            recoveryMediaId = currentItem.mediaId
            val currentPos = active.currentPosition.coerceAtLeast(0L)
            recoveryPositionMs = maxOf(currentPos, lastKnownPositionMs)
            // v8.1.1: hanya aktifkan auto-resume jaringan bila pengguna memang ingin memutar (playWhenReady)
            awaitingNetworkRecovery = active.playWhenReady

            // Bila server CDN menolak HTTP 403/410 atau chunk MP4/M4A di cache korup (Skipping atom > 2GB),
            // bersihkan cache audio lagu ini & paksa InnerTube ambil URL stream segar!
            val httpErr = generateSequence(error.cause) { it.cause }
                .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()
            val isForbiddenOrExpired = httpErr != null && (httpErr.responseCode == 403 || httpErr.responseCode == 410 || httpErr.responseCode == 416)
            val isContainerParseError = error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
            val shouldEvictCache = isContainerParseError || isForbiddenOrExpired || serviceRetryAttempts >= 1
            if (isForbiddenOrExpired) {
                runCatching { MupaMediaSessionBridge.onStreamForbidden?.invoke() }
            } else {
                if (MupaCronetEngineHolder.isQuicReady) {
                    MupaCronetEngineHolder.recordCronetFailure("player_error_${error.errorCode}")
                }
                if (serviceRetryAttempts >= 1) {
                    runCatching { MupaMediaSessionBridge.onRotateStreamProfile?.invoke() }
                }
            }
            if (shouldEvictCache) {
                evictCacheBeforeResumeTrackIds.add(currentItem.mediaId)
                forceRefreshTrackIds.add(currentItem.mediaId)
                runCatching { providerRegistry.invalidateCachedStream(currentItem.mediaId) }
            }

            // Pertahankan foreground service & HyperIsland hanya saat diizinkan (anti ForegroundServiceStartNotAllowedException)
            mediaLibrarySession?.let { session ->
                val allowFg = MupaMediaSessionBridge.isAppForeground || active.isPlaying
                runCatching { onUpdateNotification(session, /* startInForegroundRequired = */ allowFg) }
            }

            if (isDeviceNetworkAvailable()) {
                scheduleServiceRetryIfEligible(fastFirstRetry = isForbiddenOrExpired || isContainerParseError)
            }
        }
    }

    private fun isRecoverableNetworkError(error: PlaybackException): Boolean {
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> false
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED -> serviceRetryAttempts < 2
            else -> true
        }
    }

    private fun isDeviceNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun scheduleServiceRetryIfEligible(fastFirstRetry: Boolean = false) {
        if (!awaitingNetworkRecovery) return
        if (serviceRetryAttempts >= MAX_SERVICE_RETRY_ATTEMPTS) return
        serviceRetryAttempts += 1
        val delayMs = when (serviceRetryAttempts) {
            1 -> if (fastFirstRetry) 300L else 800L
            2 -> 1_600L
            3 -> 3_200L
            4 -> 5_500L
            else -> 8_500L
        }
        mainHandler.removeCallbacks(pendingRecoveryRunnable)
        mainHandler.postDelayed(pendingRecoveryRunnable, delayMs)
    }

    private fun performServiceNetworkResume() {
        if (!awaitingNetworkRecovery) return
        if (!isDeviceNetworkAvailable()) return
        val active = mediaLibrarySession?.player ?: player ?: return
        val targetMediaId = recoveryMediaId ?: active.currentMediaItem?.mediaId
        val targetIdx = recoveryMediaIndex.takeIf { it in 0 until active.mediaItemCount }
            ?: active.currentMediaItemIndex.takeIf { it in 0 until active.mediaItemCount }
            ?: return
        val targetPos = recoveryPositionMs.coerceAtLeast(0L)

        // Invalidate URL stream lama + bersihkan pool soket streaming sebelum prepare ulang
        serviceScope.launch {
            runCatching { streamingHttpClient?.connectionPool?.evictAll() }
            if (!targetMediaId.isNullOrBlank()) {
                if (evictCacheBeforeResumeTrackIds.remove(targetMediaId)) {
                    runCatching { audioCache.evictTrack(targetMediaId) }
                }
                runCatching { providerRegistry.invalidateCachedStream(targetMediaId) }
            }
            mainHandler.post {
                val p = mediaLibrarySession?.player ?: player ?: return@post
                if (!awaitingNetworkRecovery) return@post
                if (p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    awaitingNetworkRecovery = false
                    return@post
                }
                val resolvedIdx = if (!targetMediaId.isNullOrBlank()) {
                    (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == targetMediaId } ?: -1
                } else {
                    targetIdx
                }
                if (resolvedIdx !in 0 until p.mediaItemCount) {
                    awaitingNetworkRecovery = false
                    return@post
                }
                if (p.playbackState == Player.STATE_READY && p.isPlaying) {
                    awaitingNetworkRecovery = false
                    serviceRetryAttempts = 0
                    return@post
                }
                p.stop()
                p.seekTo(resolvedIdx, targetPos)
                p.prepare()
                if (p.playWhenReady) p.play()
                mediaLibrarySession?.let { session ->
                    val allowFg = MupaMediaSessionBridge.isAppForeground || p.isPlaying
                    runCatching { onUpdateNotification(session, /* startInForegroundRequired = */ allowFg) }
                }
            }
        }
    }

    private fun registerServiceNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var lastNetHandle: Long = -1L
            private var wasValidated: Boolean = true

            override fun onAvailable(network: Network) {
                val handle = network.networkHandle
                if (lastNetHandle != -1L && lastNetHandle != handle) {
                    MupaCronetEngineHolder.resetCronetCircuitBreaker()
                    evictSocketsAndResetStreams(clearStreamUrls = true)
                } else {
                    runCatching { providerRegistry.resetCircuitBreakers() }
                }
                lastNetHandle = handle
                notifyNetworkRestored()
            }

            override fun onLost(network: Network) {
                wasValidated = false
                MupaMediaSessionBridge.onServiceNetworkLost?.invoke()
                evictSocketsAndResetStreams(clearStreamUrls = false)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                val isValidated = hasInternet && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                if (isValidated && !wasValidated) {
                    // Wi-Fi/seluler baru saja pulih dari kedip/blackhole tanpa ganti SSID -> buang semua soket zombie!
                    evictSocketsAndResetStreams(clearStreamUrls = false)
                    mainHandler.post { stallRescuesForCurrentTrack = 0 }
                }
                wasValidated = isValidated
                if (hasInternet) {
                    runCatching { providerRegistry.resetCircuitBreakers() }
                    notifyNetworkRestored()
                }
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: android.net.LinkProperties) {
                val handle = network.networkHandle
                if (lastNetHandle != -1L && lastNetHandle != handle) {
                    lastNetHandle = handle
                    evictSocketsAndResetStreams(clearStreamUrls = true)
                    notifyNetworkRestored()
                }
            }

            private fun evictSocketsAndResetStreams(clearStreamUrls: Boolean) {
                serviceScope.launch {
                    runCatching { MupaMediaSessionBridge.onClearDnsCache?.invoke() }
                    if (clearStreamUrls) runCatching { providerRegistry.clearCachedStreams() }
                    runCatching { providerRegistry.resetCircuitBreakers() }
                    runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                    runCatching { okHttpClient.connectionPool.evictAll() }
                }
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            registeredNetworkCallback = callback
        }
    }

    private fun unregisterServiceNetworkCallback() {
        val cb = registeredNetworkCallback ?: return
        registeredNetworkCallback = null
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun notifyNetworkRestored() {
        mainHandler.post {
            val active = mediaLibrarySession?.player ?: player
            val stuckWithError = active != null &&
                active.playerError != null &&
                active.currentMediaItem != null &&
                active.playWhenReady
            if (awaitingNetworkRecovery || stuckWithError) {
                if (!awaitingNetworkRecovery && active != null) {
                    awaitingNetworkRecovery = true
                    recoveryMediaIndex = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
                    recoveryMediaId = active.currentMediaItem?.mediaId
                    recoveryPositionMs = maxOf(active.currentPosition.coerceAtLeast(0L), lastKnownPositionMs)
                }
                serviceRetryAttempts = 0
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                // Tunggu 450ms agar DNS & rute Wi-Fi/5G stabil sebelum menyambung ulang
                mainHandler.postDelayed(pendingRecoveryRunnable, 450L)
            }
            // v2.8 HyperIsland Artwork Fix: bila sampul sempat gagal saat internet mati (jadi logo "M"),
            // paksa refresh notifikasi/HyperIsland otomatis begitu internet pulih!
            if (resilientBitmapLoader?.hadRecentFailure == true) {
                resilientBitmapLoader?.clearFailureFlag()
                mainHandler.postDelayed({
                    mediaLibrarySession?.let { session ->
                        runCatching {
                            refreshSessionCustomLayout()
                            onUpdateNotification(session, /* startInForegroundRequired = */ false)
                        }
                    }
                }, 650L)
            }
        }
    }

    private fun ensureMediaNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Pemutar Musik Mupa",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Kontrol pemutaran, layar kunci, HyperIsland & notifikasi pulau dinamis"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        nm.createNotificationChannel(channel)
    }

    private val sessionCallback = object : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val baseResult = super.onConnect(session, controller)
            val sessionCommands = baseResult.availableSessionCommands.buildUpon()
                .add(COMMAND_TOGGLE_FAVORITE)
                .add(COMMAND_TOGGLE_SHUFFLE)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(baseResult.availablePlayerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TOGGLE_FAVORITE -> {
                    mainHandler.post {
                        MupaMediaSessionBridge.dispatchToggleFavorite()
                        refreshSessionCustomLayout()
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_TOGGLE_SHUFFLE -> {
                    mainHandler.post {
                        MupaMediaSessionBridge.dispatchToggleShuffle()
                        refreshSessionCustomLayout()
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    private fun buildSessionActivityPendingIntent(): PendingIntent? {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        } ?: return null
        return PendingIntent.getActivity(
            this,
            SESSION_ACTIVITY_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildCustomLayoutButtons(): List<CommandButton> {
        val isFav = MupaMediaSessionBridge.isCurrentFavorite
        val isShuf = MupaMediaSessionBridge.isShuffleEnabled
        val favoriteBtn = CommandButton.Builder()
            .setDisplayName(if (isFav) "Hapus Favorit" else "Favorit")
            .setIconResId(if (isFav) serviceConfig.favoriteOnIconRes else serviceConfig.favoriteOffIconRes)
            .setSessionCommand(COMMAND_TOGGLE_FAVORITE)
            .setEnabled(true)
            .build()
        val shuffleBtn = CommandButton.Builder()
            .setDisplayName(if (isShuf) "Matikan Acak" else "Acak")
            .setIconResId(if (isShuf) serviceConfig.shuffleOnIconRes else serviceConfig.shuffleOffIconRes)
            .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
            .setEnabled(true)
            .build()
        return listOf(favoriteBtn, shuffleBtn)
    }

    private fun refreshSessionCustomLayout() {
        val session = mediaLibrarySession ?: return
        val buttons = buildCustomLayoutButtons()
        if (Looper.myLooper() == Looper.getMainLooper()) {
            session.setCustomLayout(buttons)
        } else {
            mainHandler.post { mediaLibrarySession?.setCustomLayout(buttons) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureMediaNotificationChannel()
        registerServiceNetworkCallback()
        // Android 12-16 (HyperOS OS3): tangkap penolakan startForegroundService() dari latar belakang agar tidak pernah crash!
        setListener(
            object : Listener {
                override fun onForegroundServiceStartNotAllowedException() {
                    // Layanan tetap aman berjalan tanpa memicu FATAL EXCEPTION di Main Looper.
                }
            },
        )
        // Muat Kecepatan & Nada Studio persisten sejak milidetik ke-0 agar dek awal & standby selalu sinkron
        runCatching {
            val audioPrefs = getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)
            val savedSpeed = audioPrefs.getFloat("playback_speed", 1.0f).coerceIn(0.50f, 2.0f)
            val savedPitch = audioPrefs.getFloat("playback_pitch", 1.0f).coerceIn(0.75f, 1.25f)
            MupaCrossfadeConfig.setUserPlaybackParameters(savedSpeed, savedPitch)
        }

        val baseNotificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NOTIFICATION_CHANNEL_ID)
            .build().apply {
                setSmallIcon(serviceConfig.notificationSmallIconRes)
            }
        setMediaNotificationProvider(
            MupaIslandMediaNotificationProvider(
                delegate = baseNotificationProvider,
                shouldKeepIslandAlive = { awaitingNetworkRecovery },
            ),
        )

        // v5.4.0: Inisialisasi async Google Play Services Cronet (HTTP/3 QUIC) tanpa block cold-start
        MupaCronetEngineHolder.ensureInitializedAsync(this)

        val loadControl = MupaAdaptiveLoadControl()

        // v4.0.0 + v5.4.0 NetFix: Dispatcher & pool terisolasi khusus streaming audio (HTTP/2 + HTTP/1.1;
        // Cronet HTTP/3 QUIC otomatis mengambil alih begitu GMS Cronet siap!)
        val streamingDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 8
        }
        // v6.2.0 IPv4-First Smart DNS (anti-hang IPv6 broken pada ISP/seluler dual-stack, tetap simpan IPv6 sebagai fallback!)
        val ipv4PreferredDns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val all = okhttp3.Dns.SYSTEM.lookup(hostname)
                val v4 = all.filterIsInstance<java.net.Inet4Address>()
                val v6 = all.filter { it !is java.net.Inet4Address }
                return if (v4.isNotEmpty() && v6.isNotEmpty()) v4 + v6 else all
            }
        }
        val streamingOkHttp = okHttpClient.newBuilder()
            .dispatcher(streamingDispatcher)
            .dns(ipv4PreferredDns)
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .connectionPool(okhttp3.ConnectionPool(10, 45, TimeUnit.SECONDS))
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val resp = chain.proceed(chain.request())
                if (resp.isSuccessful) {
                    val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                    if (ct.startsWith("text/") || ct.startsWith("application/json")) {
                        resp.close()
                        throw IOException("Server CDN mengembalikan respons non-audio ($ct)")
                    }
                }
                resp
            }
            .build()
        streamingHttpClient = streamingOkHttp
        val okHttpUpstreamFactory = OkHttpDataSource.Factory(streamingOkHttp)
        val hybridHttpFactory = MupaCronetEngineHolder.HybridFactory(
            okHttpFallbackFactory = okHttpUpstreamFactory,
            shouldBypassCronet = { MupaMediaSessionBridge.isCellularFailoverActiveProvider?.invoke() == true },
        )
        // v4.8.0 + v5.5.0 + v6.2.0 Anti-Throttle + Hot 403 Renewal + Seamless Cronet->OkHttp Mid-Stream Fallback:
        // pecah stream googlevideo.com per 1 MB Range chunk, baca `clen`, perbarui URL 403/410 di tempat,
        // dan jika Cronet QUIC gagal di tengah lagu langsung alihkan ke OkHttp TCP di byte yang sama!
        val upstreamFactory = MupaChunkedRangeDataSource.Factory(
            upstreamFactory = hybridHttpFactory,
            fallbackUpstreamFactory = okHttpUpstreamFactory,
            onTransientUpstreamError = { io ->
                if (MupaCronetEngineHolder.isQuicReady) {
                    MupaCronetEngineHolder.recordCronetFailure(io.javaClass.simpleName)
                }
            },
            onRefreshExpiredUrl = { expiredSpec ->
                val key = expiredSpec.key
                val lookupReq = if (!key.isNullOrBlank()) activeStreamRequestsByCacheKey[key] else null
                if (lookupReq == null) {
                    null
                } else {
                    MupaMediaSessionBridge.onStreamForbidden?.invoke()
                    val refreshed = runCatching {
                        runBlocking(Dispatchers.IO) {
                            withTimeout(10_000L) {
                                providerRegistry.resolve(lookupReq, forceRefresh = true)
                            }
                        }.getOrNull()
                    }.getOrNull()
                    refreshed?.let { out ->
                        expiredSpec.buildUpon()
                            .setUri(Uri.parse(out.stream.url))
                            .setHttpRequestHeaders(out.stream.headers)
                            .build()
                    }
                }
            },
        )
        val cacheFactory = CacheDataSource.Factory()
            .setCache(audioCache.simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

        val defaultFactory = DefaultDataSource.Factory(this, cacheFactory)
        val resolvingFactory = ResolvingDataSource.Factory(defaultFactory) { dataSpec ->
            resolveDataSpec(dataSpec)
        }
        val resilientErrorPolicy = MupaResilientLoadErrorPolicy()

        val renderersFactory = MupaAudioRenderersFactory(
            context = this,
            forceFloatOutput = MupaHyperEngineConfig.losslessFlacEnabled,
            audioProcessors = customAudioProcessors.toTypedArray(),
        )

        // v5.5.0: Index seeking MP3 VBR/CBR akurat (Gramophone) + Hardware Audio Offload adaptif dengan gapless guard
        val extractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setMp3ExtractorFlags(androidx.media3.extractor.mp3.Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING)

        val trackSelector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(this).apply {
            setParameters(
                buildUponParameters()
                    .setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true)
                    // v6.0.2 CRITICAL Fix: Matikan Hardware Audio Offload karena pipeline DSP kustom Mupa
                    // (EQ 5-Band, Sub-Bass, Volume Boost, Super Crossfade Filter, ReplayGain, LyricsAutoSync)
                    // akan di-bypass diam-diam oleh Media3 DefaultAudioSink jika OUTPUT_MODE_OFFLOAD aktif!
                    .setAudioOffloadPreferences(
                        androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(
                                androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED,
                            )
                            .build(),
                    ),
            )
        }

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(resolvingFactory, extractorsFactory)
                    .setLoadErrorHandlingPolicy(resilientErrorPolicy),
            )
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // v4.9.0 Battery Diet: bangunkan loop ExoPlayer berdasarkan kebutuhan buffer (bukan polling 10ms)
            .experimentalSetDynamicSchedulingEnabled(true)
            // v2.4 Adaptive WakeMode: mulai di WAKE_MODE_NONE, naik otomatis ke NETWORK/LOCAL hanya saat memutar
            .setWakeMode(C.WAKE_MODE_NONE)
            .build()

        exoPlayer.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
        exoPlayer.addListener(serviceRecoveryListener)
        val primaryMixDspForRg = customAudioProcessors.filterIsInstance<MupaMixDspProcessor>().firstOrNull()
        val statsAnalyticsListener = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
                override fun onAudioInputFormatChanged(
                    eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                    format: androidx.media3.common.Format,
                    decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                ) {
                    val activeP = mediaLibrarySession?.player ?: player ?: exoPlayer
                    val activeMix = crossfadeEngine?.currentActiveMixDsp() ?: primaryMixDspForRg
                    val cur = MupaMediaSessionBridge.latestAudioStats
                    MupaMediaSessionBridge.latestAudioStats = cur.copy(
                        mediaId = activeP.currentMediaItem?.mediaId.orEmpty(),
                        mimeType = format.sampleMimeType ?: format.containerMimeType.orEmpty(),
                        codecs = format.codecs.orEmpty(),
                        bitrateBps = if (format.bitrate > 0) format.bitrate else format.averageBitrate,
                        sampleRateHz = format.sampleRate,
                        channelCount = format.channelCount,
                        pcmEncoding = format.pcmEncoding,
                    )
                    // v5.5.0 ReplayGain 2.0 & Opus R128 Auto Album/Track (Pure Kotlin)
                    val rgTags = MupaReplayGainParser.parseFromFormat(format)
                    if (!rgTags.isEmpty) {
                        val idx = activeP.currentMediaItemIndex
                        val curAlbum = activeP.currentMediaItem?.mediaMetadata?.albumTitle?.toString()?.trim().orEmpty()
                        val prevAlbum = if (idx > 0 && idx - 1 < activeP.mediaItemCount) activeP.getMediaItemAt(idx - 1).mediaMetadata.albumTitle?.toString()?.trim().orEmpty() else ""
                        val nextAlbum = if (idx >= 0 && idx + 1 < activeP.mediaItemCount) activeP.getMediaItemAt(idx + 1).mediaMetadata.albumTitle?.toString()?.trim().orEmpty() else ""
                        val preferAlbum = curAlbum.isNotEmpty() && (curAlbum.equals(prevAlbum, true) || curAlbum.equals(nextAlbum, true))
                        val rgLinear = MupaReplayGainParser.calculateSafeLinearGain(rgTags, preferAlbumMode = preferAlbum)
                        activeMix?.setReplayGainLinear(rgLinear)
                        val usedDb = if (preferAlbum && rgTags.albumGainDb != null) rgTags.albumGainDb else rgTags.trackGainDb
                        val modeLabel = if (preferAlbum && rgTags.albumGainDb != null) "Album" else "Track"
                        MupaMediaSessionBridge.latestReplayGainLabel = if (usedDb != null) {
                            String.format(java.util.Locale.US, "%+.1f dB · %s", usedDb, modeLabel)
                        } else {
                            "Netral (0 dB)"
                        }
                    } else {
                        activeMix?.setReplayGainLinear(1f)
                        MupaMediaSessionBridge.latestReplayGainLabel = "Netral (0 dB)"
                    }
                }

                override fun onAudioDecoderInitialized(
                    eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                    decoderName: String,
                    initializedTimestampMs: Long,
                    initializationDurationMs: Long,
                ) {
                    val activeP = mediaLibrarySession?.player ?: player ?: exoPlayer
                    val cur = MupaMediaSessionBridge.latestAudioStats
                    MupaMediaSessionBridge.latestAudioStats = cur.copy(
                        mediaId = activeP.currentMediaItem?.mediaId.orEmpty(),
                        decoderName = decoderName,
                    )
                }
            }
        exoPlayer.addAnalyticsListener(statsAnalyticsListener)
        player = exoPlayer
        updateAdaptiveWakeMode(exoPlayer)
        val bitmapLoader = MupaResilientBitmapLoader(this, okHttpClient, serviceScope)
        resilientBitmapLoader = bitmapLoader
        val sessionBuilder = MediaLibrarySession.Builder(
            this,
            exoPlayer,
            sessionCallback,
        )
            .setPeriodicPositionUpdateEnabled(false)
            .setBitmapLoader(bitmapLoader)
            .setCustomLayout(buildCustomLayoutButtons())
        buildSessionActivityPendingIntent()?.let { pendingIntent ->
            sessionBuilder.setSessionActivity(pendingIntent)
        }
        mediaLibrarySession = sessionBuilder.build()
        MupaMediaSessionBridge.attachSessionRefresher { refreshSessionCustomLayout() }
        val primaryMixDsp = customAudioProcessors.filterIsInstance<MupaMixDspProcessor>().firstOrNull()
        crossfadeEngine = MupaCrossfadeEngine(
            context = this,
            initialActivePlayer = exoPlayer,
            initialActiveMixDsp = primaryMixDsp,
            dataSourceFactory = resolvingFactory,
            extractorsFactory = extractorsFactory,
            forceFloatOutputProvider = { MupaHyperEngineConfig.losslessFlacEnabled },
            loadErrorHandlingPolicy = resilientErrorPolicy,
            audioProcessorsFactory = {
                val standbyMix = MupaMixDspProcessor()
                val clonedProcessors = customAudioProcessors.mapNotNull { processor ->
                    when (processor) {
                        is com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor -> processor.createSyncedClone()
                        is com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor -> processor.createSyncedClone()
                        else -> null
                    }
                }
                (clonedProcessors + standbyMix) to standbyMix
            },
            onReleaseProcessors = { clones ->
                val eqMasters = customAudioProcessors.filterIsInstance<com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor>()
                clones.filterIsInstance<com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor>().forEach { clone ->
                    eqMasters.forEach { master -> master.removeSyncedClone(clone) }
                }
                val fxMasters = customAudioProcessors.filterIsInstance<com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor>()
                clones.filterIsInstance<com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor>().forEach { clone ->
                    fxMasters.forEach { master -> master.removeSyncedClone(clone) }
                }
            },
            onActivePlayerSwapped = { newActive ->
                player?.removeListener(serviceRecoveryListener)
                player?.removeAnalyticsListener(statsAnalyticsListener)
                (player as? ExoPlayer)?.setWakeMode(C.WAKE_MODE_NONE)
                newActive.addListener(serviceRecoveryListener)
                newActive.addAnalyticsListener(statsAnalyticsListener)
                player = newActive
                updateAdaptiveWakeMode(newActive)
                mediaLibrarySession?.player = newActive
                refreshSessionCustomLayout()
            },
        ).also { it.attach() }
        MupaMediaSessionBridge.onApplyPlaybackParameters = { spd, pt ->
            val applyNow = {
                val engine = crossfadeEngine
                if (engine != null) {
                    engine.applyPlaybackParametersDirect(spd, pt)
                } else {
                    MupaCrossfadeConfig.setUserPlaybackParameters(spd, pt)
                    player?.playbackParameters = MupaCrossfadeConfig.getUserPlaybackParameters()
                }
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyNow()
            } else {
                mainHandler.post(applyNow)
            }
        }
    }

    /**
     * v2.4 Battery: Adaptif WakeLock & WifiLock sesuai jenis sumber & status pemutaran.
     * - Streaming aktif -> WAKE_MODE_NETWORK (cegah Doze memutus buffer saat layar mati)
     * - Lokal/offline aktif -> WAKE_MODE_LOCAL (radio Wi-Fi/seluler bebas tidur!)
     * - Pause/idle/selesai -> WAKE_MODE_NONE (0 WakeLock drain)
     */
    private fun updateAdaptiveWakeMode(active: ExoPlayer) {
        val state = active.playbackState
        val isActivePlayback = (active.playWhenReady || awaitingNetworkRecovery) &&
            state != Player.STATE_IDLE &&
            state != Player.STATE_ENDED
        val targetMode = if (!isActivePlayback) {
            C.WAKE_MODE_NONE
        } else {
            val scheme = active.currentMediaItem?.localConfiguration?.uri?.scheme?.lowercase()
            val isStreaming = scheme == STREAM_SCHEME || scheme == "http" || scheme == "https"
            if (isStreaming) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL
        }
        runCatching { active.setWakeMode(targetMode) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaLibrarySession

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val p = session.player
        // Hindari memaksa startForegroundService() dari latar belakang saat pemutaran tidak aktif
        // (mencegah FATAL ForegroundServiceStartNotAllowedException pada Android 12-16 / HyperOS OS3).
        val isAllowedInBg = MupaMediaSessionBridge.isAppForeground || p.isPlaying
        val keepForeground = when {
            startInForegroundRequired && (isAllowedInBg || (p.playWhenReady && p.playbackState == Player.STATE_READY)) -> true
            !isAllowedInBg -> false
            else -> awaitingNetworkRecovery || p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        }
        runCatching {
            super.onUpdateNotification(session, keepForeground)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> mainHandler.post {
                if (!MupaMediaSessionBridge.dispatchPlayPause()) {
                    val p = mediaLibrarySession?.player ?: player
                    if (p != null) {
                        if (p.isPlaying) {
                            awaitingNetworkRecovery = false
                            p.pause()
                        } else {
                            p.play()
                        }
                    }
                }
            }
            ACTION_WIDGET_NEXT -> mainHandler.post {
                if (!MupaMediaSessionBridge.dispatchSkipNext()) {
                    val p = mediaLibrarySession?.player ?: player
                    if (p != null && p.hasNextMediaItem()) {
                        p.seekToNextMediaItem()
                        p.play()
                    }
                }
            }
            ACTION_WIDGET_PREV -> mainHandler.post {
                if (!MupaMediaSessionBridge.dispatchSkipPrevious()) {
                    val p = mediaLibrarySession?.player ?: player
                    if (p != null && p.hasPreviousMediaItem()) {
                        p.seekToPreviousMediaItem()
                        p.play()
                    }
                }
            }
            ACTION_WIDGET_FAVORITE -> mainHandler.post {
                MupaMediaSessionBridge.dispatchToggleFavorite()
                refreshSessionCustomLayout()
            }
            ACTION_WIDGET_REPEAT -> mainHandler.post {
                MupaMediaSessionBridge.dispatchCycleRepeat()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaLibrarySession?.player
        if (!awaitingNetworkRecovery && (
                currentPlayer == null ||
                    !currentPlayer.playWhenReady ||
                    currentPlayer.mediaItemCount == 0 ||
                    currentPlayer.playbackState == Player.STATE_ENDED
                )
        ) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        unregisterServiceNetworkCallback()
        serviceScope.cancel()
        runCatching { player?.removeListener(serviceRecoveryListener) }
        MupaMediaSessionBridge.onApplyPlaybackParameters = null
        MupaMediaSessionBridge.attachSessionRefresher(null)
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        crossfadeEngine?.release()
        crossfadeEngine = null
        runCatching { streamingHttpClient?.connectionPool?.evictAll() }
        streamingHttpClient = null
        resilientBitmapLoader = null
        player = null
        super.onDestroy()
    }

    private fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme != STREAM_SCHEME) {
            return dataSpec
        }

        val trackId = uri.host.orEmpty().ifBlank { uri.lastPathSegment.orEmpty() }
        val title = uri.getQueryParameter("title").orEmpty()
        val artist = uri.getQueryParameter("artist").orEmpty()
        val durationMs = uri.getQueryParameter("dur")?.toLongOrNull() ?: 0L
        if (trackId.isBlank()) {
            throw IOException("TrackId streaming kosong")
        }

        // v5.8.0 Smart Offline-First: prioritaskan berkas unduhan offline atau folder lokal (0 kuota, 0ms, bebas buffering!)
        if (MupaHyperEngineConfig.preferOfflineWhenStreaming) {
            val offlineTarget = MupaMediaSessionBridge.resolveOfflineFilePath?.invoke(trackId, title, artist)
            if (!offlineTarget.isNullOrBlank()) {
                when {
                    offlineTarget.startsWith("content://") -> {
                        return dataSpec.buildUpon()
                            .setUri(Uri.parse(offlineTarget))
                            .build()
                    }
                    offlineTarget.startsWith("file://") -> {
                        val parsed = Uri.parse(offlineTarget)
                        val f = parsed.path?.let { java.io.File(it) }
                        if (f != null && f.exists() && f.length() > 1024L) {
                            return dataSpec.buildUpon()
                                .setUri(parsed)
                                .build()
                        }
                    }
                    else -> {
                        val offlineFile = java.io.File(offlineTarget)
                        if (offlineFile.exists() && offlineFile.length() > 1024L) {
                            return dataSpec.buildUpon()
                                .setUri(Uri.fromFile(offlineFile))
                                .build()
                        }
                    }
                }
            }
        }

        val shouldForceRefresh = forceRefreshTrackIds.remove(trackId)
        if (shouldForceRefresh) {
            runCatching { audioCache.evictTrack(trackId) }
        } else {
            // v5.4.0 Cache-First 0ms (setara Mochy): bila seluruh lagu sudah tersimpan utuh di SimpleCache disk,
            // langsung putar dari disk dalam 0ms TANPA memanggil InnerTube / jaringan sama sekali!
            val cachedKey = audioCache.findWholeCachedKey(trackId, dataSpec.position)
            if (cachedKey != null) {
                return dataSpec.buildUpon()
                    .setKey(cachedKey)
                    .build()
            }
        }

        val lookupRequest = StreamLookupRequest(
            trackId = trackId,
            title = title,
            artistName = artist,
            durationMs = durationMs,
            quality = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                com.xeno.mupa.streaming.api.AudioQualityPreference.LOW
            } else {
                com.xeno.mupa.streaming.api.AudioQualityPreference.HIGH
            },
        )
        val outcome = runBlocking(Dispatchers.IO) {
            withTimeout(16_000L) {
                providerRegistry.resolve(
                    lookupRequest,
                    forceRefresh = shouldForceRefresh,
                )
            }
        }.getOrElse { err ->
            throw IOException("Gagal menyelesaikan stream untuk $trackId: ${err.message}", err)
        }

        // Hanya simpan permanen ke cache disk bila berasal dari InnerTube terverifikasi;
        // hasil fallback sementara maupun FLAC besar memakai kunci sementara agar cache reguler tidak tergusur!
        val isFlacStream = outcome.providerId == "monochrome" ||
            outcome.stream.mimeType?.contains("flac", ignoreCase = true) == true
        val cacheKey = when {
            isFlacStream -> "mupa_tmp_flac_${trackId}_${System.currentTimeMillis() / 300_000L}"
            outcome.providerId == "innertube" || outcome.providerId == "cache" ->
                audioCache.buildCacheKey(trackId, outcome.stream.mimeType)
            else ->
                "mupa_tmp_${outcome.providerId}_${trackId}_${System.currentTimeMillis() / 60_000L}"
        }
        if (activeStreamRequestsByCacheKey.size > 32) {
            activeStreamRequestsByCacheKey.clear()
        }
        activeStreamRequestsByCacheKey[cacheKey] = lookupRequest

        return dataSpec.buildUpon()
            .setUri(Uri.parse(outcome.stream.url))
            .setKey(cacheKey)
            .setHttpRequestHeaders(outcome.stream.headers)
            .build()
    }

    companion object {
        const val NOTIFICATION_CHANNEL_ID = "mupa_playback_channel"
        const val STREAM_SCHEME = "mupa-stream"
        const val EXTRA_OPEN_NOW_PLAYING = "com.xeno.mupa.extra.OPEN_NOW_PLAYING"
        const val ACTION_TOGGLE_FAVORITE = "com.xeno.mupa.action.TOGGLE_FAVORITE"
        const val ACTION_TOGGLE_SHUFFLE = "com.xeno.mupa.action.TOGGLE_SHUFFLE"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.xeno.mupa.action.WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.xeno.mupa.action.WIDGET_NEXT"
        const val ACTION_WIDGET_PREV = "com.xeno.mupa.action.WIDGET_PREV"
        const val ACTION_WIDGET_FAVORITE = "com.xeno.mupa.action.WIDGET_FAVORITE"
        const val ACTION_WIDGET_REPEAT = "com.xeno.mupa.action.WIDGET_REPEAT"
        private const val SESSION_ACTIVITY_REQUEST_CODE = 1001
        private const val MAX_SERVICE_RETRY_ATTEMPTS = 6
        private const val STALL_POLL_INTERVAL_MS = 1_500L
        private const val STALL_RESCUE_THRESHOLD_MS = 4_500L
        private const val BACKGROUND_STALL_RESCUE_THRESHOLD_MS = 6_500L
        private const val READY_FREEZE_THRESHOLD_MS = 5_500L
        private const val MAX_STALL_RESCUES_PER_TRACK = 5

        private val COMMAND_TOGGLE_FAVORITE = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)
        private val COMMAND_TOGGLE_SHUFFLE = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)

        fun buildStreamingUri(trackId: String, title: String, artist: String, durationMs: Long = 0L): Uri =
            Uri.Builder()
                .scheme(STREAM_SCHEME)
                .authority(trackId)
                .appendQueryParameter("title", title)
                .appendQueryParameter("artist", artist)
                .apply {
                    if (durationMs > 0L) appendQueryParameter("dur", durationMs.toString())
                }
                .build()

        fun buildMediaItem(
            trackId: String,
            title: String,
            artist: String,
            albumTitle: String? = null,
            artworkUrl: String? = null,
            localContentUri: String? = null,
            durationMs: Long = 0L,
        ): MediaItem {
            val targetUri = when {
                !localContentUri.isNullOrBlank() -> Uri.parse(localContentUri)
                trackId.startsWith("content://") || trackId.startsWith("file://") -> Uri.parse(trackId)
                else -> buildStreamingUri(trackId, title, artist, durationMs)
            }
            val metadata = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .apply {
                    if (!albumTitle.isNullOrBlank()) setAlbumTitle(albumTitle)
                    if (!artworkUrl.isNullOrBlank()) setArtworkUri(Uri.parse(artworkUrl))
                }
                .build()
            return MediaItem.Builder()
                .setMediaId(trackId)
                .setUri(targetUri)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
