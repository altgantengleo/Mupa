package com.xeno.mupa.performance

import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.aggregator.ProviderRegistry
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.MupaIpv4PreferredDns
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Diagnostik & penyegaran jaringan langsung di dalam aplikasi (v8.2):
 * 1. Bersihkan connection pool zombie, stream URL cache, dan circuit breaker.
 * 2. Ukur latensi DNS (stateless IPv4-first / OS netd), resolusi InnerTube, dan kecepatan nyata 512 KB Range chunk `googlevideo.com`.
 */
object MupaNetworkDiagnosticsRunner {
    @Volatile
    private var okHttpClient: OkHttpClient? = null

    @Volatile
    private var providerRegistry: ProviderRegistry? = null

    @Volatile
    private var innerTubeProvider: InnerTubeProvider? = null

    @Volatile
    private var audioCacheEvictor: ((String) -> Unit)? = null

    fun attach(
        client: OkHttpClient?,
        registry: ProviderRegistry?,
        innerTube: InnerTubeProvider?,
    ) {
        if (client != null) okHttpClient = client
        if (registry != null) providerRegistry = registry
        if (innerTube != null) innerTubeProvider = innerTube
    }

    fun attachAudioCacheEvictor(evictor: ((String) -> Unit)?) {
        audioCacheEvictor = evictor
    }

    /**
     * Bersihkan cache jaringan/URL/profil secara deterministik untuk benchmark cold-start (debug harness).
     */
    fun clearCachesForBench(trackId: String? = null, clearVerifiedId: Boolean = false) {
        quietly { okHttpClient?.connectionPool?.evictAll() }
        quietly { providerRegistry?.clearCachedStreams() }
        quietly { providerRegistry?.resetCircuitBreakers() }
        quietly { innerTubeProvider?.clearPreferredProfile() }
        if (!trackId.isNullOrBlank()) {
            quietly { audioCacheEvictor?.invoke(trackId) }
            if (clearVerifiedId) {
                quietly { com.xeno.mupa.streaming.api.VerifiedStreamIdStore.remove(trackId) }
            }
        }
    }

    suspend fun resetAndDiagnose(): String = withContext(Dispatchers.IO) {
        val client = okHttpClient ?: return@withContext mupaText("Belum siap, coba sebentar lagi", "Not ready yet, try again in a moment", "尚未就绪，请稍后再试")

        // 1. Segarkan total seluruh state jaringan (soket, URL stream, circuit breaker)
        quietly { client.connectionPool.evictAll() }
        quietly { providerRegistry?.clearCachedStreams() }
        quietly { providerRegistry?.resetCircuitBreakers() }
        quietly { innerTubeProvider?.clearPreferredProfile() }

        // 2. Ukur DNS lookup nyata (OS netd + IPv4-first stateless)
        val tDns = System.nanoTime()
        val dnsOk = runCatching { MupaIpv4PreferredDns.lookup("www.youtube.com").isNotEmpty() }.getOrDefault(false)
        val dnsMs = ((System.nanoTime() - tDns) / 1_000_000L).coerceAtLeast(1L)
        if (!dnsOk) {
            return@withContext mupaText("Tidak ada internet, atau DNS-nya tidak menjawab", "No internet, or the DNS is not answering", "无网络，或 DNS 无响应")
        }

        // 3. Ukur resolusi InnerTube + kecepatan nyata 512 KB Range chunk HTTP/1.1
        val itProvider = innerTubeProvider ?: return@withContext mupaText("Sudah disambung ulang", "Reconnected", "已重新连接")
        val tRes = System.nanoTime()
        val stream = itProvider.resolveAudio(
            StreamLookupRequest(
                trackId = "gset79KMmt0",
                title = "Snowman",
                artistName = "Sia",
                durationMs = 165_000L,
                quality = AudioQualityPreference.HIGH,
            ),
        ).getOrNull()
        val resMs = ((System.nanoTime() - tRes) / 1_000_000L).coerceAtLeast(1L)
        if (stream == null) {
            return@withContext mupaText(
                "Internet ada, tapi YouTube belum memberi lagunya. Coba lagi sebentar lagi. (DNS $dnsMs ms, pencarian $resMs ms)",
                "You are online, but YouTube did not give the song. Try again in a moment. (DNS $dnsMs ms, lookup $resMs ms)",
                "网络正常，但 YouTube 未返回歌曲，请稍后再试。（DNS $dnsMs ms，查找 $resMs ms）",
            )
        }

        val chunkClient = client.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
        val reqBuilder = Request.Builder()
            .url(stream.url)
            .header("Range", "bytes=0-524287")
            .get()
        stream.headers.forEach { (k, v) -> reqBuilder.header(k, v) }

        val tChunk = System.nanoTime()
        val downloadedBytes = runSuspendCatching {
            chunkClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
                if (!resp.isSuccessful) -resp.code.toLong()
                else resp.body?.bytes()?.size?.toLong() ?: 0L
            }
        }.getOrDefault(0L)
        val chunkSec = ((System.nanoTime() - tChunk) / 1_000_000_000.0).coerceAtLeast(0.01)

        if (downloadedBytes <= 0L) {
            return@withContext mupaText(
                "Lagunya ketemu, tapi unduhannya gagal. (DNS $dnsMs ms, pencarian $resMs ms, kode ${-downloadedBytes})",
                "The song was found, but the download failed. (DNS $dnsMs ms, lookup $resMs ms, code ${-downloadedBytes})",
                "找到歌曲，但下载失败。（DNS $dnsMs ms，查找 $resMs ms，代码 ${-downloadedBytes}）",
            )
        }
        val mbps = (downloadedBytes.toDouble() / (1024.0 * 1024.0)) / chunkSec
        val transport = com.xeno.mupa.playback.MupaMediaSessionBridge.streamingTransportLabel
        mupaText(
            "Lagu ketemu dalam $resMs ms, diunduh ${String.format(Locale.GERMANY, "%.1f", mbps)} MB per detik (DNS $dnsMs ms, $transport)",
            "Song found in $resMs ms, downloaded at ${String.format(Locale.US, "%.1f", mbps)} MB a second (DNS $dnsMs ms, $transport)",
            "$resMs ms 找到歌曲，下载速度每秒 ${String.format(Locale.US, "%.1f", mbps)} MB（DNS $dnsMs ms，$transport）",
        )
    }
}
