package com.xeno.mupa.playback.fx

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Freeverb+ Stereo Room Stage (100% Pure Kotlin, 32-bit Float internal):
 * - 8 damped comb filters + 4 allpass diffusers per channel (kanal kanan di-detune +23 sampel untuk stereo lebar).
 * - Pre-delay ring buffer (0..80 ms) & 1-pole bass low-cut (10..600 Hz) agar kick drum tetap bersih & kering.
 * - Anti-denormal (1e-18f) + per-sample smoothing bebas bunyi zipper saat slider digeser.
 * - Mendeteksi ekor hening secara presisi sehingga DSP bisa kembali ke 0% CPU zero-copy bypass.
 *
 * Sebagian diadaptasi dari Mochy Music (GPL-3.0), (C) realidkroo dan kontributor Mochy Music:
 * https://github.com/realidkroo/mochy-music (lihat NOTICE).
 */
internal class MupaReverbStage {

    private var sampleRate = 48_000
    private var channels = 2

    private var combsL: Array<DampedComb> = emptyArray()
    private var combsR: Array<DampedComb> = emptyArray()
    private var allpassL: Array<Allpass> = emptyArray()
    private var allpassR: Array<Allpass> = emptyArray()
    private var preDelay = FloatArray(1)
    private var preDelayIndex = 0
    private var lowCutState = 0f
    private var lowCutInput = 0f

    private var amount = 0f
    private var wet1 = 0f
    private var wet2 = 0f
    private var dryGain = 1f
    private var mix = 0f
    private var tailPeak = 0f
    private var roomEmpty = true

    fun configure(sampleRateHz: Int, channelCount: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8_000)
        channels = channelCount.coerceIn(1, 2)
        val scale = sampleRate.toFloat() / 44_100f
        combsL = COMB_TUNINGS.map { DampedComb((it * scale).roundToInt().coerceAtLeast(4)) }.toTypedArray()
        combsR = COMB_TUNINGS.map { DampedComb(((it + STEREO_SPREAD) * scale).roundToInt().coerceAtLeast(4)) }.toTypedArray()
        allpassL = ALLPASS_TUNINGS.map { Allpass((it * scale).roundToInt().coerceAtLeast(2)) }.toTypedArray()
        allpassR = ALLPASS_TUNINGS.map { Allpass(((it + STEREO_SPREAD) * scale).roundToInt().coerceAtLeast(2)) }.toTypedArray()
        preDelay = FloatArray(((MAX_PRE_DELAY_MS / 1000f) * sampleRate).roundToInt().coerceAtLeast(1) + 1)
        reset()
    }

    fun reset() {
        combsL.forEach { it.clear() }
        combsR.forEach { it.clear() }
        allpassL.forEach { it.clear() }
        allpassR.forEach { it.clear() }
        preDelay.fill(0f)
        preDelayIndex = 0
        lowCutState = 0f
        lowCutInput = 0f
        amount = 0f
        tailPeak = 0f
        roomEmpty = true
    }

    fun isIdle(config: MupaReverbConfig): Boolean {
        if (!config.enabled && amount <= 0.0005f && tailPeak < SILENT_TAIL_EPS) {
            if (!roomEmpty) reset()
            return true
        }
        return false
    }

    fun processInPlace(buffer: FloatArray, frames: Int, config: MupaReverbConfig) {
        if (frames <= 0 || combsL.isEmpty()) return
        val target = if (config.enabled) 1f else 0f
        if (target == 0f && amount <= 0.0005f && tailPeak < SILENT_TAIL_EPS) {
            if (!roomEmpty) reset()
            return
        }
        roomEmpty = false

        val feedback = (config.roomSize.coerceIn(0f, 1f) * SCALE_ROOM + OFFSET_ROOM).coerceIn(0f, 0.98f)
        val damp = config.damping.coerceIn(0f, 1f) * SCALE_DAMP
        for (c in combsL) c.set(feedback, damp)
        for (c in combsR) c.set(feedback, damp)

        val delayFrames = (config.preDelayMs.coerceIn(0f, MAX_PRE_DELAY_MS) / 1000f * sampleRate)
            .roundToInt()
            .coerceIn(0, preDelay.size - 1)
        val lowCut = exp(-2.0 * PI * config.lowCutHz.coerceIn(10f, 600f) / sampleRate).toFloat()

        val width = config.width.coerceIn(0f, 1f)
        val wetLevel = config.wet.coerceIn(0f, 1f) * SCALE_WET
        val targetWet1 = wetLevel * (width * 0.5f + 0.5f)
        val targetWet2 = wetLevel * ((1f - width) * 0.5f)
        val targetDry = config.dry.coerceIn(0f, 1f)
        val targetMix = config.mix.coerceIn(0f, 1f)

        val invFrames = 1f / frames
        val toggleStep = 1f / (sampleRate * TOGGLE_SECONDS).coerceAtLeast(1f)
        val dWet1 = (targetWet1 - wet1) * invFrames
        val dWet2 = (targetWet2 - wet2) * invFrames
        val dDry = (targetDry - dryGain) * invFrames
        val dMix = (targetMix - mix) * invFrames

        var maxWet = 0f
        var sawNonFinite = false
        var idx = 0
        for (f in 0 until frames) {
            val rawL = buffer[idx]
            val rawR = if (channels == 2) buffer[idx + 1] else rawL
            val inL = if (rawL.isFinite()) rawL else 0f
            val inR = if (rawR.isFinite()) rawR else 0f

            amount = if (target > amount) min(target, amount + toggleStep) else max(target, amount - toggleStep)
            wet1 += dWet1
            wet2 += dWet2
            dryGain += dDry
            mix += dMix

            val send = (inL + inR) * FIXED_GAIN
            preDelay[preDelayIndex] = send
            var readIdx = preDelayIndex - delayFrames
            if (readIdx < 0) readIdx += preDelay.size
            preDelayIndex = if (preDelayIndex + 1 == preDelay.size) 0 else preDelayIndex + 1
            val rawDelayed = preDelay[readIdx]
            val delayed = if (rawDelayed.isFinite()) rawDelayed else 0f

            val nextLowCut = lowCut * (lowCutState + delayed - lowCutInput)
            if (nextLowCut.isFinite()) {
                lowCutState = nextLowCut
                lowCutInput = delayed
            } else {
                lowCutState = 0f
                lowCutInput = 0f
                sawNonFinite = true
            }
            val input = lowCutState + ANTI_DENORMAL

            var accL = 0f
            var accR = 0f
            for (c in combsL) accL += c.process(input)
            for (a in allpassL) accL = a.process(accL)
            if (channels == 2) {
                for (c in combsR) accR += c.process(input)
                for (a in allpassR) accR = a.process(accR)
            }
            if (!accL.isFinite() || !accR.isFinite()) {
                sawNonFinite = true
                accL = 0f
                accR = 0f
            }

            val wetMag = max(abs(accL), abs(accR))
            if (wetMag > maxWet) maxWet = wetMag

            val g = amount * mix
            if (channels == 2) {
                val roomL = accL * wet1 + accR * wet2 + inL * dryGain
                val roomR = accR * wet1 + accL * wet2 + inR * dryGain
                val outL = inL + (roomL - inL) * g
                val outR = inR + (roomR - inR) * g
                buffer[idx] = if (outL.isFinite()) outL else inL
                buffer[idx + 1] = if (outR.isFinite()) outR else inR
                idx += 2
            } else {
                val room = accL * (wet1 + wet2) + inL * dryGain
                val out = inL + (room - inL) * g
                buffer[idx] = if (out.isFinite()) out else inL
                idx++
            }
        }
        wet1 = targetWet1
        wet2 = targetWet2
        dryGain = targetDry
        mix = targetMix
        tailPeak = if (maxWet.isFinite()) maxWet else 0f
        if (sawNonFinite || (target == 0f && amount <= 0.0005f)) {
            reset()
        }
    }

    private class DampedComb(size: Int) {
        private val buf = FloatArray(size)
        private var pos = 0
        private var filterStore = 0f
        private var feedback = 0.84f
        private var damp1 = 0.2f
        private var damp2 = 0.8f

        fun set(feedback: Float, damp: Float) {
            this.feedback = feedback
            this.damp1 = damp
            this.damp2 = 1f - damp
        }

        fun process(input: Float): Float {
            val rawOut = buf[pos]
            val output = if (rawOut.isFinite()) rawOut else 0f
            val nextStore = output * damp2 + filterStore * damp1 + ANTI_DENORMAL
            filterStore = if (nextStore.isFinite()) nextStore else 0f
            val safeIn = if (input.isFinite()) input else 0f
            val next = safeIn + filterStore * feedback
            buf[pos] = if (!next.isFinite() || abs(next) < 1e-12f) 0f else next
            pos++
            if (pos == buf.size) pos = 0
            return output
        }

        fun clear() {
            buf.fill(0f)
            pos = 0
            filterStore = 0f
        }
    }

    private class Allpass(size: Int) {
        private val buf = FloatArray(size)
        private var pos = 0

        fun process(input: Float): Float {
            val rawBufOut = buf[pos]
            val bufOut = if (rawBufOut.isFinite()) rawBufOut else 0f
            val safeIn = if (input.isFinite()) input else 0f
            val out = -safeIn + bufOut
            val next = safeIn + bufOut * ALLPASS_FEEDBACK + ANTI_DENORMAL
            buf[pos] = if (!next.isFinite() || abs(next) < 1e-12f) 0f else next
            pos++
            if (pos == buf.size) pos = 0
            return if (out.isFinite()) out else 0f
        }

        fun clear() {
            buf.fill(0f)
            pos = 0
        }
    }

    private companion object {
        val COMB_TUNINGS = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val ALLPASS_TUNINGS = intArrayOf(556, 441, 341, 225)
        const val STEREO_SPREAD = 23
        const val ALLPASS_FEEDBACK = 0.5f
        const val FIXED_GAIN = 0.015f
        const val SCALE_WET = 3.0f
        const val SCALE_DAMP = 0.4f
        const val SCALE_ROOM = 0.28f
        const val OFFSET_ROOM = 0.70f
        const val MAX_PRE_DELAY_MS = 80f
        const val TOGGLE_SECONDS = 0.045f
        const val ANTI_DENORMAL = 1e-18f
        const val SILENT_TAIL_EPS = 1e-5f
    }
}
