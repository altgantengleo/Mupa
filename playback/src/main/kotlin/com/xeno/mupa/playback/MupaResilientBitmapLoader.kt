package com.xeno.mupa.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.SettableFuture
import androidx.media3.session.MediaNotification
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.IOException

/**
 * BitmapLoader tangguh untuk HyperIsland / MediaNotification (v2.8):
 * - Menyimpan LRU cache 20 sampul terakhir di RAM sehingga saat internet mati sebentar, sampul
 *   TIDAK pernah hilang/kembali ke logo "M".
 * - Tidak men-cache kegagalan, dan menandai `hadRecentFailure` agar saat internet kembali pulih
 *   `MupaPlaybackService` otomatis memuat ulang sampul HD ke HyperIsland!
 */
internal const val MAX_ARTWORK_BITMAP_BYTES = 5 * 1024 * 1024

internal fun readBytesCapped(input: java.io.InputStream, maxBytes: Int = MAX_ARTWORK_BITMAP_BYTES): ByteArray? {
    if (maxBytes <= 0) return null
    val out = java.io.ByteArrayOutputStream(minOf(maxBytes, 16_384))
    val buf = ByteArray(8_192)
    var total = 0
    while (true) {
        val read = input.read(buf)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buf, 0, read)
    }
    return out.toByteArray()
}

@OptIn(UnstableApi::class)
internal class MupaResilientBitmapLoader(
    private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val scope: CoroutineScope,
) : BitmapLoader {
    private val cache = object : LruCache<String, Bitmap>(20) {}

    @Volatile
    var hadRecentFailure: Boolean = false
        private set

    fun clearFailureFlag() {
        hadRecentFailure = false
    }

    override fun supportsMimeType(mimeType: String): Boolean =
        mimeType.startsWith("image/", ignoreCase = true)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        if (data.size > MAX_ARTWORK_BITMAP_BYTES) {
            future.setException(IOException("Ukuran bitmap melebihi batas 5 MB"))
            return future
        }
        val job = scope.launch {
            try {
                val bmp = runCatching { decodeScaledBitmap(data, maxDim = 512) }.getOrNull()
                if (bmp != null) future.set(bmp) else future.setException(IOException("Gagal decode bitmap"))
            } finally {
                if (!future.isDone) future.cancel(false)
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, java.util.concurrent.Executor { it.run() })
        return future
    }

    private val diskCoverDir: java.io.File by lazy {
        java.io.File(context.cacheDir, "hyperisland_covers").apply { mkdirs() }
    }

    private fun diskCacheFileFor(key: String): java.io.File {
        val hex = key.hashCode().toUInt().toString(16) + "_" + key.length
        return java.io.File(diskCoverDir, "cov_$hex.jpg")
    }

    private fun readFileCapped(file: java.io.File): ByteArray? {
        if (!file.exists() || !file.isFile) return null
        val len = file.length()
        if (len <= 0L || len > MAX_ARTWORK_BITMAP_BYTES.toLong()) return null
        return file.inputStream().use { readBytesCapped(it, MAX_ARTWORK_BITMAP_BYTES) }
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val key = uri.toString()
        cache.get(key)?.takeIf { !it.isRecycled }?.let { cached ->
            return Futures.immediateFuture(cached)
        }
        val future = SettableFuture.create<Bitmap>()
        val job = scope.launch {
            try {
                val bmp = runSuspendCatching {
                    when (uri.scheme?.lowercase()) {
                        "http", "https" -> {
                            val diskFile = diskCacheFileFor(key)
                            val fromNet = runSuspendCatching {
                                val req = okhttp3.Request.Builder().url(key).get().build()
                                okHttpClient.newCall(req).awaitResponse().use { resp ->
                                    if (!resp.isSuccessful) return@use null
                                    val body = resp.body ?: return@use null
                                    val declaredLen = body.contentLength()
                                    if (declaredLen > MAX_ARTWORK_BITMAP_BYTES.toLong()) return@use null
                                    val bytes = body.byteStream().use { readBytesCapped(it, MAX_ARTWORK_BITMAP_BYTES) }
                                        ?: return@use null
                                    decodeScaledBitmap(bytes, maxDim = 512)?.also { decoded ->
                                        quietly {
                                            val tmp = java.io.File(diskCoverDir, "${diskFile.name}.${System.nanoTime()}.tmp")
                                            try {
                                                java.io.FileOutputStream(tmp).use { fos ->
                                                    decoded.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                                                }
                                                if (!tmp.renameTo(diskFile)) {
                                                    tmp.copyTo(diskFile, overwrite = true)
                                                }
                                            } finally {
                                                if (tmp.exists()) quietly { tmp.delete() }
                                            }
                                        }
                                    }
                                }
                            }.getOrNull()
                            fromNet ?: readFileCapped(diskFile)?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        "file" -> uri.path?.let { p ->
                            readFileCapped(java.io.File(p))?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        null, "" -> {
                            // Path file lokal/offline langsung tanpa skema file:// (mis. /data/user/0/.../cover.jpg)
                            readFileCapped(java.io.File(key))?.let { bytes ->
                                decodeScaledBitmap(bytes, maxDim = 512)
                            }
                        }
                        "content" -> {
                            val direct = runCatching {
                                context.contentResolver.openInputStream(uri)?.use { ins ->
                                    readBytesCapped(ins, MAX_ARTWORK_BITMAP_BYTES)?.let { bytes ->
                                        decodeScaledBitmap(bytes, maxDim = 512)
                                    }
                                }
                            }.getOrNull()
                            val thumb = direct ?: if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                runCatching {
                                    context.contentResolver.loadThumbnail(uri, android.util.Size(512, 512), null)
                                }.getOrNull()
                            } else {
                                null
                            }
                            thumb ?: runCatching {
                                val retriever = android.media.MediaMetadataRetriever()
                                try {
                                    retriever.setDataSource(context, uri)
                                    retriever.embeddedPicture
                                        ?.takeIf { it.size <= MAX_ARTWORK_BITMAP_BYTES }
                                        ?.let { pic -> decodeScaledBitmap(pic, maxDim = 512) }
                                } finally {
                                    quietly { retriever.release() }
                                }
                            }.getOrNull()
                        }
                        else -> null
                    }
                }.getOrNull()

                if (bmp != null) {
                    cache.put(key, bmp)
                    hadRecentFailure = false
                    future.set(bmp)
                } else {
                    hadRecentFailure = true
                    future.setException(IOException("Gagal memuat sampul HyperIsland: $key"))
                }
            } finally {
                if (!future.isDone) future.cancel(false)
            }
        }
        future.addListener({ if (future.isCancelled) job.cancel() }, java.util.concurrent.Executor { it.run() })
        return future
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > maxDim * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
