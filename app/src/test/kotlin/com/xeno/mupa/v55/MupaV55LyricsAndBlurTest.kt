package com.xeno.mupa.v55

import com.xeno.mupa.core.designsystem.component.MupaBlurEffectCache
import com.xeno.mupa.data.lyrics.TtmlLyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV55LyricsAndBlurTest {

    @Test
    fun `TTML parser extracts duet secondary voice and x-bg backing vocals`() {
        val sampleTtml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:01.000" end="00:04.000" ttm:agent="v1">
                    <span begin="00:01.000" end="00:02.000">Hello</span>
                    <span begin="00:02.100" end="00:03.000">world</span>
                    <span ttm:role="x-bg" begin="00:03.100" end="00:03.900">(yeah yeah)</span>
                  </p>
                  <p begin="00:04.500" end="00:07.000" ttm:agent="v2">
                    <span begin="00:04.500" end="00:06.500">Reply duet line</span>
                  </p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val parsed = TtmlLyricsParser.parse(sampleTtml)
        assertTrue(parsed.isSynced)
        assertEquals(3, parsed.lines.size)

        val lead = parsed.lines[0]
        assertEquals("Hello world", lead.text)
        assertFalse(lead.isSecondaryVoice)
        assertFalse(lead.isBackgroundVocal)

        val bg = parsed.lines[1]
        assertEquals("(yeah yeah)", bg.text)
        assertTrue(bg.isBackgroundVocal)

        val duet = parsed.lines[2]
        assertEquals("Reply duet line", duet.text)
        assertTrue(duet.isSecondaryVoice)
        assertFalse(duet.isBackgroundVocal)
    }

    @Test
    fun `MupaBlurEffectCache quantizes to 2px steps below 32px`() {
        assertEquals(0f, MupaBlurEffectCache.quantizeRadiusPx(0.3f, sdkInt = 35), 0.01f)
        assertEquals(6f, MupaBlurEffectCache.quantizeRadiusPx(5.4f, sdkInt = 35), 0.01f)
        assertEquals(10f, MupaBlurEffectCache.quantizeRadiusPx(10.8f, sdkInt = 35), 0.01f)
        assertEquals(24f, MupaBlurEffectCache.quantizeRadiusPx(23.5f, sdkInt = 35), 0.01f)
    }
}
