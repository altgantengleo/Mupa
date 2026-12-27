package com.xeno.mupa.debug

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaNetworkAbConfig
import com.xeno.mupa.performance.MupaDualNetworkEngine
import com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner
import com.xeno.mupa.playback.MupaCronetEngineHolder
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaPlaybackService
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Debug-only ADB benchmark receiver (lives in `app/src/debug` -> 0 bytes in release APK).
 *
 * Supported ADB broadcasts (`adb -s emulator-5554 shell am broadcast -n com.xeno.mupa.debug/com.xeno.mupa.debug.MupaNetBenchReceiver ...`):
 * 1. `com.xeno.mupa.debug.BENCH_SET_AB`
 *    Extras: `reset` (bool), `cronet` (bool), `dns_cache` (bool), `dual_net` (bool),
 *            `chunking` (bool), `start_buffer_ms` (int; <=0 or "auto" clears override).
 * 2. `com.xeno.mupa.debug.BENCH_PLAY_CORPUS`
 *    Extras: `track_id` (String, required), `title` (String), `artist` (String),
 *            `duration_ms` (Long/Int/String), `clear_cache` (bool, default true),
 *            `keep_verified_id` (bool, default false).
 * 3. `com.xeno.mupa.debug.BENCH_STOP`
 * 4. `com.xeno.mupa.debug.BENCH_DIAGNOSE`
 */
class MupaNetBenchReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext ?: context
        ensureDiagnosticsAttached()

        when (action) {
            ACTION_BENCH_SET_AB -> handleSetAb(appContext, intent.extras)
            ACTION_BENCH_PLAY_CORPUS -> handlePlayCorpus(appContext, intent.extras)
            ACTION_BENCH_STOP -> handleStop(appContext)
            ACTION_BENCH_DIAGNOSE -> handleDiagnose()
        }
    }

    private fun handleSetAb(appContext: Context, extras: Bundle?) {
        if (extras != null) {
            if (readBooleanExtra(extras, "reset") == true) {
                MupaNetworkAbConfig.resetDefaults()
                MupaHyperEngineConfig.isEnabled = false
                MupaDualNetworkEngine.setEnabled(appContext, false)
                MupaCronetEngineHolder.resetCronetCircuitBreaker()
            }
            readBooleanExtra(extras, "cronet")?.let { enabled ->
                MupaNetworkAbConfig.cronetEnabled = enabled
                if (enabled) {
                    MupaCronetEngineHolder.ensureInitializedAsync(appContext)
                }
                MupaCronetEngineHolder.resetCronetCircuitBreaker()
            }
            readBooleanExtra(extras, "dns_cache")?.let { enabled ->
                MupaNetworkAbConfig.customDnsCacheEnabled = enabled
                if (enabled) {
                    MupaHyperEngineConfig.isEnabled = true
                }
            }
            readBooleanExtra(extras, "dual_net")?.let { enabled ->
                MupaNetworkAbConfig.dualNetworkFailoverEnabled = enabled
                MupaDualNetworkEngine.setEnabled(appContext, enabled)
            }
            readBooleanExtra(extras, "chunking")?.let { MupaNetworkAbConfig.chunkedRangeEnabled = it }
            if (extras.containsKey("start_buffer_ms")) {
                val raw = extras.get("start_buffer_ms")
                val parsed = when (raw) {
                    is Int -> raw
                    is Long -> raw.toInt()
                    is String -> if (raw.equals("auto", ignoreCase = true) || raw.equals("null", ignoreCase = true)) 0 else raw.toIntOrNull()
                    else -> null
                }
                if (parsed != null) {
                    MupaNetworkAbConfig.overrideStartBufferMs = if (parsed > 0) parsed else null
                }
            }
        }
        val bufText = MupaNetworkAbConfig.overrideStartBufferMs?.toString() ?: "auto"
        Log.i(
            TAG,
            "EVENT=AB_CONFIG cronet=${MupaNetworkAbConfig.cronetEnabled} " +
                "quicReady=${MupaCronetEngineHolder.isQuicReady} " +
                "dnsCache=${MupaNetworkAbConfig.customDnsCacheEnabled} " +
                "dnsHits=${MupaHyperEngineConfig.dnsCacheHits} " +
                "dualNet=${MupaNetworkAbConfig.dualNetworkFailoverEnabled} " +
                "dualNetWarm=${MupaDualNetworkEngine.isCellularWarm} " +
                "chunking=${MupaNetworkAbConfig.chunkedRangeEnabled} " +
                "startBufferMs=$bufText " +
                "transport=\"${sanitize(MupaMediaSessionBridge.streamingTransportLabel)}\" " +
                "tMs=${SystemClock.elapsedRealtime()}",
        )
    }

    private fun handlePlayCorpus(appContext: Context, extras: Bundle?) {
        val trackId = extras?.getString("track_id")?.trim().orEmpty()
        if (trackId.isBlank()) {
            Log.w(TAG, "EVENT=BENCH_ERROR reason=\"missing_track_id\" tMs=${SystemClock.elapsedRealtime()}")
            return
        }
        val title = extras?.getString("title")?.trim().orEmpty().ifBlank { trackId }
        val artist = extras?.getString("artist")?.trim().orEmpty()
        val durationMs = readLongExtra(extras, "duration_ms") ?: 0L
        val clearCache = readBooleanExtra(extras, "clear_cache") ?: true
        val keepVerifiedId = readBooleanExtra(extras, "keep_verified_id") ?: false
        val category = classifyTrackCategory(trackId)

        val pending = goAsync()
        benchScope.launch {
            try {
                if (clearCache) {
                    MupaNetworkDiagnosticsRunner.clearCachesForBench(
                        trackId = trackId,
                        clearVerifiedId = !keepVerifiedId,
                    )
                }
                withBenchController(
                    appContext = appContext,
                    onFailure = { runCatching { pending.finish() } },
                ) { controller ->
                    try {
                        controller.stop()
                        controller.clearMediaItems()
                        val mediaItem = MupaPlaybackService.buildMediaItem(
                            trackId = trackId,
                            title = title,
                            artist = artist,
                            durationMs = durationMs,
                        )
                        val tapMs = SystemClock.elapsedRealtime()
                        synchronized(sessionLock) {
                            activeTrackId = trackId
                            activeCategory = category
                            activeTapElapsedMs = tapMs
                            activeHadFirstReady = false
                            activeRebufferCount = 0
                        }
                        Log.i(
                            TAG,
                            "EVENT=TAP_PLAY trackId=$trackId cat=$category clearCache=$clearCache " +
                                "keepVerifiedId=$keepVerifiedId title=\"${sanitize(title)}\" " +
                                "artist=\"${sanitize(artist)}\" durMs=$durationMs tMs=$tapMs",
                        )
                        controller.setMediaItem(mediaItem)
                        controller.prepare()
                        controller.play()
                    } finally {
                        runCatching { pending.finish() }
                    }
                }
            } catch (t: Throwable) {
                Log.e(
                    TAG,
                    "EVENT=BENCH_ERROR trackId=$trackId reason=\"${sanitize(t.message ?: t.javaClass.simpleName)}\" " +
                        "tMs=${SystemClock.elapsedRealtime()}",
                )
                runCatching { pending.finish() }
            }
        }
    }

    private fun handleStop(appContext: Context) {
        val pending = goAsync()
        withBenchController(
            appContext = appContext,
            onFailure = { runCatching { pending.finish() } },
        ) { controller ->
            try {
                controller.stop()
                controller.clearMediaItems()
                synchronized(sessionLock) {
                    activeTrackId = null
                    activeHadFirstReady = false
                    activeRebufferCount = 0
                }
                Log.i(TAG, "EVENT=BENCH_STOP tMs=${SystemClock.elapsedRealtime()}")
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    private fun handleDiagnose() {
        val pending = goAsync()
        benchScope.launch {
            try {
                val summary = MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                Log.i(TAG, "EVENT=DIAG_RESULT summary=\"${sanitize(summary)}\" tMs=${SystemClock.elapsedRealtime()}")
            } catch (t: Throwable) {
                Log.e(
                    TAG,
                    "EVENT=DIAG_ERROR msg=\"${sanitize(t.message ?: t.javaClass.simpleName)}\" " +
                        "tMs=${SystemClock.elapsedRealtime()}",
                )
            } finally {
                runCatching { pending.finish() }
            }
        }
    }

    companion object {
        const val TAG = "MupaNetBench"
        const val ACTION_BENCH_SET_AB = "com.xeno.mupa.debug.BENCH_SET_AB"
        const val ACTION_BENCH_PLAY_CORPUS = "com.xeno.mupa.debug.BENCH_PLAY_CORPUS"
        const val ACTION_BENCH_STOP = "com.xeno.mupa.debug.BENCH_STOP"
        const val ACTION_BENCH_DIAGNOSE = "com.xeno.mupa.debug.BENCH_DIAGNOSE"

        private val benchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val sessionLock = Any()

        @Volatile
        private var diagnosticsAttached = false

        @Volatile
        private var cachedController: MediaController? = null

        @Volatile
        private var pendingFuture: ListenableFuture<MediaController>? = null

        private var activeTrackId: String? = null
        private var activeCategory: String = "other"
        private var activeTapElapsedMs: Long = 0L
        private var activeHadFirstReady: Boolean = false
        private var activeRebufferCount: Int = 0

        private val benchPlayerListener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val ctrl = cachedController ?: return
                val now = SystemClock.elapsedRealtime()
                val mediaId = ctrl.currentMediaItem?.mediaId ?: synchronized(sessionLock) { activeTrackId }.orEmpty()
                val stateLabel = when (playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> "READY"
                    Player.STATE_ENDED -> "ENDED"
                    else -> "UNKNOWN_$playbackState"
                }
                val posMs = ctrl.currentPosition.coerceAtLeast(0L)
                val bufMs = ctrl.bufferedPosition.coerceAtLeast(0L)
                val playWhenReady = ctrl.playWhenReady
                val isPlaying = ctrl.isPlaying

                var emitFirstAudioTtfa: Long? = null
                var emitRebufferNum: Int? = null
                var cat = classifyTrackCategory(mediaId)
                synchronized(sessionLock) {
                    if (activeTrackId != null && (mediaId.isBlank() || mediaId == activeTrackId)) {
                        cat = activeCategory
                        if (playbackState == Player.STATE_READY && playWhenReady && !activeHadFirstReady) {
                            activeHadFirstReady = true
                            emitFirstAudioTtfa = (now - activeTapElapsedMs).coerceAtLeast(0L)
                        } else if (playbackState == Player.STATE_BUFFERING && activeHadFirstReady && playWhenReady) {
                            activeRebufferCount += 1
                            emitRebufferNum = activeRebufferCount
                        }
                    }
                }

                Log.i(
                    TAG,
                    "EVENT=PLAYER_STATE trackId=$mediaId cat=$cat state=$stateLabel " +
                        "playWhenReady=$playWhenReady isPlaying=$isPlaying posMs=$posMs bufMs=$bufMs tMs=$now",
                )
                emitFirstAudioTtfa?.let { ttfa ->
                    Log.i(
                        TAG,
                        "EVENT=FIRST_AUDIO trackId=$mediaId cat=$cat ttfaMs=$ttfa posMs=$posMs bufMs=$bufMs " +
                            "transport=\"${sanitize(MupaMediaSessionBridge.streamingTransportLabel)}\" tMs=$now",
                    )
                }
                emitRebufferNum?.let { count ->
                    Log.i(
                        TAG,
                        "EVENT=REBUFFER trackId=$mediaId cat=$cat count=$count posMs=$posMs bufMs=$bufMs tMs=$now",
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val ctrl = cachedController
                val now = SystemClock.elapsedRealtime()
                val mediaId = ctrl?.currentMediaItem?.mediaId ?: synchronized(sessionLock) { activeTrackId }.orEmpty()
                val cat = classifyTrackCategory(mediaId)
                Log.w(
                    TAG,
                    "EVENT=PLAYER_ERROR trackId=$mediaId cat=$cat errorCode=${error.errorCodeName} " +
                        "msg=\"${sanitize(error.message ?: error.javaClass.simpleName)}\" tMs=$now",
                )
            }
        }

        fun ensureDiagnosticsAttached() {
            if (diagnosticsAttached) return
            diagnosticsAttached = true
            MupaStreamingDiagnostics.isDebugLoggingEnabled = true
            MupaStreamingDiagnostics.onNetBenchEvent = { event, kv ->
                val suffix = if (kv.isBlank()) "" else " $kv"
                Log.i(TAG, "EVENT=$event$suffix tMs=${SystemClock.elapsedRealtime()}")
            }
        }

        private fun withBenchController(
            appContext: Context,
            onFailure: () -> Unit = {},
            onReady: (MediaController) -> Unit,
        ) {
            val mainExec = ContextCompat.getMainExecutor(appContext)
            try {
                mainExec.execute {
                    try {
                        val existing = cachedController
                        if (existing != null && existing.isConnected) {
                            onReady(existing)
                            return@execute
                        }
                        cachedController = null
                        val future = pendingFuture ?: MediaController.Builder(
                            appContext,
                            SessionToken(appContext, ComponentName(appContext, MupaPlaybackService::class.java)),
                        ).buildAsync().also { pendingFuture = it }

                        future.addListener(
                            {
                                val ctrl = runCatching { future.get() }.getOrNull()
                                if (pendingFuture === future) pendingFuture = null
                                if (ctrl != null) {
                                    if (cachedController !== ctrl) {
                                        cachedController = ctrl
                                        ctrl.addListener(benchPlayerListener)
                                    }
                                    onReady(ctrl)
                                } else {
                                    Log.e(
                                        TAG,
                                        "EVENT=BENCH_ERROR reason=\"controller_connect_failed\" tMs=${SystemClock.elapsedRealtime()}",
                                    )
                                    onFailure()
                                }
                            },
                            mainExec,
                        )
                    } catch (t: Throwable) {
                        Log.e(
                            TAG,
                            "EVENT=BENCH_ERROR reason=\"${sanitize(t.message ?: t.javaClass.simpleName)}\" tMs=${SystemClock.elapsedRealtime()}",
                        )
                        onFailure()
                    }
                }
            } catch (t: Throwable) {
                Log.e(
                    TAG,
                    "EVENT=BENCH_ERROR reason=\"${sanitize(t.message ?: t.javaClass.simpleName)}\" tMs=${SystemClock.elapsedRealtime()}",
                )
                onFailure()
            }
        }

        internal fun classifyTrackCategory(trackId: String): String = when {
            trackId.startsWith("dz_", ignoreCase = true) -> "dz"
            trackId.startsWith("it_", ignoreCase = true) -> "it"
            VerifiedStreamIdStore.isYouTubeVideoId(trackId) -> "yt"
            else -> "other"
        }

        private fun readBooleanExtra(extras: Bundle?, key: String): Boolean? {
            if (extras == null || !extras.containsKey(key)) return null
            return when (val v = extras.get(key)) {
                is Boolean -> v
                is String -> when {
                    v.equals("true", ignoreCase = true) || v == "1" -> true
                    v.equals("false", ignoreCase = true) || v == "0" -> false
                    else -> null
                }
                is Number -> v.toInt() != 0
                else -> null
            }
        }

        private fun readLongExtra(extras: Bundle?, key: String): Long? {
            if (extras == null || !extras.containsKey(key)) return null
            return when (val v = extras.get(key)) {
                is Long -> v
                is Int -> v.toLong()
                is String -> v.toLongOrNull()
                else -> null
            }
        }

        private fun sanitize(raw: String): String =
            raw.replace('"', '\'').replace('\n', ' ').replace('\r', ' ').trim()
    }
}
