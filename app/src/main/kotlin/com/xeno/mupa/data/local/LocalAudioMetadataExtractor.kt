package com.xeno.mupa.data.local

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Size
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.local.db.LocalTrackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Helper pure-Kotlin untuk deduplikasi & fallback metadata import lokal (dapat diuji unit test JVM).
 */
object LocalImportRules {
    val SUPPORTED_EXTENSIONS: Set<String> = setOf("mp3", "flac", "m4a", "aac", "ogg", "wav", "opus")

    val SUPPORTED_MIME_TYPES: Array<String> = arrayOf(
        "audio/*",
        "audio/mpeg",
        "audio/flac",
        "audio/x-flac",
        "audio/mp4",
        "audio/aac",
        "audio/ogg",
        "audio/wav",
        "audio/x-wav",
        "audio/opus",
    )

    fun isSupportedAudioFileName(fileName: String?): Boolean {
        val ext = fileName?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return ext in SUPPORTED_EXTENSIONS
    }

    fun fallbackTitleFromFileName(fileName: String): String {
        val noExt = fileName.substringBeforeLast('.').trim()
        return noExt.ifBlank { "Audio Lokal" }
    }

    fun fingerprintKey(title: String, durationMs: Long, fileSizeBytes: Long): String {
        val normTitle = title.lowercase().replace(Regex("""[^a-z0-9]"""), "")
        val durBucket = (durationMs / 1_000L).coerceAtLeast(0L)
        return "$normTitle|$durBucket|$fileSizeBytes"
    }

    fun isDuplicate(
        candidateUri: String,
        candidateTitle: String,
        candidateDurationMs: Long,
        candidateFileSize: Long,
        existingUris: Set<String>,
        existingFingerprints: Set<String>,
    ): Boolean {
        if (candidateUri in existingUris) return true
        if (candidateFileSize > 0L && candidateDurationMs > 0L) {
            val fp = fingerprintKey(candidateTitle, candidateDurationMs, candidateFileSize)
            if (fp in existingFingerprints) return true
        }
        return false
    }
}

/**
 * Ekstraksi metadata & artwork tertanam secara aman di Dispatchers.IO.
 * - Menangani SecurityException (izin dicabut) dan file audio korup tanpa crash.
 * - Artwork tertanam dikompresi <= 512px JPEG ke cache disk agar Coil tidak memuat bitmap penuh.
 */
class LocalAudioMetadataExtractor(
    private val appContext: Context,
) {
    private val artworkCacheDir: File by lazy {
        File(appContext.filesDir, "local_artwork").apply { mkdirs() }
    }

    suspend fun extract(
        uri: Uri,
        folderTreeUri: String? = null,
        knownFileName: String? = null,
        knownFileSize: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        fallbackCoverBytes: ByteArray? = null,
    ): Result<LocalTrackEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (queriedName, queriedSize) = queryDisplayNameAndSize(uri)
            val originalFileName = (knownFileName ?: queriedName ?: uri.lastPathSegment ?: "audio.mp3")
                .substringAfterLast('/')
            val fileSize = if (knownFileSize > 0L) knownFileSize else queriedSize

            val retriever = MediaMetadataRetriever()
            var title: String? = null
            var artist: String? = null
            var album: String? = null
            var durationMs = 0L
            var artworkPath: String? = null

            try {
                retriever.setDataSource(appContext, uri)
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.coerceAtLeast(0L)
                    ?: 0L
                val picBytes = runCatching { retriever.embeddedPicture }.getOrNull()
                    ?.takeIf { it.isNotEmpty() }
                    ?: extractEmbeddedPictureFromStream(uri)
                    ?: extractArtworkFromMediaStore(originalFileName, fileSize)
                    ?: fallbackCoverBytes?.takeIf { it.isNotEmpty() }
                if (picBytes != null) {
                    artworkPath = saveHdArtwork(uri.toString(), picBytes)
                }
            } finally {
                quietly { retriever.release() }
            }

            val finalTitle = title?.takeIf { it.isNotBlank() }
                ?: LocalImportRules.fallbackTitleFromFileName(originalFileName)
            val finalArtist = artist?.takeIf { it.isNotBlank() }.orEmpty()

            LocalTrackEntity(
                uriString = uri.toString(),
                folderTreeUri = folderTreeUri,
                title = finalTitle,
                artist = finalArtist,
                album = album?.takeIf { it.isNotBlank() },
                durationMs = durationMs,
                artworkCachePath = artworkPath,
                originalFileName = originalFileName,
                fileSizeBytes = fileSize,
                dateAddedEpochMs = nowMs,
                isMissing = false,
            )
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        quietly {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    /**
     * Ekstraksi ulang cover art HD (v3.6.1) 4-tier:
     * 1) MediaMetadataRetriever.embeddedPicture
     * 2) Parser biner langsung (FLAC METADATA_BLOCK_PICTURE, ID3v2 APIC, MP4/M4A covr)
     * 3) MediaStore loadThumbnail / albumart berdasarkan nama & ukuran file
     * 4) Fallback gambar cover di folder yang sama
     */
    suspend fun extractHdArtworkOnly(
        uri: Uri,
        knownFileName: String? = null,
        knownFileSize: Long = 0L,
        fallbackCoverBytes: ByteArray? = null,
    ): String? = withContext(Dispatchers.IO) {
        var picBytes: ByteArray? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            picBytes = runCatching { retriever.embeddedPicture }.getOrNull()?.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) {
            // Lanjut ke parser biner & MediaStore
        } finally {
            quietly { retriever.release() }
        }
        if (picBytes == null) {
            picBytes = extractEmbeddedPictureFromStream(uri)
        }
        if (picBytes == null && !knownFileName.isNullOrBlank()) {
            picBytes = extractArtworkFromMediaStore(knownFileName, knownFileSize)
        }
        if (picBytes == null) {
            picBytes = fallbackCoverBytes?.takeIf { it.isNotEmpty() }
        }
        picBytes?.let { saveHdArtwork(uri.toString(), it) }
    }

    /**
     * Tier 2: Membaca langsung header file audio untuk FLAC METADATA_BLOCK_PICTURE, ID3v2 APIC, dan MP4/M4A covr
     * yang kerap gagal dideteksi MediaMetadataRetriever bawaan Android.
     */
    private fun extractEmbeddedPictureFromStream(uri: Uri): ByteArray? = runCatching {
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            // Baca hingga 2.5 MB pertama (cukup untuk header ID3v2 / FLAC PICTURE / MP4 moov)
            val maxRead = 2_600_000
            val out = ByteArrayOutputStream(65_536)
            val buf = ByteArray(16_384)
            var total = 0
            while (total < maxRead) {
                val n = input.read(buf, 0, minOf(buf.size, maxRead - total))
                if (n <= 0) break
                out.write(buf, 0, n)
                total += n
            }
            val data = out.toByteArray()
            if (data.size < 32) return@use null

            // 1. FLAC: magic "fLaC" -> cari block type 6 (PICTURE)
            if (data[0] == 'f'.code.toByte() && data[1] == 'L'.code.toByte() &&
                data[2] == 'a'.code.toByte() && data[3] == 'C'.code.toByte()
            ) {
                parseFlacPicture(data)?.let { return@use it }
            }

            // 2. ID3v2: magic "ID3" -> cari frame APIC atau PIC lalu potong mulai signature JPEG/PNG/WebP
            if (data[0] == 'I'.code.toByte() && data[1] == 'D'.code.toByte() && data[2] == '3'.code.toByte()) {
                parseId3v2Picture(data)?.let { return@use it }
            }

            // 3. MP4/M4A: cari atom "covr" -> "data"
            parseMp4CovrPicture(data)?.let { return@use it }

            // 4. Fallback universal: cari blok JPEG (FF D8 FF ... FF D9) atau PNG (89 50 4E 47 ... IEND) tertanam di 1.5MB awal
            findEmbeddedImagePayload(data, startOffset = 0, endOffset = minOf(data.size, 1_800_000))
        }
    }.getOrNull()

    private fun parseFlacPicture(data: ByteArray): ByteArray? {
        var pos = 4
        while (pos + 4 <= data.size) {
            val header = data[pos].toInt() and 0xFF
            val isLast = (header and 0x80) != 0
            val blockType = header and 0x7F
            val len = ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)
            pos += 4
            if (len < 0 || pos + len > data.size) break
            if (blockType == 6 && len > 32) {
                var p = pos + 4 // skip picture type
                if (p + 4 > pos + len) break
                val mimeLen = readBeInt(data, p)
                p += 4 + mimeLen.coerceAtLeast(0)
                if (p + 4 > pos + len) break
                val descLen = readBeInt(data, p)
                p += 4 + descLen.coerceAtLeast(0) + 16 // skip width, height, depth, colors
                if (p + 4 > pos + len) break
                val picLen = readBeInt(data, p)
                p += 4
                if (picLen > 64 && p + picLen <= pos + len) {
                    return data.copyOfRange(p, p + picLen)
                }
            }
            pos += len
            if (isLast) break
        }
        return null
    }

    private fun parseId3v2Picture(data: ByteArray): ByteArray? {
        if (data.size < 16) return null
        val version = data[3].toInt() and 0xFF
        val tagSize = ((data[6].toInt() and 0x7F) shl 21) or
            ((data[7].toInt() and 0x7F) shl 14) or
            ((data[8].toInt() and 0x7F) shl 7) or
            (data[9].toInt() and 0x7F)
        val limit = minOf(data.size, 10 + tagSize)
        var pos = 10
        while (pos + 10 < limit) {
            val f0 = data[pos].toInt().toChar()
            val f1 = data[pos + 1].toInt().toChar()
            val f2 = data[pos + 2].toInt().toChar()
            val f3 = data[pos + 3].toInt().toChar()
            if (f0 == '\u0000') break
            val frameSize = if (version == 4) {
                ((data[pos + 4].toInt() and 0x7F) shl 21) or
                    ((data[pos + 5].toInt() and 0x7F) shl 14) or
                    ((data[pos + 6].toInt() and 0x7F) shl 7) or
                    (data[pos + 7].toInt() and 0x7F)
            } else {
                readBeInt(data, pos + 4)
            }
            if (frameSize <= 0 || pos + 10 + frameSize > limit) break
            if (f0 == 'A' && f1 == 'P' && f2 == 'I' && f3 == 'C') {
                val frameStart = pos + 10
                val frameEnd = frameStart + frameSize
                findEmbeddedImagePayload(data, frameStart, frameEnd)?.let { return it }
            }
            pos += 10 + frameSize
        }
        return null
    }

    private fun parseMp4CovrPicture(data: ByteArray): ByteArray? {
        // Cari urutan ASCII "covr" lalu box "data" di dalamnya
        val limit = data.size - 24
        var i = 0
        while (i < limit) {
            if (data[i] == 'c'.code.toByte() && data[i + 1] == 'o'.code.toByte() &&
                data[i + 2] == 'v'.code.toByte() && data[i + 3] == 'r'.code.toByte()
            ) {
                // Box "data" biasanya berada 8 byte sesudah "covr"
                val searchEnd = minOf(data.size - 16, i + 64)
                var j = i + 4
                while (j < searchEnd) {
                    if (data[j] == 'd'.code.toByte() && data[j + 1] == 'a'.code.toByte() &&
                        data[j + 2] == 't'.code.toByte() && data[j + 3] == 'a'.code.toByte()
                    ) {
                        val boxSize = if (j >= 4) readBeInt(data, j - 4) else 0
                        val payloadStart = j + 12 // skip "data" (4) + type (4) + locale (4)
                        val payloadEnd = if (boxSize > 16) minOf(data.size, (j - 4) + boxSize) else data.size
                        if (payloadStart < payloadEnd && payloadEnd - payloadStart > 64) {
                            return data.copyOfRange(payloadStart, payloadEnd)
                        }
                    }
                    j++
                }
            }
            i++
        }
        return null
    }

    private fun findEmbeddedImagePayload(data: ByteArray, startOffset: Int, endOffset: Int): ByteArray? {
        val safeEnd = minOf(endOffset, data.size)
        var i = startOffset.coerceAtLeast(0)
        while (i + 8 < safeEnd) {
            // JPEG SOI: FF D8 FF
            if (data[i] == 0xFF.toByte() && data[i + 1] == 0xD8.toByte() && data[i + 2] == 0xFF.toByte()) {
                val slice = data.copyOfRange(i, safeEnd)
                if (isDecodableImage(slice)) return slice
            }
            // PNG signature: 89 50 4E 47 0D 0A 1A 0A
            if (data[i] == 0x89.toByte() && data[i + 1] == 0x50.toByte() &&
                data[i + 2] == 0x4E.toByte() && data[i + 3] == 0x47.toByte()
            ) {
                val slice = data.copyOfRange(i, safeEnd)
                if (isDecodableImage(slice)) return slice
            }
            // WebP: RIFF....WEBP
            if (i + 12 < safeEnd &&
                data[i] == 'R'.code.toByte() && data[i + 1] == 'I'.code.toByte() &&
                data[i + 2] == 'F'.code.toByte() && data[i + 3] == 'F'.code.toByte() &&
                data[i + 8] == 'W'.code.toByte() && data[i + 9] == 'E'.code.toByte() &&
                data[i + 10] == 'B'.code.toByte() && data[i + 11] == 'P'.code.toByte()
            ) {
                val slice = data.copyOfRange(i, safeEnd)
                if (isDecodableImage(slice)) return slice
            }
            i++
        }
        return null
    }

    private fun isDecodableImage(bytes: ByteArray): Boolean {
        if (bytes.size < 64) return false
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        return opts.outWidth >= 32 && opts.outHeight >= 32
    }

    private fun readBeInt(data: ByteArray, offset: Int): Int =
        ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)

    /**
     * Tier 3: Fallback ke indeks MediaStore Android (loadThumbnail 1024px / albumart) saat SAF gagal mengekstrak tag.
     */
    private fun extractArtworkFromMediaStore(fileName: String, fileSize: Long): ByteArray? = runCatching {
        val cleanName = fileName.substringAfterLast('/').trim()
        if (cleanName.isEmpty()) return@runCatching null
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.SIZE,
        )
        val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ?"
        val args = arrayOf(cleanName)
        var mediaId: Long? = null
        var albumId: Long? = null
        appContext.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val albId = cursor.getLong(1)
                val sz = cursor.getLong(2)
                if (mediaId == null || (fileSize > 0L && sz == fileSize)) {
                    mediaId = id
                    albumId = albId
                    if (fileSize > 0L && sz == fileSize) break
                }
            }
        }
        val foundMediaId = mediaId ?: return@runCatching null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, foundMediaId)
            val bmp = runCatching {
                appContext.contentResolver.loadThumbnail(contentUri, Size(1024, 1024), null)
            }.getOrNull()
            if (bmp != null) {
                return@runCatching try {
                    ByteArrayOutputStream().use { bos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 94, bos)
                        bos.toByteArray()
                    }
                } finally {
                    bmp.recycle()
                }
            }
        }
        val foundAlbumId = albumId ?: return@runCatching null
        val artUri = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), foundAlbumId)
        appContext.contentResolver.openInputStream(artUri)?.use { it.readBytes() }?.takeIf { it.size > 64 }
    }.getOrNull()

    /**
     * Mupa v3.6.0 True HD Artwork Pipeline:
     * - Jika gambar tertanam asli sudah <= 1400px & <= 700KB (JPEG/PNG/WebP), simpan byte mentah 100% tanpa re-encode!
     * - Jika lebih besar, downscale presisi ke 1200px (bukan lompat kelipatan 2 ke 300px!) dengan JPEG kualitas 94%.
     */
    private fun saveHdArtwork(uriKey: String, bytes: ByteArray): String? = runCatching {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(uriKey.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        val outFile = File(artworkCacheDir, "art_hd_$hash.jpg")
        if (outFile.exists() && outFile.length() > 256L) return outFile.absolutePath

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return null
        val maxDim = maxOf(rawW, rawH)

        // Passthrough mentah untuk gambar HD wajar (0% kehilangan ketajaman)
        val isJpegOrPng = bytes.size >= 4 && (
            (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) ||
                (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte())
            )
        if (maxDim <= 1400 && bytes.size <= 750_000 && isJpegOrPng) {
            FileOutputStream(outFile).use { stream -> stream.write(bytes) }
            return outFile.absolutePath
        }

        // Decode dengan inSampleSize konservatif agar resolusi >= 1200px sebelum scaling halus
        var sample = 1
        while (maxDim / (sample * 2) >= HD_TARGET_PX) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        val finalBitmap = try {
            val curMax = maxOf(decoded.width, decoded.height)
            if (curMax > HD_TARGET_PX) {
                val scale = HD_TARGET_PX.toFloat() / curMax.toFloat()
                val dstW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val dstH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, dstW, dstH, true)
            } else {
                decoded
            }
        } catch (_: Throwable) {
            decoded
        }
        try {
            FileOutputStream(outFile).use { stream ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 94, stream)
            }
        } finally {
            if (finalBitmap !== decoded) finalBitmap.recycle()
            decoded.recycle()
        }
        outFile.absolutePath
    }.getOrNull()

    companion object {
        private const val HD_TARGET_PX = 1200
    }
}
