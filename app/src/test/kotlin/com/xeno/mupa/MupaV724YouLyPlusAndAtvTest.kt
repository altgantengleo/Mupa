package com.xeno.mupa

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.LyricsWord
import com.xeno.mupa.data.lyrics.EnhancedLrcCodec
import com.xeno.mupa.data.lyrics.LrcParser
import com.xeno.mupa.data.lyrics.LyricsPlusParser
import com.xeno.mupa.ui.player.LyricsSyncCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV724YouLyPlusAndAtvTest {

    @Test
    fun lyricsPlusPreservesShortSyllablesAndEnhancedLrcRoundtripKeepsSilenceGaps() {
        val json = """
            {
              "type": "Word",
              "metadata": { "source": "Apple" },
              "lyrics": [
                {
                  "time": 32952,
                  "duration": 2713,
                  "text": "water now",
                  "syllabus": [
                    { "time": 33475, "duration": 41, "text": "wa" },
                    { "time": 33516, "duration": 306, "text": "ter " },
                    { "time": 34200, "duration": 500, "text": "now" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = LyricsPlusParser.parse(json)
        assertNotNull(parsed)
        val rawWords = parsed!!.parsed.lines.first().wordTimings
        assertEquals(3, rawWords.size)
        // Fast Apple syllable "wa" (41 ms) must NOT be stretched to 60 ms
        assertEquals(33_516L, rawWords[0].endMs)
        assertEquals(33_822L, rawWords[1].endMs)
        assertEquals(34_200L, rawWords[2].startMs)

        // EnhancedLrcCodec -> LrcParser roundtrip must preserve the 378 ms silence gap between "ter" and "now"
        val encoded = EnhancedLrcCodec.encode(parsed.parsed.lines, isSynced = true)
        val roundtrip = LrcParser.parseDetailed(encoded).lines.first().wordTimings
        assertEquals(3, roundtrip.size)
        assertEquals("wa", roundtrip[0].text)
        assertEquals(33_475L, roundtrip[0].startMs)
        assertEquals(33_516L, roundtrip[0].endMs)
        assertEquals("ter", roundtrip[1].text)
        assertEquals(33_822L, roundtrip[1].endMs)
        assertEquals("now", roundtrip[2].text)
        assertEquals(34_200L, roundtrip[2].startMs)
        assertEquals(34_700L, roundtrip[2].endMs)
    }

    @Test
    fun lyricsSyncUses300msLineLeadInMatchingMochy() {
        val lines = listOf(
            LyricsLine(timestampMs = 4_000L, endTimestampMs = 6_500L, text = "Line 1"),
            LyricsLine(timestampMs = 10_000L, endTimestampMs = 12_500L, text = "Line 2"),
        )
        // 250 ms before Line 2 -> already active (300 ms lead-in) with progress clamped at 0f
        val early = LyricsSyncCalculator.compute(lines, positionMs = 9_750L)
        assertEquals(1, early.index)
        assertEquals(0f, early.lineProgress, 0.001f)

        // 400 ms before Line 2 -> still Line 1
        val beforeLead = LyricsSyncCalculator.compute(lines, positionMs = 9_600L)
        assertEquals(0, beforeLead.index)
        assertTrue(beforeLead.lineProgress >= 1f - 0.001f)

        // Explicit mid-line progress stays tied to exact effectivePos (not shifted by lead-in)
        val mid = LyricsSyncCalculator.compute(lines, positionMs = 11_250L)
        assertEquals(1, mid.index)
        assertEquals(0.5f, mid.lineProgress, 0.01f)
    }

    @Test
    fun enhancedLrcEncodesGapTagOnlyWhenRealSilenceExists() {
        val line = LyricsLine(
            timestampMs = 1_000L,
            endTimestampMs = 3_000L,
            text = "Hello world",
            wordTimings = listOf(
                LyricsWord(startMs = 1_000L, endMs = 1_400L, text = "Hello"),
                LyricsWord(startMs = 1_410L, endMs = 1_800L, text = "world"), // 10 ms gap (< 25 ms)
            ),
        )
        val encoded = EnhancedLrcCodec.encode(listOf(line), isSynced = true)
        assertEquals("[00:01.000]<00:01.000>Hello <00:01.410>world<00:01.800>", encoded)
    }
}
