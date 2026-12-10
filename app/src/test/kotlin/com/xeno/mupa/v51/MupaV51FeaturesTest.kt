package com.xeno.mupa.v51

import com.xeno.mupa.data.artwork.AppleMusicAnimatedArtworkRepository
import com.xeno.mupa.data.playback.MupaSponsorBlockRepository
import com.xeno.mupa.data.playback.SponsorSegment
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig
import com.xeno.mupa.streaming.innertube.InnerTubeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV51FeaturesTest {

    @Test
    fun `SAPISID extraction and SAPISIDHASH computation are deterministic`() {
        val cookie = "VISITOR_INFO1_LIVE=abc; SAPISID=test_sapi_123/xyz; SID=foo"
        assertEquals("test_sapi_123/xyz", InnerTubeAuthConfig.extractSapisidFromCookie(cookie))

        val hash = InnerTubeAuthConfig.computeSapisidHash(
            sapisid = "test_sapi_123/xyz",
            origin = "https://music.youtube.com",
            epochSeconds = 1_700_000_000L,
        )
        assertTrue(hash.startsWith("SAPISIDHASH 1700000000_"))
        assertEquals("SAPISIDHASH 1700000000_".length + 40, hash.length)
    }

    @Test
    fun `InnerTubeParser prioritizes Premium 256k twin itags and blocks AI auto-dub`() {
        val itag141 = InnerTubeParser.scoreFormat("audio/mp4", 256_000, itag = 141, isOriginal = true)
        val itag774 = InnerTubeParser.scoreFormat("audio/webm", 256_000, itag = 774, isOriginal = true)
        val itag140 = InnerTubeParser.scoreFormat("audio/mp4", 128_000, itag = 140, isOriginal = true)
        val autoDub = InnerTubeParser.scoreFormat("audio/mp4", 256_000, itag = 141, isAutoDubbed = true, antiAutoDub = true)

        assertTrue("itag 141 should beat itag 774", itag141 > itag774)
        assertTrue("itag 774 should beat standard itag 140", itag774 > itag140)
        assertTrue("Original audio must decisively beat auto-dubbed track", itag140 > autoDub)
    }

    @Test
    fun `SponsorBlock prefix hashing, JSON parsing, and anti-loop skip selection work cleanly`() {
        val prefix = MupaSponsorBlockRepository.sha256Prefix4("dQw4w9WgXcQ")
        assertEquals(4, prefix.length)

        val sampleJson = """
            [
              {
                "videoID": "dQw4w9WgXcQ",
                "segments": [
                  {"UUID": "seg-1", "category": "music_offtopic", "segment": [0.0, 14.5]},
                  {"UUID": "seg-2", "category": "outro", "segment": [195.0, 212.0]}
                ]
              }
            ]
        """.trimIndent()
        val segments = MupaSponsorBlockRepository.parseSegmentsJson(sampleJson, "dQw4w9WgXcQ")
        assertEquals(2, segments.size)
        assertEquals(14_500L, segments[0].endMs)

        val hit = MupaSponsorBlockRepository.findActiveSkipSegment(segments, positionMs = 3_000L, alreadySkippedUuids = emptySet())
        assertNotNull(hit)
        assertEquals("seg-1", hit!!.uuid)

        val noLoop = MupaSponsorBlockRepository.findActiveSkipSegment(segments, positionMs = 3_000L, alreadySkippedUuids = setOf("seg-1"))
        assertNull(noLoop)
    }

    @Test
    fun `Apple Music SSR HTML extractor resolves both tall and square HLS animated artwork`() {
        val sampleHtml = """
            {"editorialVideo":{"motionDetailTall":{"video":"https:\/\/mvod.itunes.apple.com\/itunes-assets\/tall.m3u8"},"motionDetailSquare":{"video":"https:\/\/mvod.itunes.apple.com\/itunes-assets\/square.m3u8"}}}
        """.trimIndent()
        val urls = AppleMusicAnimatedArtworkRepository.extractMotionUrlsFromHtml(sampleHtml)
        assertNotNull(urls)
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/tall.m3u8", urls!!.tallHlsUrl)
        assertEquals("https://mvod.itunes.apple.com/itunes-assets/square.m3u8", urls.squareHlsUrl)
        assertEquals(urls.tallHlsUrl, urls.bestFor(isFullBleedPortrait = true))
        assertEquals(urls.squareHlsUrl, urls.bestFor(isFullBleedPortrait = false))
    }
}
