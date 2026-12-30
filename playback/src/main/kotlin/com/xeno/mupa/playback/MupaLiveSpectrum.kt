package com.xeno.mupa.playback

import com.xeno.mupa.playback.fx.MupaRadix2Fft
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Salinan mono dari audio yang baru saja melewati EQ dan efek. Hanya merekam selama ada layar yang membacanya
 * (berhenti sendiri dua detik setelah pembacaan terakhir), jadi pemutaran biasa tidak terbebani.
 */
object MupaSpectrumTap {
    private const val CAPACITY = 1 shl 16
    private const val WANTED_NANOS = 2_000_000_000L
    private const val STALE_NANOS = 600_000_000L

    /** Perkiraan isi buffer AudioTrack: audio yang sudah diproses tetapi belum terdengar. */
    private const val OUTPUT_DELAY_SECONDS = 0.25

    private val ring = FloatArray(CAPACITY)

    @Volatile private var written = 0L
    @Volatile private var lastWriteNanos = 0L
    @Volatile private var lastReadNanos = 0L

    @Volatile
    var sampleRate = 48_000
        private set

    fun isWanted(nowNanos: Long = System.nanoTime()): Boolean =
        lastReadNanos != 0L && nowNanos - lastReadNanos < WANTED_NANOS

    /** Dipanggil thread audio. Posisi [buffer] tidak berubah. */
    fun capture(buffer: ByteBuffer, isFloat: Boolean, channels: Int, rate: Int, nowNanos: Long = System.nanoTime()) {
        val bytes = if (isFloat) 4 else 2
        val frameBytes = bytes * channels
        val frames = buffer.remaining() / frameBytes
        if (frames == 0) return
        val order = buffer.order()
        buffer.order(ByteOrder.nativeOrder())
        val start = buffer.position()
        val right = if (channels > 1) bytes else 0
        var at = written
        for (f in 0 until frames) {
            val p = start + f * frameBytes
            ring[(at and (CAPACITY - 1L)).toInt()] = if (isFloat) {
                (buffer.getFloat(p) + buffer.getFloat(p + right)) * 0.5f
            } else {
                (buffer.getShort(p) + buffer.getShort(p + right)) / 65_536f
            }
            at++
        }
        buffer.order(order)
        sampleRate = rate
        lastWriteNanos = nowNanos
        written = at
    }

    /** Mengisi [window] dengan audio yang kira-kira sedang terdengar; false bila tidak ada suara. */
    fun read(window: FloatArray, nowNanos: Long = System.nanoTime()): Boolean {
        lastReadNanos = nowNanos
        val end = written
        val since = nowNanos - lastWriteNanos
        if (end == 0L || since > STALE_NANOS) return false
        val behind = ((OUTPUT_DELAY_SECONDS - since / 1e9) * sampleRate).toLong().coerceAtLeast(0L)
        val from = end - behind - window.size
        if (from < 0) return false
        for (i in window.indices) window[i] = ring[((from + i) and (CAPACITY - 1L)).toInt()]
        return true
    }

    fun clear() {
        written = 0L
    }
}

/**
 * Spektrum lagu yang sedang terdengar, dihitung paling sering sekali per frame dan dipakai bersama oleh semua gambar.
 * Hanya untuk main thread.
 */
object MupaLiveSpectrum {
    const val BANDS = 48
    private const val SIZE = 4096
    private const val MIN_STEP_NANOS = 7_000_000L

    // Tepi EQ (60 Hz dan 12 kHz) bertipe shelf: efek penuhnya ada di luar frekuensinya, jadi titiknya digeser ke sana.
    private val ANCHOR_X = floatArrayOf(0f, 0.1f, 0.3f, 0.5f, 0.7f, 0.9f, 1f)
    private val ANCHOR_HZ = floatArrayOf(20f, 32f, 250f, 1_000f, 4_000f, 15_500f, 20_000f)

    private val fft = MupaRadix2Fft(SIZE)
    private val window = FloatArray(SIZE)
    private val real = FloatArray(SIZE)
    private val imaginary = FloatArray(SIZE)
    private val hann = FloatArray(SIZE) { (0.5 - 0.5 * cos(2 * PI * it / (SIZE - 1))).toFloat() }
    private val edges = FloatArray(BANDS + 1) { frequencyAt(it / BANDS.toFloat()) }
    private var lastNanos = 0L
    private var usualBass = 0f

    /** Tinggi tiap pita 0..1, dari bass ke treble. */
    val bands = FloatArray(BANDS)

    var low = 0f
        private set
    var mid = 0f
        private set
    var high = 0f
        private set

    /** Lonjakan bass dibanding rata-ratanya sendiri, 0..1. */
    var beat = 0f
        private set

    /** Keras audio mentah (RMS). */
    var level = 0f
        private set

    var isLive = false
        private set

    /** Frekuensi pada posisi mendatar [x] (0..1) di grafik. */
    fun frequencyAt(x: Float): Float {
        var k = 1
        while (k < ANCHOR_X.lastIndex && x > ANCHOR_X[k]) k++
        val t = (x - ANCHOR_X[k - 1]) / (ANCHOR_X[k] - ANCHOR_X[k - 1])
        return exp(ln(ANCHOR_HZ[k - 1]) + (ln(ANCHOR_HZ[k]) - ln(ANCHOR_HZ[k - 1])) * t)
    }

    fun update(nowNanos: Long = System.nanoTime()) {
        val elapsed = nowNanos - lastNanos
        if (elapsed in 0 until MIN_STEP_NANOS) return
        val dt = if (lastNanos == 0L) 0f else (elapsed / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = nowNanos
        val heard = MupaSpectrumTap.read(window, nowNanos)
        if (heard) transform() else level = 0f
        val fall = exp(-dt * 7f)
        val binHz = MupaSpectrumTap.sampleRate / SIZE.toFloat()
        for (b in 0 until BANDS) {
            val wanted = if (heard) height(edges[b] / binHz, edges[b + 1] / binHz, b) else 0f
            bands[b] = max(wanted, bands[b] * fall)
        }
        low = average(0, 13)
        mid = average(14, 33)
        high = average(34, BANDS - 1)
        usualBass += (low - usualBass) * (1f - exp(-dt * 1.5f))
        beat = max(((low - usualBass) * 4f).coerceIn(0f, 1f), beat * exp(-dt * 9f))
        isLive = low + mid + high > 0.02f
    }

    private fun transform() {
        var sum = 0f
        for (i in 0 until SIZE) {
            sum += window[i] * window[i]
            real[i] = window[i] * hann[i]
        }
        level = sqrt(sum / SIZE)
        imaginary.fill(0f)
        fft.forward(real, imaginary)
    }

    private fun height(from: Float, to: Float, band: Int): Float {
        var peak = 0f
        if (to - from < 1f) {
            // Pita bass lebih sempit dari satu bin: ambil nilai di antara dua bin supaya tidak bertangga.
            val at = (from + to) / 2
            val bin = at.toInt()
            peak = power(bin) + (power(bin + 1) - power(bin)) * (at - bin)
        } else {
            for (bin in from.toInt()..to.toInt()) peak = max(peak, power(bin))
        }
        // 0 dB = nada penuh. Musik makin pelan ke treble, jadi diberi kemiringan agar seluruh pita terlihat.
        val db = 10f * log10(peak * 16f / (SIZE.toFloat() * SIZE) + 1e-12f) + band * 0.55f
        return ((db + 62f) / 60f).coerceIn(0f, 1f)
    }

    private fun power(bin: Int): Float {
        val b = bin.coerceIn(1, SIZE / 2 - 1)
        return real[b] * real[b] + imaginary[b] * imaginary[b]
    }

    private fun average(from: Int, to: Int): Float {
        var sum = 0f
        for (b in from..to) sum += bands[b]
        return sum / (to - from + 1)
    }
}
