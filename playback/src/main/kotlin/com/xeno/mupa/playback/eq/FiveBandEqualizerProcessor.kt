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
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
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

    @Volatile
    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var inputEncoding: Int = C.ENCODING_PCM_16BIT

    // Direct Form II Transposed state: [channel][band][z1, z2]
    private var z1: Array<DoubleArray> = Array(2) { DoubleArray(BAND_COUNT) }
    private var z2: Array<DoubleArray> = Array(2) { DoubleArray(BAND_COUNT) }
    private var subZ1: DoubleArray = DoubleArray(2)
    private var subZ2: DoubleArray = DoubleArray(2)
    private var frameWork: DoubleArray = DoubleArray(2)

    // Smooth perceptual volume boost + stereo-linked anti-crackle dynamics state
    private var smoothedBoostGain: Double = 1.0
    private var boostSmoothCoeff: Double = exp(-1.0 / (BOOST_SMOOTH_SECONDS * 48_000.0))
    private var compEnv: Double = 0.0
    private var compGain: Double = 1.0
    private var compEnvAttackCoeff: Double = exp(-1.0 / (COMP_ENV_ATTACK_SECONDS * 48_000.0))
    private var compEnvReleaseCoeff: Double = exp(-1.0 / (COMP_ENV_RELEASE_SECONDS * 48_000.0))
    private var compGainAttackCoeff: Double = exp(-1.0 / (COMP_GAIN_ATTACK_SECONDS * 48_000.0))
    private var compGainReleaseCoeff: Double = exp(-1.0 / (COMP_GAIN_RELEASE_SECONDS * 48_000.0))
    private var limGain: Double = 1.0
    private var limHoldLeft: Int = 0
    private var limHoldFrames: Int = (LIMITER_HOLD_SECONDS * 48_000.0).roundToInt().coerceAtLeast(1)
    private var limAttackCoeff: Double = exp(-1.0 / (LIMITER_ATTACK_SECONDS * 48_000.0))
    private var limReleaseCoeff: Double = exp(-1.0 / (LIMITER_RELEASE_SECONDS * 48_000.0))
    @Volatile
    private var hasProcessedFrame: Boolean = false
    private var configured = false
    private var drained = false
    private var prngState: Int = 0x9E3779B9.toInt()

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
        val sr = sampleRateHz
        gainsDb = clamped
        coeffs = computeAllCoeffs(sr, clamped)
        val snapshot = clamped.toList()
        syncedClones.forEach { it.setBandGains(snapshot) }
    }

    fun setSubBassPunchDb(gainDb: Float) {
        val clamped = gainDb.coerceIn(0f, MAX_GAIN_DB)
        val sr = sampleRateHz
        subBassPunchDb = clamped
        subBassCoeff = lowShelf(sr.toDouble(), SUB_BASS_FREQ_HZ, clamped.toDouble())
        syncedClones.forEach { it.setSubBassPunchDb(clamped) }
    }

    fun currentSubBassPunchDb(): Float = subBassPunchDb

    fun setVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(MIN_VOLUME_BOOST_PERCENT, MAX_VOLUME_BOOST_PERCENT)
        volumeBoostPercent = clamped
        if (!hasProcessedFrame) {
            smoothedBoostGain = boostPercentToLinear(clamped)
        }
        syncedClones.forEach { it.setVolumeBoostPercent(clamped) }
    }

    fun currentVolumeBoostPercent(): Int = volumeBoostPercent

    fun currentGains(): List<Float> = gainsDb.toList()

    fun isFlatOrDisabled(): Boolean =
        !enabled || (
            gainsDb.all { abs(it) < 0.05f } &&
                subBassPunchDb < 0.05f &&
                volumeBoostPercent <= MIN_VOLUME_BOOST_PERCENT &&
                abs(smoothedBoostGain - 1.0) < 0.0005 &&
                abs(compGain - 1.0) < 0.0005 &&
                limGain >= 0.9995
            )

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        inputEncoding = inputAudioFormat.encoding
        // Format yang sama (pergantian lagu) tidak mengulang filter dari nol supaya sambungannya tidak berbunyi "krek".
        if (configured && sampleRateHz == inputAudioFormat.sampleRate && channelCount == inputAudioFormat.channelCount) {
            return inputAudioFormat
        }
        configured = true
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 8)
        updateDynamicsCoeffs(sampleRateHz)
        coeffs = computeAllCoeffs(sampleRateHz, gainsDb)
        subBassCoeff = lowShelf(sampleRateHz.toDouble(), SUB_BASS_FREQ_HZ, subBassPunchDb.toDouble())
        resetFilterState()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        hasProcessedFrame = true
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
        val targetBoostGain = boostPercentToLinear(volumeBoostPercent)
        val channels = channelCount
        if (frameWork.size < channels) frameWork = DoubleArray(channels)
        val isFloatPcm = inputEncoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloatPcm) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        val totalFrames = remaining / bytesPerFrame

        for (f in 0 until totalFrames) {
            // 1. Exponential gain smoothing (tau = 25 ms) -> 0 klik / zipper noise saat geser slider
            val nextBoost = targetBoostGain + (smoothedBoostGain - targetBoostGain) * boostSmoothCoeff
            smoothedBoostGain = if (abs(nextBoost - targetBoostGain) < 1e-5) targetBoostGain else nextBoost
            val boostNorm = if (smoothedBoostGain > 1.0001) {
                (ln(smoothedBoostGain) / MAX_VOLUME_BOOST_LN).coerceIn(0.0, 1.0)
            } else {
                0.0
            }

            // 2. EQ 5-band + Sub-Bass 45 Hz per channel + ukur stereo-linked frame peak & RMS
            var framePeakRaw = 0.0
            var frameSqSum = 0.0
            for (ch in 0 until channels) {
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

                frameWork[ch] = x
                val ax = abs(x)
                if (ax > framePeakRaw) framePeakRaw = ax
                frameSqSum += x * x
            }

            // 3. Kompresor RMS lambat & stereo-linked (khusus saat boost > 100%) — bass bebas pumping/retak
            val frameRms = sqrt(frameSqSum / channels)
            val envCoeff = if (frameRms > compEnv) compEnvAttackCoeff else compEnvReleaseCoeff
            compEnv = (frameRms + (compEnv - frameRms) * envCoeff).let { if (it.isFinite()) it else 0.0 }
            val compTarget = if (boostNorm > 0.001 && compEnv > COMP_THRESHOLD) {
                val ratio = 1.0 + boostNorm * COMP_MAX_EXTRA_RATIO
                val reduced = (compEnv / COMP_THRESHOLD).pow((1.0 / ratio) - 1.0)
                if (reduced.isFinite()) reduced.coerceIn(0.25, 1.0) else 1.0
            } else {
                1.0
            }
            val cgCoeff = if (compTarget < compGain) compGainAttackCoeff else compGainReleaseCoeff
            val nextComp = compTarget + (compGain - compTarget) * cgCoeff
            compGain = if (abs(nextComp - compTarget) < 1e-5) compTarget else nextComp

            // 4. Stereo-linked Peak Limiter (-0.8 dBFS ceiling, 65 ms hold > 1 siklus bass 20 Hz, 160 ms release)
            val preLimGain = smoothedBoostGain * compGain
            val boostedPeak = framePeakRaw * preLimGain
            val neededLim = if (boostedPeak > LIMITER_CEILING) {
                (LIMITER_CEILING / boostedPeak).coerceIn(0.05, 1.0)
            } else {
                1.0
            }
            if (neededLim < limGain) {
                limHoldLeft = limHoldFrames
                limGain = neededLim + (limGain - neededLim) * limAttackCoeff
            } else if (limHoldLeft > 0) {
                limHoldLeft--
            } else {
                val nextLim = 1.0 + (limGain - 1.0) * limReleaseCoeff
                limGain = if (nextLim > 0.9997) 1.0 else nextLim
            }
            if (!limGain.isFinite()) limGain = 1.0

            val totalGain = preLimGain * limGain

            // 5. Safety C1 soft-knee catcher (> 0.90 -> max 0.955 = -0.4 dBFS) + round + TPDF dither 16-bit
            for (ch in 0 until channels) {
                val s = frameWork[ch] * totalGain
                val absS = abs(s)
                val safe = if (!s.isFinite()) {
                    0.0
                } else if (absS > SAFETY_KNEE_START) {
                    val sign = if (s >= 0.0) 1.0 else -1.0
                    sign * (SAFETY_KNEE_START + SAFETY_HEADROOM * tanh((absS - SAFETY_KNEE_START) / SAFETY_HEADROOM))
                } else {
                    s
                }
                if (isFloatPcm) {
                    output.putFloat(safe.toFloat().coerceIn(-1f, 1f))
                } else {
                    val dithered = safe + nextTpdfDitherOffset()
                    val pcm = (dithered * 32767.0).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    output.putShort(pcm.toShort())
                }
            }
        }

        // Salin byte sisa jika ukuran buffer tidak habis dibagi ukuran frame
        while (inputBuffer.hasRemaining()) {
            output.put(inputBuffer.get())
        }

        output.flip()
    }

    override fun onQueueEndOfStream() {
        drained = true
    }

    /** Hanya pindah posisi yang mengulang filter; setelah rantai dikuras suaranya masih berlanjut. */
    override fun onFlush() {
        if (!drained) resetFilterState()
        drained = false
    }

    override fun onReset() {
        hasProcessedFrame = false
        drained = false
        resetFilterState()
    }

    private fun updateDynamicsCoeffs(sr: Int) {
        val fs = sr.toDouble().coerceAtLeast(8_000.0)
        boostSmoothCoeff = exp(-1.0 / (BOOST_SMOOTH_SECONDS * fs))
        compEnvAttackCoeff = exp(-1.0 / (COMP_ENV_ATTACK_SECONDS * fs))
        compEnvReleaseCoeff = exp(-1.0 / (COMP_ENV_RELEASE_SECONDS * fs))
        compGainAttackCoeff = exp(-1.0 / (COMP_GAIN_ATTACK_SECONDS * fs))
        compGainReleaseCoeff = exp(-1.0 / (COMP_GAIN_RELEASE_SECONDS * fs))
        limHoldFrames = (LIMITER_HOLD_SECONDS * fs).roundToInt().coerceAtLeast(1)
        limAttackCoeff = exp(-1.0 / (LIMITER_ATTACK_SECONDS * fs))
        limReleaseCoeff = exp(-1.0 / (LIMITER_RELEASE_SECONDS * fs))
    }

    private fun nextTpdfDitherOffset(): Double {
        val r1 = xorshift32().toLong() and 0xFFFFFFFFL
        val r2 = xorshift32().toLong() and 0xFFFFFFFFL
        return ((r1 - r2).toDouble() / 4_294_967_296.0) * (1.0 / 32_768.0)
    }

    private fun xorshift32(): Int {
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        prngState = x
        return x
    }

    private fun resetFilterState() {
        z1 = Array(channelCount) { DoubleArray(BAND_COUNT) }
        z2 = Array(channelCount) { DoubleArray(BAND_COUNT) }
        subZ1 = DoubleArray(channelCount)
        subZ2 = DoubleArray(channelCount)
        frameWork = DoubleArray(channelCount)
        smoothedBoostGain = boostPercentToLinear(volumeBoostPercent)
        compEnv = 0.0
        compGain = 1.0
        limGain = 1.0
        limHoldLeft = 0
    }

    companion object {
        const val BAND_COUNT = 5
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f
        const val SUB_BASS_FREQ_HZ = 45.0
        const val MIN_VOLUME_BOOST_PERCENT = 100
        const val MAX_VOLUME_BOOST_PERCENT = 200
        // Kurva dB perseptual rata: 100%=0 dB, 125%=+2 dB, 150%=+4 dB, 175%=+6 dB, 200%=+8 dB (~2.51x)
        const val MAX_VOLUME_BOOST_DB = 8.0
        private val MAX_VOLUME_BOOST_LINEAR = 10.0.pow(MAX_VOLUME_BOOST_DB / 20.0)
        private val MAX_VOLUME_BOOST_LN = ln(MAX_VOLUME_BOOST_LINEAR)
        private const val BOOST_SMOOTH_SECONDS = 0.025
        private const val COMP_THRESHOLD = 0.35
        private const val COMP_MAX_EXTRA_RATIO = 1.4
        private const val COMP_ENV_ATTACK_SECONDS = 0.020
        private const val COMP_ENV_RELEASE_SECONDS = 0.160
        private const val COMP_GAIN_ATTACK_SECONDS = 0.018
        private const val COMP_GAIN_RELEASE_SECONDS = 0.140
        // Ceiling -0.8 dBFS untuk ruang bebas inter-sample clipping pada DAC & TWS/Bluetooth
        private const val LIMITER_CEILING = 0.9120108393559098
        private const val LIMITER_ATTACK_SECONDS = 0.00030
        private const val LIMITER_HOLD_SECONDS = 0.065
        private const val LIMITER_RELEASE_SECONDS = 0.160
        // Safety C1 soft-knee catcher (> 0.90 -> max 0.955 = -0.4 dBFS) hanya menangkap transien sub-ms
        private const val SAFETY_KNEE_START = 0.90
        private const val SAFETY_HEADROOM = 0.055
        val BAND_FREQUENCIES_HZ = listOf(60, 250, 1000, 4000, 12000)
        val BAND_LABELS = listOf("60Hz", "250Hz", "1kHz", "4kHz", "12kHz")

        fun boostPercentToLinear(percent: Int): Double {
            val clamped = percent.coerceIn(MIN_VOLUME_BOOST_PERCENT, MAX_VOLUME_BOOST_PERCENT)
            if (clamped <= MIN_VOLUME_BOOST_PERCENT) return 1.0
            val db = ((clamped - MIN_VOLUME_BOOST_PERCENT) / 100.0) * MAX_VOLUME_BOOST_DB
            return 10.0.pow(db / 20.0)
        }

        /**
         * Respons gabungan yang benar-benar diterapkan ke audio, dalam dB, untuk setiap [frequenciesHz].
         * Memakai koefisien filter yang sama dengan pemrosesan, jadi grafiknya bukan perkiraan.
         */
        fun responseDb(gainsDb: FloatArray, subBassDb: Float, frequenciesHz: FloatArray, into: FloatArray, sampleRate: Int = 48_000) {
            val filters = computeAllCoeffs(sampleRate, gainsDb) + lowShelf(sampleRate.toDouble(), SUB_BASS_FREQ_HZ, subBassDb.toDouble())
            for (i in frequenciesHz.indices) {
                val w = 2.0 * PI * frequenciesHz[i] / sampleRate
                val c1 = cos(w)
                val s1 = sin(w)
                val c2 = cos(2 * w)
                val s2 = sin(2 * w)
                var power = 1.0
                for (f in filters) {
                    val nr = f.b0 + f.b1 * c1 + f.b2 * c2
                    val ni = f.b1 * s1 + f.b2 * s2
                    val dr = 1.0 + f.a1 * c1 + f.a2 * c2
                    val di = f.a1 * s1 + f.a2 * s2
                    power *= (nr * nr + ni * ni) / (dr * dr + di * di)
                }
                into[i] = (10.0 * ln(power) / ln(10.0)).toFloat()
            }
        }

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
