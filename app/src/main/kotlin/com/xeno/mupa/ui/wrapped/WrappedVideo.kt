package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import android.view.Surface
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal const val FPS = 30
private const val BIT_RATE = 7_000_000
private const val CONVERT_WORKERS = 4
private const val TAG = "MupaWrappedVideo"

/**
 * Membuat seluruh Kilas Balik jadi satu MP4 tegak. Mengembalikan null bila gagal; bila dibatalkan, berkasnya dibuang.
 * [onProgress] dipanggil dari thread latar dengan nilai 0..1.
 */
internal suspend fun renderWrappedVideo(
    context: Context,
    stats: ListeningStatsSnapshot,
    covers: List<MemoryCover>,
    year: Int,
    displayName: String,
    initials: String,
    avatarFile: File?,
    soundtrack: StorySoundtrack?,
    onProgress: (Float) -> Unit,
): File? {
    covers.loadAll(context)
    covers.firstOrNull()?.loadHero(context)
    return withContext(Dispatchers.Default) {
        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        val part = File(dir, "mupa_kilas_balik_$year.mp4.part")
        val target = File(dir, "mupa_kilas_balik_$year.mp4")
        val avatar = avatarFile?.let { BitmapFactory.decodeFile(it.path) }

        suspend fun make(onGpu: Boolean): Boolean = try {
            val started = System.nanoTime()
            StoryVideoWriter(part, onGpu, soundtrack).use { writer ->
                val frames = WrappedVideoFrames(context, stats, covers, year, displayName, initials, avatar, writer.width, writer.height, soundtrack?.pulse ?: FloatArray(0))
                val total = (frames.totalSeconds * FPS).roundToInt()
                if (onGpu) encodeOnGpu(frames, total, writer, onProgress) else encodeOnCpu(frames, total, writer, onProgress)
            }
            Log.i(TAG, "gpu=$onGpu: ${(System.nanoTime() - started) / 1_000_000} ms")
            target.delete()
            part.renameTo(target)
        } catch (ce: CancellationException) {
            part.delete()
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Video gagal dibuat, gpu=$onGpu", e)
            part.delete()
            false
        }

        if (make(onGpu = true) || make(onGpu = false)) target else null
    }
}

/** Chip grafis menggambar, lalu gambarnya langsung diserahkan ke chip video tanpa disalin lewat prosesor. */
private suspend fun encodeOnGpu(frames: WrappedVideoFrames, total: Int, writer: StoryVideoWriter, onProgress: (Float) -> Unit) {
    // OpenGL terikat pada satu thread.
    val thread = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    try {
        coroutineScope {
            launch(thread) {
                GlFrameSender(writer.width, writer.height, writer.inputSurface!!).use { sender ->
                    for (index in 0 until total) {
                        ensureActive()
                        sender.send(writer.timeOf(index) * 1_000) { frames.next(it, 1f / FPS) }
                    }
                    writer.endOfSurface()
                }
            }
            writer.drainToEnd { written -> if (written % 6 == 0) onProgress(written / total.toFloat()) }
        }
    } finally {
        thread.close()
    }
    check(writer.written == total) { "Hanya ${writer.written} dari $total frame" }
    writer.stop()
}

/** Cadangan bila chip grafisnya menolak. Menggambar dan mengodekan berjalan bersamaan. */
private suspend fun encodeOnCpu(frames: WrappedVideoFrames, total: Int, writer: StoryVideoWriter, onProgress: (Float) -> Unit) {
    coroutineScope {
        val free = Channel<Bitmap>(3)
        val ready = Channel<Bitmap>(3)
        repeat(3) { free.send(Bitmap.createBitmap(writer.width, writer.height, Bitmap.Config.ARGB_8888)) }
        launch {
            repeat(total) {
                val bitmap = free.receive()
                frames.next(Canvas(bitmap), 1f / FPS)
                ready.send(bitmap)
            }
            ready.close()
        }
        var done = 0
        for (bitmap in ready) {
            ensureActive()
            writer.add(bitmap, done)
            free.send(bitmap)
            done++
            if (done % 6 == 0) onProgress(done / total.toFloat())
        }
    }
    writer.finish()
}

/** H.264 di dalam MP4. Masukannya [inputSurface], atau frame YUV lewat [add] bila [onSurface] false. */
private class StoryVideoWriter(file: File, onSurface: Boolean, private val soundtrack: StorySoundtrack?) : AutoCloseable {
    private val codec: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    val width: Int
    val height: Int
    var inputSurface: Surface? = null
        private set

    /** Frame yang sudah masuk berkas. */
    @Volatile
    var written = 0
        private set
    private val muxer: MediaMuxer
    private val info = MediaCodec.BufferInfo()
    private val audioInfo = MediaCodec.BufferInfo()
    private var track = -1
    private var audioTrack = -1
    private var nextPacket = 0
    private val pixels by lazy { IntArray(width * height) }
    private val luma by lazy { ByteArray(width * height) }
    private val blue by lazy { ByteArray(width * height / 4) }
    private val red by lazy { ByteArray(width * height / 4) }
    private var frames = 0

    init {
        val video = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities
        val full = video != null && video.isSizeSupported(1080, 1920) && video.areSizeAndRateSupported(1080, 1920, FPS.toDouble())
        width = if (full) 1080 else 720
        height = if (full) 1920 else 1280
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, if (onSurface) CodecCapabilities.COLOR_FormatSurface else CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, if (full) BIT_RATE else BIT_RATE / 2)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
        }
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            if (onSurface) inputSurface = codec.createInputSurface()
            codec.start()
            muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } catch (e: Exception) {
            codec.release()
            throw e
        }
    }

    suspend fun add(bitmap: Bitmap, index: Int) {
        coroutineScope {
            List(CONVERT_WORKERS) { w ->
                async {
                    val from = height / 2 * w / CONVERT_WORKERS * 2
                    val to = height / 2 * (w + 1) / CONVERT_WORKERS * 2
                    bitmap.getPixels(pixels, from * width, width, 0, from, width, to - from)
                    rgbToYuv(pixels, width, from, to, luma, blue, red)
                }
            }.awaitAll()
        }
        val buffer = nextInput()
        val size = codec.getInputBuffer(buffer)!!.capacity()
        val image = codec.getInputImage(buffer) ?: error("Encoder tanpa gambar masukan")
        copyPlane(luma, width, height, image.planes[0])
        copyPlane(blue, width / 2, height / 2, image.planes[1])
        copyPlane(red, width / 2, height / 2, image.planes[2])
        codec.queueInputBuffer(buffer, 0, size, timeOf(index), 0)
        frames = index + 1
        drain(waitForEnd = false)
    }

    fun finish() {
        codec.queueInputBuffer(nextInput(), 0, 0, timeOf(frames), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(waitForEnd = true)
        stop()
    }

    fun endOfSurface() = codec.signalEndOfInputStream()

    /** Mengambil hasil sampai frame terakhir, sementara gambarnya masuk dari thread lain. */
    suspend fun drainToEnd(onWritten: (Int) -> Unit) {
        try {
            var idle = 0
            while (true) {
                currentCoroutineContext().ensureActive()
                val before = written
                if (step(10_000)) return
                idle = if (written > before) 0 else idle + 1
                if (idle > 0) {
                    if (idle > 800) error("Encoder tidak selesai")
                } else {
                    onWritten(written)
                }
            }
        } catch (e: Exception) {
            // Melepas encoder membangunkan thread penggambar yang mungkin sedang menunggu tempat kosong.
            quietly { codec.stop() }
            throw e
        }
    }

    fun stop() {
        writeAudioUntil(Long.MAX_VALUE)
        muxer.stop()
    }

    /** Suara ditulis berselang-seling dengan gambarnya supaya videonya lancar diputar sambil diunduh. */
    private fun writeAudioUntil(timeUs: Long) {
        val packets = soundtrack?.packets ?: return
        while (nextPacket < packets.size && packets[nextPacket].timeUs <= timeUs) {
            val packet = packets[nextPacket++]
            audioInfo.set(0, packet.bytes.size, packet.timeUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
            muxer.writeSampleData(audioTrack, ByteBuffer.wrap(packet.bytes), audioInfo)
        }
    }

    fun timeOf(index: Int) = index * 1_000_000L / FPS

    private fun nextInput(): Int {
        repeat(500) {
            val index = codec.dequeueInputBuffer(10_000)
            if (index >= 0) return index
            drain(waitForEnd = false)
        }
        error("Encoder berhenti menerima frame")
    }

    private fun drain(waitForEnd: Boolean) {
        var idle = 0
        while (true) {
            val before = written
            if (step(if (waitForEnd) 10_000 else 0)) return
            if (written > before) idle = 0 else if (!waitForEnd) return else if (++idle > 500) error("Encoder tidak selesai")
        }
    }

    /** Mengolah satu keluaran encoder; true bila itu yang terakhir. */
    private fun step(waitUs: Long): Boolean {
        val index = codec.dequeueOutputBuffer(info, waitUs)
        if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            track = muxer.addTrack(codec.outputFormat)
            if (soundtrack != null) audioTrack = muxer.addTrack(soundtrack.format)
            muxer.start()
        }
        if (index < 0) return false
        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        if (!isConfig && info.size > 0) {
            muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
            written++
            writeAudioUntil(info.presentationTimeUs)
        }
        codec.releaseOutputBuffer(index, false)
        return info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
    }

    override fun close() {
        quietly { codec.stop() }
        codec.release()
        inputSurface?.release()
        quietly { muxer.release() }
    }
}

private fun copyPlane(source: ByteArray, columns: Int, rows: Int, plane: Image.Plane) {
    val buffer: ByteBuffer = plane.buffer
    val step = plane.pixelStride
    val stride = plane.rowStride
    if (step == 1) {
        for (y in 0 until rows) {
            buffer.position(y * stride)
            buffer.put(source, y * columns, columns)
        }
        return
    }
    // Biru dan merah berselang-seling di memori yang sama, jadi hanya byte miliknya yang boleh ditulis.
    for (y in 0 until rows) {
        var at = y * stride
        val row = y * columns
        for (x in 0 until columns) {
            buffer.put(at, source[row + x])
            at += step
        }
    }
}

/** BT.709 rentang terbatas untuk baris [from] sampai [to] (genap); warna diambil rata-rata dari empat piksel. */
internal fun rgbToYuv(pixels: IntArray, width: Int, from: Int, to: Int, luma: ByteArray, blue: ByteArray, red: ByteArray) {
    for (y in from until to) {
        val row = y * width
        for (x in 0 until width) {
            val p = pixels[row + x]
            luma[row + x] = (16 + ((47 * (p shr 16 and 255) + 157 * (p shr 8 and 255) + 16 * (p and 255) + 128) shr 8)).toByte()
        }
    }
    for (y in from until to step 2) {
        val row = y * width
        for (x in 0 until width step 2) {
            val a = pixels[row + x]
            val b = pixels[row + x + 1]
            val c = pixels[row + width + x]
            val d = pixels[row + width + x + 1]
            val r = (a shr 16 and 255) + (b shr 16 and 255) + (c shr 16 and 255) + (d shr 16 and 255)
            val g = (a shr 8 and 255) + (b shr 8 and 255) + (c shr 8 and 255) + (d shr 8 and 255)
            val u = (a and 255) + (b and 255) + (c and 255) + (d and 255)
            val at = y / 2 * (width / 2) + x / 2
            blue[at] = (128 + ((-26 * r - 86 * g + 112 * u + 512) shr 10)).toByte()
            red[at] = (128 + ((112 * r - 102 * g - 10 * u + 512) shr 10)).toByte()
        }
    }
}
