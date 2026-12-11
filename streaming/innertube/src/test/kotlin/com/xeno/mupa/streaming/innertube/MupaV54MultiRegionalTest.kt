package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.StreamingError
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV54MultiRegionalTest {

    @After
    fun tearDown() {
        MupaSearchRegionConfig.activeRegion = SearchRegion.INDONESIA
    }

    @Test
    fun `non-artist localized tokens across JP KR CN IN ID EN are filtered`() {
        val localizedLabels = listOf(
            "Song", "Lagu", "Video", "曲", "動画", "노래", "동영상", "歌曲", "视频", "गाना",
            "1.2M views", "500 rb ditonton", "12万 回視聴", "300만회", "10万次观看",
        )
        for (tok in localizedLabels) {
            assertTrue("Expected '$tok' to be filtered as non-artist label", InnerTubeParser.isNonArtistLabelToken(tok))
        }
        assertFalse(InnerTubeParser.isNonArtistLabelToken("YOASOBI"))
        assertFalse(InnerTubeParser.isNonArtistLabelToken("아이유"))
        assertFalse(InnerTubeParser.isNonArtistLabelToken("周杰伦"))
    }

    @Test
    fun `localized GeoBlocked reasons and guest LOGIN_REQUIRED BotCheck are classified properly`() {
        val jpGeoJson = """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"この動画はお住まいの国では公開されていません"}}"""
        val jpErr = InnerTubeParser.parsePlayerResponse(jpGeoJson, AudioQualityPreference.HIGH).exceptionOrNull()
        assertTrue("Expected GeoBlocked for JP reason, got $jpErr", jpErr is StreamingError.GeoBlocked)

        val krGeoJson = """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"현재 국가에서는 이 동영상을 볼 수 없습니다"}}"""
        val krErr = InnerTubeParser.parsePlayerResponse(krGeoJson, AudioQualityPreference.HIGH).exceptionOrNull()
        assertTrue("Expected GeoBlocked for KR reason, got $krErr", krErr is StreamingError.GeoBlocked)

        val guestLoginJson = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
        val botErr = InnerTubeParser.parsePlayerResponse(guestLoginJson, AudioQualityPreference.HIGH).exceptionOrNull()
        assertTrue("Expected BotCheck for guest LOGIN_REQUIRED, got $botErr", botErr is StreamingError.BotCheck)
    }

    @Test
    fun `dominantScriptFamily distinguishes Hangul Kana CJK Devanagari and Latin`() {
        assertEquals("hangul", InnerTubeProvider.dominantScriptFamily("아이유 - 밤편지"))
        assertEquals("kana", InnerTubeProvider.dominantScriptFamily("夜に駆ける"))
        assertEquals("cjk", InnerTubeProvider.dominantScriptFamily("晴天"))
        assertEquals("devanagari", InnerTubeProvider.dominantScriptFamily("केसरिया"))
        assertEquals("latin", InnerTubeProvider.dominantScriptFamily("Blinding Lights"))
    }

    @Test
    fun `stream headers adapt Accept-Language to active search region`() {
        MupaSearchRegionConfig.activeRegion = SearchRegion.JAPAN
        val jpHeaders = InnerTubeProfiles.VISIONOS.buildStreamHeaders()
        assertTrue(jpHeaders["Accept-Language"].orEmpty().startsWith("ja"))

        MupaSearchRegionConfig.activeRegion = SearchRegion.KOREA
        val krHeaders = InnerTubeProfiles.VISIONOS.buildStreamHeaders()
        assertTrue(krHeaders["Accept-Language"].orEmpty().startsWith("ko"))

        MupaSearchRegionConfig.activeRegion = SearchRegion.GLOBAL
        val globalHeaders = InnerTubeProfiles.VISIONOS.buildStreamHeaders()
        assertEquals("en-US,en;q=0.9", globalHeaders["Accept-Language"])
    }
}
