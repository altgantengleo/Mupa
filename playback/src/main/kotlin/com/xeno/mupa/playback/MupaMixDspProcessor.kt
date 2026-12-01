package com.xeno.mupa.playback

import android.os.SystemClock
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
import kotlin.math.sin
import kotlin.math.sqrt

enum class MixDeckRole {
    /** Pemutaran normal: 100% bypass audio (0% CPU saat Super Crossfade mati). */
    PASS_THROUGH,
    /** Dek keluar: sapuan DJ Low-Pass Filter 16 kHz -> 360 Hz + equal-power fade hangat. */
    OUTGOING,
    /** Dek masuk: masuk lewat DJ High-Pass Filter 780 Hz -> 28 Hz lalu membuka penuh (bass drop) di titik tengah! */
    INCOMING,
}

/**
 * DSP DJ Mixing nyata per-dek untuk Mupa Super Crossfade:
 * - Mendukung PCM 16-bit maupun PCM Float (agar tak pernah bypass diam-diam di Android 14/15).
 * - Selama Super Crossfade:
 *   - Dek Masuk (INCOMING): 2nd-order Butterworth High-Pass Filter (780 Hz -> 28 Hz) sehingga
 *     melodi/hi-hat masuk lapang & jernih di atas lagu lama, lalu bass membuka penuh tepat di midpoint.
 *   - Dek Keluar (OUTGOING): 2nd-order Butterworth Low-Pass Filter (16 kHz -> 360 Hz) sehingga
 *     lagu lama meleleh hangat ke latar belakang tanpa pernah bertabrakan dengan vokal lagu baru.
 *   - Smoothing gain per-sampel (nol klik, nol zipper noise).
 * - Pemantau kick/beat nyata (LPF 160 Hz) + deteksi outro alami (isOutroQuiet).
 */
@OptIn(UnstableApi::class)
class MupaMixDspProcessor : BaseAudioProcessor() {

    @Volatile
    private var role: MixDeckRole = MixDeckRole.PASS_THROUGH

    @Volatile
    private var targetProgress: Float = 0f

    @Volatile
    private var targetGain: Float = 1f

    @Volatile
    private var loudnessTrimLinear: Float = 1f

    @Volatile
    var lastBeatElapsedMs: Long = 0L
        private set

    @Volatile
    var isOutroQuiet: Boolean = false
        private set

    @Volatile
    var liveRms: Float = 0f
        private set

    @Volatile
    var hasDetectedAudioOnDeck: Boolean = false
        private set

    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var isFloatEncoding: Boolean = false

    // State DSP audio-thread
    private var smoothedGain: Float = 1f
    private var smoothedFilterWet: Float = 0f
    private var lastFilterRole: MixDeckRole = MixDeckRole.PASS_THROUGH
    private var lastCutoffHz: Double = 0.0

    // Koefisien & state biquad 2nd-order Butterworth (HPF untuk INCOMING, LPF untuk OUTGOING)
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = DoubleArray(8)
    private var z2 = DoubleArray(8)

    // Detektor pulsa kick (LPF 160 Hz) untuk beat transient & outro energy
    private var bassLpfAlpha = 0.08
    private var bassLpfState = 0.0
    private var hopSamplesTarget = 960
    private var hopSampleCount = 0
    private var hopBassEnergy = 0.0
    private var hopFullEnergy = 0.0
    private var prevBassRms = 0f
    private var avgBassFlux = 0.01f
    private var baselineFullRms = 0.08f
    private var smoothFullRms = 0.08f
    private var lastTrackedId: String? = null

    private val fluxRing = FloatArray(RING_SIZE)
    private var fluxCursor = 0
    private var fluxFilled = 0
    private var hopsSinceBpm = 0

    fun setPassThrough() {
        role = MixDeckRole.PASS_THROUGH
        targetProgress = 0f
        targetGain = 1f
        loudnessTrimLinear = 1f
    }

    fun prepareIncomingDeck(loudnessTrim: Float = 1f) {
        role = MixDeckRole.INCOMING
        targetProgress = 0f
        targetGain = 0f
        smoothedGain = 0f
        smoothedFilterWet = 1f
        loudnessTrimLinear = loudnessTrim.coerceIn(0.75f, 1.25f)
        hasDetectedAudioOnDeck = false
    }

    fun updateMixProgress(
        newRole: MixDeckRole,
        progress: Float,
        equalPowerGain: Float,
        loudnessTrim: Float = 1f,
    ) {
        role = newRole
        targetProgress = progress.coerceIn(0f, 1f)
        targetGain = equalPowerGain.coerceIn(0f, 1f)
        loudnessTrimLinear = loudnessTrim.coerceIn(0.75f, 1.25f)
    }

    fun resetAudioDetection() {
        hasDetectedAudioOnDeck = false
        isOutroQuiet = false
        lastBeatElapsedMs = 0L
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        isFloatEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        sampleRateHz = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 8)
        hopSamplesTarget = (sampleRateHz / HOP_HZ).coerceAtLeast(160)
        val effFs = (sampleRateHz / 4.0).coerceAtLeast(2_000.0)
        val rc = 1.0 / (2.0 * PI * 160.0)
        val dt = 1.0 / effFs
        bassLpfAlpha = (dt / (rc + dt)).coerceIn(0.01, 0.5)
        resetFilterState()
        resetAnalyzerWindow()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val activeRole = role
        val superOn = MupaCrossfadeConfig.isSuperCrossfadeEnabled()

        // Fast-path: 0% CPU saat tidak crossfade dan Super Crossfade mati
        if (activeRole == MixDeckRole.PASS_THROUGH && !superOn) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val startPos = inputBuffer.position()
        val channels = channelCount
        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        val totalFrames = remaining / bytesPerFrame

        if (activeRole == MixDeckRole.PASS_THROUGH) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            if (lastFilterRole != MixDeckRole.PASS_THROUGH) {
                lastFilterRole = MixDeckRole.PASS_THROUGH
                lastCutoffHz = 0.0
                smoothedFilterWet = 0f
                resetFilterState()
            }
            smoothedGain = 1f
            analyzeBeatAndEnergy(inputBuffer, startPos, totalFrames, bytesPerFrame)
            return
        }

        // Hitung parameter DJ Filter Sweep (HPF untuk INCOMING, LPF untuk OUTGOING)
        val p = targetProgress
        val (desiredCutoffHz, targetWet) = computeDjSweepParams(activeRole, p)
        if (lastFilterRole != activeRole) {
            resetFilterState()
            lastFilterRole = activeRole
            lastCutoffHz = 0.0
        }
        val logDiff = if (lastCutoffHz > 0.0) abs(ln(desiredCutoffHz / lastCutoffHz)) else 99.0
        if (logDiff >= 0.035) {
            if (activeRole == MixDeckRole.INCOMING) {
                updateButterworthHpf(desiredCutoffHz)
            } else {
                updateButterworthLpf(desiredCutoffHz)
            }
            lastCutoffHz = desiredCutoffHz
        }

        val finalTargetGain = (targetGain * loudnessTrimLinear).coerceIn(0f, 1.35f)
        val out = replaceOutputBuffer(remaining)

        var frameEnergyAccum = 0.0
        for (frame in 0 until totalFrames) {
            smoothedGain += (finalTargetGain - smoothedGain) * 0.0025f
            smoothedFilterWet += (targetWet - smoothedFilterWet) * 0.0020f
            val g = smoothedGain.toDouble()
            val wet = smoothedFilterWet.toDouble()
            val dry = 1.0 - wet

            for (ch in 0 until channels) {
                val rawSample = if (isFloatEncoding) {
                    inputBuffer.float.toDouble()
                } else {
                    inputBuffer.short.toDouble() / 32768.0
                }
                if (ch == 0) frameEnergyAccum += rawSample * rawSample

                val filtered = b0 * rawSample + z1[ch]
                z1[ch] = b1 * rawSample - a1 * filtered + z2[ch]
                z2[ch] = b2 * rawSample - a2 * filtered

                val mixed = (dry * rawSample + wet * filtered) * g
                val clamped = mixed.coerceIn(-0.9999, 0.9999)
                if (isFloatEncoding) {
                    out.putFloat(clamped.toFloat())
                } else {
                    val pcm = (clamped * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out.putShort(pcm.toShort())
                }
            }
        }
        out.flip()

        if (totalFrames > 0) {
            val blockRms = sqrt(frameEnergyAccum / totalFrames).toFloat()
            liveRms = blockRms
            if (blockRms > 0.014f) {
                hasDetectedAudioOnDeck = true
            }
        }
    }

    /**
     * Kurva DJ Filter Sweep yang TERDENGAR JELAS & MUSIKAL baik di speaker HP maupun earphone:
     * - INCOMING (High-Pass Filter):
     *   - 0.00..0.28: tahan HPF di 780 Hz (vokal atas/hi-hat/synth masuk lapang tanpa mud/kick bentrok).
     *   - 0.28..0.58: sapu logaritmik 780 Hz -> 32 Hz (bass mekar penuh tepat di titik tukar!).
     *   - 0.58..0.72: wet blend turun halus 1 -> 0 (100% audio murni tanpa filter!).
     * - OUTGOING (Low-Pass Filter):
     *   - 0.00..0.22: audio penuh (wet naik lembut 0 -> 1 di 16 kHz).
     *   - 0.22..1.00: sapu logaritmik 16 kHz -> 340 Hz (lagu lama meleleh hangat ke latar belakang!).
     */
    private fun computeDjSweepParams(deckRole: MixDeckRole, progress: Float): Pair<Double, Float> {
        val p = progress.coerceIn(0f, 1f)
        val nyquistSafe = (sampleRateHz * 0.42).coerceAtLeast(8_000.0)
        return when (deckRole) {
            MixDeckRole.INCOMING -> {
                val cutoff = when {
                    p <= 0.28f -> 780.0
                    p >= 0.58f -> 32.0
                    else -> {
                        val t = ((p - 0.28f) / 0.30f).toDouble()
                        val smooth = t * t * (3.0 - 2.0 * t)
                        exp(ln(780.0) + (ln(32.0) - ln(780.0)) * smooth)
                    }
                }
                val wet = when {
                    p <= 0.56f -> 1f
                    p >= 0.72f -> 0f
                    else -> 1f - ((p - 0.56f) / 0.16f)
                }
                cutoff to wet
            }
            MixDeckRole.OUTGOING -> {
                val topHz = minOf(16_000.0, nyquistSafe)
                val cutoff = when {
                    p <= 0.20f -> topHz
                    else -> {
                        val t = ((p - 0.20f) / 0.80f).toDouble()
                        val smooth = t * t * (3.0 - 2.0 * t)
                        exp(ln(topHz) + (ln(340.0) - ln(topHz)) * smooth)
                    }
                }
                val wet = when {
                    p <= 0.12f -> p / 0.12f
                    else -> 1f
                }
                cutoff to wet
            }
            MixDeckRole.PASS_THROUGH -> 1_000.0 to 0f
        }
    }

    private fun updateButterworthHpf(cutoffHz: Double) {
        val fc = cutoffHz.coerceIn(22.0, sampleRateHz * 0.42)
        val w0 = 2.0 * PI * fc / sampleRateHz.toDouble()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * 0.70710678)

        val rawB0 = (1.0 + cosW0) * 0.5
        val rawB1 = -(1.0 + cosW0)
        val rawB2 = (1.0 + cosW0) * 0.5
        val rawA0 = 1.0 + alpha
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    private fun updateButterworthLpf(cutoffHz: Double) {
        val fc = cutoffHz.coerceIn(120.0, sampleRateHz * 0.45)
        val w0 = 2.0 * PI * fc / sampleRateHz.toDouble()
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val alpha = sinW0 / (2.0 * 0.70710678)

        val rawB0 = (1.0 - cosW0) * 0.5
        val rawB1 = 1.0 - cosW0
        val rawB2 = (1.0 - cosW0) * 0.5
        val rawA0 = 1.0 + alpha
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha

        b0 = rawB0 / rawA0
        b1 = rawB1 / rawA0
        b2 = rawB2 / rawA0
        a1 = rawA1 / rawA0
        a2 = rawA2 / rawA0
    }

    private fun analyzeBeatAndEnergy(
        buf: ByteBuffer,
        startPos: Int,
        totalFrames: Int,
        bytesPerFrame: Int,
    ) {
        val activeId = MupaCrossfadeConfig.getCurrentPlayingTrackId()
        if (activeId != null && activeId != lastTrackedId) {
            lastTrackedId = activeId
            resetAnalyzerWindow()
        }
        val needBpm = activeId != null && MupaCrossfadeConfig.getTrackBpm(activeId) == null
        var frame = 0
        while (frame < totalFrames) {
            val offset = startPos + frame * bytesPerFrame
            val sample = if (isFloatEncoding) {
                buf.getFloat(offset).toDouble()
            } else {
                buf.getShort(offset).toDouble() / 32768.0
            }
            bassLpfState += bassLpfAlpha * (sample - bassLpfState)
            hopBassEnergy += bassLpfState * bassLpfState
            hopFullEnergy += sample * sample
            hopSampleCount += 4

            if (hopSampleCount >= hopSamplesTarget) {
                val count = (hopSampleCount / 4.0).coerceAtLeast(1.0)
                val bassRms = sqrt(hopBassEnergy / count).toFloat()
                val fullRms = sqrt(hopFullEnergy / count).toFloat()
                liveRms = fullRms
                if (fullRms > 0.014f) hasDetectedAudioOnDeck = true

                smoothFullRms = smoothFullRms * 0.85f + fullRms * 0.15f
                if (fullRms > 0.025f) {
                    baselineFullRms = (baselineFullRms * 0.992f + fullRms * 0.008f).coerceAtLeast(0.04f)
                }
                isOutroQuiet = smoothFullRms < baselineFullRms * 0.55f

                val bassFlux = (bassRms - prevBassRms).coerceAtLeast(0f)
                prevBassRms = bassRms
                avgBassFlux = avgBassFlux * 0.94f + bassFlux * 0.06f
                val now = SystemClock.elapsedRealtime()
                if (bassFlux > avgBassFlux * 2.1f && bassFlux > 0.012f && (now - lastBeatElapsedMs) >= 260L) {
                    lastBeatElapsedMs = now
                }

                if (needBpm) {
                    fluxRing[fluxCursor] = bassFlux
                    fluxCursor = (fluxCursor + 1) % RING_SIZE
                    if (fluxFilled < RING_SIZE) fluxFilled++
                    hopsSinceBpm++
                    if (fluxFilled >= MIN_HOPS_FOR_BPM && hopsSinceBpm >= BPM_EVAL_INTERVAL_HOPS) {
                        hopsSinceBpm = 0
                        estimateBpmFromFluxRing()?.let { bpm ->
                            MupaCrossfadeConfig.putTrackBpm(activeId!!, bpm)
                        }
                    }
                }

                hopBassEnergy = 0.0
                hopFullEnergy = 0.0
                hopSampleCount = 0
            }
            frame += 4
        }
    }

    private fun estimateBpmFromFluxRing(): Float? {
        val count = fluxFilled
        if (count < MIN_HOPS_FOR_BPM) return null
        var energy = 0f
        for (i in 0 until count) energy += fluxRing[i] * fluxRing[i]
        if (energy < 0.0002f) return null

        var bestLag = -1
        var bestScore = 0f
        for (lag in MIN_LAG..MAX_LAG) {
            var corr = 0f
            val limit = count - lag
            var idxA = (fluxCursor - count + RING_SIZE) % RING_SIZE
            var idxB = (idxA + lag) % RING_SIZE
            for (k in 0 until limit) {
                corr += fluxRing[idxA] * fluxRing[idxB]
                idxA = (idxA + 1) % RING_SIZE
                idxB = (idxB + 1) % RING_SIZE
            }
            val norm = corr / limit.coerceAtLeast(1)
            val bpm = (60f * HOP_HZ) / lag.toFloat()
            val prior = if (bpm in 84f..146f) 1.12f else 1.0f
            if (norm * prior > bestScore) {
                bestScore = norm * prior
                bestLag = lag
            }
        }
        if (bestLag <= 0) return null
        return ((60f * HOP_HZ) / bestLag.toFloat()).coerceIn(68f, 176f)
    }

    override fun onFlush() {
        resetFilterState()
    }

    override fun onReset() {
        resetFilterState()
        resetAnalyzerWindow()
    }

    private fun resetFilterState() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    private fun resetAnalyzerWindow() {
        bassLpfState = 0.0
        hopSampleCount = 0
        hopBassEnergy = 0.0
        hopFullEnergy = 0.0
        prevBassRms = 0f
        avgBassFlux = 0.01f
        baselineFullRms = 0.08f
        smoothFullRms = 0.08f
        isOutroQuiet = false
        fluxCursor = 0
        fluxFilled = 0
        hopsSinceBpm = 0
    }

    companion object {
        private const val HOP_HZ = 50
        private const val RING_SIZE = 300
        private const val MIN_HOPS_FOR_BPM = 180
        private const val BPM_EVAL_INTERVAL_HOPS = 100
        private const val MIN_LAG = 17
        private const val MAX_LAG = 44
    }
}
