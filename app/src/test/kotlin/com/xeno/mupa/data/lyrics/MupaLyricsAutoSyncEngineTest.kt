package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.playback.MupaAudioEnergyBridge
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MupaLyricsAutoSyncEngineTest {

    private val sampleLines = listOf(
        LyricsLine(timestampMs = 2_000L, endTimestampMs = 4_200L, text = "Baris pertama"),
        LyricsLine(timestampMs = 6_000L, endTimestampMs = 8_200L, text = "Baris kedua"),
        LyricsLine(timestampMs = 10_000L, endTimestampMs = 12_200L, text = "Baris ketiga"),
    )

    private fun buildVocalSamples(trueShiftMs: Long): List<MupaAudioEnergyBridge.TrackEnergySample> {
        // Vocal energy is high whenever (trackPos + trueShiftMs) falls inside a lyric interval
        val out = ArrayList<MupaAudioEnergyBridge.TrackEnergySample>()
        var pos = 0L
        while (pos <= 13_000L) {
            val shifted = pos + trueShiftMs
            val singing = sampleLines.any { l -> shifted in l.timestampMs..(l.endTimestampMs ?: (l.timestampMs + 2_000L)) }
            val rms = if (singing) 0.42f else 0.04f
            out.add(MupaAudioEnergyBridge.TrackEnergySample(trackPositionMs = pos, vocalRms = rms, fullRms = rms + 0.05f))
            pos += 50L
        }
        return out
    }

    @Test
    fun detectsPositiveOffsetAccurately() {
        val samples = buildVocalSamples(trueShiftMs = 1_200L)
        val res = MupaLyricsAutoSyncEngine.estimateOptimalOffset(samples, sampleLines, currentOffsetMs = 0L)
        assertTrue("Expected offset change, got $res", res.changed)
        assertTrue("Expected ~+1200ms, got ${res.offsetMs}", abs(res.offsetMs - 1_200L) <= 200L)
    }

    @Test
    fun detectsNegativeOffsetAccurately() {
        val samples = buildVocalSamples(trueShiftMs = -900L)
        val res = MupaLyricsAutoSyncEngine.estimateOptimalOffset(samples, sampleLines, currentOffsetMs = 0L)
        assertTrue("Expected offset change, got $res", res.changed)
        assertTrue("Expected ~-900ms, got ${res.offsetMs}", abs(res.offsetMs - (-900L)) <= 200L)
    }

    @Test
    fun keepsOffsetStableWhenAlreadySynced() {
        val samples = buildVocalSamples(trueShiftMs = 0L)
        val res = MupaLyricsAutoSyncEngine.estimateOptimalOffset(samples, sampleLines, currentOffsetMs = 0L)
        assertFalse("Should not drift when already synced: $res", res.changed)
    }

    @Test
    fun handlesTooFewSamplesGracefully() {
        val tiny = buildVocalSamples(trueShiftMs = 1_000L).take(10)
        val res = MupaLyricsAutoSyncEngine.estimateOptimalOffset(tiny, sampleLines, currentOffsetMs = 0L)
        assertFalse(res.changed)
    }
}
