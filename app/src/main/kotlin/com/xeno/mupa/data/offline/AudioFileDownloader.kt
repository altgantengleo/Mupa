package com.xeno.mupa.data.offline

import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Server berhenti melayani mulai [offset]; alamat baru harus dibuktikan melayani byte itu. */
internal class StreamRefusedException(val offset: Long, code: Int) : IOException("HTTP $code di byte $offset")

/**
 * Mengunduh satu berkas audio dalam potongan Range <= 1 MB yang ditarik beberapa pekerja sekaligus, karena YouTube
 * melambatkan permintaan besar. Potongan yang putus dilanjutkan dari byte terakhirnya.
 */
internal class AudioFileDownloader(private val client: () -> OkHttpClient) {

    suspend fun download(
        url: String,
        headers: Map<String, String>,
        target: File,
        workers: Int = 6,
        onProgress: (Float) -> Unit,
    ) {
        var totalBytes = OfflineDownloadRepository.extractContentLengthFromUrl(url) ?: -1L
        var supportsRange = totalBytes > 0L
        if (!supportsRange) {
            client().newCall(request(url, headers, "bytes=0-0")).awaitResponse().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                if (resp.code == 206) {
                    supportsRange = true
                    totalBytes = resp.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: -1L
                } else {
                    totalBytes = resp.body?.contentLength() ?: -1L
                }
            }
        }
        if (supportsRange && totalBytes > 256 * 1024L) {
            downloadChunks(url, headers, target, totalBytes, workers.coerceIn(1, 6), onProgress)
        } else {
            downloadWhole(url, headers, target, onProgress)
        }
        if (target.length() < 2_048L) error("Berkas audio terlalu kecil")
    }

    private suspend fun downloadChunks(
        url: String,
        headers: Map<String, String>,
        target: File,
        totalBytes: Long,
        workers: Int,
        onProgress: (Float) -> Unit,
    ) {
        if (target.exists()) target.delete()
        RandomAccessFile(target, "rw").use { it.setLength(totalBytes) }
        val chunkSize = if (totalBytes <= 6L * ONE_MB) ((totalBytes + 5L) / 6L).coerceAtLeast(128 * 1024L) else ONE_MB
        val chunkCount = ((totalBytes + chunkSize - 1L) / chunkSize).toInt()
        val nextChunk = AtomicInteger(0)
        val written = AtomicLong(0L)
        val lastReportMs = AtomicLong(0L)
        fun report() {
            val now = System.currentTimeMillis()
            val prev = lastReportMs.get()
            if (now - prev >= REPORT_EVERY_MS && lastReportMs.compareAndSet(prev, now)) {
                onProgress(progressOf(written.get(), totalBytes))
            }
        }

        coroutineScope {
            List(minOf(workers, chunkCount)) {
                async(Dispatchers.IO) {
                    val buf = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val idx = nextChunk.getAndIncrement()
                        if (idx >= chunkCount) break
                        var at = idx * chunkSize
                        val end = minOf(totalBytes, at + chunkSize)
                        var failures = 0
                        while (at < end) {
                            val before = at
                            val res = runSuspendCatching {
                                client().newCall(request(url, headers, "bytes=$at-${end - 1L}")).awaitResponse().use { resp ->
                                    if (resp.code == 403 || resp.code == 410) throw StreamRefusedException(at, resp.code)
                                    if (resp.code != 206) error("Potongan $idx: HTTP ${resp.code}")
                                    val served = resp.header("Content-Range")
                                    if (served != null && !served.startsWith("bytes $at-", ignoreCase = true)) {
                                        error("Potongan $idx: rentang keliru ($served)")
                                    }
                                    val input = (resp.body ?: error("Potongan $idx kosong")).byteStream()
                                    RandomAccessFile(target, "rw").use { file ->
                                        file.seek(at)
                                        while (at < end) {
                                            val n = input.read(buf, 0, minOf(buf.size.toLong(), end - at).toInt())
                                            if (n < 0) throw IOException("Potongan $idx terputus di byte $at")
                                            file.write(buf, 0, n)
                                            at += n
                                            written.addAndGet(n.toLong())
                                            report()
                                        }
                                    }
                                }
                            }
                            val err = res.exceptionOrNull() ?: continue
                            // Alamatnya yang ditolak: mengulang alamat yang sama percuma.
                            if (err is StreamRefusedException) throw err
                            failures = if (at > before) 1 else failures + 1
                            if (failures >= MAX_FAILURES_IN_A_ROW) throw err
                            delay(150L * failures)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun downloadWhole(url: String, headers: Map<String, String>, target: File, onProgress: (Float) -> Unit) {
        client().newCall(request(url, headers, range = null)).awaitResponse().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("Body kosong")
            val total = body.contentLength()
            var written = 0L
            var lastReport = 0L
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        written += n
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= REPORT_EVERY_MS) {
                            lastReport = now
                            onProgress(if (total > 0L) progressOf(written, total) else 0.55f)
                        }
                    }
                }
            }
        }
    }

    private fun request(url: String, headers: Map<String, String>, range: String?): Request =
        Request.Builder().url(url).get().apply {
            headers.forEach { (k, v) -> header(k, v) }
            if (range != null) header("Range", range)
        }.build()

    companion object {
        private const val ONE_MB = 1_048_576L
        private const val BUFFER_BYTES = 64 * 1024
        private const val REPORT_EVERY_MS = 100L
        private const val MAX_FAILURES_IN_A_ROW = 3

        /** 0,10 pertama milik pencarian alamat. Selalu naik bersama byte, jadi unduhan pelan tidak dikira macet. */
        fun progressOf(written: Long, total: Long): Float =
            (0.10f + 0.88f * (written.toFloat() / total.toFloat())).coerceIn(0.10f, 0.98f)
    }
}
