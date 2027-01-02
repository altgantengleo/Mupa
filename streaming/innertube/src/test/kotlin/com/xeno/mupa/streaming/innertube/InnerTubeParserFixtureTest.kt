package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.streaming.api.AudioQualityPreference
import com.xeno.mupa.streaming.api.StreamingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeParserFixtureTest {

    @Test
    fun parsesPlayerAdaptiveFormatsAndPrioritizesStableAacOverOpus() {
        val fixture = """
            {
              "playabilityStatus": { "status": "OK" },
              "streamingData": {
                "expiresInSeconds": "21540",
                "adaptiveFormats": [
                  {
                    "itag": 140,
                    "url": "https://rr1.example.test/audio140",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 129000
                  },
                  {
                    "itag": 251,
                    "url": "https://rr1.example.test/audio251",
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 132000
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = InnerTubeParser.parsePlayerResponse(
            rawJson = fixture,
            quality = AudioQualityPreference.HIGH,
            nowEpochMs = 1_000_000L,
        ).getOrThrow()

        val stream = parsed.stream!!
        assertEquals("https://rr1.example.test/audio140", stream.url)
        assertEquals("audio/mp4", stream.mimeType)
        assertEquals(129, stream.bitrateKbps)
        assertEquals(1_000_000L + 21_540_000L, stream.expiresAtEpochMs)
    }

    @Test
    fun mapsBotCheckPlayabilityToTypedBotCheckError() {
        val fixture = """
            {
              "playabilityStatus": {
                "status": "LOGIN_REQUIRED",
                "reason": "Sign in to confirm you're not a bot"
              }
            }
        """.trimIndent()

        val result = InnerTubeParser.parsePlayerResponse(fixture)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is StreamingError.BotCheck)
    }

    @Test
    fun parsesSearchSongsFixtureTolerantlyWithoutCrashingOnExtraFields() {
        val fixture = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "dQw4w9WgXcQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Evaluasi" } ] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Hindia" }, { "text": " • " }, { "text": "3:34" } ] } } }
                                        ],
                                        "thumbnail": {
                                          "musicThumbnailRenderer": {
                                            "thumbnail": {
                                              "thumbnails": [ { "url": "https://img.example.test/cover.jpg" } ]
                                            }
                                          }
                                        }
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val tracks = InnerTubeParser.parseSearchTracks(fixture).getOrThrow()
        assertEquals(1, tracks.size)
        assertEquals("dQw4w9WgXcQ", tracks[0].id)
        assertEquals("Evaluasi", tracks[0].title)
        assertEquals("Hindia", tracks[0].artistName)
        assertEquals(214_000L, tracks[0].durationMs)
    }

    private fun listRow(videoId: String, title: String, vararg details: String): String {
        val runs = details.joinToString(""", {"text":" • "}, """) { """{"text":"$it"}""" }
        return """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$videoId"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[$runs]}}}]}}"""
    }

    /** Bentuk barisnya disalin dari jawaban YouTube Music dalam bahasa Inggris, Jepang, Korea, Mandarin, dan Hindi. */
    @Test
    fun podcastEpisodes_areNotSongs_inAnyLanguage() {
        val rows = listOf(
            listRow("_lg1MZt6Q-I", "The Bond Market Is Flipping Out", "Episode", "Sep 15, 2026", "The Daily"),
            listRow("zV-K9gK5dnQ", "川島明（MC：徳井義実）", "エピソード", "6 日前", "ポッドフリックス"),
            listRow("U0dhYpNKBvc", "인간 시대의 끝이 도래했다", "에피소드", "2025. 6. 8.", "침착맨의 둥지"),
            listRow("w5StLB5NhYM", "先不用急著變好", "分集", "6天前", "Chu"),
            listRow("HLMy1ZTCrhM", "4-Hour Astrology Podcast", "एपिसोड", "2 दिन पहले", "TRS"),
            listRow("kuLkAqOmJ3M", "daily feedback", "Song", "Arthur Lancaster"),
            listRow("G6GnF_J2z50", "Unit 1", "Track", "Michael Meyer"),
            listRow("dQw4w9WgXcQ", "First", "Episode", "First - Single", "3:34"),
        )
        val tracks = InnerTubeParser.parseSearchTracks("""{"contents":[${rows.joinToString(",")}]}""").getOrThrow()
        assertEquals(
            listOf("daily feedback" to "Arthur Lancaster", "Unit 1" to "Michael Meyer", "First" to "Episode"),
            tracks.map { it.title to it.artistName },
        )
    }

    @Test
    fun radioAlbumName_isReadAfterTheDot_evenWithSeveralArtists() {
        fun item(id: String, vararg runs: String) =
            """{"playlistPanelVideoRenderer":{"videoId":"$id","title":{"runs":[{"text":"Lagu"}]},"lengthText":{"runs":[{"text":"2:08"}]},
               "longBylineText":{"runs":[${runs.joinToString(",") { """{"text":"$it"}""" }}]}}}"""
        val rows = listOf(
            item("aaaaaaaaaa1", "elude", " & ", "Tonyrz", " • ", "ABNORMAL", " • ", "2024"),
            item("aaaaaaaaaa2", "Sia", " • ", "This Is Acting", " • ", "2016"),
            item("aaaaaaaaaa3", "elude", " & ", "Tonyrz"),
            item("aaaaaaaaaa4", "Sia", " • ", "12M views", " • ", "1M likes"),
            item("aaaaaaaaaa5", "elude", ", ", "Tonyrz", " & ", "DJ V12", " • ", "2024"),
        )
        val json = """{"continuationContents":{"playlistPanelContinuation":{"contents":[${rows.joinToString(",")}]}}}"""
        val tracks = InnerTubeParser.parseNextResponse(json).getOrThrow().tracks
        assertEquals(listOf("ABNORMAL", "This Is Acting", null, null, null), tracks.map { it.albumTitle })
        assertEquals(listOf("elude", "Sia", "elude", "Sia", "elude"), tracks.map { it.artistName })
    }

    @Test
    fun handlesMalformedJsonWithParseErrorInsteadOfCrash() {
        val result = InnerTubeParser.parseSearchTracks("{broken-json")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is StreamingError.ParseError)
    }

    @Test
    fun upscalesGoogleThumbnailUrlsToHdAndExtractsVisitorData() {
        val lowRes = "https://yt3.googleusercontent.com/abc123=w60-h60-p-l90-rj"
        val hd = InnerTubeParser.upscaleArtworkUrl(lowRes)
        assertEquals("https://yt3.googleusercontent.com/abc123=w544-h544-p-l90-rj", hd)

        val visitorJson = """{"responseContext":{"visitorData":"CgtVisitor12345"}}"""
        assertEquals("CgtVisitor12345", InnerTubeParser.extractVisitorData(visitorJson))
    }

    @Test
    fun prefersOfficialSongsOverBroadExceptUnmatchedOrExplicitVideoQueries() {
        val molAtv = com.xeno.mupa.core.model.Track(
            id = "MURua52_YPg",
            title = "My Ordinary Life",
            artistName = "The Living Tombstone",
            durationMs = 231_000L,
            sourceType = com.xeno.mupa.core.model.AudioSourceType.STREAMING,
        )
        val unrelated = com.xeno.mupa.core.model.Track(
            id = "xxxxxxxxxxx",
            title = "Random Song",
            artistName = "Unknown",
            durationMs = 200_000L,
            sourceType = com.xeno.mupa.core.model.AudioSourceType.STREAMING,
        )
        assertTrue(InnerTubeProvider.shouldPreferSongsOverBroad("my ordinary life", listOf(molAtv)))
        assertTrue(InnerTubeProvider.shouldPreferSongsOverBroad("my ordinary life the living tombstone", listOf(molAtv)))
        // OST/anime query missing from ATV shelf keeps broad Top Result at #0 (v6.3.8 rescue intact)
        org.junit.Assert.assertFalse(InnerTubeProvider.shouldPreferSongsOverBroad("amu to imu no uta", listOf(unrelated)))
        // Explicit MV/slowed/lyric queries keep broad results first
        org.junit.Assert.assertFalse(InnerTubeProvider.shouldPreferSongsOverBroad("my ordinary life mv", listOf(molAtv)))
        org.junit.Assert.assertFalse(InnerTubeProvider.shouldPreferSongsOverBroad("my ordinary life slowed", listOf(molAtv)))
    }
}
