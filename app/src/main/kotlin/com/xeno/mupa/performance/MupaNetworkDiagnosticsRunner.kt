package com.xeno.mupa.performance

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
        runCatching { okHttpClient?.connectionPool?.evictAll() }
        runCatching { providerRegistry?.clearCachedStreams() }
        runCatching { providerRegistry?.resetCircuitBreakers() }
        runCatching { innerTubeProvider?.clearPreferredProfile() }
        if (!trackId.isNullOrBlank()) {
            runCatching { audioCacheEvictor?.invoke(trackId) }
            if (clearVerifiedId) {
                runCatching { com.xeno.mupa.streaming.api.VerifiedStreamIdStore.remove(trackId) }
            }
        }
    }

    suspend fun resetAndDiagnose(): String = withContext(Dispatchers.IO) {
        val client = okHttpClient ?: return@withContext "Mesin jaringan belum siap"

        // 1. Segarkan total seluruh state jaringan (soket, URL stream, circuit breaker)
        runCatching { client.connectionPool.evictAll() }
        runCatching { providerRegistry?.clearCachedStreams() }
        runCatching { providerRegistry?.resetCircuitBreakers() }
        runCatching { innerTubeProvider?.clearPreferredProfile() }

        // 2. Ukur DNS lookup nyata (OS netd + IPv4-first stateless)
        val tDns = System.nanoTime()
        val dnsOk = runCatching { MupaIpv4PreferredDns.lookup("www.youtube.com").isNotEmpty() }.getOrDefault(false)
        val dnsMs = ((System.nanoTime() - tDns) / 1_000_000L).coerceAtLeast(1L)
        if (!dnsOk) {
            return@withContext "DNS gagal (${dnsMs} ms) — periksa koneksi internet"
        }

        // 3. Ukur resolusi InnerTube + kecepatan nyata 512 KB Range chunk HTTP/1.1
        val itProvider = innerTubeProvider ?: return@withContext "Jaringan disegarkan · DNS ${dnsMs} ms"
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
            return@withContext "DNS ${dnsMs} ms · InnerTube gagal (${resMs} ms) — coba ulangi"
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
            return@withContext "DNS ${dnsMs} ms · Resolve ${resMs} ms · CDN error ($downloadedBytes)"
        }
        val mbps = (downloadedBytes.toDouble() / (1024.0 * 1024.0)) / chunkSec
        val speedText = String.format(Locale.US, "%.1f MB/s", mbps)
        val regionCode = com.xeno.mupa.core.model.MupaSearchRegionConfig.activeRegion.code
        val transport = com.xeno.mupa.playback.MupaMediaSessionBridge.streamingTransportLabel
        "[$regionCode · $transport] DNS ${dnsMs}ms · API ${resMs}ms · CDN $speedText"
    }
}
