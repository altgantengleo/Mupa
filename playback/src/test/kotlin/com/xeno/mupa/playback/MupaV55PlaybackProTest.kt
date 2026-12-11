package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV55PlaybackProTest {

    @Test
    fun `replayGain parser handles ID3 RG2 track vs album mode and peak clamping`() {
        val tags = MupaReplayGainParser.parseFromKeyValueMap(
            mapOf(
                "REPLAYGAIN_TRACK_GAIN" to "-6.0 dB",
                "REPLAYGAIN_TRACK_PEAK" to "0.95",
                "REPLAYGAIN_ALBUM_GAIN" to "+4.0 dB",
                "REPLAYGAIN_ALBUM_PEAK" to "0.90",
            ),
        )
        // Track mode: -6 dB ≈ 0.501 linear
        val trackLinear = MupaReplayGainParser.calculateSafeLinearGain(tags, preferAlbumMode = false)
        assertEquals(0.501f, trackLinear, 0.02f)

        // Album mode: +4 dB ≈ 1.585, clamped by 0.98 / 0.90 ≈ 1.089 to prevent clipping!
        val albumLinear = MupaReplayGainParser.calculateSafeLinearGain(tags, preferAlbumMode = true)
        assertTrue("Expected peak-clamped gain <= 1.09, got $albumLinear", albumLinear <= 1.095f)
        assertTrue("Expected boosted gain > 1.0, got $albumLinear", albumLinear > 1.0f)
    }

    @Test
    fun `replayGain parser converts Opus R128 Q7_8 with +5 dB offset`() {
        // -1280 / 256 = -5.0 dB at -23 LUFS -> +5 dB = 0.0 dB at -18 LUFS -> linear ~1.0
        val tags = MupaReplayGainParser.parseFromKeyValueMap(
            mapOf("R128_TRACK_GAIN" to "-1280"),
        )
        val linear = MupaReplayGainParser.calculateSafeLinearGain(tags, preferAlbumMode = false)
        assertEquals(1.0f, linear, 0.02f)
    }

    @Test
    fun `replayGain parser decodes Apple iTunNORM SoundCheck`() {
        // 000003E8 hex = 1000 decimal -> -10 * log10(1000/1000) = 0 dB -> linear ~1.0
        val tags = MupaReplayGainParser.parseFromKeyValueMap(
            mapOf("iTunNORM" to "000003E8 000003E8 00000000 00000000"),
        )
        val linear = MupaReplayGainParser.calculateSafeLinearGain(tags, preferAlbumMode = false)
        assertEquals(1.0f, linear, 0.02f)
    }
}
