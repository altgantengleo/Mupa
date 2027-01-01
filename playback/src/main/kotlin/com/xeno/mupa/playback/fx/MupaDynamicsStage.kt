package com.xeno.mupa.playback.fx

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Dynamics Stage (100% Pure Kotlin, 32-bit Float internal):
 * - Stereo-linked RMS Loudness Compressor + makeup gain (halus tanpa memompa).
 * - O(1) amortized Monotonic-Deque Lookahead True-Peak Limiter (ceiling -0.5 dBFS = 0.944f,
 *   lookahead 5 ms, hold 65 ms > 1 siklus bass agar bebas buzz/clipping).
 * - TPDF Dither (fast zero-alloc xorshift32) dipakai hanya saat encoding balik ke PCM_16BIT.
 */
internal class MupaDynamicsStage {

    data class BlockMetrics(
        val peakLinear: Float,
        val minGainApplied: Float,
        val clippedSamples: Int,
    )

    private var sampleRate = 48_000
    private var channels = 2

    // Compressor state
    private var compAmount = 0f
    private var rmsEnv = 0f
    private var compGain = 1f
    private var smoothedBoostLinear = 1f
    private var compAttack = 0f
    private var compRelease = 0f
    private var compGainAttack = 0f
    private var compGainRelease = 0f
    private var boostSmoothCoeff = 0f

    // Lookahead peak limiter state (O(1) monotonic deque)
    var latencyFrames = 1
        private set
    private var window = 2
    private var holdFrames = 1
    private var releaseStep = 0.001f
    private var delayBuf = FloatArray(0)
    private var delayPos = 0
    private var minGainDeque = FloatArray(0)
    private var minFrameDeque = LongArray(0)
    private var minHead = 0
    private var minSize = 0
    private var held = FloatArray(0)
    private var heldPos = 0
    private var heldSum = 0.0
    private var heldOnes = 0
    private var limEnvelope = 1f
    private var holdLeft = 0
    private var frameCounter = 0L

    // Fast zero-alloc PRNG untuk TPDF Dither (±1 LSB)
    private var prngState = 0x9E3779B9.toInt()

    fun configure(sampleRateHz: Int, channelCount: Int) {
        sampleRate = sampleRateHz.coerceAtLeast(8_000)
        channels = channelCount.coerceIn(1, 2)
        compAttack = exp(-1.0 / (0.018 * sampleRate)).toFloat()
        compRelease = exp(-1.0 / (0.150 * sampleRate)).toFloat()
        compGainAttack = exp(-1.0 / (0.016 * sampleRate)).toFloat()
        compGainRelease = exp(-1.0 / (0.130 * sampleRate)).toFloat()
        boostSmoothCoeff = exp(-1.0 / (0.025 * sampleRate)).toFloat()
        latencyFrames = (sampleRate * LOOKAHEAD_SECONDS).toInt().coerceAtLeast(1)
        window = latencyFrames + 1
        holdFrames = (sampleRate * HOLD_SECONDS).toInt().coerceAtLeast(1)
        releaseStep = (1.0 - exp(-1.0 / (LIMITER_RELEASE_SECONDS * sampleRate))).toFloat()
        delayBuf = FloatArray(latencyFrames * channels)
        minGainDeque = FloatArray(window)
        minFrameDeque = LongArray(window)
        held = FloatArray(window)
        reset()
    }

    fun reset() {
        compAmount = 0f
        rmsEnv = 0f
        compGain = 1f
        smoothedBoostLinear = 1f
        delayBuf.fill(0f)
        delayPos = 0
        minHead = 0
        minSize = 0
        held.fill(1f)
        heldPos = 0
        heldSum = window.toDouble()
        heldOnes = window
        limEnvelope = 1f
        holdLeft = 0
        frameCounter = 0L
    }

    val isLimiterResting: Boolean
        get() = limEnvelope >= 0.9999f && heldOnes == window

    /** Benar bila limiter aktif, sehingga keluaran tertunda [latencyFrames]. */
    fun delaysOutput(config: MupaLoudnessConfig): Boolean = config.limiterEnabled || !isLimiterResting

    /**
     * Menyalin [latencyFrames] terakhir yang masih tertahan di limiter tanpa mengubah keadaannya,
     * sehingga suara berikutnya bisa menyambung tepat setelah bagian ini dilewati.
     */
    fun copyTail(into: FloatArray) {
        val nextGain = if (minSize > 0) minGainDeque[minHead] else 1f
        var sum = heldSum
        for (f in 0 until latencyFrames) {
            sum += nextGain.toDouble() - held[(heldPos + f) % window].toDouble()
            val gain = (sum / window).toFloat().coerceIn(0.05f, 1f)
            val source = ((delayPos + f) % latencyFrames) * channels
            for (c in 0 until channels) into[f * channels + c] = delayBuf[source + c] * gain
        }
    }

    fun isIdle(config: MupaLoudnessConfig): Boolean =
        !config.enabled && compAmount <= 0.0005f && isLimiterResting

    fun nextTpdfDitherOffset(): Float {
        val r1 = xorshift32().toLong() and 0xFFFFFFFFL
        val r2 = xorshift32().toLong() and 0xFFFFFFFFL
        // Triangular PDF dalam [-1, +1] * 1 LSB (1/32768)
        return ((r1 - r2).toFloat() / 4_294_967_296f) * (1f / 32_768f)
    }

    private fun xorshift32(): Int {
        var x = prngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        prngState = x
        return x
    }

    fun processInPlace(buffer: FloatArray, frames: Int, config: MupaLoudnessConfig): BlockMetrics {
        if (frames <= 0 || delayBuf.isEmpty()) return BlockMetrics(0f, 1f, 0)

        val targetComp = if (config.enabled) 1f else 0f
        val boostLinear = if (config.enabled) 10.0.pow(config.boostDb.coerceIn(0f, 12f) / 20.0).toFloat() else 1f
        val compression = config.compression.coerceIn(0f, 1f)
        val toggleStep = 1f / (sampleRate * SMOOTH_SECONDS).coerceAtLeast(1f)

        var maxPeak = 0f
        var minAppliedGain = 1f
        var clipped = 0

        // Pass 1: Stereo-linked RMS compressor + boost (hanya bila aktif atau masih ramp down)
        if (targetComp > 0f || compAmount > 0.0005f) {
            val threshold = 0.25f - compression * 0.14f // ~ -12 dBFS turun ke -19 dBFS
            val ratio = 1f + compression * 3.5f
            var idx = 0
            for (f in 0 until frames) {
                compAmount = if (targetComp > compAmount) {
                    min(targetComp, compAmount + toggleStep)
                } else {
                    max(targetComp, compAmount - toggleStep)
                }
                val nextBoost = boostLinear + (smoothedBoostLinear - boostLinear) * boostSmoothCoeff
                smoothedBoostLinear = if (abs(nextBoost - boostLinear) < 1e-4f) boostLinear else nextBoost
                val l = buffer[idx].let { if (it.isFinite()) it else 0f }
                val r = (if (channels == 2) buffer[idx + 1] else l).let { if (it.isFinite()) it else 0f }
                val inst = max(abs(l), abs(r))
                val coeff = if (inst > rmsEnv) compAttack else compRelease
                val nextEnv = inst + (rmsEnv - inst) * coeff
                rmsEnv = if (nextEnv.isFinite()) nextEnv else 0f
                val targetGain = if (rmsEnv > threshold && rmsEnv > 1e-5f) {
                    val over = rmsEnv / threshold
                    val reduced = over.toDouble().pow((1.0 / ratio) - 1.0).toFloat()
                    if (reduced.isFinite()) reduced * smoothedBoostLinear else smoothedBoostLinear
                } else {
                    smoothedBoostLinear
                }
                val gainCoeff = if (targetGain < compGain) compGainAttack else compGainRelease
                val nextCompGain = targetGain + (compGain - targetGain) * gainCoeff
                compGain = if (nextCompGain.isFinite()) nextCompGain else 1f
                val effGain = 1f + (compGain - 1f) * compAmount
                if (effGain < minAppliedGain) minAppliedGain = effGain
                buffer[idx] = l * effGain
                if (channels == 2) buffer[idx + 1] = r * effGain
                idx += channels
            }
        }

        // Pass 2: Lookahead True-Peak Limiter (-0.5 dBFS) dengan monotonic deque O(1)
        if (config.limiterEnabled || !isLimiterResting) {
            var idx = 0
            for (f in 0 until frames) {
                var framePeak = 0f
                for (c in 0 until channels) {
                    val raw = buffer[idx + c]
                    val safe = if (raw.isFinite()) raw else 0f
                    if (safe.isNaN() != raw.isNaN() || safe != raw) buffer[idx + c] = safe
                    val s = abs(safe)
                    if (s > framePeak) framePeak = s
                }
                val needed = if (framePeak > CEILING_LINEAR) CEILING_LINEAR / framePeak else 1f
                if (needed < 1f) holdLeft = holdFrames else if (holdLeft > 0) holdLeft--

                val recovered = limEnvelope + (1f - limEnvelope) * releaseStep
                val resting = when {
                    holdLeft > 0 -> limEnvelope
                    else -> recovered
                }
                val nextEnv = min(needed, resting)
                limEnvelope = if (nextEnv.isFinite()) nextEnv.coerceIn(0.05f, 1f) else 1f

                val smoothGain = pushWindowAndAverage(pushMinDeque(frameCounter, limEnvelope))
                if (smoothGain < minAppliedGain) minAppliedGain = smoothGain
                frameCounter++

                // Keluarkan sampel tertunda `latencyFrames` dengan gain ramp halus
                val dBase = delayPos * channels
                for (c in 0 until channels) {
                    val incoming = buffer[idx + c]
                    val delayed = delayBuf[dBase + c]
                    delayBuf[dBase + c] = incoming
                    val out = delayed * smoothGain
                    val absOut = abs(out)
                    if (absOut > maxPeak) maxPeak = absOut
                    if (absOut > 1.0f) clipped++
                    buffer[idx + c] = out
                }
                delayPos++
                if (delayPos == latencyFrames) delayPos = 0
                idx += channels
            }
        } else {
            var idx = 0
            val total = frames * channels
            while (idx < total) {
                val absOut = abs(buffer[idx])
                if (absOut > maxPeak) maxPeak = absOut
                if (absOut > 1.0f) clipped++
                idx++
            }
        }
        return BlockMetrics(maxPeak, minAppliedGain, clipped)
    }

    private fun pushMinDeque(frameIdx: Long, value: Float): Float {
        // v8.1.1 CRITICAL: Buang elemen di luar jendela lookahead SEBELUM insert
        // agar ring buffer tidak pernah overflow/wrap dan menimpa head saat release panjang!
        val cutoff = frameIdx - window + 1
        while (minSize > 0 && minFrameDeque[minHead] < cutoff) {
            minHead = (minHead + 1) % window
            minSize--
        }
        // Buang elemen yang lebih besar di belakang
        while (minSize > 0) {
            val tailIdx = (minHead + minSize - 1) % window
            if (minGainDeque[tailIdx] >= value) minSize-- else break
        }
        val insertIdx = (minHead + minSize) % window
        minGainDeque[insertIdx] = value
        minFrameDeque[insertIdx] = frameIdx
        minSize++
        return minGainDeque[minHead]
    }

    private fun pushWindowAndAverage(gainVal: Float): Float {
        val safeGain = if (gainVal.isFinite()) gainVal.coerceIn(0.05f, 1f) else 1f
        val old = held[heldPos]
        if (old >= 0.9999f) heldOnes--
        if (safeGain >= 0.9999f) heldOnes++
        heldSum += safeGain.toDouble() - old.toDouble()
        held[heldPos] = safeGain
        heldPos++
        if (heldPos == window) heldPos = 0
        if (!heldSum.isFinite() || heldSum < 0.0) {
            held.fill(1f)
            heldSum = window.toDouble()
            heldOnes = window
            return 1f
        }
        return (heldSum / window.toDouble()).toFloat().coerceIn(0.05f, 1f)
    }

    companion object {
        /** -0.5 dBFS ceiling (10^(-0.5/20)) agar bebas inter-sample clipping pada DAC/Bluetooth. */
        const val CEILING_LINEAR = 0.94406086f
        private const val LOOKAHEAD_SECONDS = 0.005f
        private const val HOLD_SECONDS = 0.065f
        private const val LIMITER_RELEASE_SECONDS = 0.180f
        private const val SMOOTH_SECONDS = 0.040f
    }
}
