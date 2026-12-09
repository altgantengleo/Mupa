package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class MonochromeLosslessProviderTest {

    @After
    fun tearDown() {
        MupaHyperEngineConfig.losslessFlacEnabled = false
        MupaHyperEngineConfig.losslessWifiOnly = true
        MupaHyperEngineConfig.isCurrentlyOnMeteredCellular = false
        MupaHyperEngineConfig.isDataSaverEnabled = false
        MupaHyperEngineConfig.losslessServerUrl = ""
    }

    @Test
    fun parsesHiFiSearchAndBase64ManifestUrl() {
        val provider = MonochromeLosslessProvider(OkHttpClient())
        val searchJson = """
            {
              "data": {
                "items": [
                  {
                    "id": 5211432,
                    "title": "Jatuh Suka",
                    "duration": 236,
                    "artist": { "name": "Tulus" }
                  }
                ]
              }
            }
        """.trimIndent()
        val parsed = provider.parseHiFiSearchTracks(searchJson)
        assertEquals(1, parsed.size)
        assertEquals("5211432", parsed[0].id)
        assertEquals("Jatuh Suka", parsed[0].title)
        assertEquals("Tulus", parsed[0].artistName)
        assertEquals(236_000L, parsed[0].durationMs)

        val manifestPayload = """{"mimeType":"audio/flac","urls":["https://cdn.example.com/audio/5211432.flac"]}"""
        val b64 = Base64.getEncoder().encodeToString(manifestPayload.toByteArray(StandardCharsets.UTF_8))
        val trackJson = """{"data":{"manifest":"$b64"}}"""
        val extracted = provider.extractHiFiStreamUrl(trackJson)
        assertEquals("https://cdn.example.com/audio/5211432.flac", extracted)
    }

    @Test
    fun parsesMonochromeRestSearchTracks() {
        val provider = MonochromeLosslessProvider(OkHttpClient())
        val json = """
            {
              "tracks": [
                {
                  "id": "166150306084560896",
                  "trackId": "166150306084560896",
                  "title": "Jatuh Suka",
                  "artistNames": ["Tulus"],
                  "duration": 236
                }
              ]
            }
        """.trimIndent()
        val tracks = provider.parseMonochromeSearchTracks(json)
        assertEquals(1, tracks.size)
        assertEquals("166150306084560896", tracks[0].id)
        assertEquals("Tulus", tracks[0].artistName)
        assertEquals(236_000L, tracks[0].durationMs)
    }

    @Test
    fun registrySkipsMonochromeWhenOffAndFallsBackWhenOnAndFailing() = runTest {
        var monochromeCalls = 0
        val fakeMonochrome = object : StreamingAudioProvider {
            override val providerId = MonochromeLosslessProvider.PROVIDER_ID
            override val priority = 1
            override val supportsDirectTrackId = false
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                monochromeCalls += 1
                return Result.failure(StreamingError.Unavailable("Offline"))
            }
        }
        val fakeInnerTube = object : StreamingAudioProvider {
            override val providerId = "innertube"
            override val priority = 10
            override val supportsDirectTrackId = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                return Result.success(ResolvedStream(url = "https://yt.example/stream.m4a", mimeType = "audio/mp4"))
            }
        }
        val registry = ProviderRegistry(listOf(fakeMonochrome, fakeInnerTube), hedgeDelayMs = 0L)
        val req = StreamLookupRequest("abc12345678", "Jatuh Suka", "Tulus", 236_000L)

        // OFF -> 0 calls to monochrome
        MupaHyperEngineConfig.losslessFlacEnabled = false
        val offRes = registry.resolve(req)
        assertTrue(offRes.isSuccess)
        assertEquals("innertube", offRes.getOrNull()?.providerId)
        assertEquals(0, monochromeCalls)

        // ON -> calls monochrome once, fails fast, immediately falls back to innertube
        MupaHyperEngineConfig.losslessFlacEnabled = true
        val onRes = registry.resolve(req)
        assertTrue(onRes.isSuccess)
        assertNotNull(onRes.getOrNull())
        assertEquals("innertube", onRes.getOrNull()?.providerId)
        assertEquals(1, monochromeCalls)
    }
}
