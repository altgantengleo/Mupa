package com.xeno.mupa.playback.eq

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class EqPreset(
    val label: String,
    val gainsDb: List<Float>,
) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f)),
    VOCAL("Vocal", listOf(-2f, 1f, 4f, 3f, 0f)),
    BASS("Bass", listOf(6f, 3f, 0f, -1f, -1f)),
    TREBLE("Treble", listOf(-1f, -1f, 0f, 3f, 5f)),
    WARM("Warm", listOf(3f, 2f, 0f, -2f, -3f)),
    CUSTOM("Kustom", listOf(0f, 0f, 0f, 0f, 0f)),
}

/**
 * Equalizer 5-band RBJ biquad nyata untuk Media3 ExoPlayer (60, 250, 1000, 4000, 12000 Hz; -12..+12 dB).
 * Menghindari Android LoudnessEnhancer bawaan yang bermasalah (sesuai docs/AUDIT.md §3.1 & §7.8).
 * Otomatis bypass tanpa biaya CPU saat semua band 0 dB (Flat) atau dimatikan.
 */
@OptIn(UnstableApi::class)
class FiveBandEqualizerProcessor : BaseAudioProcessor() {

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
    )

    @Volatile
    private var enabled: Boolean = true

    @Volatile
    private var gainsDb: FloatArray = floatArrayOf(0f, 0f, 0f, 0f, 0f)

    @Volatile
    private var subBassPunchDb: Float = 0f

    @Volatile
    private var subBassCoeff: BiquadCoeffs = lowShelf(48_000.0, SUB_BASS_FREQ_HZ, 0.0)

    @Volatile
    private var volumeBoostPercent: Int = MIN_VOLUME_BOOST_PERCENT

    @Volatile
    private var coeffs: Array<BiquadCoeffs> = computeAllCoeffs(48_000, floatArrayOf(0f, 0f, 0f, 0f, 0f))

    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var inputEncoding: Int = C.ENCODING_PCM_16BIT

    // Direct Form II Transposed state: [channel][band][z1, z2]
    private var z1: Array<DoubleArray> = Array(2) { DoubleArray(BAND_COUNT) }
    private var z2: Array<DoubleArray> = Array(2) { DoubleArray(BAND_COUNT) }
    private var subZ1: DoubleArray = DoubleArray(2)
    private var subZ2: DoubleArray = DoubleArray(2)

    // Klon tersinkron untuk dek sekunder crossfade agar tiap ExoPlayer punya ByteBuffer & state filter terpisah
    private val syncedClones = java.util.concurrent.CopyOnWriteArrayList<FiveBandEqualizerProcessor>()

    fun createSyncedClone(): FiveBandEqualizerProcessor {
        val clone = FiveBandEqualizerProcessor()
        clone.setEnabled(enabled)
        clone.setBandGains(gainsDb.toList())
        clone.setSubBassPunchDb(subBassPunchDb)
        clone.setVolumeBoostPercent(volumeBoostPercent)
        syncedClones.add(clone)
        return clone
    }

    fun removeSyncedClone(clone: FiveBandEqualizerProcessor) {
        syncedClones.remove(clone)
    }

    fun setEnabled(isEnabled: Boolean) {
        enabled = isEnabled
        syncedClones.forEach { it.setEnabled(isEnabled) }
    }

    fun setBandGains(newGainsDb: List<Float>) {
        val clamped = FloatArray(BAND_COUNT) { idx ->
            newGainsDb.getOrElse(idx) { 0f }.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
        gainsDb = clamped
        coeffs = computeAllCoeffs(sampleRateHz, clamped)
        val snapshot = clamped.toList()
        syncedClones.forEach { it.setBandGains(snapshot) }
    }

    fun setSubBassPunchDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(0f, MAX_GAIN_DB)
        subBassPunchDb = clamped
        subBassCoeff = lowShelf(sampleRateHz.toDouble(), SUB_BASS_FREQ_HZ, clamped.toDouble())
        syncedClones.forEach { it.setSubBassPunchDb(clamped) }
    }

    fun currentSubBassPunchDb(): Float = subBassPunchDb

    fun setVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_VOLUME_BOOST_PERCENT, MAX_VOLUME_BOOST_PERCENT)
        volumeBoostPercent = clamped
        syncedClones.forEach { it.setVolumeBoostPercent(clamped) }
    }

    fun currentVolumeBoostPercent(): Int = volumeBoostPercent

    fun currentGains(): List<Float> = gainsDb.toList()

    fun isFlatOrDisabled(): Boolean =
        !enabled || (gainsDb.all { abs(it) < 0.05f } && subBassPunchDb < 0.05f && volumeBoostPercent <= MIN_VOLUME_BOOST_PERCENT)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        inputEncoding = inputAudioFormat.encoding
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 8)
        coeffs = computeAllCoeffs(sampleRateHz, gainsDb)
        subBassCoeff = lowShelf(sampleRateHz.toDouble(), SUB_BASS_FREQ_HZ, subBassPunchDb.toDouble())
        resetFilterState()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val output = replaceOutputBuffer(remaining)
        if (isFlatOrDisabled()) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        val activeCoeffs = coeffs
        val hasEqBands = gainsDb.any { abs(it) >= 0.05f }
        val hasSubBass = subBassPunchDb >= 0.05f
        val sbCoeff = subBassCoeff
        val boostPct = volumeBoostPercent
        // 100% = 1.0x (0 dB), 200% = 2.5x (~+8 dB) dengan soft-knee tanh limiter agar kencang tanpa pecah
        val boostGain = if (boostPct > MIN_VOLUME_BOOST_PERCENT) {
            1.0 + ((boostPct - MIN_VOLUME_BOOST_PERCENT) / 100.0) * 1.5
        } else {
            1.0
        }
        val channels = channelCount
        val isFloatPcm = inputEncoding == C.ENCODING_PCM_FLOAT
        val totalSamples = if (isFloatPcm) remaining / 4 else remaining / 2

        for (i in 0 until totalSamples) {
            val ch = i % channels
            var x = if (isFloatPcm) {
                inputBuffer.float.toDouble().let { if (it.isFinite()) it else 0.0 }
            } else {
                inputBuffer.short.toDouble() / 32768.0
            }

            if (hasEqBands) {
                val chZ1 = z1[ch]
                val chZ2 = z2[ch]
                for (b in 0 until BAND_COUNT) {
                    val c = activeCoeffs[b]
                    val y = c.b0 * x + chZ1[b]
                    val nz1 = c.b1 * x - c.a1 * y + chZ2[b]
                    val nz2 = c.b2 * x - c.a2 * y
                    if (y.isFinite() && nz1.isFinite() && nz2.isFinite()) {
                        chZ1[b] = nz1
                        chZ2[b] = nz2
                        x = y
                    } else {
                        chZ1[b] = 0.0
                        chZ2[b] = 0.0
                    }
                }
            }

            if (hasSubBass) {
                val y = sbCoeff.b0 * x + subZ1[ch]
                val nz1 = sbCoeff.b1 * x - sbCoeff.a1 * y + subZ2[ch]
                val nz2 = sbCoeff.b2 * x - sbCoeff.a2 * y
                if (y.isFinite() && nz1.isFinite() && nz2.isFinite()) {
                    subZ1[ch] = nz1
                    subZ2[ch] = nz2
                    x = y
                } else {
                    subZ1[ch] = 0.0
                    subZ2[ch] = 0.0
                }
            }

            if (boostGain > 1.0) {
                x *= boostGain
            }

            // Soft-knee limiter di atas 0.78: sinyal normal tetap transparan, puncak boost 200% halus tanpa distorsi kasar
            val absX = abs(x)
            val limited = if (absX > 0.78) {
                val sign = if (x >= 0.0) 1.0 else -1.0
                sign * (0.78 + 0.219 * tanh((absX - 0.78) / 0.22))
            } else {
                x
            }
            if (isFloatPcm) {
                output.putFloat(limited.toFloat().coerceIn(-1f, 1f))
            } else {
                val pcm = (limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(pcm.toShort())
            }
        }

        output.flip()
    }

    override fun onFlush() {
        resetFilterState()
    }

    override fun onReset() {
        resetFilterState()
    }

    private fun resetFilterState() {
        z1 = Array(channelCount) { DoubleArray(BAND_COUNT) }
        z2 = Array(channelCount) { DoubleArray(BAND_COUNT) }
        subZ1 = DoubleArray(channelCount)
        subZ2 = DoubleArray(channelCount)
    }

    companion object {
        const val BAND_COUNT = 5
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
        const val SUB_BASS_FREQ_HZ = 45.0
        const val MIN_VOLUME_BOOST_PERCENT = 100
        const val MAX_VOLUME_BOOST_PERCENT = 200
        val BAND_FREQUENCIES_HZ = listOf(60, 250, 1000, 4000, 12000)
        val BAND_LABELS = listOf("60Hz", "250Hz", "1kHz", "4kHz", "12kHz")

        private fun computeAllCoeffs(sampleRate: Int, gains: FloatArray): Array<BiquadCoeffs> {
            return Array(BAND_COUNT) { idx ->
                val freq = BAND_FREQUENCIES_HZ[idx].toDouble().coerceAtMost(sampleRate * 0.45)
                val gain = gains[idx].toDouble()
                when (idx) {
                    0 -> lowShelf(sampleRate.toDouble(), freq, gain)
                    BAND_COUNT - 1 -> highShelf(sampleRate.toDouble(), freq, gain)
                    else -> peakingEq(sampleRate.toDouble(), freq, gain, q = 1.0)
                }
            }
        }

        private fun peakingEq(fs: Double, f0: Double, gainDb: Double, q: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cosW0
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cosW0
            val a2 = 1.0 - alpha / a
            return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }

        private fun lowShelf(fs: Double, f0: Double, gainDb: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
            val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
            return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }

        private fun highShelf(fs: Double, f0: Double, gainDb: Double): BiquadCoeffs {
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW0 = cos(w0)
            val alpha = sin(w0) / 2.0 * sqrt(2.0)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
            val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
            val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
            val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
            return BiquadCoeffs(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
        }
    }
}
