package com.xeno.mupa.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.SettableFuture
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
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
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * V8.2 Single-Owner LoadErrorPolicy:
 * Returns [C.TIME_UNSET] (0 retries) for all classified streaming errors so ExoPlayer hands
 * control straight to [MupaPlaybackRecoveryPolicy] (eliminates L6 double-retry).
 */
@OptIn(UnstableApi::class)
internal class MupaResilientLoadErrorPolicy(
    private val recoveryPolicy: MupaPlaybackRecoveryPolicy,
) : DefaultLoadErrorHandlingPolicy(0) {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (!recoveryPolicy.shouldLoadErrorPolicyRetry(loadErrorInfo.exception)) {
            return C.TIME_UNSET
        }
        return C.TIME_UNSET
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int = 0
}

/**
 * BitmapLoader tangguh untuk HyperIsland / MediaNotification (v2.8):
 * - Menyimpan LRU cache 20 sampul terakhir di RAM sehingga saat internet mati sebentar, sampul
 *   TIDAK pernah hilang/kembali ke logo "M".
 * - Tidak men-cache kegagalan, dan menandai `hadRecentFailure` agar saat internet kembali pulih
 *   `MupaPlaybackService` otomatis memuat ulang sampul HD ke HyperIsland!
 */
internal const val MAX_ARTWORK_BITMAP_BYTES = 5 * 1024 * 1024

/** Posisi byte penolakan HTTP 403 di tengah stream, atau null bila galat lain / ditolak sejak awal. */
internal fun refusedByteOffset(error: Throwable): Long? =
    generateSequence(error) { it.cause }
        .take(8)
        .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
        .firstOrNull()
        ?.takeIf { it.responseCode == 403 }
        ?.dataSpec
        ?.position
        ?.takeIf { it > 0L }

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
    private val isForegroundHeld: () -> Boolean,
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
            // Sampul yang selesai dimuat saat player IDLE juga membuat Media3 melepas foreground.
            { notification ->
                if (!isForegroundHeld()) onNotificationChangedCallback.onNotificationChanged(notification)
            },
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

    @Inject
    lateinit var networkCoordinator: MupaNetworkStateCoordinator

    private var player: ExoPlayer? = null
    private var streamingHttpClient: OkHttpClient? = null
    private var sharedCacheDataSourceFactory: CacheDataSource.Factory? = null
    private var streamPreloader: MupaStreamPreloader? = null
    private var resilientBitmapLoader: MupaResilientBitmapLoader? = null
    private var crossfadeEngine: MupaCrossfadeEngine? = null
    private var mediaLibrarySession: MediaLibrarySession? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // V8.2 Single Recovery Policy & Coordinated Stall Watchdog
    private val recoveryPolicy = MupaPlaybackRecoveryPolicy()
    private var recoveryMediaIndex: Int = C.INDEX_UNSET
    private var recoveryMediaId: String? = null
    private val resumePosition = MupaResumePositionTracker()
    private var pendingRetryAction: RecoveryAction.RetryTrack? = null
    private var lastPlaybackState: Int = Player.STATE_IDLE
    private var lastPlaybackStateTrackId: String? = null
    private var readyPlayingSinceElapsedMs: Long = 0L

    private val forceRefreshTrackIds = ConcurrentHashMap.newKeySet<String>()
    private val evictCacheBeforeResumeTrackIds = ConcurrentHashMap.newKeySet<String>()

    /** Byte tempat HTTP 403 muncul di tengah lagu: URL pengganti harus terbukti melayani byte itu. */
    private val refusedByteOffsets = ConcurrentHashMap<String, Long>()
    private val preloadResolvedHeadersByUrl = ConcurrentHashMap<String, Map<String, String>>()
    private var stallTrackId: String? = null
    private var stallLastBufferedMs: Long = -1L
    private var stallLastPositionMs: Long = -1L
    private var stallSinceElapsedMs: Long = 0L
    @Volatile
    private var stallRescueInFlight: Boolean = false

    // v8.4.1: hanya diakses dari main thread.
    private var recoveryExecutionsInFlight: Int = 0
    private var resumeRecoveryAfterSuppression: Boolean = false

    private fun isRecoveryPending(): Boolean =
        pendingRetryAction != null ||
            recoveryExecutionsInFlight > 0 ||
            resumeRecoveryAfterSuppression ||
            recoveryPolicy.isAwaitingNetworkRecovery

    private val foregroundHold = MupaRecoveryForegroundHold()
    private val foregroundHoldTimeoutRunnable = Runnable {
        mediaLibrarySession?.let { onUpdateNotification(it, /* startInForegroundRequired = */ false) }
    }

    private fun foregroundHoldRemainingMs(p: Player): Long = foregroundHold.remainingMs(
        playWhenReady = p.playWhenReady,
        playbackState = p.playbackState,
        isRecoveryPending = isRecoveryPending(),
        nowMs = android.os.SystemClock.elapsedRealtime(),
    )

    /** Pemulihan bisa berakhir tanpa perubahan status player; tanpa ini foreground baru lepas saat batas waktu habis. */
    private fun releaseForegroundIfRecoveryEnded() {
        val session = mediaLibrarySession ?: return
        if (session.player.playbackState == Player.STATE_IDLE && !isRecoveryPending()) {
            onUpdateNotification(session, /* startInForegroundRequired = */ false)
        }
    }

    private val outageFallback = MupaOutageFallback(
        player = { mediaLibrarySession?.player ?: player },
        isEnabled = { MupaHyperEngineConfig.keepsPlayingWithoutInternet },
        schedule = { delayMs, task ->
            holdAwakeForOutage(delayMs)
            mainHandler.postDelayed(task, delayMs)
        },
        unschedule = { task ->
            mainHandler.removeCallbacks(task)
            releaseOutageWakeLock()
        },
        nowMs = android.os.SystemClock::elapsedRealtime,
        findOnDevice = ::findOnDevice,
        stuckPositionMs = { resumePosition.recoveryMs },
        onStarted = {
            MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.PLAYING_FROM_PHONE)
            mainHandler.removeCallbacks(hidePhoneNoticeRunnable)
            mainHandler.postDelayed(hidePhoneNoticeRunnable, PHONE_NOTICE_MS)
        },
    )
    private var outageWakeLock: android.os.PowerManager.WakeLock? = null

    /** Sesudah galat ExoPlayer melepas WakeLock-nya; tanpa ini penghitung waktu ikut tidur saat layar mati. */
    private fun holdAwakeForOutage(delayMs: Long) {
        runCatching {
            val lock = outageWakeLock
                ?: (getSystemService(POWER_SERVICE) as android.os.PowerManager)
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "mupa:outage")
                    .apply { setReferenceCounted(false) }
                    .also { outageWakeLock = it }
            // Lepas sendiri sesudah lagu cadangan sempat dicari dan disiapkan.
            lock.acquire(delayMs + 10_000L)
        }
    }

    private fun releaseOutageWakeLock() {
        runCatching { outageWakeLock?.takeIf { it.isHeld }?.release() }
    }

    private val hidePhoneNoticeRunnable = Runnable { hidePhoneNotice() }

    private fun hidePhoneNotice() {
        if (MupaMediaSessionBridge.streamIssue.value == MupaStreamIssue.PLAYING_FROM_PHONE) {
            MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)
        }
    }

    private fun findOnDevice(
        current: MediaItem,
        upcoming: List<MediaItem>,
        answer: (MupaOutageFallback.Pick?) -> Unit,
    ) {
        val qualityTag = currentStreamQualityTag()
        serviceScope.launch {
            val pick = runCatching {
                upcoming.indexOfFirst { isOnDevice(it, qualityTag) }.takeIf { it >= 0 }?.let { MupaOutageFallback.Pick.Upcoming(it) }
                    ?: MupaMediaSessionBridge.pickOfflineBackup
                        ?.invoke(current, upcoming.mapTo(hashSetOf(current.mediaId)) { it.mediaId })
                        ?.let { MupaOutageFallback.Pick.Extra(it) }
            }.getOrNull()
            mainHandler.post { answer(pick) }
        }
    }

    private fun isOnDevice(item: MediaItem, qualityTag: String): Boolean {
        val scheme = item.localConfiguration?.uri?.scheme?.lowercase()
        if (scheme == "content" || scheme == "file") return true
        val title = item.mediaMetadata.title?.toString().orEmpty()
        val artist = item.mediaMetadata.artist?.toString().orEmpty()
        return !MupaMediaSessionBridge.resolveOfflineFilePath?.invoke(item.mediaId, title, artist).isNullOrBlank() ||
            audioCache.findWholeCachedKey(item.mediaId, preferredQualityTag = qualityTag) != null
    }

    private val stallWatchdogRunnable = object : Runnable {
        override fun run() {
            val active = mediaLibrarySession?.player ?: player ?: return
            val state = active.playbackState
            val isAudioFocusSuppressed = active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            val isMonitoredState = active.playWhenReady &&
                !isAudioFocusSuppressed &&
                (state == Player.STATE_BUFFERING || state == Player.STATE_READY)
            if (!isMonitoredState) {
                stallSinceElapsedMs = 0L
                readyPlayingSinceElapsedMs = 0L
                return
            }
            val currentItem = active.currentMediaItem
            val scheme = currentItem?.localConfiguration?.uri?.scheme?.lowercase()
            val isStreamingItem = scheme == STREAM_SCHEME || scheme == "http" || scheme == "https"
            if (!isStreamingItem) {
                stallSinceElapsedMs = 0L
                return
            }

            val mediaId = currentItem?.mediaId.orEmpty()
            val now = android.os.SystemClock.elapsedRealtime()
            val curPos = active.currentPosition.coerceAtLeast(0L)
            val bufPos = active.bufferedPosition.coerceAtLeast(0L)
            resumePosition.onProgress(curPos)

            val madeProgress = when {
                mediaId != stallTrackId -> {
                    stallTrackId = mediaId
                    stallLastBufferedMs = bufPos
                    stallLastPositionMs = curPos
                    stallSinceElapsedMs = now
                    readyPlayingSinceElapsedMs = if (state == Player.STATE_READY) now else 0L
                    true
                }
                state == Player.STATE_READY && curPos > stallLastPositionMs + 150L -> {
                    stallLastPositionMs = curPos
                    stallLastBufferedMs = bufPos
                    stallSinceElapsedMs = now
                    if (readyPlayingSinceElapsedMs == 0L) {
                        readyPlayingSinceElapsedMs = now
                    }
                    if (mediaId.isNotBlank()) {
                        recoveryPolicy.onTrackPlayingSmoothly(mediaId, now - readyPlayingSinceElapsedMs)
                        outageFallback.onPlaying(mediaId)
                    }
                    true
                }
                state == Player.STATE_BUFFERING && bufPos > stallLastBufferedMs + 400L -> {
                    stallLastBufferedMs = bufPos
                    stallLastPositionMs = curPos
                    stallSinceElapsedMs = now
                    readyPlayingSinceElapsedMs = 0L
                    true
                }
                else -> {
                    if (state != Player.STATE_READY) {
                        readyPlayingSinceElapsedMs = 0L
                    }
                    false
                }
            }

            if (!madeProgress && !stallRescueInFlight && stallSinceElapsedMs > 0L && mediaId.isNotBlank()) {
                val stalledMs = now - stallSinceElapsedMs
                val stallAction = recoveryPolicy.onStallDetected(
                    trackId = mediaId,
                    isBuffering = state == Player.STATE_BUFFERING,
                    stalledMs = stalledMs,
                    networkHealth = networkCoordinator.snapshot.value.health,
                    playWhenReady = active.playWhenReady,
                    isSuppressed = isAudioFocusSuppressed,
                )

                if (stallAction is RecoveryAction.WaitForSignal || stallAction is RecoveryAction.TerminalFailure) {
                    handleExhaustedStall(active, mediaId, curPos, stallAction)
                    return
                }
                if (stallAction is RecoveryAction.RetryTrack) {
                    stallRescueInFlight = true
                    stallSinceElapsedMs = now
                    MupaHyperEngineConfig.recordStallRescue()
                    MupaStreamingDiagnostics.emitNetBench(
                        "STALL_RESCUE",
                        "trackId=$mediaId isBuffering=${state == Player.STATE_BUFFERING} stalledMs=$stalledMs",
                    )
                    val idx = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
                    val resumePos = resumePosition.stallResumeMs(curPos)
                    executeRecoveryAction(
                        action = stallAction,
                        targetMediaId = mediaId,
                        fallbackIdx = idx,
                        basePositionMs = resumePos,
                        isStallRescue = true,
                        stallStartPosMs = curPos,
                    )
                }
            }
            mainHandler.postDelayed(this, STALL_POLL_INTERVAL_MS)
        }
    }

    /** Jatah rescue cepat habis: hentikan buffering yang macet, lalu coba lagi pelan-pelan atau laporkan gagal. */
    private fun handleExhaustedStall(active: Player, trackId: String, positionMs: Long, action: RecoveryAction) {
        recoveryMediaIndex = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
        recoveryMediaId = trackId
        resumePosition.onFailure(positionMs)
        mainHandler.removeCallbacks(pendingRecoveryRunnable)
        if (action is RecoveryAction.WaitForSignal) {
            android.util.Log.w("MupaNet", "play $trackId STALL -> wait-signal#${action.attempt} in ${action.retry.delayMs}ms")
            pendingRetryAction = action.retry
            MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.WAITING_FOR_NETWORK)
            mainHandler.postDelayed(pendingRecoveryRunnable, action.retry.delayMs)
            outageFallback.onWaiting(isOffline = networkCoordinator.snapshot.value.health == NetworkHealth.OFFLINE)
        } else {
            android.util.Log.w("MupaNet", "play $trackId STALL -> stop")
            pendingRetryAction = null
            resumeRecoveryAfterSuppression = false
            MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.FAILED_NETWORK)
        }
        active.stop()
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
        val action = pendingRetryAction
        pendingRetryAction = null
        if (action != null) {
            performScheduledRetry(action)
        }
        releaseForegroundIfRecoveryEnded()
    }

    private val serviceRecoveryListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val active = mediaLibrarySession?.player ?: player ?: return
            val currentMediaId = active.currentMediaItem?.mediaId.orEmpty()
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            updateGlobalPlaybackActive(active)

            MupaStreamingDiagnostics.emitNetBench(
                "PLAYER_STATE",
                "trackId=$currentMediaId state=$playbackState playWhenReady=${active.playWhenReady}",
            )
            if (
                lastPlaybackState == Player.STATE_READY &&
                playbackState == Player.STATE_BUFFERING &&
                active.playWhenReady &&
                currentMediaId.isNotBlank() &&
                currentMediaId == lastPlaybackStateTrackId
            ) {
                MupaStreamingDiagnostics.emitNetBench(
                    "REBUFFER",
                    "trackId=$currentMediaId posMs=${active.currentPosition.coerceAtLeast(0L)}",
                )
            }
            lastPlaybackState = playbackState
            lastPlaybackStateTrackId = currentMediaId

            if (playbackState == Player.STATE_READY) {
                resumeRecoveryAfterSuppression = false
                // Lagu dari HP tidak membuktikan apa-apa soal jaringan.
                if (currentMediaId != outageFallback.onDeviceId) networkCoordinator.reportTransportSuccess()
                pendingRetryAction = null
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                outageFallback.stopTimer()
                val pos = active.currentPosition
                resumePosition.onProgress(pos)
                val isSuppressed = active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (active.playWhenReady && !isSuppressed) {
                    if (readyPlayingSinceElapsedMs == 0L) {
                        readyPlayingSinceElapsedMs = android.os.SystemClock.elapsedRealtime()
                    }
                    startStallWatchdog()
                    schedulePreloaderForCurrentQueue(active)
                } else {
                    readyPlayingSinceElapsedMs = 0L
                    stopStallWatchdog()
                }
            } else if (playbackState == Player.STATE_BUFFERING) {
                readyPlayingSinceElapsedMs = 0L
                val pos = active.currentPosition
                resumePosition.onProgress(pos)
                if (active.playWhenReady) startStallWatchdog()
            } else {
                readyPlayingSinceElapsedMs = 0L
                stopStallWatchdog()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val active = mediaLibrarySession?.player ?: player
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            updateGlobalPlaybackActive(active)
            if (!playWhenReady) {
                MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)
                recoveryPolicy.onUserPause()
                outageFallback.stopTimer()
                pendingRetryAction = null
                resumeRecoveryAfterSuppression = false
                readyPlayingSinceElapsedMs = 0L
                stopStallWatchdog()
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                streamPreloader?.cancel()
            } else {
                val suppressed = active?.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    active?.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }?.let {
                        recoveryPolicy.onUserManualPlayOrSkip(it)
                    }
                }
                if (!suppressed && (active?.playbackState == Player.STATE_BUFFERING || active?.playbackState == Player.STATE_READY)) {
                    if (active.playbackState == Player.STATE_READY) {
                        readyPlayingSinceElapsedMs = android.os.SystemClock.elapsedRealtime()
                    }
                    startStallWatchdog()
                    schedulePreloaderForCurrentQueue(active)
                }
            }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            val active = mediaLibrarySession?.player ?: player
            updateGlobalPlaybackActive(active)
            if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                // Game/notifikasi mengambil audio sebentar: ingat pemulihan yang tertunda, lanjutkan saat fokus kembali.
                if (active?.playWhenReady == true && isRecoveryPending()) resumeRecoveryAfterSuppression = true
                MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)
                recoveryPolicy.onUserPause()
                outageFallback.stopTimer()
                pendingRetryAction = null
                readyPlayingSinceElapsedMs = 0L
                stopStallWatchdog()
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                streamPreloader?.cancel()
            } else if (
                active?.playWhenReady == true &&
                active.playbackState == Player.STATE_IDLE &&
                resumeRecoveryAfterSuppression
            ) {
                resumeRecoveryAfterSuppression = false
                MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.RETRYING)
                performScheduledRetry(RecoveryAction.RetryTrack(delayMs = 0L, evictUrlCache = true))
            } else if (active?.playWhenReady == true &&
                (active.playbackState == Player.STATE_BUFFERING || active.playbackState == Player.STATE_READY)
            ) {
                startStallWatchdog()
                schedulePreloaderForCurrentQueue(active)
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            val active = mediaLibrarySession?.player ?: player ?: return
            if (active.playWhenReady && active.playbackState == Player.STATE_READY) {
                schedulePreloaderForCurrentQueue(active)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            val active = mediaLibrarySession?.player ?: player ?: return
            val seekMediaId = newPosition.mediaItem?.mediaId ?: return
            if (seekMediaId != active.currentMediaItem?.mediaId) return
            resumePosition.onSeek(newPosition.positionMs, isRecoveringTrack = seekMediaId == recoveryMediaId)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val active = mediaLibrarySession?.player ?: player
            (active as? ExoPlayer)?.let { updateAdaptiveWakeMode(it) }
            updateGlobalPlaybackActive(active)
            resumePosition.onTrackChanged()
            outageFallback.onTrackChanged(byItself = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
            stallTrackId = mediaItem?.mediaId
            stallLastBufferedMs = -1L
            stallLastPositionMs = -1L
            stallSinceElapsedMs = 0L
            readyPlayingSinceElapsedMs = 0L
            pendingRetryAction = null
            resumeRecoveryAfterSuppression = false
            mainHandler.removeCallbacks(pendingRecoveryRunnable)
            streamPreloader?.cancel()

            val newMediaId = mediaItem?.mediaId.orEmpty()
            if (
                newMediaId.isNotBlank() &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK || reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED)
            ) {
                recoveryPolicy.onUserManualPlayOrSkip(newMediaId)
            }
            // Perpindahan ke lagu cadangan baru sampai ke sini sesudah pesannya terbit.
            if (newMediaId != outageFallback.onDeviceId || !outageFallback.isActive) {
                MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)
            }
            if (active != null && active.playWhenReady) {
                // Setelah galat, player diam di IDLE: loncat lagu dari headset/notifikasi hanya memindah indeks,
                // jadi lagu tujuan harus disiapkan di sini agar benar-benar dimuat.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && active.playbackState == Player.STATE_IDLE) {
                    active.prepare()
                }
                schedulePreloaderForCurrentQueue(active)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val active = mediaLibrarySession?.player ?: player ?: return
            val currentItem = active.currentMediaItem ?: return
            val scheme = currentItem.localConfiguration?.uri?.scheme?.lowercase()
            val isStreamingItem = scheme == STREAM_SCHEME || scheme == "http" || scheme == "https"
            if (!isStreamingItem) {
                MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.FAILED_SOURCE)
                return
            }

            val trackId = currentItem.mediaId
            recoveryMediaIndex = active.currentMediaItemIndex.takeIf { it >= 0 } ?: 0
            recoveryMediaId = trackId
            val currentPos = active.currentPosition.coerceAtLeast(0L)
            val recoveryPositionMs = resumePosition.onFailure(currentPos)

            val failureClass = recoveryPolicy.classify(error)
            refusedByteOffset(error)?.let { refusedByteOffsets[trackId] = it }
            val isNetworkFailure = failureClass == FailureClass.DNS ||
                failureClass == FailureClass.CONNECT ||
                failureClass == FailureClass.READ_TIMEOUT ||
                failureClass == FailureClass.HTTP_5XX
            networkCoordinator.reportTransportError(isNetworkError = isNetworkFailure)

            val snap = networkCoordinator.snapshot.value
            val isSuppressed = active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            val action = recoveryPolicy.onPlayerError(
                trackId = trackId,
                error = error,
                networkHealth = snap.health,
                playWhenReady = active.playWhenReady,
                isSuppressed = isSuppressed,
                isCatalogTrack = !isDirectYouTubeVideoId(trackId),
                bytesPlayed = recoveryPositionMs,
                isNetworkValidated = snap.isValidated,
            )

            logRecovery(trackId, failureClass, error, action, snap.health)

            when (action) {
                is RecoveryAction.WaitForNetwork -> {
                    MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.WAITING_FOR_NETWORK)
                    pendingRetryAction = null
                    mainHandler.removeCallbacks(pendingRecoveryRunnable)
                    outageFallback.onWaiting(isOffline = true)
                }
                is RecoveryAction.WaitForSignal -> {
                    if (isNetworkFailure) outageFallback.onWaiting(isOffline = snap.health == NetworkHealth.OFFLINE)
                    val isRefused = refusedByteOffsets.containsKey(trackId) && !isNetworkFailure
                    MupaMediaSessionBridge.publishStreamIssue(
                        if (isRefused) MupaStreamIssue.RETRYING else MupaStreamIssue.WAITING_FOR_NETWORK,
                    )
                    pendingRetryAction = action.retry
                    mainHandler.removeCallbacks(pendingRecoveryRunnable)
                    mainHandler.postDelayed(pendingRecoveryRunnable, action.retry.delayMs)
                }
                is RecoveryAction.RetryTrack -> {
                    MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.RETRYING)
                    pendingRetryAction = action
                    mainHandler.removeCallbacks(pendingRecoveryRunnable)
                    mainHandler.postDelayed(pendingRecoveryRunnable, action.delayMs.coerceAtLeast(0L))
                }
                is RecoveryAction.FailoverRateLimited -> {
                    // ProviderRegistry already cooled down the rate-limited provider; try secondary once cleanly.
                    val failoverAction = RecoveryAction.RetryTrack(
                        delayMs = 250L,
                        evictUrlCache = true,
                        evictAudioDiskCache = false,
                    )
                    MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.RETRYING)
                    pendingRetryAction = failoverAction
                    mainHandler.removeCallbacks(pendingRecoveryRunnable)
                    mainHandler.postDelayed(pendingRecoveryRunnable, failoverAction.delayMs)
                }
                is RecoveryAction.TerminalFailure -> {
                    MupaMediaSessionBridge.publishStreamIssue(
                        when {
                            !active.playWhenReady || isSuppressed -> MupaStreamIssue.NONE
                            isNetworkFailure -> MupaStreamIssue.FAILED_NETWORK
                            else -> MupaStreamIssue.FAILED_SOURCE
                        },
                    )
                    pendingRetryAction = null
                    // Galat saat fokus audio diambil aplikasi lain bukan kegagalan akhir: lanjutkan ketika fokus kembali.
                    resumeRecoveryAfterSuppression =
                        active.playWhenReady && isSuppressed && failureClass != FailureClass.UNSUPPORTED_CODEC
                    mainHandler.removeCallbacks(pendingRecoveryRunnable)
                }
            }

            // Setelah status pemulihan tercatat, supaya layanan tidak lepas dari foreground saat menunggu retry.
            mediaLibrarySession?.let { session ->
                val allowFg = MupaMediaSessionBridge.isAppForeground || active.isPlaying
                runCatching { onUpdateNotification(session, /* startInForegroundRequired = */ allowFg) }
            }
        }
    }

    /** Satu baris logcat (tag MupaNet) per kegagalan: penyebab asli tanpa judul lagu maupun URL. */
    private fun logRecovery(
        trackId: String,
        failureClass: FailureClass,
        error: PlaybackException,
        action: RecoveryAction,
        health: NetworkHealth,
    ) {
        val step = when (action) {
            is RecoveryAction.WaitForNetwork -> "wait-network"
            is RecoveryAction.WaitForSignal -> "wait-signal#${action.attempt} in ${action.retry.delayMs}ms"
            is RecoveryAction.RetryTrack -> "retry in ${action.delayMs}ms"
            is RecoveryAction.FailoverRateLimited -> "failover"
            is RecoveryAction.TerminalFailure -> "stop"
        }
        val http = generateSequence<Throwable>(error) { it.cause }
            .take(8)
            .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        val httpInfo = http?.let {
            val client = runCatching { it.dataSpec.uri.getQueryParameter("c") }.getOrNull()
            " http=${it.responseCode} client=${client ?: "?"} pos=${it.dataSpec.position}"
        }.orEmpty()
        android.util.Log.w("MupaNet", "play $trackId ${failureClass.name}$httpInfo net=${health.name} -> $step")
    }

    private fun retryPlaybackFromUser() {
        mainHandler.post {
            val p = mediaLibrarySession?.player ?: player ?: return@post
            val trackId = p.currentMediaItem?.mediaId ?: return@post
            pendingRetryAction = null
            mainHandler.removeCallbacks(pendingRecoveryRunnable)
            if (!p.playWhenReady) p.playWhenReady = true
            recoveryPolicy.onUserManualPlayOrSkip(trackId)
            MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.RETRYING)
            executeRecoveryAction(
                action = RecoveryAction.RetryTrack(
                    delayMs = 0L,
                    evictUrlCache = true,
                    resetProviderBreakers = true,
                ),
                targetMediaId = trackId,
                fallbackIdx = p.currentMediaItemIndex,
                basePositionMs = if (trackId == recoveryMediaId) {
                    resumePosition.networkResumeMs(p.currentPosition)
                } else {
                    p.currentPosition
                },
                isStallRescue = false,
                stallStartPosMs = 0L,
            )
        }
    }

    private fun performScheduledRetry(action: RecoveryAction.RetryTrack) {
        val active = mediaLibrarySession?.player ?: player ?: return
        if (!active.playWhenReady || active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            return
        }
        val targetMediaId = recoveryMediaId ?: active.currentMediaItem?.mediaId ?: return
        val targetIdx = recoveryMediaIndex.takeIf { it in 0 until active.mediaItemCount }
            ?: active.currentMediaItemIndex.takeIf { it in 0 until active.mediaItemCount }
            ?: return
        val targetPos = resumePosition.recoveryMs
        executeRecoveryAction(
            action = action,
            targetMediaId = targetMediaId,
            fallbackIdx = targetIdx,
            basePositionMs = targetPos,
            isStallRescue = false,
            stallStartPosMs = 0L,
        )
    }

    private fun executeRecoveryAction(
        action: RecoveryAction.RetryTrack,
        targetMediaId: String,
        fallbackIdx: Int,
        basePositionMs: Long,
        isStallRescue: Boolean,
        stallStartPosMs: Long,
    ) {
        recoveryExecutionsInFlight += 1
        serviceScope.launch {
            try {
                if (action.demoteProfileAndClearVisitor) {
                    runCatching { MupaMediaSessionBridge.onStreamForbidden?.invoke() }
                    runCatching { providerRegistry.resetCircuitBreakers() }
                } else if (action.rotateProfile) {
                    runCatching { MupaMediaSessionBridge.onRotateStreamProfile?.invoke() }
                }
                if (action.resetProviderBreakers) {
                    runCatching { providerRegistry.resetCircuitBreakers() }
                }
                if (action.evictVerifiedId && targetMediaId.isNotBlank()) {
                    runCatching { VerifiedStreamIdStore.invalidate(targetMediaId) }
                }
                if (action.evictHttpPool) {
                    runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                }
                if (action.evictAudioDiskCache && targetMediaId.isNotBlank()) {
                    evictCacheBeforeResumeTrackIds.add(targetMediaId)
                    runCatching { audioCache.evictTrack(targetMediaId) }
                }
                if (action.evictUrlCache && targetMediaId.isNotBlank()) {
                    forceRefreshTrackIds.add(targetMediaId)
                    runCatching { providerRegistry.invalidateCachedStream(targetMediaId) }
                }
            } finally {
                mainHandler.post {
                    if (isStallRescue) {
                        stallRescueInFlight = false
                    }
                    try {
                        restartPlayerForRecovery(action, targetMediaId, fallbackIdx, basePositionMs, isStallRescue, stallStartPosMs)
                    } finally {
                        // Baru setelah prepare(): sebelum itu player masih IDLE dan foreground akan terlepas.
                        recoveryExecutionsInFlight = (recoveryExecutionsInFlight - 1).coerceAtLeast(0)
                        releaseForegroundIfRecoveryEnded()
                    }
                }
            }
        }
    }

    private fun restartPlayerForRecovery(
        action: RecoveryAction.RetryTrack,
        targetMediaId: String,
        fallbackIdx: Int,
        basePositionMs: Long,
        isStallRescue: Boolean,
        stallStartPosMs: Long,
    ) {
        val p = mediaLibrarySession?.player ?: player ?: return
        if (!p.playWhenReady || p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) return
        if (isStallRescue) {
            if (p.currentMediaItem?.mediaId != targetMediaId) return
            if (p.playbackState == Player.STATE_READY && p.isPlaying && p.currentPosition > stallStartPosMs + 200L) return
        } else if (p.playbackState == Player.STATE_READY && p.isPlaying) {
            return
        }
        val resolvedIdx = if (targetMediaId.isNotBlank()) {
            (0 until p.mediaItemCount).firstOrNull { p.getMediaItemAt(it).mediaId == targetMediaId } ?: -1
        } else {
            fallbackIdx
        }
        if (resolvedIdx !in 0 until p.mediaItemCount) return
        val seekPos = if (action.restartFromZero) 0L else basePositionMs.coerceAtLeast(0L)
        p.stop()
        p.seekTo(resolvedIdx, seekPos)
        p.prepare()
        if (p.playWhenReady) p.play()
        // Tanpa onUpdateNotification di sini: controller Media3 bisa masih melihat IDLE sesaat dan melepas foreground.
        // Media3 memanggilnya sendiri begitu status BUFFERING sampai ke controller.
    }

    private fun observeNetworkCoordinatorTransitions() {
        networkCoordinator.start()
        serviceScope.launch {
            networkCoordinator.transitions.collect { ev ->
                when (ev.kind) {
                    TransitionKind.HANDOVER -> {
                        runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                        runCatching { providerRegistry.clearCachedStreamsForOldEpoch(ev.epoch) }
                        resumeAwaitingTrackOnNetworkOnline()
                        refreshArtworkIfNeededAfterNetwork()
                    }
                    TransitionKind.RESTORED -> {
                        runCatching { streamingHttpClient?.connectionPool?.evictAll() }
                        resumeAwaitingTrackOnNetworkOnline()
                        refreshArtworkIfNeededAfterNetwork()
                    }
                    TransitionKind.LOST -> {
                        streamPreloader?.cancel()
                    }
                }
            }
        }
    }

    private fun resumeAwaitingTrackOnNetworkOnline() {
        mainHandler.post {
            outageFallback.onNetworkRestored()
            hidePhoneNotice()
            val active = mediaLibrarySession?.player ?: player ?: return@post
            val isSuppressed =
                active.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
            val shouldResume = recoveryPolicy.onNetworkRestored(
                playWhenReady = active.playWhenReady,
                isSuppressed = isSuppressed,
            )
            if (shouldResume) {
                pendingRetryAction = null
                mainHandler.removeCallbacks(pendingRecoveryRunnable)
                val targetId = recoveryMediaId ?: active.currentMediaItem?.mediaId.orEmpty()
                val idx = recoveryMediaIndex.takeIf { it in 0 until active.mediaItemCount }
                    ?: active.currentMediaItemIndex.takeIf { it in 0 until active.mediaItemCount }
                    ?: 0
                val pos = resumePosition.networkResumeMs(active.currentPosition)
                executeRecoveryAction(
                    action = RecoveryAction.RetryTrack(
                        delayMs = 0L,
                        evictUrlCache = true,
                        evictAudioDiskCache = false,
                    ),
                    targetMediaId = targetId,
                    fallbackIdx = idx,
                    basePositionMs = pos,
                    isStallRescue = false,
                    stallStartPosMs = 0L,
                )
            }
            releaseForegroundIfRecoveryEnded()
        }
    }

    private fun refreshArtworkIfNeededAfterNetwork() {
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

    private fun isDevicePowerRestricted(): Boolean {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (powerManager?.isPowerSaveMode == true) return true
        val xiaomiSaveMode = runCatching {
            Settings.System.getInt(contentResolver, "POWER_SAVE_MODE_OPEN", 0) == 1
        }.getOrDefault(false)
        if (xiaomiSaveMode) return true
        val batteryManager = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        if (batteryManager != null) {
            val pct = runCatching {
                batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            }.getOrDefault(100)
            val charging = runCatching { batteryManager.isCharging }.getOrDefault(false)
            if (pct in 1..15 && !charging) return true
        }
        return false
    }

    private fun initStreamPreloader(cacheFactory: CacheDataSource.Factory) {
        streamPreloader?.cancel()
        streamPreloader = MupaStreamPreloader(
            scope = serviceScope,
            isNetworkOnline = { networkCoordinator.isOnline.value },
            isMetered = { networkCoordinator.isMetered.value || MupaHyperEngineConfig.isEffectivelyMetered },
            isDataSaverActive = {
                MupaHyperEngineConfig.effectiveDataSaverEnabled ||
                    networkCoordinator.snapshot.value.isOsDataSaverOn
            },
            isPowerRestricted = { isDevicePowerRestricted() },
            isPlayerStableAndIdle = {
                withContext(Dispatchers.Main.immediate) {
                    val p = mediaLibrarySession?.player ?: player ?: return@withContext false
                    if (
                        p.playbackState != Player.STATE_READY ||
                        p.isLoading ||
                        !p.playWhenReady ||
                        p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE
                    ) {
                        return@withContext false
                    }
                    val minBufMs = if (MupaMediaSessionBridge.isAppForeground) 6_000L else 15_000L
                    val bufferedAheadMs = (p.bufferedPosition - p.currentPosition).coerceAtLeast(0L)
                    bufferedAheadMs >= minBufMs
                }
            },
            resolveStreamUrl = { track, budgetMs ->
                val quality = if (MupaHyperEngineConfig.effectiveDataSaverEnabled) {
                    com.xeno.mupa.streaming.api.AudioQualityPreference.LOW
                } else {
                    com.xeno.mupa.streaming.api.AudioQualityPreference.HIGH
                }
                val resolved = providerRegistry.resolve(
                    StreamLookupRequest(
                        trackId = track.id,
                        title = track.title,
                        artistName = track.artistName,
                        durationMs = track.durationMs,
                        quality = quality,
                    ),
                    forceRefresh = false,
                    totalBudgetMs = budgetMs,
                    isPreload = true,
                ).getOrNull()?.stream
                if (resolved != null && resolved.url.isNotBlank()) {
                    if (preloadResolvedHeadersByUrl.size > 32) {
                        preloadResolvedHeadersByUrl.clear()
                    }
                    preloadResolvedHeadersByUrl[resolved.url] = resolved.headers
                }
                resolved
            },
            warmStreamHead = { cacheKey, url, maxBytes, shouldYield ->
                val headers = preloadResolvedHeadersByUrl.remove(url).orEmpty()
                val bytes = audioCache.warmAudioHeadWithDataSource(
                    cacheKey = cacheKey,
                    uri = Uri.parse(url),
                    dataSourceFactory = cacheFactory,
                    maxBytes = maxBytes,
                    shouldYield = shouldYield,
                    headers = headers,
                )
                if (bytes > 0L) {
                    MupaHyperEngineConfig.audioHeadPrefetchHits += 1L
                }
                bytes
            },
            buildCacheKey = { track, mime ->
                audioCache.buildCacheKey(track.id, mime, currentStreamQualityTag())
            },
        )
    }

    private fun currentStreamQualityTag(): String =
        if (MupaHyperEngineConfig.effectiveDataSaverEnabled) "low" else "high"

    private fun schedulePreloaderForCurrentQueue(active: Player) {
        val preloader = streamPreloader ?: return
        val currentIdx = active.currentMediaItemIndex
        val count = active.mediaItemCount
        if (currentIdx !in 0 until count) {
            preloader.cancel()
            return
        }
        val currentId = active.getMediaItemAt(currentIdx).mediaId
        val upcoming = ArrayList<Track>(MupaStreamPreloader.WIFI_MAX_TRACKS_CAP)
        var idx = currentIdx + 1
        while (idx < count && upcoming.size < MupaStreamPreloader.WIFI_MAX_TRACKS_CAP) {
            val item = active.getMediaItemAt(idx)
            val uri = item.localConfiguration?.uri
            if (uri?.scheme?.lowercase() == STREAM_SCHEME) {
                val trackId = item.mediaId.ifBlank { uri.host.orEmpty() }
                if (trackId.isNotBlank()) {
                    upcoming.add(
                        Track(
                            id = trackId,
                            title = uri.getQueryParameter("title")
                                ?: item.mediaMetadata.title?.toString().orEmpty(),
                            artistName = uri.getQueryParameter("artist")
                                ?: item.mediaMetadata.artist?.toString().orEmpty(),
                            albumTitle = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                            durationMs = uri.getQueryParameter("dur")?.toLongOrNull() ?: 0L,
                            sourceType = AudioSourceType.STREAMING,
                        ),
                    )
                }
            }
            idx += 1
        }
        preloader.scheduleNext(currentTrackId = currentId, upcomingTracks = upcoming)
    }

    private fun updateGlobalPlaybackActive(active: Player?) {
        val state = active?.playbackState ?: Player.STATE_IDLE
        isPlaybackActive = active != null &&
            active.playWhenReady &&
            (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
    }

    private fun isDirectYouTubeVideoId(trackId: String): Boolean =
        trackId.length == 11 && trackId.all { it.isLetterOrDigit() || it == '_' || it == '-' }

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
        observeNetworkCoordinatorTransitions()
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
                shouldKeepIslandAlive = { recoveryPolicy.isAwaitingNetworkRecovery },
                isForegroundHeld = {
                    (mediaLibrarySession?.player ?: player)?.let { foregroundHoldRemainingMs(it) > 0L } ?: false
                },
            ),
        )

        val loadControl = MupaAdaptiveLoadControl()

        // V8.2 Single Clean Streaming OkHttp: HTTP/2 + HTTP/1.1, stateless IPv4-first DNS,
        // retryOnConnectionFailure(false), Content-Type integrity guard, 0-overhead debug EventListener.
        val streamingDispatcher = okhttp3.Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 8
        }
        val statelessIpv4Dns = object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> {
                val all = okhttp3.Dns.SYSTEM.lookup(hostname)
                val v4 = all.filterIsInstance<java.net.Inet4Address>()
                val v6 = all.filter { it !is java.net.Inet4Address }
                return if (v4.isNotEmpty() && v6.isNotEmpty()) v4 + v6 else all
            }
        }
        val netBenchEventListenerFactory = EventListener.Factory { _ ->
            if (MupaStreamingDiagnostics.onNetBenchEvent == null) {
                EventListener.NONE
            } else {
                object : EventListener() {
                    private var startNs: Long = 0L
                    override fun callStart(call: Call) {
                        startNs = System.nanoTime()
                    }
                    override fun responseHeadersEnd(call: Call, response: Response) {
                        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                        MupaStreamingDiagnostics.emitNetBench(
                            "HTTP_CALL",
                            "host=${call.request().url.host} code=${response.code} elapsedMs=$elapsedMs",
                        )
                    }
                    override fun callFailed(call: Call, ioe: IOException) {
                        val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(0L)
                        MupaStreamingDiagnostics.emitNetBench(
                            "HTTP_CALL",
                            "host=${call.request().url.host} err=${ioe.javaClass.simpleName} elapsedMs=$elapsedMs",
                        )
                    }
                }
            }
        }
        val nonAudioContentGuard = okhttp3.Interceptor { chain ->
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
        val streamingOkHttp = OkHttpClient.Builder()
            .dispatcher(streamingDispatcher)
            .dns(statelessIpv4Dns)
            .protocols(listOf(okhttp3.Protocol.HTTP_2, okhttp3.Protocol.HTTP_1_1))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.SECONDS)
            .connectionPool(okhttp3.ConnectionPool(10, 45, TimeUnit.SECONDS))
            .retryOnConnectionFailure(false)
            .eventListenerFactory(netBenchEventListenerFactory)
            .addInterceptor(nonAudioContentGuard)
            .build()
        streamingHttpClient = streamingOkHttp
        val okHttpUpstreamFactory = OkHttpDataSource.Factory(streamingOkHttp)
        // V8.2 Pure Chunked Range (4 MB sejak v8.3.1) DataSource -> OkHttp HTTP/2 (zero Cronet / zero DualNetwork / zero hot-403 runBlocking).
        val upstreamFactory = MupaChunkedRangeDataSource.Factory(
            upstreamFactory = okHttpUpstreamFactory,
        )
        val cacheFactory = CacheDataSource.Factory()
            .setCache(audioCache.simpleCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        sharedCacheDataSourceFactory = cacheFactory
        initStreamPreloader(cacheFactory)

        val defaultFactory = DefaultDataSource.Factory(this, cacheFactory)
        val resolvingFactory = ResolvingDataSource.Factory(defaultFactory) { dataSpec ->
            resolveDataSpec(dataSpec)
        }
        val resilientErrorPolicy = MupaResilientLoadErrorPolicy(recoveryPolicy)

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
        MupaMediaSessionBridge.onDeclineOfflineBackup = {
            mainHandler.post {
                hidePhoneNotice()
                outageFallback.decline()
            }
        }
        MupaMediaSessionBridge.onRetryPlayback = { retryPlaybackFromUser() }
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
        val isActivePlayback = (active.playWhenReady || recoveryPolicy.isAwaitingNetworkRecovery) &&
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
        // Saat IDLE, Media3 melepas foreground apa pun nilai yang dikirim: jangan teruskan selama menunggu pemulihan.
        mainHandler.removeCallbacks(foregroundHoldTimeoutRunnable)
        val holdMs = foregroundHoldRemainingMs(p)
        if (holdMs > 0L) {
            mainHandler.postDelayed(foregroundHoldTimeoutRunnable, holdMs)
            return
        }
        // Hindari memaksa startForegroundService() dari latar belakang saat pemutaran tidak aktif
        // (mencegah FATAL ForegroundServiceStartNotAllowedException pada Android 12-16 / HyperOS OS3).
        val isAllowedInBg = MupaMediaSessionBridge.isAppForeground || p.isPlaying
        // v8.4.1: selama pemulihan/buffering di latar belakang, layanan HARUS tetap foreground. Bila lepas, OS boleh
        // membekukan proses (retry tidak pernah jalan) dan Android 15+ menolak permintaan fokus audio berikutnya.
        val holdForRecovery = p.playWhenReady && p.playbackState != Player.STATE_ENDED &&
            (isRecoveryPending() || p.playbackState == Player.STATE_BUFFERING)
        val keepForeground = when {
            holdForRecovery -> true
            startInForegroundRequired && (isAllowedInBg || (p.playWhenReady && p.playbackState == Player.STATE_READY)) -> true
            !isAllowedInBg -> false
            else -> recoveryPolicy.isAwaitingNetworkRecovery || p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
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
                            p.pause()
                        } else {
                            p.currentMediaItem?.mediaId?.takeIf { it.isNotBlank() }?.let {
                                recoveryPolicy.onUserManualPlayOrSkip(it)
                            }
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
        if (!recoveryPolicy.isAwaitingNetworkRecovery && (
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
        isPlaybackActive = false
        mainHandler.removeCallbacksAndMessages(null)
        releaseOutageWakeLock()
        streamPreloader?.cancel()
        streamPreloader = null
        sharedCacheDataSourceFactory = null
        serviceScope.cancel()
        runCatching { player?.removeListener(serviceRecoveryListener) }
        MupaMediaSessionBridge.onApplyPlaybackParameters = null
        MupaMediaSessionBridge.attachSessionRefresher(null)
        MupaMediaSessionBridge.onRetryPlayback = null
        MupaMediaSessionBridge.onDeclineOfflineBackup = null
        MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)
        mediaLibrarySession?.release()
        mediaLibrarySession = null
        crossfadeEngine?.release()
        crossfadeEngine = null
        runCatching {
            streamingHttpClient?.dispatcher?.apply {
                cancelAll()
                executorService.shutdown()
            }
            streamingHttpClient?.connectionPool?.evictAll()
        }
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
        if (MupaHyperEngineConfig.preferOfflineWhenStreaming || trackId == outageFallback.onDeviceId) {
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
        val shouldEvictDiskCache = evictCacheBeforeResumeTrackIds.remove(trackId)
        val activeQualityTag = currentStreamQualityTag()
        if (shouldEvictDiskCache) {
            runCatching { audioCache.evictTrack(trackId) }
        } else if (!shouldForceRefresh) {
            // v5.4.0 Cache-First 0ms (setara Mochy): bila seluruh lagu sudah tersimpan utuh di SimpleCache disk,
            // langsung putar dari disk dalam 0ms TANPA memanggil InnerTube / jaringan sama sekali!
            val cachedKey = audioCache.findWholeCachedKey(trackId, dataSpec.position, activeQualityTag)
            if (cachedKey != null) {
                return dataSpec.buildUpon()
                    .setKey(cachedKey)
                    .build()
            }
        }

        val resumeByteOffset = if (shouldForceRefresh) {
            refusedByteOffsets[trackId] ?: 0L
        } else {
            refusedByteOffsets.remove(trackId)
            0L
        }
        val lookupRequest = StreamLookupRequest(
            trackId = trackId,
            resumeByteOffset = resumeByteOffset,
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
            withTimeout(12_500L) {
                providerRegistry.resolve(
                    lookupRequest,
                    forceRefresh = shouldForceRefresh,
                    totalBudgetMs = 12_000L,
                    isPreload = false,
                )
            }
        }.getOrElse { err ->
            throw IOException("Gagal menyelesaikan stream untuk $trackId: ${err.message}", err)
        }

        // Hanya simpan permanen ke cache disk bila berasal dari InnerTube terverifikasi;
        // hasil fallback sementara maupun FLAC besar memakai kunci sementara agar cache reguler tidak tergusur!
        val isFlacStream = outcome.providerId == "monochrome" ||
            outcome.stream.mimeType?.contains("flac", ignoreCase = true) == true
        val resolvedQualityTag = if (lookupRequest.quality == com.xeno.mupa.streaming.api.AudioQualityPreference.LOW) {
            "low"
        } else {
            "high"
        }
        val cacheKey = when {
            isFlacStream -> "mupa_tmp_flac_${trackId}_${System.currentTimeMillis() / 300_000L}"
            outcome.providerId == "innertube" || outcome.providerId == "cache" ->
                audioCache.buildCacheKey(trackId, outcome.stream.mimeType, resolvedQualityTag)
            else ->
                "mupa_tmp_${outcome.providerId}_${trackId}_${System.currentTimeMillis() / 60_000L}"
        }

        val resolvedUri = Uri.parse(outcome.stream.url)
        val resolvedLength = resolvedUri.getQueryParameter("clen")?.toLongOrNull()
            ?: outcome.stream.headers.entries
                .firstOrNull { it.key.equals("Content-Length", ignoreCase = true) }
                ?.value?.toLongOrNull()
        val specBuilder = dataSpec.buildUpon()
            .setUri(resolvedUri)
            .setKey(cacheKey)
            .setHttpRequestHeaders(outcome.stream.headers)
        if (resolvedLength != null && resolvedLength > 0L) {
            val cachedLength = runCatching {
                ContentMetadata.getContentLength(audioCache.simpleCache.getContentMetadata(cacheKey))
            }.getOrDefault(C.LENGTH_UNSET.toLong())
            if (cachedLength > 0L && cachedLength != resolvedLength) {
                runCatching { audioCache.simpleCache.removeResource(cacheKey) }
            }
            specBuilder.setCustomData(ResolvedContentLength(resolvedLength))
        }
        return specBuilder.build()
    }

    companion object {
        @Volatile
        var isPlaybackActive: Boolean = false
            internal set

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
        private const val STALL_POLL_INTERVAL_MS = 1_500L
        private const val PHONE_NOTICE_MS = 12_000L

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
