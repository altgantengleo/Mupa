package com.xeno.mupa.playback

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Pengelola SimpleCache Media3 untuk cache audio (default 500 MB) + cooperative disk audio-head prewarm.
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
        openedLimitBytes = maxBytes
        // v3.9.0: bersihkan otomatis kunci cache lama (`mupa_stream_*`) atau sementara (`mupa_tmp_*`)
        // agar file audio tercemar dari fallback lama tidak pernah diputar permanen dari disk.
        Thread({
            quietly {
                val staleKeys = simpleCache.keys.filter { !it.startsWith(CACHE_KEY_PREFIX) }
                staleKeys.forEach { key ->
                    quietly { simpleCache.removeResource(key) }
                }
            }
        }, "MupaCacheClean").apply { isDaemon = true }.start()
    }

    fun buildCacheKey(trackId: String, mimeType: String?, qualityTag: String? = null): String =
        buildStreamCacheKey(trackId, mimeType, qualityTag)

    /**
     * v5.4.0 Cache-First 0ms: cek apakah lagu sudah tersimpan UTUH `[0, totalLen)` di SimpleCache disk.
     * Selalu memverifikasi seluruh rentang `[0, totalLen)` agar backward seek extractor (mis. `moov` MP4)
     * tidak pernah bocor ke `OkHttpDataSource` dengan skema `mupa-stream://`.
     */
    fun findWholeCachedKey(
        trackId: String,
        position: Long = 0L,
        preferredQualityTag: String? = null,
    ): String? {
        if (trackId.isBlank()) return null
        val safePos = position.coerceAtLeast(0L)
        for (key in candidateStreamKeys(trackId, preferredQualityTag)) {
            val totalLen = runCatching {
                ContentMetadata.getContentLength(simpleCache.getContentMetadata(key))
            }.getOrDefault(C.LENGTH_UNSET.toLong())
            if (totalLen > 16_384L && safePos < totalLen) {
                val wholeCached = runCatching {
                    simpleCache.isCached(key, 0L, totalLen)
                }.getOrDefault(false)
                if (wholeCached) return key
            }
        }
        return null
    }

    /**
     * V8.2 Unified Cooperative Audio-Head Prewarm (NET_COMPARE §4.4):
     * - Reads through the **EXACT SAME** `CacheDataSource.Factory` and cache key as ExoPlayer.
     * - Skips immediately when `simpleCache.getCachedBytes(cacheKey, 0, maxBytes) >= maxBytes`.
     * - Checks `shouldYield()` before opening and between 32 KB read chunks, yielding `yieldDelayMs`
     *   (default 500 ms) whenever the active player is loading/buffering.
     */
    suspend fun warmAudioHeadWithDataSource(
        cacheKey: String,
        uri: Uri,
        dataSourceFactory: DataSource.Factory,
        maxBytes: Long,
        shouldYield: suspend () -> Boolean,
        headers: Map<String, String> = emptyMap(),
        yieldDelayMs: Long = PREWARM_YIELD_DELAY_MS,
    ): Long {
        if (cacheKey.isBlank() || maxBytes <= 0L) return 0L
        val alreadyCached = runCatching {
            simpleCache.getCachedBytes(cacheKey, 0L, maxBytes)
        }.getOrDefault(0L)
        if (alreadyCached >= maxBytes) return alreadyCached

        return withContext(Dispatchers.IO) {
            warmWithDataSourceLoop(
                cacheKey = cacheKey,
                uri = uri,
                dataSourceFactory = dataSourceFactory,
                maxBytes = maxBytes,
                headers = headers,
                shouldYield = shouldYield,
                delayFn = { delay(it) },
                yieldDelayMs = yieldDelayMs,
            )
        }
    }

    fun evictTrack(trackId: String) {
        if (trackId.isBlank()) return
        candidateStreamKeys(trackId).forEach { key ->
            quietly { simpleCache.removeResource(key) }
        }
        STREAM_MIME_TAGS.forEach { tag ->
            quietly { simpleCache.removeResource("mupa_stream_v2_${tag}_$trackId") }
            quietly { simpleCache.removeResource("mupa_stream_${tag}_$trackId") }
        }
    }

    /**
     * v6.0.2 FATAL Fix: Hapus isi cache lewat API resmi SimpleCache.removeResource()
     * (JANGAN pernah deleteRecursively folder mupa_audio_cache di belakang SimpleCache yang sedang hidup!).
     */
    fun clearAll() {
        val keys = runCatching { simpleCache.keys.toList() }.getOrDefault(emptyList())
        keys.forEach { key ->
            quietly { simpleCache.removeResource(key) }
        }
    }

    fun release() {
        quietly { simpleCache.release() }
    }

    companion object {
        /** Batas ruang yang dipakai sejak aplikasi dibuka; 0 bila cache belum dibuka. */
        @Volatile
        var openedLimitBytes: Long = 0L
            private set

        private const val TAG = "MupaAudioCache"
        // v4.1.0: Naik ke v3 agar cache audio lama sebelum perbaikan durasi hl="id" & strict artist guard otomatis bersih!
        private const val CACHE_KEY_PREFIX = "mupa_stream_v3_"
        private val STREAM_MIME_TAGS = listOf("m4a", "opus", "aud")
        const val PREWARM_YIELD_DELAY_MS: Long = 500L
        const val PREWARM_READ_CHUNK_BYTES: Int = 32_768

        fun buildStreamCacheKey(
            trackId: String,
            mimeType: String?,
            qualityTag: String? = null,
        ): String {
            val tag = when {
                mimeType.orEmpty().contains("mp4", ignoreCase = true) ||
                    mimeType.orEmpty().contains("aac", ignoreCase = true) -> "m4a"
                mimeType.orEmpty().contains("webm", ignoreCase = true) ||
                    mimeType.orEmpty().contains("opus", ignoreCase = true) -> "opus"
                else -> "aud"
            }
            val normQuality = qualityTag?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            return if (normQuality != null) {
                "${CACHE_KEY_PREFIX}${tag}_${normQuality}_$trackId"
            } else {
                "${CACHE_KEY_PREFIX}${tag}_$trackId"
            }
        }

        fun candidateStreamKeys(
            trackId: String,
            preferredQualityTag: String? = null,
        ): List<String> {
            if (trackId.isBlank()) return emptyList()
            val normPref = preferredQualityTag?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            val qualityOrder = buildList {
                if (normPref != null) add(normPref)
                if (normPref != "high") add("high")
                if (normPref != "low") add("low")
            }
            val keys = ArrayList<String>(12)
            for (q in qualityOrder) {
                for (tag in STREAM_MIME_TAGS) {
                    keys.add("${CACHE_KEY_PREFIX}${tag}_${q}_$trackId")
                }
            }
            // Legacy untagged keys remain readable so existing cached songs still hit.
            for (tag in STREAM_MIME_TAGS) {
                keys.add("${CACHE_KEY_PREFIX}${tag}_$trackId")
            }
            return keys
        }

        internal suspend fun warmWithDataSourceLoop(
            cacheKey: String,
            uri: Uri,
            dataSourceFactory: DataSource.Factory,
            maxBytes: Long,
            headers: Map<String, String> = emptyMap(),
            shouldYield: suspend () -> Boolean,
            delayFn: suspend (Long) -> Unit = { delay(it) },
            yieldDelayMs: Long = PREWARM_YIELD_DELAY_MS,
        ): Long {
            if (cacheKey.isBlank() || maxBytes <= 0L) return 0L

            while (shouldYield()) {
                currentCoroutineContext().ensureActive()
                delayFn(yieldDelayMs)
            }
            currentCoroutineContext().ensureActive()

            val dataSource = dataSourceFactory.createDataSource()
            val dataSpec = DataSpec.Builder()
                .setUri(uri)
                .setKey(cacheKey)
                .setPosition(0L)
                .setLength(maxBytes)
                .setHttpRequestHeaders(headers)
                .build()

            var totalRead = 0L
            val buffer = ByteArray(PREWARM_READ_CHUNK_BYTES)
            try {
                dataSource.open(dataSpec)
                while (totalRead < maxBytes) {
                    currentCoroutineContext().ensureActive()
                    while (shouldYield()) {
                        currentCoroutineContext().ensureActive()
                        delayFn(yieldDelayMs)
                    }
                    val toRead = minOf(buffer.size.toLong(), maxBytes - totalRead).toInt()
                    val read = dataSource.read(buffer, 0, toRead)
                    if (read == C.RESULT_END_OF_INPUT) break
                    if (read > 0) {
                        totalRead += read
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (io: IOException) {
                quietly { Log.d(TAG, "Audio head prewarm interrupted for $cacheKey after $totalRead B: ${io.message}") }
            } finally {
                quietly { dataSource.close() }
            }
            return totalRead
        }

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
