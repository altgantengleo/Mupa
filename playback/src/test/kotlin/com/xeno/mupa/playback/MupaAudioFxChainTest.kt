package com.xeno.mupa.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.playback.fx.MupaLoudnessConfig
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.playback.fx.MupaSignalPathTelemetry
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MupaAudioFxChainTest {

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder()).apply {
            asShortBuffer().put(samples)
            position(0)
            limit(samples.size * 2)
        }

    private fun pcmFloatBuffer(samples: FloatArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 4).order(ByteOrder.nativeOrder()).apply {
            asFloatBuffer().put(samples)
            position(0)
            limit(samples.size * 4)
        }

    @Test
    fun bypassWhenAllEffectsOffIsBitExact() {
        val fx = MupaAudioFxChainProcessor()
        fx.updateConfig(MupaAudioFxConfig())
        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        fx.configure(fmt)
        fx.flush()

        val inputSamples = ShortArray(200) { i -> ((sin(i * 0.1) * 12_000)).toInt().toShort() }
        fx.queueInput(pcm16Buffer(inputSamples))
        val out = fx.output.order(ByteOrder.nativeOrder())
        val outSamples = ShortArray(out.remaining() / 2)
        out.asShortBuffer().get(outSamples)

        assertTrue(MupaSignalPathTelemetry.snapshot().bypassActive)
        assertEquals(inputSamples.size, outSamples.size)
        for (i in inputSamples.indices) {
            assertEquals(inputSamples[i], outSamples[i])
        }
    }

    @Test
    fun reverbDualFormatProducesStableDecayingTailWithoutNan() {
        listOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT).forEach { encoding ->
            val fx = MupaAudioFxChainProcessor()
            fx.updateConfig(
                MupaAudioFxConfig(
                    reverb = MupaReverbConfig().withPreset(MupaReverbPreset.DREAMY),
                    loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = true),
                ),
            )
            val fmt = AudioProcessor.AudioFormat(48_000, 2, encoding)
            assertEquals(fmt, fx.configure(fmt))
            fx.flush()

            // Feed short impulse + silence blocks
            val frames = 2_048
            var nonZeroTail = false
            repeat(6) { blockIdx ->
                if (encoding == C.ENCODING_PCM_FLOAT) {
                    val data = FloatArray(frames * 2) { idx ->
                        if (blockIdx == 0 && idx < 4) 0.7f else 0f
                    }
                    fx.queueInput(pcmFloatBuffer(data))
                    val out = fx.output.order(ByteOrder.nativeOrder())
                    while (out.hasRemaining()) {
                        val s = out.float
                        assertTrue("NaN/Inf in float reverb output", s.isFinite())
                        assertTrue("Float reverb exceeded unity: $s", abs(s) <= 1.0f)
                        if (blockIdx >= 1 && abs(s) > 0.0005f) nonZeroTail = true
                    }
                } else {
                    val data = ShortArray(frames * 2) { idx ->
                        if (blockIdx == 0 && idx < 4) 22_000.toShort() else 0
                    }
                    fx.queueInput(pcm16Buffer(data))
                    val out = fx.output.order(ByteOrder.nativeOrder())
                    while (out.hasRemaining()) {
                        val s = out.short.toInt()
                        if (blockIdx >= 1 && abs(s) > 10) nonZeroTail = true
                    }
                }
            }
            assertTrue("Expected audible reverb tail for encoding=$encoding", nonZeroTail)
            assertFalse(MupaSignalPathTelemetry.snapshot().bypassActive)
        }
    }

    @Test
    fun lookaheadPeakLimiterClampsLoudSignalUnderHalfDbfs() {
        MupaSignalPathTelemetry.resetClipCounter()
        val fx = MupaAudioFxChainProcessor()
        fx.updateConfig(
            MupaAudioFxConfig(
                loudness = MupaLoudnessConfig(enabled = true, boostDb = 10f, compression = 0.0f, limiterEnabled = true),
            ),
        )
        val fmt = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        fx.configure(fmt)
        fx.flush()

        // 1 kHz loud sine (+ boost 10 dB -> far above 0 dBFS without limiter)
        val frames = 4_096
        val input = FloatArray(frames * 2) { idx ->
            val f = idx / 2
            (sin(2.0 * PI * 1_000.0 * f / 48_000.0) * 0.85).toFloat()
        }
        var maxPeak = 0f
        repeat(3) {
            fx.queueInput(pcmFloatBuffer(input))
            val out = fx.output.order(ByteOrder.nativeOrder())
            while (out.hasRemaining()) {
                val s = abs(out.float)
                assertTrue(s.isFinite())
                if (s > maxPeak) maxPeak = s
            }
        }
        assertTrue("Expected limiter ceiling ~0.944f (-0.5 dBFS), got $maxPeak", maxPeak <= 0.955f)
        assertEquals(0, MupaSignalPathTelemetry.snapshot().clipCount)
    }

    @Test
    fun spatialMonoFoldsStereoAndEightDCreatesAsymmetricStereo() {
        val fxMono = MupaAudioFxChainProcessor()
        fxMono.updateConfig(
            MupaAudioFxConfig(
                spatial = MupaSpatialConfig(enabled = true, mode = MupaSpatialMode.MONO, amount = 1.0f),
                loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = false),
            ),
        )
        fxMono.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        fxMono.flush()

        // Ramp spatial toggle across 4 blocks so amount reaches 1.0f
        val stereo = FloatArray(2_400 * 2) { idx -> if (idx % 2 == 0) 0.6f else -0.2f }
        var lastL = 0f
        var lastR = 0f
        repeat(3) {
            fxMono.queueInput(pcmFloatBuffer(stereo))
            val out = fxMono.output.order(ByteOrder.nativeOrder())
            while (out.remaining() >= 8) {
                lastL = out.float
                lastR = out.float
            }
        }
        assertEquals(lastL, lastR, 0.002f)

        val fx8d = MupaAudioFxChainProcessor()
        fx8d.updateConfig(
            MupaAudioFxConfig(
                eightD = MupaEightDConfig(enabled = true, rotationSpeedHz = 0.5f, depth = 1.0f),
                loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = false),
            ),
        )
        fx8d.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        fx8d.flush()
        val tone = FloatArray(8_000 * 2) { 0.5f }
        fx8d.queueInput(pcmFloatBuffer(tone))
        val out8d = fx8d.output.order(ByteOrder.nativeOrder())
        var maxDiff = 0f
        while (out8d.remaining() >= 8) {
            val l = out8d.float
            val r = out8d.float
            val diff = abs(l - r)
            if (diff > maxDiff) maxDiff = diff
        }
        assertTrue("Expected 8D orbit L/R panning difference, got $maxDiff", maxDiff > 0.05f)
    }

    @Test
    fun cloneSyncsConfigAndEndOfStreamDrainsOnlyOnce() {
        val master = MupaAudioFxChainProcessor()
        val clone = master.createSyncedClone()
        val slowed = MupaFxScenePreset.SLOWED_REVERB.applyTo(MupaAudioFxConfig())
        master.updateConfig(slowed)
        assertEquals(MupaFxScenePreset.SLOWED_REVERB.id, clone.currentConfig().activeSceneId)
        assertTrue(clone.currentConfig().reverb.enabled)

        master.removeSyncedClone(clone)
        master.updateConfig(MupaAudioFxConfig())
        assertTrue("Removed clone must keep previous config", clone.currentConfig().reverb.enabled)

        // End-of-stream single-drain guard
        clone.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        clone.flush()
        clone.queueEndOfStream()
        val firstDrainBytes = clone.output.remaining()
        assertTrue("First drain should emit lookahead tail", firstDrainBytes > 0)
        clone.queueEndOfStream()
        val secondDrainBytes = clone.output.remaining()
        assertEquals("Second EOS drain must emit 0 bytes (prevent infinite loop)", 0, secondDrainBytes)
    }

    @Test
    fun reverbBathroomAllPresetsAndNanInjectionStayAudibleAndFinite() {
        val fx = MupaAudioFxChainProcessor()
        val fmtStereo = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT)
        val fmtMono = AudioProcessor.AudioFormat(44_100, 1, C.ENCODING_PCM_FLOAT)
        fx.configure(fmtStereo)
        fx.flush()

        val frames = 1_024
        MupaReverbPreset.entries.forEach { preset ->
            fx.updateConfig(
                MupaAudioFxConfig(
                    reverb = MupaReverbConfig().withPreset(preset),
                    loudness = MupaLoudnessConfig(enabled = false, limiterEnabled = true),
                ),
            )
            // Feed 1 NaN + Infinity spike in block 0, then 20 blocks of music-like sine
            var lastBlockEnergy = 0.0
            repeat(20) { blockIdx ->
                val data = FloatArray(frames * 2) { idx ->
                    if (blockIdx == 0 && idx == 10) Float.NaN
                    else if (blockIdx == 0 && idx == 11) Float.POSITIVE_INFINITY
                    else (sin(2.0 * PI * 440.0 * (blockIdx * frames + idx / 2) / 44_100.0) * 0.45).toFloat()
                }
                fx.queueInput(pcmFloatBuffer(data))
                val out = fx.output.order(ByteOrder.nativeOrder())
                var energy = 0.0
                var count = 0
                while (out.hasRemaining()) {
                    val s = out.float
                    assertTrue("Non-finite output for preset=$preset block=$blockIdx", s.isFinite())
                    energy += abs(s)
                    count++
                }
                lastBlockEnergy = if (count > 0) energy / count else 0.0
            }
            assertTrue("Preset $preset collapsed to silence after NaN spike: avg=$lastBlockEnergy", lastBlockEnergy > 0.05)
        }

        // Switch stereo -> mono -> stereo with Bathroom active (matches real stream transition)
        fx.updateConfig(MupaAudioFxConfig(reverb = MupaReverbConfig().withPreset(MupaReverbPreset.BATHROOM)))
        listOf(fmtMono, fmtStereo).forEach { fmt ->
            fx.configure(fmt)
            fx.flush()
            val data = FloatArray(frames * fmt.channelCount) { i ->
                (sin(2.0 * PI * 440.0 * (i / fmt.channelCount) / 44_100.0) * 0.4).toFloat()
            }
            var avg = 0.0
            repeat(6) {
                fx.queueInput(pcmFloatBuffer(data))
                val out = fx.output.order(ByteOrder.nativeOrder())
                var sum = 0.0
                var cnt = 0
                while (out.hasRemaining()) {
                    val s = out.float
                    assertTrue(s.isFinite())
                    sum += abs(s)
                    cnt++
                }
                avg = if (cnt > 0) sum / cnt else 0.0
            }
            assertTrue("Expected audible output on ch=${fmt.channelCount}, got $avg", avg > 0.05)
        }
    }
}
