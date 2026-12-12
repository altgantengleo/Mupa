package com.xeno.mupa.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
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
     * v5.4.0 Cache-First 0ms: cek apakah lagu sudah tersimpan UTUH di SimpleCache disk.
     * Jika utuh (contentLength diketahui & semua byte dari `position` hingga akhir sudah ada),
     * kembalikan cacheKey sehingga MupaPlaybackService langsung memutar 0ms TANPA memanggil InnerTube!
     */
    fun findWholeCachedKey(trackId: String, position: Long = 0L): String? {
        if (trackId.isBlank()) return null
        val safePos = position.coerceAtLeast(0L)
        for (tag in listOf("m4a", "opus", "aud")) {
            val key = "${CACHE_KEY_PREFIX}${tag}_$trackId"
            val totalLen = runCatching {
                ContentMetadata.getContentLength(simpleCache.getContentMetadata(key))
            }.getOrDefault(androidx.media3.common.C.LENGTH_UNSET.toLong())
            if (totalLen > 16_384L && safePos < totalLen) {
                val remaining = totalLen - safePos
                val wholeCached = runCatching {
                    simpleCache.isCached(key, safePos, remaining)
                }.getOrDefault(false)
                if (wholeCached) return key
            }
        }
        return null
    }

    /**
     * Menghangatkan `maxBytes` awal (default 256–640 KB ≈ 15-40 dtk audio) langsung ke SimpleCache disk
     * dengan cache key persis sama (`mupa_stream_v3_${tag}_$trackId`) yang dibaca ExoPlayer,
     * memakai pool koneksi yang sama + MupaChunkedRangeDataSource agar 0 handshake TLS ekstra
     * dan `clen` total ukuran lagu tertulis rapi ke metadata cache.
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
            val rawUpstreamFactory = MupaCronetEngineHolder.HybridFactory(
                okHttpFallbackFactory = OkHttpDataSource.Factory(httpClient),
            )
            val chunkedUpstreamFactory = MupaChunkedRangeDataSource.Factory(rawUpstreamFactory)
            val cacheDataSource = CacheDataSource.Factory()
                .setCache(simpleCache)
                .setUpstreamDataSourceFactory(chunkedUpstreamFactory)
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

    /**
     * v6.0.2 FATAL Fix: Hapus isi cache lewat API resmi SimpleCache.removeResource()
     * (JANGAN pernah deleteRecursively folder mupa_audio_cache di belakang SimpleCache yang sedang hidup!).
     */
    fun clearAll() {
        val keys = runCatching { simpleCache.keys.toList() }.getOrDefault(emptyList())
        keys.forEach { key ->
            runCatching { simpleCache.removeResource(key) }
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
