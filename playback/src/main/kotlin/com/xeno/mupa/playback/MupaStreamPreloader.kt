package com.xeno.mupa.playback

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * Polite cooperative stream preloader for Mupa V8.2 (NET_COMPARE §4.4).
 *
 * Clean-room invariants:
 * - Rapid-skip cancellation: every `scheduleNext` cancels the previous preload job immediately
 *   and waits `START_DELAY_MS` (4,000 ms) before resolving or downloading.
 * - Hard gates: aborts immediately if offline, Data Saver (Mupa or OS) is active, or device is
 *   power-restricted (Battery Saver / Xiaomi `POWER_SAVE_MODE_OPEN` / battery <= 15% unplugged).
 * - Active-track-first cooperative yielding: before each track AND during disk prewarm reads,
 *   yields `YIELD_POLL_MS` (500 ms) whenever the active player is not `STATE_READY && !isLoading`
 *   with sufficient buffered headroom.
 * - Metered vs Wi-Fi quotas:
 *   - Cellular (metered): max 1 track, 160 KB.
 *   - Wi-Fi (unmetered): 1..3 tracks, 256..384 KB depending on active profile.
 */
class MupaStreamPreloader(
    private val scope: CoroutineScope,
    private val isNetworkOnline: () -> Boolean,
    private val isMetered: () -> Boolean,
    private val isDataSaverActive: () -> Boolean,
    private val isPowerRestricted: () -> Boolean,
    private val isPlayerStableAndIdle: suspend () -> Boolean,
    private val resolveStreamUrl: suspend (track: Track, budgetMs: Long) -> ResolvedStream?,
    private val warmStreamHead: suspend (
        cacheKey: String,
        url: String,
        maxBytes: Long,
        shouldYield: suspend () -> Boolean,
    ) -> Long,
    private val buildCacheKey: (track: Track, mimeType: String?) -> String = { track, mime ->
        MupaAudioCache.buildStreamCacheKey(track.id, mime)
    },
    private val wifiMaxTracks: () -> Int = { defaultWifiTrackQuota() },
    private val wifiMaxBytes: () -> Long = { defaultWifiWarmBytes() },
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val delayFn: suspend (Long) -> Unit = { delay(it) },
    private val maxPlayerWaitMs: Long = DEFAULT_MAX_PLAYER_WAIT_MS,
) {
    private val jobLock = Any()

    @Volatile
    private var activeJob: Job? = null

    /**
     * Cancels any in-flight preload immediately and schedules polite preloading of upcoming
     * streaming tracks after `START_DELAY_MS` (4,000 ms).
     */
    fun scheduleNext(currentTrackId: String, upcomingTracks: List<Track>): Job? {
        val candidates = upcomingTracks
            .asSequence()
            .filter { it.sourceType == AudioSourceType.STREAMING }
            .filter { it.id.isNotBlank() && it.id != currentTrackId }
            .distinctBy { it.id }
            .take(WIFI_MAX_TRACKS_CAP)
            .toList()

        synchronized(jobLock) {
            activeJob?.cancel()
            activeJob = null
            if (candidates.isEmpty()) return null

            val job = scope.launch {
                runPreloadCycle(candidates)
            }
            activeJob = job
            return job
        }
    }

    /** Cancels any currently scheduled or running preload job. */
    fun cancel() {
        synchronized(jobLock) {
            activeJob?.cancel()
            activeJob = null
        }
    }

    fun isPreloading(): Boolean = activeJob?.isActive == true

    private fun canPreloadNow(): Boolean =
        isNetworkOnline() && !isDataSaverActive() && !isPowerRestricted()

    private suspend fun runPreloadCycle(candidates: List<Track>) {
        // 1. Wait 4s to survive rapid skips and let active track claim full radio/CPU.
        delayFn(START_DELAY_MS)
        coroutineContext.ensureActive()

        // 2. Check hard gates immediately after start delay.
        if (!canPreloadNow()) return

        // 3. Wait until active player is stable & idle.
        if (!awaitPlayerStableAndIdle()) return

        // 4. Determine metered vs Wi-Fi quotas.
        val metered = isMetered()
        val maxTracks = if (metered) {
            CELLULAR_MAX_TRACKS
        } else {
            wifiMaxTracks().coerceIn(1, WIFI_MAX_TRACKS_CAP)
        }
        val targetBytes = if (metered) {
            CELLULAR_PREWARM_BYTES
        } else {
            wifiMaxBytes().coerceIn(WIFI_MIN_PREWARM_BYTES, WIFI_MAX_PREWARM_BYTES)
        }

        // 5. Resolve and cooperatively warm each eligible upcoming track.
        for (track in candidates.take(maxTracks)) {
            coroutineContext.ensureActive()
            if (!canPreloadNow()) return
            if (!awaitPlayerStableAndIdle()) return

            val resolved = try {
                resolveStreamUrl(track, PRELOAD_RESOLVE_BUDGET_MS)
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                quietly { android.util.Log.d(TAG, "Preload resolve skipped for ${track.id}: ${err.message}") }
                null
            } ?: continue

            if (resolved.url.isBlank()) continue
            coroutineContext.ensureActive()
            if (!canPreloadNow()) return
            if (!awaitPlayerStableAndIdle()) return

            val cacheKey = buildCacheKey(track, resolved.mimeType)
            try {
                warmStreamHead(cacheKey, resolved.url, targetBytes) {
                    if (!canPreloadNow()) {
                        throw PreloadGateClosedException()
                    }
                    !isPlayerStableAndIdle()
                }
            } catch (_: PreloadGateClosedException) {
                // Hard gate closed mid-prewarm (e.g., offline, Data Saver, or battery saver engaged).
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Throwable) {
                quietly { android.util.Log.d(TAG, "Preload warm skipped for ${track.id}: ${err.message}") }
            }
        }
    }

    private suspend fun awaitPlayerStableAndIdle(): Boolean {
        val waitStart = clockMs()
        while (!isPlayerStableAndIdle()) {
            coroutineContext.ensureActive()
            if (!canPreloadNow()) return false
            if (maxPlayerWaitMs > 0L && (clockMs() - waitStart) >= maxPlayerWaitMs) {
                return false
            }
            delayFn(YIELD_POLL_MS)
        }
        return canPreloadNow()
    }

    private class PreloadGateClosedException : CancellationException("Preload gate closed")

    companion object {
        private const val TAG = "MupaStreamPreloader"
        const val START_DELAY_MS: Long = 4_000L
        const val YIELD_POLL_MS: Long = 500L
        const val PRELOAD_RESOLVE_BUDGET_MS: Long = 7_000L
        const val DEFAULT_MAX_PLAYER_WAIT_MS: Long = 60_000L

        const val CELLULAR_MAX_TRACKS: Int = 1
        const val CELLULAR_PREWARM_BYTES: Long = 163_840L // 160 KB (~10s @ 128 kbps)

        const val WIFI_MAX_TRACKS_CAP: Int = 3
        const val WIFI_MIN_PREWARM_BYTES: Long = 262_144L // 256 KB
        const val WIFI_MAX_PREWARM_BYTES: Long = 393_216L // 384 KB

        fun defaultWifiTrackQuota(): Int = when {
            MupaHyperEngineConfig.isUnliActive || MupaHyperEngineConfig.isOverdriveAudioOn -> 3
            MupaHyperEngineConfig.isEnabled -> 2
            else -> 1
        }

        fun defaultWifiWarmBytes(): Long = when {
            MupaHyperEngineConfig.isUnliActive || MupaHyperEngineConfig.isOverdriveAudioOn -> WIFI_MAX_PREWARM_BYTES
            else -> WIFI_MIN_PREWARM_BYTES
        }
    }
}
