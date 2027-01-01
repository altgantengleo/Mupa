package com.xeno.mupa.streaming.innertube
import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.StreamingError
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Jalur cadangan terakhir saat semua klien InnerTube gagal: NewPipeExtractor, di utas sendiri dan bisa dibatalkan. */
internal object NewPipeFallback {
    const val MIN_BUDGET_MS: Long = 2_000L

    private val newPipeReady = AtomicBoolean(false)
    @Volatile
    private var sharedNewPipeDownloader: OkHttpNewPipeDownloader? = null
    val activeNewPipeTracker = ThreadLocal<NewPipeCallTracker?>()
    private val newPipeExecutor = Executors.newCachedThreadPool(
        object : ThreadFactory {
            private val idx = AtomicInteger(0)
            override fun newThread(r: Runnable): Thread = Thread(r, "mupa-newpipe-${idx.incrementAndGet()}").apply {
                isDaemon = true
            }
        },
    )

    suspend fun resolve(
        httpClient: OkHttpClient,
        videoId: String,
        quality: AudioQualityPreference,
        budgetMs: Long,
        reqCount: AtomicInteger? = null,
    ): Result<ResolvedStream> {
        if (budgetMs < MIN_BUDGET_MS) {
            return Result.failure(StreamingError.Network("Sisa waktu tidak cukup untuk NewPipe"))
        }
        ensureNewPipeInitialized(httpClient)
        val tracker = NewPipeCallTracker(reqCount)
        val timedResult = withTimeoutOrNull(budgetMs) {
            suspendCancellableCoroutine<Result<ResolvedStream>> { cont ->
                val future = newPipeExecutor.submit {
                    val previousTracker = activeNewPipeTracker.get()
                    activeNewPipeTracker.set(tracker)
                    try {
                        if (tracker.isCancelled) {
                            if (cont.isActive) {
                                cont.resume(Result.failure(StreamingError.Network("Fallback NewPipe dibatalkan")))
                            }
                            return@submit
                        }
                        val resolved = executeNewPipeBlocking(videoId, quality)
                        if (cont.isActive) cont.resume(resolved)
                    } catch (t: Throwable) {
                        if (cont.isActive) {
                            val mapped = if (t is StreamingError) t else StreamingError.Network("Fallback NewPipe gagal: ${t.message}", t)
                            cont.resume(Result.failure(mapped))
                        }
                    } finally {
                        activeNewPipeTracker.set(previousTracker)
                    }
                }
                cont.invokeOnCancellation {
                    tracker.cancelAll()
                    future.cancel(true)
                }
            }
        }
        if (timedResult == null) {
            tracker.cancelAll()
            return Result.failure(StreamingError.Network("Fallback NewPipe melewati sisa budget (${budgetMs}ms)"))
        }
        return timedResult
    }

    private fun executeNewPipeBlocking(
        videoId: String,
        quality: AudioQualityPreference,
    ): Result<ResolvedStream> = runCatching {
        val url = "https://www.youtube.com/watch?v=$videoId"
        val info = StreamInfo.getInfo(ServiceList.YouTube, url)
        val audioStreams = info.audioStreams.orEmpty().filter { !it.content.isNullOrBlank() }
        val maxKbps = when (quality) {
            AudioQualityPreference.LOW -> 80
            AudioQualityPreference.MEDIUM -> 140
            AudioQualityPreference.HIGH -> Int.MAX_VALUE
        }
        val selected = audioStreams
            .filter { it.averageBitrate <= maxKbps }
            .maxByOrNull { it.averageBitrate }
            ?: audioStreams.maxByOrNull { it.averageBitrate }
            ?: throw StreamingError.Unavailable("NewPipe tidak menemukan stream audio")

        ResolvedStream(
            url = selected.content,
            mimeType = selected.format?.mimeType ?: "audio/mp4",
            bitrateKbps = selected.averageBitrate.takeIf { it > 0 },
            expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(4),
        )
    }.recoverCatching { err ->
        if (err is StreamingError) throw err
        throw StreamingError.Network("Fallback NewPipe gagal: ${err.message}", err)
    }

    private val newPipeLock = Any()

    private fun ensureNewPipeInitialized(client: OkHttpClient) {
        sharedNewPipeDownloader?.updateClient(client)
        if (newPipeReady.get()) return
        synchronized(newPipeLock) {
            if (!newPipeReady.get()) {
                val downloader = OkHttpNewPipeDownloader(client)
                sharedNewPipeDownloader = downloader
                NewPipe.init(downloader)
                newPipeReady.set(true)
            } else {
                sharedNewPipeDownloader?.updateClient(client)
            }
        }
    }
}
