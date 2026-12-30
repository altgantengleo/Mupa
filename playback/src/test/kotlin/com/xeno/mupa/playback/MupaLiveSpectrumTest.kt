package com.xeno.mupa.playback

import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class MupaLiveSpectrumTest {
    @After
    fun clear() = MupaSpectrumTap.clear()

    private fun tone(hz: Double, frames: Int): ByteBuffer =
        ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder()).apply {
            repeat(frames) {
                val s = (sin(2 * PI * hz * it / 48_000) * 20_000).toInt().toShort()
                putShort(s)
                putShort(s)
            }
            flip()
        }

    @Test
    fun aTone_lightsItsOwnBand_andLeavesTheBufferUntouched() {
        for (hz in listOf(60.0, 1_000.0, 8_000.0)) {
            MupaSpectrumTap.clear()
            MupaLiveSpectrum.bands.fill(0f)
            val now = System.nanoTime()
            val buffer = tone(hz, 48_000)
            MupaSpectrumTap.capture(buffer, isFloat = false, channels = 2, rate = 48_000, nowNanos = now)
            assertEquals(0, buffer.position())
            Thread.sleep(10)
            MupaLiveSpectrum.update()
            val peak = MupaLiveSpectrum.bands.indices.maxByOrNull { MupaLiveSpectrum.bands[it] }!!
            val from = MupaLiveSpectrum.frequencyAt((peak - 1) / 48f)
            val to = MupaLiveSpectrum.frequencyAt((peak + 2) / 48f)
            assertTrue("$hz Hz jatuh di $from..$to", hz in from.toDouble()..to.toDouble())
            assertTrue(MupaLiveSpectrum.level > 0.3f)
        }
    }

    @Test
    fun capture_isOnlyWanted_shortlyAfterSomeoneReads() {
        val now = System.nanoTime()
        MupaSpectrumTap.read(FloatArray(16), now)
        assertTrue(MupaSpectrumTap.isWanted(now + 1_000_000_000L))
        assertFalse(MupaSpectrumTap.isWanted(now + 3_000_000_000L))
    }

    @Test
    fun pausedAudio_readsAsSilence() {
        val now = System.nanoTime()
        MupaSpectrumTap.capture(tone(440.0, 48_000), isFloat = false, channels = 2, rate = 48_000, nowNanos = now)
        assertTrue(MupaSpectrumTap.read(FloatArray(1024), now + 100_000_000L))
        assertFalse(MupaSpectrumTap.read(FloatArray(1024), now + 900_000_000L))
    }

    /** Grafik EQ harus sama dengan yang dilakukan filter ke audio. */
    @Test
    fun drawnResponse_matchesTheFilters() {
        val out = FloatArray(3)
        FiveBandEqualizerProcessor.responseDb(FloatArray(5), 0f, floatArrayOf(60f, 1_000f, 12_000f), out)
        out.forEach { assertTrue(abs(it) < 0.001f) }
        FiveBandEqualizerProcessor.responseDb(floatArrayOf(0f, 0f, 6f, 0f, 0f), 0f, floatArrayOf(30f, 1_000f, 15_000f), out)
        assertEquals(6f, out[1], 0.01f)
        assertTrue(abs(out[0]) < 0.3f && abs(out[2]) < 0.3f)
        FiveBandEqualizerProcessor.responseDb(floatArrayOf(8f, 0f, 0f, 0f, -8f), 0f, floatArrayOf(20f, 1_000f, 19_000f), out)
        assertTrue(out[0] > 7f && out[2] < -6f)
    }
}
