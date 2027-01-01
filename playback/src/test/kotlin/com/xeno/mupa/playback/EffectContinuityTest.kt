package com.xeno.mupa.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaEightDConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

/**
 * Saat kecepatan atau lagu berganti, Media3 menguras rantai efek (`queueEndOfStream`) lalu memanggil `flush`.
 * Gema, putaran 8D, dan penguat volume harus tetap nyambung seolah tidak ada yang terjadi.
 */
class EffectContinuityTest {

    private val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)

    private fun block(index: Int, amplitude: Float = 0.6f): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(FRAMES * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until FRAMES) {
            val n = index * FRAMES + i
            buffer.putFloat(amplitude * sin(n * 0.031).toFloat())
            buffer.putFloat(amplitude * sin(n * 0.047).toFloat())
        }
        buffer.flip()
        return buffer
    }

    private fun AudioProcessor.drainInto(out: MutableList<Float>) {
        val buffer = output.order(ByteOrder.nativeOrder())
        while (buffer.remaining() >= 4) out += buffer.getFloat()
    }

    /** Memutar [BLOCKS] blok; bila [speedChangeEvery] > 0, rantai dikuras dan di-flush setiap sekian blok. */
    private fun render(processor: AudioProcessor, speedChangeEvery: Int, reconfigure: Boolean = false): List<Float> {
        val out = ArrayList<Float>()
        processor.configure(format)
        processor.flush()
        for (i in 0 until BLOCKS) {
            if (speedChangeEvery > 0 && i > 0 && i % speedChangeEvery == 0) {
                if (reconfigure) processor.configure(format)
                processor.queueEndOfStream()
                processor.drainInto(out)
                processor.flush()
            }
            processor.queueInput(block(i))
            processor.drainInto(out)
        }
        processor.queueEndOfStream()
        processor.drainInto(out)
        return out
    }

    private fun assertSameSound(expected: List<Float>, actual: List<Float>) {
        assertEquals("Panjang suara berubah", expected.size, actual.size)
        val worst = expected.indices.maxByOrNull { abs(expected[it] - actual[it]) } ?: return
        assertEquals("Suara terputus di sampel $worst", expected[worst], actual[worst], 1e-4f)
    }

    private fun fx(config: MupaAudioFxConfig) = MupaAudioFxChainProcessor().apply { updateConfig(config) }

    @Test
    fun slowedReverbStaysContinuousAcrossSpeedChanges() {
        val config = MupaFxScenePreset.SLOWED_REVERB.applyTo(MupaAudioFxConfig())
        assertSameSound(render(fx(config), 0), render(fx(config), 7))
    }

    @Test
    fun reverbTailSurvivesAGaplessSongChange() {
        val config = MupaFxScenePreset.STUDIO_WARM.applyTo(MupaAudioFxConfig())
        assertSameSound(render(fx(config), 0), render(fx(config), 9, reconfigure = true))
    }

    @Test
    fun eightDOrbitDoesNotJumpBackOnSpeedChange() {
        val config = MupaAudioFxConfig(eightD = MupaEightDConfig(enabled = true))
        assertSameSound(render(fx(config), 0), render(fx(config), 7))
    }

    @Test
    fun equalizerAndVolumeBoostStayContinuousAcrossSpeedChanges() {
        fun eq() = FiveBandEqualizerProcessor().apply {
            setBandGains(listOf(6f, 3f, 0f, -2f, 4f))
            setSubBassPunchDb(4f)
            setVolumeBoostPercent(160)
        }
        assertSameSound(render(eq(), 0), render(eq(), 7))
        assertSameSound(render(eq(), 0), render(eq(), 7, reconfigure = true))
    }

    @Test
    fun seekingStillClearsTheOldReverb() {
        val processor = fx(MupaFxScenePreset.SLOWED_REVERB.applyTo(MupaAudioFxConfig()))
        processor.configure(format)
        processor.flush()
        repeat(BLOCKS) { processor.queueInput(block(it)) }
        processor.flush()
        processor.queueInput(block(0, amplitude = 0f))
        val out = ArrayList<Float>().also { processor.drainInto(it) }
        assertTrue("Gema lama terbawa setelah pindah posisi", out.all { abs(it) < 1e-4f })
    }

    /** Setelah antrean habis, Media3 mem-flush dua kali sebelum lagu lain diputar. */
    @Test
    fun songStartedAfterTheQueueEndedHasNoOldReverb() {
        val processor = fx(MupaFxScenePreset.SLOWED_REVERB.applyTo(MupaAudioFxConfig()))
        processor.configure(format)
        processor.flush()
        repeat(BLOCKS) { processor.queueInput(block(it)) }
        processor.queueEndOfStream()
        processor.flush()
        processor.flush()
        processor.queueInput(block(0, amplitude = 0f))
        val out = ArrayList<Float>().also { processor.drainInto(it) }
        assertTrue("Gema lagu lama terbawa ke lagu baru", out.all { abs(it) < 1e-4f })
    }

    private companion object {
        const val FRAMES = 1_024
        const val BLOCKS = 60
    }
}
