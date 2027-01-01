@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.xeno.mupa.playback

import androidx.media3.common.ParserException
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.xeno.mupa.streaming.api.StreamingError
import java.io.EOFException
import java.io.FileNotFoundException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.math.roundToLong
import kotlin.random.Random

enum class FailureClass {
    DNS,
    CONNECT,
    READ_TIMEOUT,
    HTTP_403,
    HTTP_404,
    HTTP_410,
    HTTP_416,
    HTTP_429,
    HTTP_5XX,
    CONTAINER_PARSE,
    DECODER_AUDIO_TRACK,
    UNSUPPORTED_CODEC,
    OTHER,
}

sealed class RecoveryAction {
    data class WaitForNetwork(val reason: String) : RecoveryAction()

    /**
     * v8.4.0: the OS still reports the network as online but nothing gets through (lift, train, tunnel).
     * No connectivity callback will fire when the signal returns, so [retry] probes on a slow, bounded backoff.
     */
    data class WaitForSignal(val retry: RetryTrack, val attempt: Int) : RecoveryAction()

    data class RetryTrack(
        val delayMs: Long,
        val evictUrlCache: Boolean = false,
        val evictAudioDiskCache: Boolean = false,
        val evictVerifiedId: Boolean = false,
        val evictHttpPool: Boolean = false,
        val rotateProfile: Boolean = false,
        val demoteProfileAndClearVisitor: Boolean = false,
        val restartFromZero: Boolean = false,
        val resetRendererOnly: Boolean = false,
        val resetProviderBreakers: Boolean = false,
    ) : RecoveryAction()

    data class FailoverRateLimited(val cooldownMs: Long) : RecoveryAction()

    data class TerminalFailure(val reason: String) : RecoveryAction()
}

/**
 * Pure Kotlin single retry table and watchdog state machine for Mupa V8.2 (docs/NET_COMPARE.md §4.3).
 *
 * Enforces:
 * - Global per-track cap [MAX_RETRY_PER_SONG] = 3 (sum of `onPlayerError` recoveries + watchdog rescues).
 * - Per-class backoff & cache/URL/profile eviction rules for all 11 failure rows.
 * - Track budget resets ONLY on smooth playback >= 5,000 ms or explicit user play/skip (never on
 *   connectivity capability ticks).
 * - Watchdog thresholds strictly exceed streaming readTimeout and resolver budgets (>= 25s buffering / >= 10s ready-freeze)
 *   and pause when offline, paused, or audio-focus suppressed.
 * - Network restoration NEVER auto-resumes paused or suppressed playback.
 * - ExoPlayer LoadErrorHandlingPolicy performs 0 retries on classified streaming errors so Recovery
 *   is the single retry owner.
 */
class MupaPlaybackRecoveryPolicy(
    private val dnsJitterFactorProvider: () -> Double = { Random.nextDouble(-0.20, 0.20) },
    private val rateLimitJitterMsProvider: () -> Long = { Random.nextLong(0L, 2_001L) },
) {
    private data class TrackRecoveryState(
        var totalRetries: Int = 0,
        var watchdogRescues: Int = 0,
        var signalRetries: Int = 0,
        var resumedAfterOutage: Boolean = false,
        val classRetries: MutableMap<FailureClass, Int> = mutableMapOf(),
    )

    private val lock = Any()
    private val trackStates = LinkedHashMap<String, TrackRecoveryState>()

    @Volatile
    private var awaitingNetworkRecovery: Boolean = false

    @Volatile
    private var awaitingNetworkTrackId: String? = null

    val isAwaitingNetworkRecovery: Boolean
        get() = awaitingNetworkRecovery

    fun getTrackRetryCount(trackId: String): Int = synchronized(lock) {
        trackStates[trackId]?.totalRetries ?: 0
    }

    fun getWatchdogRescueCount(trackId: String): Int = synchronized(lock) {
        trackStates[trackId]?.watchdogRescues ?: 0
    }

    /**
     * Returns `false` (`C.TIME_UNSET`) for ALL classified streaming errors so
     * `MupaResilientLoadErrorPolicy` delegates immediately to this Recovery policy (zero L6 double-retry).
     */
    fun shouldLoadErrorPolicyRetry(error: Throwable): Boolean {
        val failureClass = classify(error)
        return when (failureClass) {
            FailureClass.DNS,
            FailureClass.CONNECT,
            FailureClass.READ_TIMEOUT,
            FailureClass.HTTP_403,
            FailureClass.HTTP_404,
            FailureClass.HTTP_410,
            FailureClass.HTTP_416,
            FailureClass.HTTP_429,
            FailureClass.HTTP_5XX,
            FailureClass.CONTAINER_PARSE,
            FailureClass.DECODER_AUDIO_TRACK,
            FailureClass.UNSUPPORTED_CODEC,
            FailureClass.OTHER -> false
        }
    }

    /** Pencarian berhasil dijalankan, tetapi lagunya memang tidak ada di sumber. */
    fun isSongNotFound(error: Throwable): Boolean = collectCauseChain(error).any { it is StreamingError.Unavailable }

    fun classify(error: Throwable): FailureClass {
        val playbackErrorCode = (error as? PlaybackException)?.errorCode
        return classifyPlaybackError(
            errorCode = playbackErrorCode,
            error = error,
            httpResponseCode = null,
        )
    }

    fun classifyPlaybackError(
        errorCode: Int?,
        error: Throwable? = null,
        httpResponseCode: Int? = null,
    ): FailureClass {
        val chain = error?.let { collectCauseChain(it) }.orEmpty()

        val httpCode = httpResponseCode ?: chain
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
            ?.responseCode

        if (httpCode != null) {
            when (httpCode) {
                403 -> return FailureClass.HTTP_403
                404 -> return FailureClass.HTTP_404
                410 -> return FailureClass.HTTP_410
                416 -> return FailureClass.HTTP_416
                429 -> return FailureClass.HTTP_429
                in 500..599 -> return FailureClass.HTTP_5XX
            }
        }

        if (chain.any { it is StreamingError.RateLimited }) {
            return FailureClass.HTTP_429
        }

        when (errorCode) {
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> return FailureClass.CONTAINER_PARSE

            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> return FailureClass.UNSUPPORTED_CODEC

            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED,
            PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED -> return FailureClass.DECODER_AUDIO_TRACK
        }

        if (chain.any { it is ParserException }) {
            return FailureClass.CONTAINER_PARSE
        }

        for (cause in chain) {
            when (cause) {
                is UnknownHostException -> return FailureClass.DNS
                is ConnectException,
                is NoRouteToHostException,
                is PortUnreachableException -> return FailureClass.CONNECT
                is SocketTimeoutException -> {
                    val msg = cause.message?.lowercase().orEmpty()
                    return if (msg.contains("connect")) FailureClass.CONNECT else FailureClass.READ_TIMEOUT
                }
                is EOFException,
                is SocketException,
                is ProtocolException -> return FailureClass.READ_TIMEOUT
                is FileNotFoundException -> return FailureClass.HTTP_404
            }
        }

        // Resolver failures without a java.net cause (profile timeout, spent budget, breaker cooling down).
        if (chain.any { it is StreamingError.Network || it is StreamingError.CircuitOpen }) {
            return FailureClass.READ_TIMEOUT
        }

        return when (errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> FailureClass.CONNECT
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> FailureClass.READ_TIMEOUT
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> FailureClass.HTTP_404
            else -> FailureClass.OTHER
        }
    }

    fun extractRetryAfterSeconds(error: Throwable?): Long? {
        if (error == null) return null
        val chain = collectCauseChain(error)
        chain.filterIsInstance<StreamingError.RateLimited>()
            .firstOrNull()
            ?.retryAfterSeconds
            ?.let { return it }

        val httpEx = chain.filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
        return httpEx?.headerFields?.let { extractRetryAfterSeconds(it) }
    }

    fun extractRetryAfterSeconds(headers: Map<String, List<String>>): Long? {
        val headerValue = headers.entries
            .firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
            ?.value
            ?.firstOrNull()
            ?.trim()
        return headerValue?.toLongOrNull()
    }

    fun onPlayerError(
        trackId: String,
        error: Throwable,
        networkHealth: NetworkHealth,
        playWhenReady: Boolean,
        isSuppressed: Boolean = false,
        isCatalogTrack: Boolean = false,
        bytesPlayed: Long = 0L,
        isNetworkValidated: Boolean = networkHealth == NetworkHealth.ONLINE,
    ): RecoveryAction {
        val failureClass = classify(error)
        val retryAfterSec = if (failureClass == FailureClass.HTTP_429) extractRetryAfterSeconds(error) else null
        return onPlayerError(
            trackId = trackId,
            failureClass = failureClass,
            networkHealth = networkHealth,
            playWhenReady = playWhenReady,
            isSuppressed = isSuppressed,
            isCatalogTrack = isCatalogTrack,
            bytesPlayed = bytesPlayed,
            retryAfterSeconds = retryAfterSec,
            isNetworkValidated = isNetworkValidated,
        )
    }

    fun onPlayerError(
        trackId: String,
        failureClass: FailureClass,
        networkHealth: NetworkHealth,
        playWhenReady: Boolean,
        isSuppressed: Boolean = false,
        isCatalogTrack: Boolean = false,
        bytesPlayed: Long = 0L,
        retryAfterSeconds: Long? = null,
        isNetworkValidated: Boolean = networkHealth == NetworkHealth.ONLINE,
    ): RecoveryAction = synchronized(lock) {
        if (!playWhenReady || isSuppressed) {
            awaitingNetworkRecovery = false
            awaitingNetworkTrackId = null
            return RecoveryAction.TerminalFailure("Playback paused or suppressed")
        }
        if (failureClass == FailureClass.UNSUPPORTED_CODEC) {
            return RecoveryAction.TerminalFailure("Unsupported audio codec")
        }

        // Offline / unvalidated-degraded waiting rules (do not burn retry budget while network is down).
        val networkUnavailable = networkHealth == NetworkHealth.OFFLINE ||
            (networkHealth == NetworkHealth.DEGRADED && !isNetworkValidated)
        when (failureClass) {
            FailureClass.DNS,
            FailureClass.CONNECT,
            FailureClass.READ_TIMEOUT,
            FailureClass.HTTP_5XX,
            FailureClass.OTHER -> {
                if (networkUnavailable) {
                    armNetworkWaitLocked(trackId)
                    return RecoveryAction.WaitForNetwork("$failureClass while network is $networkHealth (validated=$isNetworkValidated)")
                }
            }
            else -> Unit
        }

        val state = getOrCreateStateLocked(trackId)
        val priorClassAttempts = state.classRetries[failureClass] ?: 0
        val nextClassAttempt = priorClassAttempts + 1

        if (failureClass == FailureClass.HTTP_429) {
            val clampedSec = (retryAfterSeconds ?: RATE_LIMIT_DEFAULT_RETRY_AFTER_SEC)
                .coerceIn(RATE_LIMIT_MIN_RETRY_AFTER_SEC, RATE_LIMIT_MAX_RETRY_AFTER_SEC)
            if (priorClassAttempts >= 1 || state.totalRetries >= MAX_RETRY_PER_SONG) {
                return RecoveryAction.TerminalFailure("Rate limited, retry in ${clampedSec}s")
            }
            val jitterMs = rateLimitJitterMsProvider().coerceIn(0L, RATE_LIMIT_MAX_JITTER_MS)
            state.classRetries[failureClass] = nextClassAttempt
            state.totalRetries += 1
            return RecoveryAction.FailoverRateLimited(cooldownMs = clampedSec * 1_000L + jitterMs)
        }

        // Lagu yang sudah berbunyi sebelum jaringan putus terbukti tersedia. Tepat setelah pulih (mis. seluler lalu
        // pindah ke Wi-Fi) penyedia bisa menjawab "tidak tersedia" sesaat: tunggu, jangan langsung menyerah.
        // Begitu juga lagu yang ditolak HTTP 403 di tengah jalan: beri beberapa percobaan lambat (sesi baru bisa lolos),
        // dibatasi supaya tidak membanjiri YouTube yang sedang meminta verifikasi.
        val isRefusedMidSong = bytesPlayed > 0L &&
            state.signalRetries < MAX_REFUSED_MID_SONG_SLOW_RETRIES &&
            (
                failureClass == FailureClass.HTTP_403 ||
                    (failureClass == FailureClass.OTHER && FailureClass.HTTP_403 in state.classRetries)
                )
        val isSignalFailure = isSignalFailure(failureClass) ||
            isRefusedMidSong ||
            (failureClass == FailureClass.OTHER && state.resumedAfterOutage && bytesPlayed > 0L)
        if (state.totalRetries >= MAX_RETRY_PER_SONG) {
            if (isSignalFailure) return waitForSignalLocked(trackId, state)
            disarmNetworkWaitLocked()
            return RecoveryAction.TerminalFailure(
                "Max retries ($MAX_RETRY_PER_SONG) reached for track $trackId",
            )
        }

        val action: RecoveryAction = when (failureClass) {
            FailureClass.DNS -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = applyDnsJitter(1_000L),
                    evictUrlCache = false,
                    evictAudioDiskCache = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = applyDnsJitter(3_000L),
                    evictUrlCache = false,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("DNS failed after 2 attempts")
            }

            FailureClass.CONNECT -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 600L,
                    evictHttpPool = false,
                    evictUrlCache = false,
                    evictAudioDiskCache = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = 2_000L,
                    evictHttpPool = true,
                    evictUrlCache = true,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("Connect failed after 2 attempts")
            }

            FailureClass.READ_TIMEOUT -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 1_000L,
                    evictUrlCache = true,
                    rotateProfile = true,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("Read timeout failed after fresh-URL retry")
            }

            FailureClass.HTTP_403 -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 250L,
                    evictUrlCache = true,
                    demoteProfileAndClearVisitor = true,
                    evictAudioDiskCache = bytesPlayed <= 0L,
                    restartFromZero = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = 1_200L,
                    evictUrlCache = true,
                    demoteProfileAndClearVisitor = true,
                    evictAudioDiskCache = bytesPlayed <= 0L,
                    restartFromZero = false,
                )
                else -> RecoveryAction.TerminalFailure("HTTP 403 persisted after 2 attempts")
            }

            FailureClass.HTTP_404 -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 300L,
                    evictUrlCache = true,
                    evictVerifiedId = isCatalogTrack,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("Track unavailable (HTTP 404)")
            }

            FailureClass.HTTP_410 -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 250L,
                    evictUrlCache = true,
                    evictAudioDiskCache = false,
                    restartFromZero = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = 1_200L,
                    evictUrlCache = true,
                    evictAudioDiskCache = false,
                    restartFromZero = false,
                )
                else -> RecoveryAction.TerminalFailure("HTTP 410 persisted after 2 attempts")
            }

            FailureClass.HTTP_416 -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 300L,
                    evictUrlCache = true,
                    evictAudioDiskCache = true,
                    restartFromZero = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = 800L,
                    evictUrlCache = true,
                    evictAudioDiskCache = true,
                    restartFromZero = true,
                )
                else -> RecoveryAction.TerminalFailure("HTTP 416 persisted after 2 attempts")
            }

            FailureClass.HTTP_5XX -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 1_000L,
                    evictUrlCache = false,
                    rotateProfile = false,
                    evictAudioDiskCache = false,
                )
                2 -> RecoveryAction.RetryTrack(
                    delayMs = 3_000L,
                    evictUrlCache = true,
                    rotateProfile = true,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("HTTP 5xx persisted after 2 attempts")
            }

            FailureClass.CONTAINER_PARSE -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 300L,
                    evictAudioDiskCache = true,
                    evictUrlCache = true,
                    rotateProfile = true,
                )
                else -> RecoveryAction.TerminalFailure("Container parse failed after clean re-fetch")
            }

            FailureClass.DECODER_AUDIO_TRACK -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 900L,
                    evictUrlCache = false,
                    evictAudioDiskCache = false,
                    evictVerifiedId = false,
                    evictHttpPool = false,
                    rotateProfile = false,
                    demoteProfileAndClearVisitor = false,
                    restartFromZero = false,
                    resetRendererOnly = true,
                )
                else -> RecoveryAction.TerminalFailure("Audio decoder/track failed after renderer reset")
            }

            FailureClass.OTHER -> when (nextClassAttempt) {
                1 -> RecoveryAction.RetryTrack(
                    delayMs = 1_000L,
                    evictUrlCache = true,
                    evictAudioDiskCache = false,
                )
                else -> RecoveryAction.TerminalFailure("Unrecoverable playback error")
            }

            FailureClass.HTTP_429,
            FailureClass.UNSUPPORTED_CODEC -> RecoveryAction.TerminalFailure("Unrecoverable failure: $failureClass")
        }

        if (action is RecoveryAction.TerminalFailure) {
            if (isSignalFailure) return waitForSignalLocked(trackId, state)
            disarmNetworkWaitLocked()
        }
        if (action is RecoveryAction.RetryTrack) {
            state.classRetries[failureClass] = nextClassAttempt
            state.totalRetries += 1
        }
        action
    }

    /**
     * Coordinated stall watchdog decision.
     * Returns `null` if offline, paused, suppressed, or below threshold.
     * v8.4.1: once the fast budget is spent it moves to the bounded slow backoff ([RecoveryAction.WaitForSignal],
     * then [RecoveryAction.TerminalFailure]) instead of leaving the player buffering forever.
     */
    fun onStallDetected(
        trackId: String,
        isBuffering: Boolean,
        stalledMs: Long,
        networkHealth: NetworkHealth,
        playWhenReady: Boolean,
        isSuppressed: Boolean,
    ): RecoveryAction? = synchronized(lock) {
        if (networkHealth == NetworkHealth.OFFLINE) return null
        if (!playWhenReady || isSuppressed) return null

        val thresholdMs = if (isBuffering) STALL_BUFFERING_THRESHOLD_MS else STALL_READY_FREEZE_THRESHOLD_MS
        if (stalledMs < thresholdMs) return null

        val state = getOrCreateStateLocked(trackId)
        if (state.watchdogRescues >= MAX_WATCHDOG_RESCUES_PER_SONG || state.totalRetries >= MAX_RETRY_PER_SONG) {
            return waitForSignalLocked(trackId, state)
        }

        state.watchdogRescues += 1
        state.totalRetries += 1

        RecoveryAction.RetryTrack(
            delayMs = 0L,
            evictUrlCache = true,
            evictAudioDiskCache = false,
            evictHttpPool = state.watchdogRescues >= 2,
            rotateProfile = true,
        )
    }

    /**
     * Resets per-track recovery budget ONLY after smooth playback >= [SMOOTH_PLAYBACK_RESET_MS] (5s).
     */
    fun onTrackPlayingSmoothly(trackId: String, continuousReadyMs: Long) {
        if (continuousReadyMs < SMOOTH_PLAYBACK_RESET_MS) return
        synchronized(lock) {
            trackStates.remove(trackId)
            if (awaitingNetworkTrackId == trackId) {
                awaitingNetworkRecovery = false
                awaitingNetworkTrackId = null
            }
        }
    }

    /**
     * Explicit user pause or audio-focus suppression disarms pending network auto-resume so a
     * paused/suppressed track never keeps foreground notification flags or auto-plays on reconnect.
     */
    fun onUserPause() {
        synchronized(lock) {
            awaitingNetworkRecovery = false
            awaitingNetworkTrackId = null
        }
    }

    /**
     * Explicit user action (manual play / skip / track retry) resets the track's recovery budget.
     */
    fun onUserManualPlayOrSkip(trackId: String) {
        synchronized(lock) {
            trackStates.remove(trackId)
            awaitingNetworkRecovery = false
            awaitingNetworkTrackId = null
        }
    }

    /**
     * Returns `true` ONLY when [isAwaitingNetworkRecovery] is armed AND the user actively wants
     * playback (`playWhenReady && !isSuppressed`). Guarantees paused/suppressed tracks never auto-play.
     */
    fun onNetworkRestored(
        playWhenReady: Boolean,
        isSuppressed: Boolean,
    ): Boolean = synchronized(lock) {
        if (!awaitingNetworkRecovery) return false
        val shouldResume = playWhenReady && !isSuppressed
        if (shouldResume) awaitingNetworkTrackId?.let { getOrCreateStateLocked(it).resumedAfterOutage = true }
        awaitingNetworkRecovery = false
        awaitingNetworkTrackId = null
        shouldResume
    }

    /** Failures that say nothing about the track itself: the request never got a usable answer. */
    fun isSignalFailure(failureClass: FailureClass): Boolean =
        failureClass == FailureClass.DNS ||
            failureClass == FailureClass.CONNECT ||
            failureClass == FailureClass.READ_TIMEOUT

    private fun waitForSignalLocked(trackId: String, state: TrackRecoveryState): RecoveryAction {
        val delayMs = SIGNAL_RETRY_DELAYS_MS.getOrNull(state.signalRetries)
        if (delayMs == null) {
            disarmNetworkWaitLocked()
            return RecoveryAction.TerminalFailure("No signal after ${state.signalRetries} slow retries")
        }
        state.signalRetries += 1
        armNetworkWaitLocked(trackId)
        return RecoveryAction.WaitForSignal(
            retry = RecoveryAction.RetryTrack(
                delayMs = delayMs,
                evictUrlCache = true,
                evictHttpPool = true,
                resetProviderBreakers = true,
            ),
            attempt = state.signalRetries,
        )
    }

    private fun disarmNetworkWaitLocked() {
        awaitingNetworkRecovery = false
        awaitingNetworkTrackId = null
    }

    private fun armNetworkWaitLocked(trackId: String) {
        awaitingNetworkRecovery = true
        awaitingNetworkTrackId = trackId
    }

    private fun getOrCreateStateLocked(trackId: String): TrackRecoveryState {
        trackStates[trackId]?.let { return it }
        if (trackStates.size >= MAX_TRACKED_STATE_ENTRIES) {
            val oldestKey = trackStates.entries.firstOrNull()?.key
            if (oldestKey != null) {
                trackStates.remove(oldestKey)
            }
        }
        return TrackRecoveryState().also { trackStates[trackId] = it }
    }

    private fun applyDnsJitter(baseDelayMs: Long): Long {
        val factor = dnsJitterFactorProvider().coerceIn(-0.20, 0.20)
        return (baseDelayMs * (1.0 + factor)).roundToLong().coerceAtLeast(1L)
    }

    private fun collectCauseChain(root: Throwable): List<Throwable> {
        val list = ArrayList<Throwable>(6)
        var current: Throwable? = root
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            if (list.any { it === current }) break
            list.add(current)
            current = current.cause
            depth += 1
        }
        return list
    }

    companion object {
        const val MAX_RETRY_PER_SONG: Int = 3

        /** Slow probes while the signal is dead: about 5 minutes in total, then playback gives up. */
        val SIGNAL_RETRY_DELAYS_MS: List<Long> =
            listOf(5_000L, 10_000L, 15_000L, 20_000L) + List(8) { 30_000L }
        /** Slow retries (5s, 10s, 15s) for a song refused with HTTP 403 after it already played. */
        const val MAX_REFUSED_MID_SONG_SLOW_RETRIES: Int = 3
        const val MAX_WATCHDOG_RESCUES_PER_SONG: Int = 2
        const val SMOOTH_PLAYBACK_RESET_MS: Long = 5_000L
        /** Must exceed one legitimate slow load: 12.5s resolve + 4s connect + 8s read. */
        const val STALL_BUFFERING_THRESHOLD_MS: Long = 25_000L
        const val STALL_READY_FREEZE_THRESHOLD_MS: Long = 10_000L
        const val RATE_LIMIT_DEFAULT_RETRY_AFTER_SEC: Long = 30L
        const val RATE_LIMIT_MIN_RETRY_AFTER_SEC: Long = 5L
        const val RATE_LIMIT_MAX_RETRY_AFTER_SEC: Long = 120L
        const val RATE_LIMIT_MAX_JITTER_MS: Long = 2_000L
        private const val MAX_TRACKED_STATE_ENTRIES: Int = 128
        private const val MAX_CAUSE_DEPTH: Int = 16
    }
}
