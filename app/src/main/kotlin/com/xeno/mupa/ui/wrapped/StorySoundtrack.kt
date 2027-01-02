package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.offline.SongAudioSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Lagu yang sudah jadi AAC, siap ditulis ke video, beserta denyutnya untuk tiap frame. */
internal class StorySoundtrack(val format: MediaFormat, val packets: List<Packet>, val pulse: FloatArray) {
    class Packet(val bytes: ByteArray, val timeUs: Long)
}

/** Null bila lagunya tidak bisa diambil atau dibaca. */
internal suspend fun soundtrackFor(context: Context, track: Track, seconds: Float, fps: Int): StorySoundtrack? = try {
    SongAudioSource.from(context).withAudio(track) { uri -> soundtrackFrom(context, uri, seconds, fps) }
} catch (ce: CancellationException) {
    throw ce
} catch (e: Exception) {
    Log.w("MupaWrappedVideo", "Lagu tidak bisa diolah", e)
    null
}

internal suspend fun soundtrackFrom(context: Context, uri: Uri, seconds: Float, fps: Int): StorySoundtrack = withContext(Dispatchers.Default) {
    val start = liveliestStart(loudness(context, uri), (seconds / LOUDNESS_STEP).roundToInt()) * LOUDNESS_STEP
    val song = decodeSong(context, uri, start, seconds).atEncoderRate().filling(seconds)
    val pulse = pulsePerFrame(song, (seconds * fps).roundToInt(), fps)
    song.fadeEnds()
    val (format, packets) = encodeAac(song)
    StorySoundtrack(format, packets, pulse)
}

/** Stereo berselang-seling. */
internal class StereoPcm(val samples: ShortArray, val rate: Int) {
    val frames get() = samples.size / 2

    /** Encoder AAC pasti menerima 44,1 dan 48 kHz; laju lain diubah ke 48 kHz. */
    fun atEncoderRate(): StereoPcm {
        if (rate == 44_100 || rate == 48_000 || frames < 2) return this
        val out = ShortArray((frames * 48_000L / rate).toInt() * 2)
        for (i in 0 until out.size / 2) {
            val at = i.toDouble() * rate / 48_000
            val k = min(at.toInt(), frames - 2)
            val t = (at - k).coerceIn(0.0, 1.0)
            for (c in 0..1) out[i * 2 + c] = (samples[k * 2 + c] * (1 - t) + samples[k * 2 + 2 + c] * t).roundToInt().toShort()
        }
        return StereoPcm(out, 48_000)
    }

    /** Tepat sepanjang videonya; lagu yang lebih pendek diulang. */
    fun filling(seconds: Float): StereoPcm {
        check(frames > 0) { "Lagu kosong" }
        val size = (seconds * rate).roundToInt() * 2
        return if (samples.size == size) this else StereoPcm(ShortArray(size) { samples[it % samples.size] }, rate)
    }

    fun fadeEnds() {
        val fadeIn = (rate * FADE_IN).toInt()
        val fadeOut = (rate * FADE_OUT).toInt()
        for (i in 0 until frames) {
            val gain = min(i / fadeIn.toFloat(), (frames - 1 - i) / fadeOut.toFloat())
            if (gain >= 1f) continue
            samples[i * 2] = (samples[i * 2] * gain).toInt().toShort()
            samples[i * 2 + 1] = (samples[i * 2 + 1] * gain).toInt().toShort()
        }
    }

    private companion object {
        const val FADE_IN = 0.4f
        const val FADE_OUT = 2.2f
    }
}

/** Denyut sampul dari keras lagu dibanding biasanya; rumus yang sama dipakai layar dan video. */
internal class PulseMeter {
    private var usual = 0f

    fun next(level: Float, seconds: Float): Float {
        usual += (level - usual) * (1f - exp(-seconds * 1.2f))
        return if (usual < 0.01f) 0f else (level / usual - 0.95f) * 1.8f
    }
}

internal fun pulsePerFrame(song: StereoPcm, count: Int, fps: Int): FloatArray {
    val meter = PulseMeter()
    return FloatArray(count) { n ->
        val end = min(song.frames, (n * song.rate.toLong() / fps).toInt() + PULSE_WINDOW / 2)
        val start = (end - PULSE_WINDOW).coerceAtLeast(0)
        var sum = 0f
        for (i in start until end) {
            val v = (song.samples[i * 2] + song.samples[i * 2 + 1]) / 65_536f
            sum += v * v
        }
        meter.next(sqrt(sum / PULSE_WINDOW), 1f / fps)
    }
}

private const val PULSE_WINDOW = 4096

/**
 * Langkah pertama dari rentang [window] langkah yang paling ramai, biasanya reff. Dari beberapa rentang yang
 * hampir sama ramainya dipilih yang paling awal, supaya tidak selalu jatuh ke penghujung lagu.
 */
internal fun liveliestStart(levels: FloatArray, window: Int): Int {
    if (window <= 0 || levels.size <= window) return 0
    var sum = 0.0
    val sums = DoubleArray(levels.size - window + 1)
    for (i in levels.indices) {
        sum += levels[i]
        if (i >= window) sum -= levels[i - window]
        if (i >= window - 1) sums[i - window + 1] = sum
    }
    val loudest = sums.max()
    return sums.indexOfFirst { it >= loudest * 0.97 }
}

private const val LOUDNESS_STEP = 0.5f

/** Keras rata-rata tiap [LOUDNESS_STEP] detik sepanjang lagu. */
private suspend fun loudness(context: Context, uri: Uri): FloatArray {
    val levels = ArrayList<Float>()
    var sum = 0.0
    var count = 0
    decodeFrames(context, uri, startSeconds = 0f) { left, right, rate ->
        val v = (left + right) / 65_536.0
        sum += v * v
        if (++count >= rate * LOUDNESS_STEP) {
            levels += sqrt(sum / count).toFloat()
            sum = 0.0
            count = 0
        }
        levels.size < MAX_SCAN_SECONDS / LOUDNESS_STEP
    }
    return levels.toFloatArray()
}

/** Rekaman sangat panjang tidak dibaca seluruhnya. */
private const val MAX_SCAN_SECONDS = 480

/** Lagu mulai [start] tanpa hening pembuka, sepanjang [seconds] bila sisanya cukup panjang. */
private suspend fun decodeSong(context: Context, uri: Uri, start: Float, seconds: Float): StereoPcm {
    var out = ShortArray(0)
    var outRate = 0
    var used = 0
    var skipped = 0L
    var heard = false
    decodeFrames(context, uri, start) { left, right, rate ->
        if (out.isEmpty()) {
            out = ShortArray((seconds * rate).roundToInt() * 2)
            outRate = rate
        }
        if (heard || abs(left) >= SILENCE || abs(right) >= SILENCE || skipped++ >= rate * MAX_SKIP) {
            heard = true
            out[used++] = left.toShort()
            out[used++] = right.toShort()
        }
        used < out.size
    }
    return StereoPcm(if (used == out.size) out else out.copyOf(used), outRate)
}

/** Memberikan tiap frame stereo ke [onFrame] sampai lagu habis atau [onFrame] mengembalikan false. */
private suspend inline fun decodeFrames(context: Context, uri: Uri, startSeconds: Float, onFrame: (left: Int, right: Int, rate: Int) -> Boolean) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        if (uri.scheme == "file") extractor.setDataSource(uri.path!!) else extractor.setDataSource(context, uri, null)
        val index = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
        } ?: error("Tidak ada audio di berkas")
        extractor.selectTrack(index)
        if (startSeconds > 0f) extractor.seekTo((startSeconds * 1_000_000).toLong(), MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val input = extractor.getTrackFormat(index)
        val decoder = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
        codec = decoder
        decoder.configure(input, null, null, 0)
        decoder.start()

        var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false
        var fed = false
        var idle = 0
        var wantsMore = true
        val info = MediaCodec.BufferInfo()
        while (wantsMore) {
            currentCoroutineContext().ensureActive()
            if (!fed) {
                val slot = decoder.dequeueInputBuffer(5_000)
                if (slot >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(slot)!!, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed = true
                    } else {
                        decoder.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val slot = decoder.dequeueOutputBuffer(info, 5_000)
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val format = decoder.outputFormat
                rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                isFloat = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            }
            if (slot < 0) {
                check(++idle < 1_000) { "Decoder berhenti" }
                continue
            }
            idle = 0
            val data = decoder.getOutputBuffer(slot)!!.order(ByteOrder.nativeOrder())
            val width = if (isFloat) 4 else 2
            for (frame in 0 until info.size / (width * channels)) {
                if (!wantsMore) break
                val at = info.offset + frame * width * channels
                val left = data.sampleAt(at, isFloat)
                val right = if (channels > 1) data.sampleAt(at + width, isFloat) else left
                wantsMore = onFrame(left, right, rate)
            }
            decoder.releaseOutputBuffer(slot, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
    } finally {
        quietly { codec?.stop() }
        codec?.release()
        extractor.release()
    }
}

private fun ByteBuffer.sampleAt(at: Int, isFloat: Boolean): Int =
    if (isFloat) (getFloat(at).coerceIn(-1f, 1f) * 32_767).toInt() else getShort(at).toInt()

private const val SILENCE = 330
private const val MAX_SKIP = 20L

private suspend fun encodeAac(song: StereoPcm): Pair<MediaFormat, List<StorySoundtrack.Packet>> {
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    try {
        val wanted = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, song.rate, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
        }
        codec.configure(wanted, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        val packets = ArrayList<StorySoundtrack.Packet>()
        var format: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var at = 0
        var fed = false
        var idle = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            if (!fed) {
                val slot = codec.dequeueInputBuffer(5_000)
                if (slot >= 0) {
                    val buffer: ByteBuffer = codec.getInputBuffer(slot)!!.order(ByteOrder.nativeOrder())
                    buffer.clear()
                    val count = min(buffer.remaining() / 4 * 2, song.samples.size - at)
                    buffer.asShortBuffer().put(song.samples, at, count)
                    val time = at / 2 * 1_000_000L / song.rate
                    at += count
                    fed = at >= song.samples.size
                    codec.queueInputBuffer(slot, 0, count * 2, time, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                }
            }
            val slot = codec.dequeueOutputBuffer(info, 5_000)
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.outputFormat
            if (slot < 0) {
                check(++idle < 1_000) { "Encoder audio berhenti" }
                continue
            }
            idle = 0
            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                val bytes = ByteArray(info.size)
                codec.getOutputBuffer(slot)!!.apply { position(info.offset) }.get(bytes)
                packets += StorySoundtrack.Packet(bytes, info.presentationTimeUs)
            }
            codec.releaseOutputBuffer(slot, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        return format!! to packets
    } finally {
        quietly { codec.stop() }
        codec.release()
    }
}
