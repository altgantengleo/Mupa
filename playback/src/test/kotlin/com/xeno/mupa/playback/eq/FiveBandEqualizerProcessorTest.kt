package com.xeno.mupa.playback.eq

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@OptIn(UnstableApi::class)
class FiveBandEqualizerProcessorTest {

    @Test
    fun flatPresetBypassesSamplesBitExact() {
        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        eq.flush()
        assertTrue(eq.isFlatOrDisabled())

        val input = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder())
        val expected = ShortArray(32) { idx -> (idx * 500 - 8000).toShort() }
        expected.forEach { input.putShort(it) }
        input.flip()

        eq.queueInput(input)
        val out = eq.output
        assertEquals(64, out.remaining())
        for (i in expected.indices) {
            assertEquals(expected[i], out.short)
        }
    }

    @Test
    fun bassBoostAmplifies60HzSineWithoutOverflow() {
        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))
        eq.setBandGains(EqPreset.BASS.gainsDb)
        eq.flush()
        assertFalse(eq.isFlatOrDisabled())

        val sampleCount = 1024
        val input = ByteBuffer.allocateDirect(sampleCount * 2).order(ByteOrder.nativeOrder())
        var inEnergy = 0.0
        for (n in 0 until sampleCount) {
            val s = (sin(2.0 * PI * 60.0 * n / 48_000.0) * 6000.0).toInt().toShort()
            inEnergy += abs(s.toInt())
            input.putShort(s)
        }
        input.flip()

        eq.queueInput(input)
        val out = eq.output
        var outEnergy = 0.0
        while (out.remaining() >= 2) {
            outEnergy += abs(out.short.toInt())
        }
        assertTrue("Expected boosted 60Hz output energy ($outEnergy) > input ($inEnergy)", outEnergy > inEnergy * 1.2)
    }

    @Test
    fun presetsMatchAuditExactCurves() {
        assertEquals(listOf(6f, 3f, 0f, -1f, -1f), EqPreset.BASS.gainsDb)
        assertEquals(listOf(-2f, 1f, 4f, 3f, 0f), EqPreset.VOCAL.gainsDb)
        assertEquals(listOf(-1f, -1f, 0f, 3f, 5f), EqPreset.TREBLE.gainsDb)
        assertEquals(listOf(3f, 2f, 0f, -2f, -3f), EqPreset.WARM.gainsDb)
    }

    @Test
    fun volumeBoostUsesPerceptualDbCurve() {
        assertEquals(1.0, FiveBandEqualizerProcessor.boostPercentToLinear(100), 1e-6)
        assertEquals(1.2589, FiveBandEqualizerProcessor.boostPercentToLinear(125), 1e-3)
        assertEquals(1.5849, FiveBandEqualizerProcessor.boostPercentToLinear(150), 1e-3)
        assertEquals(1.9953, FiveBandEqualizerProcessor.boostPercentToLinear(175), 1e-3)
        assertEquals(2.5119, FiveBandEqualizerProcessor.boostPercentToLinear(200), 1e-3)
    }

    @Test
    fun volumeBoostRampIsSmoothWithoutClicks() {
        val sr = 48_000
        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(sr, 1, C.ENCODING_PCM_FLOAT))
        eq.flush()

        // Prime processing with a steady DC-equivalent low level at 100%
        val warmup = ByteBuffer.allocateDirect(64 * 4).order(ByteOrder.nativeOrder())
        repeat(64) { warmup.putFloat(0.2f) }
        warmup.flip()
        eq.queueInput(warmup)
        eq.output.clear()

        // Jump 100% -> 200% mid-stream; first sample must NOT jump instantly to 0.50f!
        eq.setVolumeBoostPercent(200)
        val input = ByteBuffer.allocateDirect(480 * 4).order(ByteOrder.nativeOrder())
        repeat(480) { input.putFloat(0.2f) }
        input.flip()
        eq.queueInput(input)
        val out = eq.output.order(ByteOrder.nativeOrder())
        val samples = FloatArray(480) { out.float }
        var maxStep = 0f
        for (i in 1 until samples.size) {
            val step = abs(samples[i] - samples[i - 1])
            if (step > maxStep) maxStep = step
        }
        assertTrue("First sample after jump should ramp gently, got ${samples[0]}", samples[0] < 0.22f)
        assertTrue("Expected smooth transition without step click, maxStep=$maxStep", maxStep < 0.005f)
        assertTrue("Expected boost to rise significantly after 10 ms, last=${samples.last()}", samples.last() > 0.28f)
    }

    @Test
    fun volumeBoost200PercentLoudBassStaysCleanAndStereoLinked() {
        val sr = 48_000
        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        eq.setVolumeBoostPercent(200)
        eq.flush()

        val totalFrames = sr / 2 // 500 ms stereo 60 Hz loud sine (-0.9 dBFS)
        val input = ByteBuffer.allocateDirect(totalFrames * 2 * 4).order(ByteOrder.nativeOrder())
        for (f in 0 until totalFrames) {
            val s = (sin(2.0 * PI * 60.0 * f / sr) * 0.90).toFloat()
            input.putFloat(s)
            input.putFloat(s)
        }
        input.flip()
        eq.queueInput(input)
        val out = eq.output.order(ByteOrder.nativeOrder())

        var maxPeak = 0f
        var sqSum = 0.0
        var measured = 0
        var maxStereoDiff = 0f
        for (f in 0 until totalFrames) {
            val l = out.float
            val r = out.float
            assertTrue("Non-finite output", l.isFinite() && r.isFinite())
            val diff = abs(l - r)
            if (diff > maxStereoDiff) maxStereoDiff = diff
            if (f >= totalFrames / 2) {
                val al = abs(l)
                if (al > maxPeak) maxPeak = al
                sqSum += (l * l).toDouble()
                measured++
            }
        }
        val rms = kotlin.math.sqrt(sqSum / measured).toFloat()
        val crestFactor = maxPeak / rms
        assertTrue("Expected safe ceiling <= 0.96f, got $maxPeak", maxPeak <= 0.96f)
        assertTrue("Expected stereo-linked L/R, maxDiff=$maxStereoDiff", maxStereoDiff < 1e-6f)
        assertTrue(
            "Expected clean sine crest factor ~1.414 (no square-wave crackle), got $crestFactor",
            crestFactor in 1.32f..1.52f,
        )
    }

    @Test
    fun volumeBoostReturnTo100RampsDownBeforeBypass() {
        val sr = 48_000
        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(sr, 1, C.ENCODING_PCM_FLOAT))
        eq.setVolumeBoostPercent(200)
        eq.flush()

        val warmup = ByteBuffer.allocateDirect(64 * 4).order(ByteOrder.nativeOrder())
        repeat(64) { warmup.putFloat(0.2f) }
        warmup.flip()
        eq.queueInput(warmup)

        eq.setVolumeBoostPercent(100)
        assertFalse("Should keep ramping smoothly before re-entering bypass", eq.isFlatOrDisabled())

        val tail = ByteBuffer.allocateDirect((sr / 2) * 4).order(ByteOrder.nativeOrder())
        repeat(sr / 2) { tail.putFloat(0.2f) }
        tail.flip()
        eq.queueInput(tail)
        assertTrue("Should return cleanly to zero-copy bypass once settled", eq.isFlatOrDisabled())
    }

    @Test
    fun sampleRateHzFieldIsVolatileAndRecomputesCoeffsAcrossRates() {
        val field = FiveBandEqualizerProcessor::class.java.getDeclaredField("sampleRateHz")
        assertTrue(
            "sampleRateHz must be @Volatile for safe audio-thread -> UI-thread visibility",
            java.lang.reflect.Modifier.isVolatile(field.modifiers),
        )

        val eq = FiveBandEqualizerProcessor()
        eq.configure(AudioProcessor.AudioFormat(44_100, 1, C.ENCODING_PCM_FLOAT))
        eq.setBandGains(listOf(6f, 0f, 0f, 0f, 0f))
        eq.setSubBassPunchDb(4f)
        eq.flush()

        val buf44 = ByteBuffer.allocateDirect(256 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 256) {
            buf44.putFloat((sin(2.0 * PI * 60.0 * i / 44_100.0) * 0.2).toFloat())
        }
        buf44.flip()
        eq.queueInput(buf44)
        val out44 = eq.output.order(ByteOrder.nativeOrder())
        while (out44.hasRemaining()) {
            assertTrue(out44.float.isFinite())
        }

        eq.configure(AudioProcessor.AudioFormat(96_000, 1, C.ENCODING_PCM_FLOAT))
        eq.setBandGains(listOf(6f, 0f, 0f, 0f, 0f))
        eq.setSubBassPunchDb(4f)
        eq.flush()

        val buf96 = ByteBuffer.allocateDirect(256 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until 256) {
            buf96.putFloat((sin(2.0 * PI * 60.0 * i / 96_000.0) * 0.2).toFloat())
        }
        buf96.flip()
        eq.queueInput(buf96)
        val out96 = eq.output.order(ByteOrder.nativeOrder())
        while (out96.hasRemaining()) {
            assertTrue(out96.float.isFinite())
        }
    }
}
