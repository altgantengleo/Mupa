package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.streaming.api.MupaStreamingDiagnostics
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import com.xeno.mupa.streaming.api.monotonicMillis
import com.xeno.mupa.streaming.api.remainingBudgetMs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.random.Random

/**
 * Circuit Breaker per penyedia streaming untuk mencegah kegagalan beruntun dan spam jaringan.
 */
class ProviderCircuitBreaker(
    private val failureThreshold: Int = 5,
    private val openDurationMs: Long = 25_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class BreakerState(
        val consecutiveFailures: Int = 0,
        val openedUntilMs: Long = 0L,
    )

    private val states = ConcurrentHashMap<String, BreakerState>()

    fun isOpen(providerId: String): Boolean {
        val state = states[providerId] ?: return false
        return state.openedUntilMs > clockMs()
    }

    fun recordSuccess(providerId: String) {
        states.remove(providerId)
    }

    fun resetAll() {
        states.clear()
    }

    fun recordFailure(providerId: String) {
        states.compute(providerId) { _, existing ->
            val current = existing ?: BreakerState()
            val nextFailures = current.consecutiveFailures + 1
            if (nextFailures >= failureThreshold) {
                BreakerState(
                    consecutiveFailures = nextFailures,
                    openedUntilMs = clockMs() + openDurationMs,
                )
            } else {
                current.copy(consecutiveFailures = nextFailures)
            }
        }
    }
}

/**
 * Cache URL stream thread-safe terisolasi per tier kualitas, lossless flag, dan networkEpoch.
 */
class ThreadSafeStreamUrlCache(
    private val defaultTtlMs: Long = 20 * 60 * 1_000L,
    private val safetyMarginMs: Long = 90_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class Entry(
        val stream: ResolvedStream,
        val validUntilMs: Long,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    fun get(cacheKey: String): ResolvedStream? {
        val entry = entries[cacheKey] ?: return null
        if (clockMs() >= entry.validUntilMs) {
            entries.remove(cacheKey)
            return null
        }
        return entry.stream
    }

    fun put(cacheKey: String, stream: ResolvedStream) {
        val expiry = stream.expiresAtEpochMs ?: (clockMs() + defaultTtlMs)
        entries[cacheKey] = Entry(
            stream = stream,
            validUntilMs = (expiry - safetyMarginMs).coerceAtLeast(clockMs() + 5_000L),
        )
    }

    fun invalidate(cacheKey: String) {
        entries.remove(cacheKey)
    }

    fun invalidateByTrackId(trackId: String) {
        val prefix = "$trackId|"
        entries.remove(trackId)
        entries.remove("flac:$trackId")
        val keys = entries.keys.filter { it.startsWith(prefix) }
        keys.forEach { entries.remove(it) }
    }

    fun clearForOldEpoch(currentEpoch: Long) {
        val suffix = "|ep$currentEpoch"
        val staleKeys = entries.keys.filterNot { it.endsWith(suffix) }
        staleKeys.forEach { entries.remove(it) }
    }

    fun size(): Int = entries.size

    fun clear() {
        entries.clear()
    }
}

/**
 * Registry + Router multi-penyedia V8.2:
 * - Single-deadline budget (default 12s interaktif / 7s preload).
 * - Zero double-retry (0 retry di ProviderRegistry; InnerTube walk profile sekali, Recovery Service owns playback retry).
 * - Zero blind PipedInvidious hedging; fallback bersih dalam sisa budget.
 * - HTTP 429 cooldown menghormati Retry-After (5..120 dtk + jitter) dan langsung failover (0 immediate retry).
 * - Single-flight dedup dengan refcount cancellation (rapid skip -> batalkan job & HTTP upstream seketika).
 * - URL cache terisolasi per `${trackId}|${tier}|${lossless}|ep${epoch}`.
 */
class ProviderRegistry(
    providers: List<StreamingAudioProvider>,
    private val circuitBreaker: ProviderCircuitBreaker = ProviderCircuitBreaker(),
    private val urlCache: ThreadSafeStreamUrlCache = ThreadSafeStreamUrlCache(),
    @Suppress("UNUSED_PARAMETER") maxRetryPerProvider: Int = 0,
    @Suppress("UNUSED_PARAMETER") baseRetryDelayMs: Long = 0L,
    @Suppress("UNUSED_PARAMETER") hedgeDelayMs: Long = 0L,
    private val monotonicClockMs: () -> Long = ::monotonicMillis,
    private val jitterMsProvider: () -> Long = { Random.nextLong(0L, 2_001L) },
    private val singleFlightScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val orderedProviders: List<StreamingAudioProvider> = providers.sortedBy { it.priority }
    private val rateLimitedUntilMs = ConcurrentHashMap<String, Long>()
    private val singleFlightLock = Any()
    private val inFlightEntries = HashMap<String, InFlightEntry>()

    @Volatile
    var networkEpochProvider: () -> Long = { 0L }

    @Volatile
    var qualityTierProvider: () -> String = { "default" }

    private class InFlightEntry(
        val key: String,
        val isPreload: Boolean,
        val deadlineMs: Long,
        val deferred: CompletableDeferred<Result<ResolutionOutcome>> = CompletableDeferred(),
        var job: Job? = null,
        var waiters: Int = 1,
        var active: Boolean = true,
    )

    data class ResolutionOutcome(
        val providerId: String,
        val stream: ResolvedStream,
        val fromCache: Boolean,
    )

    fun registeredProviderIds(): List<String> = orderedProviders.map { it.providerId }

    fun isProviderRateLimited(providerId: String): Boolean {
        val until = rateLimitedUntilMs[providerId] ?: return false
        return until > monotonicClockMs()
    }

    fun rateLimitRemainingMs(providerId: String): Long {
        val until = rateLimitedUntilMs[providerId] ?: return 0L
        return (until - monotonicClockMs()).coerceAtLeast(0L)
    }

    fun clearRateLimits() {
        rateLimitedUntilMs.clear()
    }

    fun invalidateCachedStream(trackId: String) {
        urlCache.invalidateByTrackId(trackId)
    }

    /** Hapus URL stream dari epoch jaringan lama (saat handover Wi-Fi <-> 4G). */
    fun clearCachedStreamsForOldEpoch(currentEpoch: Long) {
        urlCache.clearForOldEpoch(currentEpoch)
    }

    /** Hapus seluruh URL stream tersimpan. */
    fun clearCachedStreams() {
        urlCache.clear()
    }

    /** Reset seluruh circuit breaker penyedia stream (dipanggil saat jaringan pulih / handover). */
    fun resetCircuitBreakers() {
        circuitBreaker.resetAll()
    }

    private fun cacheKeyFor(trackId: String): String {
        val tier = qualityTierProvider().ifBlank { "default" }
        val lossless = com.xeno.mupa.core.model.MupaHyperEngineConfig.effectiveLosslessFlacEnabled
        val epoch = networkEpochProvider()
        return "$trackId|$tier|$lossless|ep$epoch"
    }

    suspend fun resolve(
        request: StreamLookupRequest,
        forceRefresh: Boolean = false,
        totalBudgetMs: Long = DEFAULT_INTERACTIVE_BUDGET_MS,
        isPreload: Boolean = false,
    ): Result<ResolutionOutcome> {
        val effectiveBudgetMs = if (isPreload && totalBudgetMs == DEFAULT_INTERACTIVE_BUDGET_MS) {
            DEFAULT_PRELOAD_BUDGET_MS
        } else {
            totalBudgetMs.coerceAtLeast(1L)
        }
        val startMonoMs = monotonicClockMs()
        val deadlineMs = startMonoMs + effectiveBudgetMs
        val cacheKey = cacheKeyFor(request.trackId)

        if (!forceRefresh) {
            urlCache.get(cacheKey)?.let { cached ->
                MupaStreamingDiagnostics.recordTimeToAudio(request.title, "cache", 0L, fromCache = true)
                return Result.success(
                    ResolutionOutcome(
                        providerId = "cache",
                        stream = cached,
                        fromCache = true,
                    ),
                )
            }
            return resolveWithSingleFlight(
                request = request,
                cacheKey = cacheKey,
                startMonoMs = startMonoMs,
                deadlineMs = deadlineMs,
                effectiveBudgetMs = effectiveBudgetMs,
                isPreload = isPreload,
            )
        } else {
            urlCache.invalidate(cacheKey)
            return withTimeoutOrNull(effectiveBudgetMs) {
                resolveUncached(request, cacheKey, startMonoMs, deadlineMs)
            } ?: Result.failure(StreamingError.Network("Resolusi melewati budget ${effectiveBudgetMs}ms"))
        }
    }

    private suspend fun resolveWithSingleFlight(
        request: StreamLookupRequest,
        cacheKey: String,
        startMonoMs: Long,
        deadlineMs: Long,
        effectiveBudgetMs: Long,
        isPreload: Boolean,
    ): Result<ResolutionOutcome> {
        var entryToStart: InFlightEntry? = null
        val entry: InFlightEntry = synchronized(singleFlightLock) {
            val existing = inFlightEntries[cacheKey]
            if (existing != null &&
                existing.active &&
                !existing.deferred.isCompleted &&
                (isPreload || !existing.isPreload)
            ) {
                existing.waiters++
                existing
            } else {
                val created = InFlightEntry(
                    key = cacheKey,
                    isPreload = isPreload,
                    deadlineMs = deadlineMs,
                )
                created.job = singleFlightScope.launch(start = CoroutineStart.LAZY) {
                    try {
                        val res = withTimeoutOrNull(effectiveBudgetMs) {
                            resolveUncached(request, cacheKey, startMonoMs, deadlineMs)
                        } ?: Result.failure(StreamingError.Network("Resolusi melewati budget ${effectiveBudgetMs}ms"))
                        created.deferred.complete(res)
                    } catch (ce: CancellationException) {
                        created.deferred.cancel(ce)
                        throw ce
                    } catch (t: Throwable) {
                        created.deferred.complete(Result.failure(t))
                    } finally {
                        synchronized(singleFlightLock) {
                            created.active = false
                            if (inFlightEntries[cacheKey] === created) {
                                inFlightEntries.remove(cacheKey)
                            }
                        }
                    }
                }
                inFlightEntries[cacheKey] = created
                entryToStart = created
                created
            }
        }

        entryToStart?.job?.start()

        return try {
            if (deadlineMs < entry.deadlineMs) {
                val remMs = remainingBudgetMs(deadlineMs, monotonicClockMs()).coerceAtLeast(1L)
                withTimeoutOrNull(remMs) {
                    entry.deferred.await()
                } ?: Result.failure(StreamingError.Network("Resolusi melewati budget ${effectiveBudgetMs}ms"))
            } else {
                entry.deferred.await()
            }
        } finally {
            var jobToCancel: Job? = null
            synchronized(singleFlightLock) {
                entry.waiters--
                if (entry.waiters <= 0 && entry.active) {
                    entry.active = false
                    if (inFlightEntries[cacheKey] === entry) {
                        inFlightEntries.remove(cacheKey)
                    }
                    jobToCancel = entry.job
                }
            }
            jobToCancel?.cancel()
        }
    }

    private suspend fun resolveUncached(
        request: StreamLookupRequest,
        cacheKey: String,
        startMonoMs: Long,
        deadlineMs: Long,
    ): Result<ResolutionOutcome> {
        val losslessOn = com.xeno.mupa.core.model.MupaHyperEngineConfig.effectiveLosslessFlacEnabled
        var lastError: Throwable = StreamingError.Unavailable("Tidak ada penyedia streaming aktif")

        // Opt-In Lossless FLAC: coba Monochrome lebih dulu (bounded 2.8s, 0 retry, fail-fast ke InnerTube)
        if (losslessOn) {
            val losslessProvider = orderedProviders.firstOrNull {
                it.providerId == com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider.PROVIDER_ID &&
                    !circuitBreaker.isOpen(it.providerId) &&
                    !isProviderRateLimited(it.providerId)
            }
            val remForLossless = remainingBudgetMs(deadlineMs, monotonicClockMs())
            if (losslessProvider != null && remForLossless > 200L) {
                val losslessBudget = minOf(LOSSLESS_MAX_BUDGET_MS, remForLossless)
                val losslessDeadline = monotonicClockMs() + losslessBudget
                val res = withTimeoutOrNull(losslessBudget) {
                    losslessProvider.resolveAudio(request, losslessDeadline)
                } ?: Result.failure(StreamingError.Network("Lossless timeout (${losslessBudget}ms)"))
                val flacStream = res.getOrNull()
                if (flacStream != null) {
                    return Result.success(finalizeSuccess(losslessProvider.providerId, flacStream, request, cacheKey, startMonoMs))
                }
                val err = res.exceptionOrNull()
                if (err != null) {
                    lastError = err
                    recordError(losslessProvider.providerId, err)
                }
            }
        }

        val candidateProviders = orderedProviders.filterNot {
            it.providerId == com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider.PROVIDER_ID
        }
        if (candidateProviders.isEmpty()) {
            return Result.failure(StreamingError.Unavailable("Tidak ada penyedia streaming aktif"))
        }

        var skippedAllDueToRateLimit = true
        var shortestRateLimitSec: Long? = null
        var attemptedAny = false
        val providerErrors = LinkedHashMap<String, Throwable>()

        for (provider in candidateProviders) {
            val remaining = remainingBudgetMs(deadlineMs, monotonicClockMs())
            if (remaining <= 0L) {
                lastError = StreamingError.Network("Sisa budget resolusi habis")
                break
            }

            if (isProviderRateLimited(provider.providerId)) {
                val remSec = ceil(rateLimitRemainingMs(provider.providerId) / 1_000.0).toLong().coerceAtLeast(1L)
                if (shortestRateLimitSec == null || remSec < shortestRateLimitSec) {
                    shortestRateLimitSec = remSec
                }
                lastError = StreamingError.RateLimited(retryAfterSeconds = remSec)
                providerErrors[provider.providerId] = lastError
                continue
            }
            skippedAllDueToRateLimit = false

            if (circuitBreaker.isOpen(provider.providerId)) {
                lastError = StreamingError.CircuitOpen(provider.providerId)
                providerErrors[provider.providerId] = lastError
                continue
            }

            attemptedAny = true
            val result = withTimeoutOrNull(remaining) {
                provider.resolveAudio(request, deadlineMs)
            }
            if (result == null) {
                lastError = StreamingError.Network("Timeout penyedia ${provider.providerId} (${remaining}ms)")
                providerErrors[provider.providerId] = lastError
                recordError(provider.providerId, lastError)
                break
            }

            val stream = result.getOrNull()
            if (stream != null) {
                return Result.success(finalizeSuccess(provider.providerId, stream, request, cacheKey, startMonoMs))
            }

            val err = result.exceptionOrNull()
            if (err != null) {
                lastError = err
                providerErrors[provider.providerId] = err
                recordError(provider.providerId, err)
            }
        }

        MupaStreamingDiagnostics.onResolveFailure?.invoke(
            "resolve ${request.trackId} " + providerErrors.entries.joinToString(" | ") { (id, e) -> "$id=${describe(e)}" },
        )
        if (!attemptedAny && skippedAllDueToRateLimit && shortestRateLimitSec != null) {
            return Result.failure(StreamingError.RateLimited(retryAfterSeconds = shortestRateLimitSec))
        }
        // Galat penyedia utama yang menentukan: "tidak ada di JioSaavn" tidak boleh menutupi YouTube yang gagal koneksi.
        return Result.failure(providerErrors.values.firstOrNull() ?: lastError)
    }

    private fun describe(err: Throwable): String = when (err) {
        is StreamingError.Network -> "Network(${err.message})"
        is StreamingError.BotCheck -> "BotCheck(${err.message})"
        is StreamingError.RateLimited -> "RateLimited(${err.retryAfterSeconds}s)"
        is StreamingError.GeoBlocked -> "GeoBlocked"
        is StreamingError.Unavailable -> "Unavailable"
        is StreamingError.CircuitOpen -> "CircuitOpen"
        is StreamingError.ParseError -> "ParseError"
        else -> "Unknown"
    }

    /** Koneksi perangkat yang putus, bukan salah penyedia. */
    private fun isDeviceConnectivityFailure(err: Throwable): Boolean =
        generateSequence(err) { it.cause }.take(8).any {
            it is java.net.UnknownHostException ||
                it is java.net.ConnectException ||
                it is java.net.NoRouteToHostException
        }

    private fun finalizeSuccess(
        providerId: String,
        stream: ResolvedStream,
        request: StreamLookupRequest,
        cacheKey: String,
        startMonoMs: Long,
    ): ResolutionOutcome {
        circuitBreaker.recordSuccess(providerId)
        rateLimitedUntilMs.remove(providerId)
        urlCache.put(cacheKey, stream)
        val elapsedMs = (monotonicClockMs() - startMonoMs).coerceAtLeast(0L)
        MupaStreamingDiagnostics.recordTimeToAudio(
            label = request.title,
            providerId = providerId,
            durationMs = elapsedMs,
        )
        return ResolutionOutcome(providerId = providerId, stream = stream, fromCache = false)
    }

    private fun recordError(providerId: String, err: Throwable?) {
        if (err == null || err is StreamingError.Unavailable) return
        if (err is StreamingError.RateLimited) {
            val clampedSeconds = (err.retryAfterSeconds ?: DEFAULT_RATE_LIMIT_SECONDS)
                .coerceIn(MIN_RATE_LIMIT_SECONDS, MAX_RATE_LIMIT_SECONDS)
            val jitterMs = jitterMsProvider().coerceIn(0L, MAX_RATE_LIMIT_JITTER_MS)
            rateLimitedUntilMs[providerId] = monotonicClockMs() + clampedSeconds * 1_000L + jitterMs
            return
        }
        // v8.3.1: InnerTube mengelola demosi per-profil secara internal; jangan buka circuit breaker global
        // untuk BotCheck per-lagu agar retry mid-song 403 tidak terlempar ke JioSaavn!
        if (providerId == "innertube" && err is StreamingError.BotCheck) return
        if (isDeviceConnectivityFailure(err)) return
        if (err !is StreamingError || err.tripsCircuitBreaker) {
            circuitBreaker.recordFailure(providerId)
        }
    }

    companion object {
        const val DEFAULT_INTERACTIVE_BUDGET_MS: Long = 12_000L
        const val DEFAULT_PRELOAD_BUDGET_MS: Long = 7_000L
        const val LOSSLESS_MAX_BUDGET_MS: Long = 2_800L
        const val DEFAULT_RATE_LIMIT_SECONDS: Long = 30L
        const val MIN_RATE_LIMIT_SECONDS: Long = 5L
        const val MAX_RATE_LIMIT_SECONDS: Long = 120L
        const val MAX_RATE_LIMIT_JITTER_MS: Long = 2_000L
    }
}
