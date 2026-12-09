package com.xeno.mupa.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.io.File

/**
 * Pengelola SimpleCache Media3 untuk cache audio (default 500 MB) + real disk audio-head prewarm.
 */
@OptIn(UnstableApi::class)
class MupaAudioCache(
    context: Context,
    maxBytes: Long = PlaybackServiceConfig.DEFAULT_AUDIO_CACHE_BYTES,
) {
    private val cacheDir = File(context.cacheDir, "mupa_audio_cache")
    private val databaseProvider = StandaloneDatabaseProvider(context.applicationContext)

    val simpleCache: SimpleCache = SimpleCache(
        cacheDir,
        LeastRecentlyUsedCacheEvictor(maxBytes.coerceAtLeast(50L * 1024L * 1024L)),
        databaseProvider,
    )

    init {
        // v3.9.0: bersihkan otomatis kunci cache lama (`mupa_stream_*`) atau sementara (`mupa_tmp_*`)
        // agar file audio tercemar dari fallback lama tidak pernah diputar permanen dari disk.
        Thread({
            runCatching {
                val staleKeys = simpleCache.keys.filter { !it.startsWith(CACHE_KEY_PREFIX) }
                staleKeys.forEach { key ->
                    runCatching { simpleCache.removeResource(key) }
                }
            }
        }, "MupaCacheClean").apply { isDaemon = true }.start()
    }

    fun buildCacheKey(trackId: String, mimeType: String?): String {
        val tag = when {
            mimeType.orEmpty().contains("mp4", ignoreCase = true) ||
                mimeType.orEmpty().contains("aac", ignoreCase = true) -> "m4a"
            mimeType.orEmpty().contains("webm", ignoreCase = true) ||
                mimeType.orEmpty().contains("opus", ignoreCase = true) -> "opus"
            else -> "aud"
        }
        return "${CACHE_KEY_PREFIX}${tag}_$trackId"
    }

    /**
     * Menghangatkan `maxBytes` awal (default 192 KB ≈ 10-12 dtk audio) langsung ke SimpleCache disk
     * dengan cache key persis sama (`mupa_stream_${tag}_$trackId`) yang dibaca ExoPlayer, sehingga tombol Next
     * berbunyi 0 ms dari disk lokal (BUKAN dibuang ke RAM!).
     */
    fun warmAudioHead(
        trackId: String,
        streamUrl: String,
        headers: Map<String, String>,
        httpClient: OkHttpClient,
        mimeType: String? = null,
        maxBytes: Long = 196_608L,
    ): Boolean {
        if (trackId.isBlank() || streamUrl.isBlank()) return false
        val cacheKey = buildCacheKey(trackId, mimeType)
        val alreadyCached = runCatching {
            simpleCache.getCachedBytes(cacheKey, 0L, maxBytes)
        }.getOrDefault(0L)
        if (alreadyCached >= 65_536L) return false

        return runCatching {
            val safeClient = httpClient.newBuilder()
                .protocols(listOf(okhttp3.Protocol.HTTP_1_1))
                .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
                .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val resp = chain.proceed(chain.request())
                    if (resp.isSuccessful) {
                        val ct = resp.header("Content-Type")?.lowercase().orEmpty()
                        if (ct.startsWith("text/") || ct.contains("json")) {
                            resp.close()
                            throw java.io.IOException("warmAudioHead menolak respons non-audio ($ct)")
                        }
                    }
                    resp
                }
                .build()
            val upstreamFactory = OkHttpDataSource.Factory(safeClient)
            val cacheDataSource = CacheDataSource.Factory()
                .setCache(simpleCache)
                .setUpstreamDataSourceFactory(upstreamFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSourceForDownloading()
            val dataSpec = DataSpec.Builder()
                .setUri(Uri.parse(streamUrl))
                .setKey(cacheKey)
                .setPosition(0L)
                .setLength(maxBytes)
                .setHttpRequestHeaders(headers)
                .build()
            CacheWriter(cacheDataSource, dataSpec, ByteArray(32_768), null).cache()
            true
        }.getOrDefault(false)
    }

    fun evictTrack(trackId: String) {
        if (trackId.isBlank()) return
        listOf("m4a", "opus", "aud").forEach { tag ->
            runCatching { simpleCache.removeResource("${CACHE_KEY_PREFIX}${tag}_$trackId") }
            runCatching { simpleCache.removeResource("mupa_stream_v2_${tag}_$trackId") }
            runCatching { simpleCache.removeResource("mupa_stream_${tag}_$trackId") }
        }
    }

    fun release() {
        runCatching { simpleCache.release() }
    }

    companion object {
        // v4.1.0: Naik ke v3 agar cache audio lama sebelum perbaikan durasi hl="id" & strict artist guard otomatis bersih!
        private const val CACHE_KEY_PREFIX = "mupa_stream_v3_"

        /** Hitung total ukuran file cache audio nyata di disk (`mupa_audio_cache`). */
        fun computeDiskUsageBytes(context: Context): Long =
            computeDirectoryBytes(File(context.cacheDir, "mupa_audio_cache"))

        /** Hitung total ukuran cache sampul Coil di disk (`coil_artwork_cache`). */
        fun computeArtworkCacheBytes(context: Context): Long =
            computeDirectoryBytes(File(context.cacheDir, "coil_artwork_cache"))

        private fun computeDirectoryBytes(dir: File): Long = runCatching {
            if (!dir.exists()) return@runCatching 0L
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }
}
