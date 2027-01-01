package com.xeno.mupa.playback

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
 * Joint Peak Limiter lintas-dek real-time (v5.2.0 — terinspirasi audit Mochy `JointLevel`):
 * - Kedua dek mempublikasikan peak amplitudo blok PCM ke objek `@Volatile` bersama (timeout 300ms).
 * - Saat 2 lagu keras bertumpuk, keduanya menghitung `sqrt(own² + partner²)` dan men-duck serentak
 *   di bawah ceiling `0.85f` (-1.4 dBFS) SEBELUM Android AudioFlinger menjumlahkannya -> 0% clipping!
 */
object MupaJointDeckLevel {
    const val CEILING = 0.85f
    private const val STALE_TIMEOUT_MS = 300L

    @Volatile
    private var outgoingPeak: Float = 0f

    @Volatile
    private var outgoingUpdatedMs: Long = 0L

    @Volatile
    private var incomingPeak: Float = 0f

    @Volatile
    private var incomingUpdatedMs: Long = 0L

    fun publishAndComputeDuckGain(
        role: MixDeckRole,
        blockPeak: Float,
        nowMs: Long = SystemClock.elapsedRealtime(),
    ): Float {
        val safePeak = if (blockPeak.isFinite()) blockPeak.coerceIn(0f, 4f) else 0f
        val partnerPeak = when (role) {
            MixDeckRole.OUTGOING -> {
                outgoingPeak = safePeak
                outgoingUpdatedMs = nowMs
                if (nowMs - incomingUpdatedMs <= STALE_TIMEOUT_MS) incomingPeak else 0f
            }
            MixDeckRole.INCOMING -> {
                incomingPeak = safePeak
                incomingUpdatedMs = nowMs
                if (nowMs - outgoingUpdatedMs <= STALE_TIMEOUT_MS) outgoingPeak else 0f
            }
            MixDeckRole.PASS_THROUGH -> return 1f
        }
        val combined = sqrt((safePeak * safePeak + partnerPeak * partnerPeak).toDouble()).toFloat()
        return if (combined > CEILING && combined > 0.0001f) {
            (CEILING / combined).coerceIn(0.45f, 1f)
        } else {
            1f
        }
    }

    fun reset() {
        outgoingPeak = 0f
        outgoingUpdatedMs = 0L
        incomingPeak = 0f
        incomingUpdatedMs = 0L
    }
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

    // v5.5.0: ReplayGain 2.0 / Opus R128 linear gain (Pure Kotlin, default 1.0f = 0% CPU fast-path)
    @Volatile
    private var replayGainLinear: Float = 1f

    private var smoothedReplayGain: Float = 1f

    @Volatile
    var lastBeatElapsedMs: Long = 0L
        private set

    @Volatile
    var isOutroQuiet: Boolean = false
        private set

    @Volatile
    var outroQuietDurationMs: Long = 0L
        private set

    @Volatile
    var liveRms: Float = 0f
        private set

    @Volatile
    var hasDetectedAudioOnDeck: Boolean = false
        private set

    private var sampleRateHz: Int = 48_000
    private var drained = false
    private var channelCount: Int = 2
    private var isFloatEncoding: Boolean = false

    // State DSP audio-thread
    private var smoothedGain: Float = 1f
    private var smoothedJointDuck: Float = 1f
    private var targetJointDuck: Float = 1f
    private var smoothedFilterWet: Float = 0f
    private var smoothedBassCutWet: Float = 0f
    private var lastFilterRole: MixDeckRole = MixDeckRole.PASS_THROUGH
    private var lastCutoffHz: Double = 0.0

    // Koefisien & state biquad 2nd-order Butterworth utama (HPF untuk INCOMING, LPF untuk OUTGOING)
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0
    private var z1 = DoubleArray(8)
    private var z2 = DoubleArray(8)

    // Koefisien & state biquad sekunder 2nd-order Butterworth HPF 185 Hz (khusus DJ Bass-Swap OUTGOING agar bass tidak bentrok!)
    private var bcB0 = 1.0
    private var bcB1 = 0.0
    private var bcB2 = 0.0
    private var bcA1 = 0.0
    private var bcA2 = 0.0
    private var bcZ1 = DoubleArray(8)
    private var bcZ2 = DoubleArray(8)

    // Detektor pulsa kick (LPF 160 Hz) & 3-band telemetry (v6.3.0: Sub-Bass / Mid-Vocal / Treble, 0 GC alloc)
    private var bassLpfAlpha = 0.08
    private var bassLpfState = 0.0
    private var midLpfAlpha = 0.55
    private var midLpfState = 0.0
    private var hopSamplesTarget = 960
    private var hopSampleCount = 0
    private var hopBassEnergy = 0.0
    private var hopMidEnergy = 0.0
    private var hopTrebleEnergy = 0.0
    private var hopFullEnergy = 0.0
    private var prevBassRms = 0f
    private var avgBassFlux = 0.01f
    private var smoothSubOut = 0f
    private var smoothMidOut = 0f
    private var smoothTrebleOut = 0f
    private var smoothBeatOut = 0f
    private var baselineFullRms = 0.08f
    private var smoothFullRms = 0.08f
    private var lastTrackedId: String? = null

    private val fluxRing = FloatArray(RING_SIZE)
    private var fluxCursor = 0
    private var fluxFilled = 0
    private var hopsSinceBpm = 0

    // State 1-pole ringan untuk pita vokal (300 Hz - 3.4 kHz) khusus LyricsAutoSync
    private var vocalLowState = 0.0
    private var vocalHighState = 0.0

    fun setPassThrough() {
        role = MixDeckRole.PASS_THROUGH
        targetProgress = 0f
        targetGain = 1f
        loudnessTrimLinear = 1f
    }

    fun setReplayGainLinear(linear: Float) {
        replayGainLinear = (if (linear.isFinite()) linear else 1f).coerceIn(0.18f, 1.995f)
    }

    fun prepareIncomingDeck(loudnessTrim: Float = 1f) {
        targetProgress = 0f
        targetGain = 0f
        smoothedGain = 0f
        smoothedFilterWet = 1f
        loudnessTrimLinear = (if (loudnessTrim.isFinite()) loudnessTrim else 1f).coerceIn(0.75f, 1.25f)
        hasDetectedAudioOnDeck = false
        // Publish volatile role TERAKHIR agar audio thread tidak melihat burst gain penuh
        role = MixDeckRole.INCOMING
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
        outroQuietDurationMs = 0L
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
        val rcMid = 1.0 / (2.0 * PI * 2_400.0)
        midLpfAlpha = (dt / (rcMid + dt)).coerceIn(0.15, 0.92)
        updateBassCutHpf(185.0)
        resetFilterState()
        resetAnalyzerWindow()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val activeRole = role
        // Prosesor ini yang terakhir di rantai, jadi yang direkam sudah melewati EQ dan efek.
        if (activeRole != MixDeckRole.OUTGOING && MupaSpectrumTap.isWanted()) {
            MupaSpectrumTap.capture(inputBuffer, isFloatEncoding, channelCount, sampleRateHz)
        }
        val superOn = MupaCrossfadeConfig.isSuperCrossfadeEnabled()

        // Fast-path: 0% CPU saat tidak crossfade, Super Crossfade mati, LyricsAutoSync tidak merekam,
        // dan ReplayGain tidak aktif (~1.0f)
        val captureVocal = MupaAudioEnergyBridge.captureEnabled
        val rgTarget = replayGainLinear
        val replayGainActive = abs(rgTarget - 1f) >= 0.004f || abs(smoothedReplayGain - 1f) >= 0.004f
        if (activeRole == MixDeckRole.PASS_THROUGH && !superOn && !captureVocal && !replayGainActive) {
            if (lastFilterRole != MixDeckRole.PASS_THROUGH || smoothedGain < 0.999f || smoothedJointDuck < 0.999f) {
                resetFilterState()
                lastFilterRole = MixDeckRole.PASS_THROUGH
                smoothedGain = 1f
                smoothedFilterWet = 0f
                targetJointDuck = 1f
                smoothedJointDuck = 1f
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())

        val startPos = inputBuffer.position()
        val channels = channelCount
        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val bytesPerFrame = bytesPerSample * channels
        val totalFrames = remaining / bytesPerFrame

        if (activeRole == MixDeckRole.PASS_THROUGH) {
            if (!replayGainActive) {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
            } else {
                val out = replaceOutputBuffer(remaining)
                for (frame in 0 until totalFrames) {
                    smoothedReplayGain += (rgTarget - smoothedReplayGain) * 0.003f
                    val g = smoothedReplayGain.toDouble()
                    for (ch in 0 until channels) {
                        val rawSample = if (isFloatEncoding) {
                            inputBuffer.float.toDouble()
                        } else {
                            inputBuffer.short.toDouble() / 32768.0
                        }
                        var scaled = rawSample * g
                        // Soft-knee saturation di atas 0.92 agar boost ReplayGain 100% bebas clipping tanpa NDK!
                        if (abs(scaled) > 0.92) {
                            scaled = kotlin.math.tanh(scaled * 1.05) * 0.985
                        }
                        if (isFloatEncoding) {
                            out.putFloat(scaled.toFloat().coerceIn(-1f, 1f))
                        } else {
                            val pcm = (scaled * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            out.putShort(pcm.toShort())
                        }
                    }
                }
                out.flip()
            }
            if (lastFilterRole != MixDeckRole.PASS_THROUGH) {
                lastFilterRole = MixDeckRole.PASS_THROUGH
                lastCutoffHz = 0.0
                smoothedFilterWet = 0f
                resetFilterState()
            }
            smoothedGain = 1f
            if (superOn) {
                analyzeBeatAndEnergy(inputBuffer, startPos, totalFrames, bytesPerFrame)
            }
            if (captureVocal) {
                sampleVocalEnvelopeDecimated(inputBuffer, startPos, totalFrames, bytesPerFrame)
            }
            return
        }

        // Hitung parameter Super Crossfade v2: True DJ Bass-Swap + Vocal-Safe Sweep + Soft Limiter
        val p = targetProgress
        val clubMode = MupaCrossfadeConfig.isClubDjMode()
        val (desiredCutoffHz, targetWet) = computeDjSweepParams(activeRole, p, clubMode)
        val targetBassCutWet = if (activeRole == MixDeckRole.OUTGOING) {
            // Tukar bass keluar secara halus tepat di midpoint (0.36..0.62) saat kick lagu baru masuk -> 0 bentrok bass!
            val start = if (clubMode) 0.34f else 0.38f
            val end = if (clubMode) 0.58f else 0.64f
            val t = ((p - start) / (end - start)).coerceIn(0f, 1f)
            t * t * (3f - 2f * t)
        } else {
            0f
        }
        if (lastFilterRole != activeRole) {
            resetFilterState()
            lastFilterRole = activeRole
            lastCutoffHz = 0.0
            smoothedBassCutWet = 0f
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

        val finalTargetGain = (targetGain * loudnessTrimLinear * replayGainLinear).coerceIn(0f, 1.35f)
        val out = replaceOutputBuffer(remaining)

        var frameEnergyAccum = 0.0
        var blockPeak = 0f
        for (frame in 0 until totalFrames) {
            smoothedGain += (finalTargetGain - smoothedGain) * 0.0025f
            smoothedJointDuck += (targetJointDuck - smoothedJointDuck) * 0.008f
            smoothedFilterWet += (targetWet - smoothedFilterWet) * 0.0020f
            smoothedBassCutWet += (targetBassCutWet - smoothedBassCutWet) * 0.0022f
            val g = (smoothedGain * smoothedJointDuck).toDouble()
            val wet = smoothedFilterWet.toDouble()
            val dry = 1.0 - wet
            val bassCut = smoothedBassCutWet.toDouble()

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

                var shaped = dry * rawSample + wet * filtered
                if (activeRole == MixDeckRole.OUTGOING && bassCut > 0.001) {
                    val bassCutSample = bcB0 * shaped + bcZ1[ch]
                    bcZ1[ch] = bcB1 * shaped - bcA1 * bassCutSample + bcZ2[ch]
                    bcZ2[ch] = bcB2 * shaped - bcA2 * bassCutSample
                    shaped = shaped * (1.0 - bassCut) + bassCutSample * bassCut
                }

                val preDuckPeak = abs(shaped * smoothedGain.toDouble()).toFloat()
                if (preDuckPeak > blockPeak) blockPeak = preDuckPeak

                val mixed = shaped * g
                // Soft-clip limiter halus di atas 0.85 agar puncak gabungan 2 lagu tidak pernah pecah/distorsi
                val clamped = softLimitSample(mixed)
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
            targetJointDuck = MupaJointDeckLevel.publishAndComputeDuckGain(activeRole, blockPeak)
            val blockRms = sqrt(frameEnergyAccum / totalFrames).toFloat()
            liveRms = blockRms
            if (blockRms > 0.014f) {
                hasDetectedAudioOnDeck = true
            }
        }
    }

    /**
     * Kurva Super Crossfade v2 (Smooth vs Club DJ):
     * - SMOOTH: vokal & mid tetap jernih (LPF hangat berhenti di 1.45 kHz, HPF masuk 380 -> 26 Hz) + bass-swap 185 Hz di midpoint.
     * - CLUB DJ: sapuan filter ekspresif (HPF 780 -> 26 Hz masuk, LPF 16 kHz -> 360 Hz keluar) + bass-swap tegas.
     */
    private fun computeDjSweepParams(deckRole: MixDeckRole, progress: Float, clubMode: Boolean): Pair<Double, Float> {
        val p = progress.coerceIn(0f, 1f)
        val nyquistSafe = (sampleRateHz * 0.42).coerceAtLeast(8_000.0)
        return when (deckRole) {
            MixDeckRole.INCOMING -> {
                val startHz = if (clubMode) 780.0 else 380.0
                val holdUntil = if (clubMode) 0.28f else 0.22f
                val openAt = if (clubMode) 0.58f else 0.56f
                val cutoff = when {
                    p <= holdUntil -> startHz
                    p >= openAt -> 26.0
                    else -> {
                        val t = ((p - holdUntil) / (openAt - holdUntil)).toDouble()
                        val smooth = t * t * (3.0 - 2.0 * t)
                        exp(ln(startHz) + (ln(26.0) - ln(startHz)) * smooth)
                    }
                }
                val wet = when {
                    p <= openAt -> 1f
                    p >= openAt + 0.16f -> 0f
                    else -> 1f - ((p - openAt) / 0.16f)
                }
                cutoff to wet
            }
            MixDeckRole.OUTGOING -> {
                val topHz = minOf(16_000.0, nyquistSafe)
                val bottomHz = if (clubMode) 360.0 else 1_450.0
                val cutoff = when {
                    p <= 0.22f -> topHz
                    else -> {
                        val t = ((p - 0.22f) / 0.78f).toDouble()
                        val smooth = t * t * (3.0 - 2.0 * t)
                        exp(ln(topHz) + (ln(bottomHz) - ln(topHz)) * smooth)
                    }
                }
                val wet = when {
                    p <= 0.14f -> p / 0.14f
                    else -> if (clubMode) 1f else 0.78f
                }
                cutoff to wet
            }
            MixDeckRole.PASS_THROUGH -> 1_000.0 to 0f
        }
    }

    private fun sampleVocalEnvelopeDecimated(
        buf: ByteBuffer,
        startPos: Int,
        totalFrames: Int,
        bytesPerFrame: Int,
    ) {
        if (totalFrames <= 0) return
        val stride = 8
        var count = 0
        var fullAcc = 0.0
        var vocalAcc = 0.0
        var f = 0
        while (f < totalFrames) {
            val offset = startPos + f * bytesPerFrame
            val sample = if (isFloatEncoding) {
                buf.getFloat(offset).toDouble()
            } else {
                buf.getShort(offset).toDouble() / 32768.0
            }
            // Bandpass 1-pole kasar di pita vokal (~300 Hz .. 3.4 kHz pada 48 kHz / stride 8 = 6 kHz)
            vocalLowState += (sample - vocalLowState) * 0.28
            vocalHighState += (sample - vocalHighState) * 0.82
            val vocalBand = vocalHighState - vocalLowState
            fullAcc += sample * sample
            vocalAcc += vocalBand * vocalBand
            count++
            f += stride
        }
        if (count > 0) {
            val fullRms = sqrt(fullAcc / count).toFloat()
            val vocalRms = sqrt(vocalAcc / count).toFloat()
            MupaAudioEnergyBridge.recordAudioBlock(vocalRms = vocalRms, fullRms = fullRms)
        }
    }

    private fun softLimitSample(x: Double): Double {
        val ax = abs(x)
        if (ax <= 0.85) return x
        val excess = ax - 0.85
        val limited = 0.85 + (0.149 * excess) / (excess + 0.15)
        return if (x >= 0.0) limited.coerceAtMost(0.9999) else (-limited).coerceAtLeast(-0.9999)
    }

    private fun updateBassCutHpf(cutoffHz: Double) {
        val fc = cutoffHz.coerceIn(40.0, sampleRateHz * 0.40)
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

        bcB0 = rawB0 / rawA0
        bcB1 = rawB1 / rawA0
        bcB2 = rawB2 / rawA0
        bcA1 = rawA1 / rawA0
        bcA2 = rawA2 / rawA0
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
            midLpfState += midLpfAlpha * (sample - midLpfState)
            val midSample = midLpfState - bassLpfState
            val trebleSample = sample - midLpfState
            hopBassEnergy += bassLpfState * bassLpfState
            hopMidEnergy += midSample * midSample
            hopTrebleEnergy += trebleSample * trebleSample
            hopFullEnergy += sample * sample
            hopSampleCount += 4

            if (hopSampleCount >= hopSamplesTarget) {
                val count = (hopSampleCount / 4.0).coerceAtLeast(1.0)
                val bassRms = sqrt(hopBassEnergy / count).toFloat()
                val midRms = sqrt(hopMidEnergy / count).toFloat()
                val trebleRms = sqrt(hopTrebleEnergy / count).toFloat()
                val fullRms = sqrt(hopFullEnergy / count).toFloat()
                liveRms = fullRms
                if (fullRms > 0.014f) hasDetectedAudioOnDeck = true

                smoothFullRms = smoothFullRms * 0.85f + fullRms * 0.15f
                if (fullRms > 0.025f) {
                    baselineFullRms = (baselineFullRms * 0.992f + fullRms * 0.008f).coerceAtLeast(0.04f)
                }
                isOutroQuiet = smoothFullRms < baselineFullRms * 0.55f
                if (smoothFullRms < baselineFullRms * 0.44f && hasDetectedAudioOnDeck) {
                    outroQuietDurationMs = (outroQuietDurationMs + (1000L / HOP_HZ)).coerceAtMost(15_000L)
                } else {
                    outroQuietDurationMs = 0L
                }

                val bassFlux = (bassRms - prevBassRms).coerceAtLeast(0f)
                prevBassRms = bassRms
                avgBassFlux = avgBassFlux * 0.94f + bassFlux * 0.06f
                val now = SystemClock.elapsedRealtime()
                val isBeatHit = bassFlux > avgBassFlux * 2.1f && bassFlux > 0.012f && (now - lastBeatElapsedMs) >= 260L
                if (isBeatHit) {
                    lastBeatElapsedMs = now
                }

                // v6.3.0 Living Audio-Reactive Telemetry (0 GC alloc, adaptive normalization ke baseline lagu)
                val normScale = (1.0f / baselineFullRms.coerceIn(0.05f, 0.35f)).coerceIn(2.8f, 12.0f)
                val rawSub = (bassRms * normScale * 0.62f).coerceIn(0f, 1f)
                val rawMid = (midRms * normScale * 0.58f).coerceIn(0f, 1f)
                val rawTreble = (trebleRms * normScale * 0.72f).coerceIn(0f, 1f)
                val rawBeat = if (isBeatHit) {
                    1f
                } else {
                    ((bassFlux / (avgBassFlux + 0.018f)) * 0.38f).coerceIn(0f, 0.85f)
                }
                // Fast attack, smooth organic release agar visual mewah & tidak gelisah
                smoothSubOut = if (rawSub > smoothSubOut) smoothSubOut * 0.45f + rawSub * 0.55f else smoothSubOut * 0.82f + rawSub * 0.18f
                smoothMidOut = if (rawMid > smoothMidOut) smoothMidOut * 0.50f + rawMid * 0.50f else smoothMidOut * 0.84f + rawMid * 0.16f
                smoothTrebleOut = if (rawTreble > smoothTrebleOut) smoothTrebleOut * 0.50f + rawTreble * 0.50f else smoothTrebleOut * 0.82f + rawTreble * 0.18f
                smoothBeatOut = if (rawBeat > smoothBeatOut) smoothBeatOut * 0.28f + rawBeat * 0.72f else smoothBeatOut * 0.78f + rawBeat * 0.22f
                com.xeno.mupa.core.model.MupaLiveAudioTelemetry.publish(
                    subBassEnergy = smoothSubOut,
                    midVocalEnergy = smoothMidOut,
                    trebleAirEnergy = smoothTrebleOut,
                    beatEnergy = smoothBeatOut,
                )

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
                hopMidEnergy = 0.0
                hopTrebleEnergy = 0.0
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

    override fun onQueueEndOfStream() {
        drained = true
    }

    /** Filter crossfade tetap hidup saat kecepatan berubah; hanya pindah posisi yang mengulangnya. */
    override fun onFlush() {
        if (!drained) resetFilterState()
        drained = false
        com.xeno.mupa.core.model.MupaLiveAudioTelemetry.reset()
    }

    override fun onReset() {
        role = MixDeckRole.PASS_THROUGH
        targetProgress = 0f
        targetGain = 1f
        smoothedGain = 1f
        smoothedFilterWet = 0f
        loudnessTrimLinear = 1f
        replayGainLinear = 1f
        smoothedReplayGain = 1f
        targetJointDuck = 1f
        smoothedJointDuck = 1f
        lastFilterRole = MixDeckRole.PASS_THROUGH
        hasDetectedAudioOnDeck = false
        drained = false
        resetFilterState()
        resetAnalyzerWindow()
        com.xeno.mupa.core.model.MupaLiveAudioTelemetry.reset()
    }

    private fun resetFilterState() {
        z1.fill(0.0)
        z2.fill(0.0)
        bcZ1.fill(0.0)
        bcZ2.fill(0.0)
    }

    private fun resetAnalyzerWindow() {
        bassLpfState = 0.0
        midLpfState = 0.0
        hopSampleCount = 0
        hopBassEnergy = 0.0
        hopMidEnergy = 0.0
        hopTrebleEnergy = 0.0
        hopFullEnergy = 0.0
        prevBassRms = 0f
        avgBassFlux = 0.01f
        smoothSubOut = 0f
        smoothMidOut = 0f
        smoothTrebleOut = 0f
        smoothBeatOut = 0f
        baselineFullRms = 0.08f
        smoothFullRms = 0.08f
        isOutroQuiet = false
        outroQuietDurationMs = 0L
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
