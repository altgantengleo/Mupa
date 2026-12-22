package com.xeno.mupa.playback.fx

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Spatial Audio (BS2B-inspired Crossfeed / Virtual Speakers / Mono), 8D Orbit, & Seat Pan
 * dalam 1 stage 32-bit Float zero-allocation (v7.3.0).
 */
internal class MupaSpatialAndPanStage {

    private var sampleRate = 48_000
    private var channels = 2

    // Spatial state (BS2B crossfeed / virtual speakers delay + 1-pole shadowing LP + optional HRTF 3D)
    private var spatialAmount = 0f
    private var delayL = FloatArray(1)
    private var delayR = FloatArray(1)
    private var delayPos = 0
    private var lpCrossL = 0f
    private var lpCrossR = 0f
    private val hrtfProcessor = MupaHrtfProcessor()
    private val hrtfPair = FloatArray(2)
    @Volatile private var pendingHrtfSphere: MupaHrtfSphere? = null
    private var appliedHrtfSphere: MupaHrtfSphere? = null
    private var dryDelayL = FloatArray(256)
    private var dryDelayR = FloatArray(256)
    private var dryDelayPos = 0
    private var wasHrtfActive = false

    // v8.1.1 CRITICAL: hanya tulis pending volatile — DILARANG configure() dari loader thread!
    fun setHrtfSphere(sphere: MupaHrtfSphere?) {
        pendingHrtfSphere = sphere
    }

    private fun syncHrtfOnAudioThread() {
        val next = pendingHrtfSphere
        if (appliedHrtfSphere !== next) {
            appliedHrtfSphere = next
            hrtfProcessor.configure(sampleRate, next)
            val delayLen = hrtfProcessor.latencySamples.coerceAtLeast(1)
            if (dryDelayL.size != delayLen) {
                dryDelayL = FloatArray(delayLen)
                dryDelayR = FloatArray(delayLen)
            } else {
                dryDelayL.fill(0f)
                dryDelayR.fill(0f)
            }
            dryDelayPos = 0
        }
    }

    // 8D orbit state
    private var eightDAmount = 0f
    private var eightDDepth = 0f
    private var eightDPhase = 0.0

    // Seat pan state
    private var seatPanCurrent = 0f
    private var seatDepthCurrent = 0f
    private var seatLowL = 0f
    private var seatLowR = 0f

    fun configure(sampleRateHz: Int, channelCount: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8_000)
        channels = channelCount.coerceIn(1, 2)
        // Interaural time delay maks ~0.6 ms (Virtual Speakers sudut lebar)
        val maxDelay = (sampleRate * 0.00065f).roundToInt().coerceAtLeast(2)
        delayL = FloatArray(maxDelay)
        delayR = FloatArray(maxDelay)
        appliedHrtfSphere = pendingHrtfSphere
        hrtfProcessor.configure(sampleRate, appliedHrtfSphere)
        val dLen = hrtfProcessor.latencySamples.coerceAtLeast(1)
        dryDelayL = FloatArray(dLen)
        dryDelayR = FloatArray(dLen)
        dryDelayPos = 0
        reset()
    }

    fun reset() {
        delayL.fill(0f)
        delayR.fill(0f)
        delayPos = 0
        lpCrossL = 0f
        lpCrossR = 0f
        hrtfProcessor.reset()
        dryDelayL.fill(0f)
        dryDelayR.fill(0f)
        dryDelayPos = 0
        wasHrtfActive = false
        spatialAmount = 0f
        eightDAmount = 0f
        eightDDepth = 0f
        eightDPhase = 0.0
        seatPanCurrent = 0f
        seatDepthCurrent = 0f
        seatLowL = 0f
        seatLowR = 0f
    }

    fun isIdle(spatial: MupaSpatialConfig, eightD: MupaEightDConfig, seat: MupaSeatPanConfig): Boolean {
        if (channels != 2) return true
        val spIdle = !spatial.enabled && spatialAmount <= 0.0005f
        val d8Idle = !eightD.enabled && eightDAmount <= 0.0005f
        val stIdle = !seat.enabled && abs(seatPanCurrent) <= 0.0005f && abs(seatDepthCurrent) <= 0.0005f
        return spIdle && d8Idle && stIdle
    }

    fun processInPlace(
        buffer: FloatArray,
        frames: Int,
        spatial: MupaSpatialConfig,
        eightD: MupaEightDConfig,
        seat: MupaSeatPanConfig,
    ) {
        if (frames <= 0 || channels != 2) return
        if (isIdle(spatial, eightD, seat)) return

        val toggleStep = 1f / (sampleRate * SMOOTH_SECONDS).coerceAtLeast(1f)

        // 1. Spatial (Crossfeed / Virtual Speakers / HRTF 3D / Mono)
        val isHrtfModeNow = spatial.mode == MupaSpatialMode.HRTF && (spatial.enabled || spatialAmount > 0.0005f)
        if (wasHrtfActive && !isHrtfModeNow) {
            hrtfProcessor.reset()
            dryDelayL.fill(0f)
            dryDelayR.fill(0f)
            dryDelayPos = 0
            wasHrtfActive = false
        }
        if (spatial.enabled || spatialAmount > 0.0005f) {
            val targetAmt = if (spatial.enabled) spatial.amount.coerceIn(0f, 1f) else 0f
            when (spatial.mode) {
                MupaSpatialMode.MONO -> {
                    var idx = 0
                    for (f in 0 until frames) {
                        spatialAmount = approach(spatialAmount, targetAmt, toggleStep)
                        val l = buffer[idx]
                        val r = buffer[idx + 1]
                        val mono = (l + r) * 0.5f
                        buffer[idx] = l + (mono - l) * spatialAmount
                        buffer[idx + 1] = r + (mono - r) * spatialAmount
                        idx += 2
                    }
                }
                MupaSpatialMode.HRTF -> {
                    syncHrtfOnAudioThread()
                    if (hrtfProcessor.isReady) {
                        wasHrtfActive = true
                        val angleDeg = (if (spatial.speakerAngleDeg.isFinite()) spatial.speakerAngleDeg else 30f).coerceIn(10f, 75f)
                        val elevDeg = (if (spatial.hrtfElevationDeg.isFinite()) spatial.hrtfElevationDeg else 0f).coerceIn(-30f, 45f)
                        val dLen = dryDelayL.size
                        var idx = 0
                        for (f in 0 until frames) {
                            spatialAmount = approach(spatialAmount, targetAmt, toggleStep)
                            val inL = buffer[idx].let { if (it.isFinite()) it else 0f }
                            val inR = buffer[idx + 1].let { if (it.isFinite()) it else 0f }
                            // v8.1.1: sejajarkan dry delay == latensi overlap-save agar bebas comb-filtering!
                            val dryL = dryDelayL[dryDelayPos]
                            val dryR = dryDelayR[dryDelayPos]
                            dryDelayL[dryDelayPos] = inL
                            dryDelayR[dryDelayPos] = inR
                            dryDelayPos++
                            if (dryDelayPos >= dLen) dryDelayPos = 0

                            hrtfProcessor.processSample(inL, inR, angleDeg, elevDeg, hrtfPair)
                            buffer[idx] = dryL + (hrtfPair[0] - dryL) * spatialAmount
                            buffer[idx + 1] = dryR + (hrtfPair[1] - dryR) * spatialAmount
                            idx += 2
                        }
                    } else {
                        // Fallback halus ke BS2B Virtual Speakers bila dataset HRTF belum selesai dimuat
                        processCrossfeedOrSpeakers(
                            buffer = buffer,
                            frames = frames,
                            spatial = spatial,
                            isSpeakers = true,
                            targetAmt = targetAmt,
                            toggleStep = toggleStep,
                        )
                    }
                }
                MupaSpatialMode.CROSSFEED, MupaSpatialMode.VIRTUAL_SPEAKERS -> {
                    processCrossfeedOrSpeakers(
                        buffer = buffer,
                        frames = frames,
                        spatial = spatial,
                        isSpeakers = spatial.mode == MupaSpatialMode.VIRTUAL_SPEAKERS,
                        targetAmt = targetAmt,
                        toggleStep = toggleStep,
                    )
                }
            }
        }

        // 2. 8D Orbit (equal-power block-trig pan)
        if (eightD.enabled || eightDAmount > 0.0005f) {
            val targetEnabled = if (eightD.enabled) 1f else 0f
            val targetDepth = eightD.depth.coerceIn(0f, 1f)
            val speedHz = eightD.rotationSpeedHz.coerceIn(0.05f, 0.50f).toDouble()
            val phaseStep = TWO_PI * speedHz / sampleRate
            var idx = 0
            var frame = 0
            while (frame < frames) {
                val block = min(TRIG_BLOCK_FRAMES, frames - frame)
                val pan = sin(eightDPhase) * eightDDepth
                val theta = (pan + 1.0) * QUARTER_PI
                val gL = cos(theta).toFloat()
                val gR = sin(theta).toFloat()
                for (b in 0 until block) {
                    eightDAmount = approach(eightDAmount, targetEnabled, toggleStep)
                    eightDDepth = approach(eightDDepth, targetDepth, toggleStep)
                    val l = buffer[idx]
                    val r = buffer[idx + 1]
                    buffer[idx] = l + (l * gL - l) * eightDAmount
                    buffer[idx + 1] = r + (r * gR - r) * eightDAmount
                    idx += 2
                }
                eightDPhase = (eightDPhase + phaseStep * block) % TWO_PI
                frame += block
            }
        }

        // 3. Seat Pan (posisi duduk L/R & kedalaman hangat)
        if (seat.enabled || abs(seatPanCurrent) > 0.0005f || abs(seatDepthCurrent) > 0.0005f) {
            val targetPan = if (seat.enabled) (-seat.pan).coerceIn(-1f, 1f) * MAX_SEAT_PAN else 0f
            val targetDepth = if (seat.enabled) seat.depth.coerceIn(-1f, 1f) else 0f
            val lpKeep = exp(-2.0 * PI * 3_400.0 / sampleRate).toFloat()
            var idx = 0
            for (f in 0 until frames) {
                seatPanCurrent = approach(seatPanCurrent, targetPan, toggleStep)
                seatDepthCurrent = approach(seatDepthCurrent, targetDepth, toggleStep)
                val theta = (seatPanCurrent + 1f) * QUARTER_PI.toFloat()
                val distGain = 1f + seatDepthCurrent * 0.14f
                val gL = min(1.05f, (cos(theta.toDouble()) / CENTER_GAIN).toFloat()) * distGain
                val gR = min(1.05f, (sin(theta.toDouble()) / CENTER_GAIN).toFloat()) * distGain
                val shade = max(abs(seatPanCurrent) / MAX_SEAT_PAN * 0.25f, max(0f, -seatDepthCurrent) * 0.45f)

                val l = buffer[idx].let { if (it.isFinite()) it else 0f }
                val r = buffer[idx + 1].let { if (it.isFinite()) it else 0f }
                seatLowL = (l + (seatLowL - l) * lpKeep).let { if (it.isFinite()) it else 0f }
                seatLowR = (r + (seatLowR - r) * lpKeep).let { if (it.isFinite()) it else 0f }
                val shapedL = l + (seatLowL - l) * shade
                val shapedR = r + (seatLowR - r) * shade
                buffer[idx] = shapedL * gL
                buffer[idx + 1] = shapedR * gR
                idx += 2
            }
        }
    }

    private fun processCrossfeedOrSpeakers(
        buffer: FloatArray,
        frames: Int,
        spatial: MupaSpatialConfig,
        isSpeakers: Boolean,
        targetAmt: Float,
        toggleStep: Float,
    ) {
        val cutoffHz = if (isSpeakers) {
            (900f - spatial.speakerAngleDeg.coerceIn(10f, 60f) * 5f).coerceIn(450f, 950f)
        } else {
            spatial.cutoffHz.coerceIn(300f, 1_500f)
        }
        val feedDb = if (isSpeakers) 3.2f else spatial.feedDb.coerceIn(1.5f, 12f)
        val feedGain = 10.0.pow(-feedDb / 20.0).toFloat()
        val directGain = 1f / (1f + feedGain * 0.72f)
        val lpKeep = exp(-2.0 * PI * cutoffHz / sampleRate).toFloat()
        val delaySec = if (isSpeakers) {
            (0.00022f + (spatial.speakerAngleDeg.coerceIn(10f, 60f) / 60f) * 0.00032f)
        } else {
            0.00026f
        }
        val delayFrames = (delaySec * sampleRate).roundToInt().coerceIn(1, delayL.size - 1)

        var idx = 0
        for (f in 0 until frames) {
            spatialAmount = approach(spatialAmount, targetAmt, toggleStep)
            val inL = buffer[idx].let { if (it.isFinite()) it else 0f }
            val inR = buffer[idx + 1].let { if (it.isFinite()) it else 0f }

            delayL[delayPos] = inL
            delayR[delayPos] = inR
            var readIdx = delayPos - delayFrames
            if (readIdx < 0) readIdx += delayL.size
            delayPos++
            if (delayPos == delayL.size) delayPos = 0

            val dL = delayL[readIdx]
            val dR = delayR[readIdx]
            lpCrossL = (dL + (lpCrossL - dL) * lpKeep).let { if (it.isFinite()) it else 0f }
            lpCrossR = (dR + (lpCrossR - dR) * lpKeep).let { if (it.isFinite()) it else 0f }

            // Head shadow: sisi seberang masuk teredam frekuensi tinggi + sedikit delay ITD
            val outL = (inL + lpCrossR * feedGain) * directGain
            val outR = (inR + lpCrossL * feedGain) * directGain
            buffer[idx] = inL + (outL - inL) * spatialAmount
            buffer[idx + 1] = inR + (outR - inR) * spatialAmount
            idx += 2
        }
    }

    private fun approach(current: Float, target: Float, step: Float): Float =
        if (target > current) min(target, current + step) else max(target, current - step)

    private companion object {
        const val TWO_PI = PI * 2.0
        const val QUARTER_PI = PI / 4.0
        const val CENTER_GAIN = 0.70710678
        const val MAX_SEAT_PAN = 0.65f
        const val TRIG_BLOCK_FRAMES = 64
        const val SMOOTH_SECONDS = 0.045f
    }
}
