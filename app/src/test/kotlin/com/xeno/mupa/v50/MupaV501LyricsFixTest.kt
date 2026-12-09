package com.xeno.mupa.v50

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.lyrics.KugouAndJapanLyricsProvider
import com.xeno.mupa.data.lyrics.LrcLibLyricsProvider
import com.xeno.mupa.data.lyrics.MupaLyricsRomanizer
import com.xeno.mupa.ui.player.estimateLineVocalSpanMs
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV501LyricsFixTest {

    @Test
    fun `LRCLIB candidate selection preserves Korean Hangul and CJK titles`() {
        val wrongCand = buildJsonObject {
            put("trackName", "Random Pop Song")
            put("artistName", "Other")
            put("duration", 147.0)
            put("syncedLyrics", "[00:01.00]Wrong song")
        }
        val koreanCand = buildJsonObject {
            put("trackName", "밤양갱")
            put("artistName", "비비 (BIBI)")
            put("duration", 147.0)
            put("syncedLyrics", "[00:05.00]달디달고 달디달고 달디단 밤양갱")
        }

        val picked = LrcLibLyricsProvider.selectBestCandidate(
            candidates = listOf(wrongCand, koreanCand),
            targetDurationMs = 147_000L,
            expectedTitle = "밤양갱",
            expectedArtist = "비비",
        )
        assertNotNull(picked)
        assertTrue(picked!!.lines.first().text.contains("밤양갱"))
    }

    @Test
    fun `Korean romanizer applies liaison and detects ko script on mixed K-Pop lyrics`() {
        assertEquals("saranghae", MupaLyricsRomanizer.romanize("사랑해"))
        assertEquals("meogeo", MupaLyricsRomanizer.romanize("먹어"))
        assertEquals("isseo", MupaLyricsRomanizer.romanize("있어"))

        val mixedLines = listOf(
            LyricsLine(timestampMs = 0L, text = "Baby I'm super shy"),
            LyricsLine(timestampMs = 2000L, text = "지금 너에게 말할게 사랑해"),
        )
        assertEquals("ko", MupaLyricsRomanizer.detectDominantScriptLang(mixedLines))
    }

    @Test
    fun `bilingual title splitter and Korean MV clutter cleaner work cleanly`() {
        assertEquals("밤양갱", TrackDisplayRules.cleanTitleForLyrics("밤양갱 [Official M/V] (Color Coded)"))
        val variants = KugouAndJapanLyricsProvider.extractBilingualVariants("밤양갱 (Bam Yang Gang)", "비비 (BIBI)")
        assertTrue(variants.any { it.first == "밤양갱" && it.second == "비비" })
        assertTrue(variants.any { it.first == "Bam Yang Gang" && it.second == "BIBI" })
    }

    @Test
    fun `estimateLineVocalSpanMs caps long instrumental gaps proportionally for Korean and Latin`() {
        val koreanShort = estimateLineVocalSpanMs("사랑해", rawSpanMs = 12_000L)
        assertTrue("Short Korean line should not crawl 12s: $koreanShort", koreanShort in 1_200L..2_600L)

        val normalLine = estimateLineVocalSpanMs("달디달고 달디달고 달디단 밤양갱", rawSpanMs = 3_200L)
        assertEquals(3_200L, normalLine)
    }
}
