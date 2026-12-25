package com.xeno.mupa

import com.xeno.mupa.data.spotify.MupaSpotifyPersonalRepository
import com.xeno.mupa.streaming.aggregator.providers.SpotifyCatalogProvider
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MupaV59SpotifyProTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @After
    fun tearDown() {
        SpotifyAuthConfig.clearSession()
    }

    @Test
    fun spotifyAuthConfigLifecycleAndExpiration() {
        SpotifyAuthConfig.clearSession()
        assertFalse(SpotifyAuthConfig.hasActiveToken())
        assertFalse(SpotifyAuthConfig.hasSavedSession())

        SpotifyAuthConfig.updateSession(
            bearer = "Bearer BQ_FAKE_VALID_TOKEN_1234567890_ABCDEF",
            clientToken = "CT_123",
            accountName = "Ponsky",
        )
        assertTrue(SpotifyAuthConfig.hasActiveToken())
        assertEquals("BQ_FAKE_VALID_TOKEN_1234567890_ABCDEF", SpotifyAuthConfig.activeBearerToken())
        assertEquals("Ponsky", SpotifyAuthConfig.activeAccountName())

        var expiredCalled = false
        SpotifyAuthConfig.onTokenExpiredCallback = { expiredCalled = true }
        SpotifyAuthConfig.markTokenExpired()
        assertTrue(expiredCalled)
        assertFalse(SpotifyAuthConfig.hasActiveToken())
        assertTrue(SpotifyAuthConfig.hasSavedSession())
    }

    @Test
    fun spotifyCatalogProviderSkipsInZeroMsWhenSignedOutAndParsesCleanJson() = runTest {
        SpotifyAuthConfig.clearSession()
        val provider = SpotifyCatalogProvider(OkHttpClient())

        // Saat belum login, harus langsung return kosong tanpa error
        val empty = provider.searchTracks("blue", 10)
        assertTrue(empty.isSuccess)
        assertTrue(empty.getOrNull().orEmpty().isEmpty())

        // Uji parsing JSON Spotify tracks, artists, & albums
        val tracksJson = json.parseToJsonElement(
            """
            [
              {
                "id": "track123",
                "name": "blue",
                "duration_ms": 214000,
                "artists": [{"name": "yung kai"}],
                "album": {
                  "name": "blue",
                  "images": [{"width": 640, "url": "https://i.scdn.co/image/640"}]
                }
              }
            ]
            """.trimIndent(),
        ).jsonArray
        val tracks = provider.parseTracksArray(tracksJson)
        assertEquals(1, tracks.size)
        assertEquals("sp_track123", tracks[0].id)
        assertEquals("blue", tracks[0].title)
        assertEquals("yung kai", tracks[0].artistName)
        assertEquals(214_000L, tracks[0].durationMs)
        assertEquals("https://i.scdn.co/image/640", tracks[0].artworkUrl)

        val artistsJson = json.parseToJsonElement(
            """
            [
              {
                "id": "art99",
                "name": "yung kai",
                "followers": {"total": 500000},
                "images": [{"width": 640, "url": "https://i.scdn.co/image/art"}]
              }
            ]
            """.trimIndent(),
        ).jsonArray
        val artists = provider.parseArtistsArray(artistsJson)
        assertEquals(1, artists.size)
        assertEquals("sp_art_art99", artists[0].id)
        assertEquals("yung kai", artists[0].name)
    }

    @Test
    fun spotifyPersonalRepositoryParsesRecentlyPlayedAndTopTracks() {
        val dir = Files.createTempDirectory("mupa_sp_personal_test").toFile()
        try {
            val repo = MupaSpotifyPersonalRepository(
                cacheFile = File(dir, "cache.json"),
                baseHttpClient = OkHttpClient(),
            )
            val recentRoot = json.parseToJsonElement(
                """
                {
                  "items": [
                    {
                      "track": {
                        "id": "r1",
                        "name": "blue",
                        "duration_ms": 214000,
                        "artists": [{"name": "yung kai"}],
                        "album": {"name": "blue", "images": [{"width": 640, "url": "https://i.scdn.co/image/1"}]}
                      }
                    },
                    {
                      "track": {
                        "id": "r1",
                        "name": "blue",
                        "duration_ms": 214000,
                        "artists": [{"name": "yung kai"}],
                        "album": {"name": "blue", "images": [{"width": 640, "url": "https://i.scdn.co/image/1"}]}
                      }
                    }
                  ]
                }
                """.trimIndent(),
            ).jsonObject
            val recent = repo.parseRecentlyPlayed(recentRoot)
            assertEquals(1, recent.size) // Deduplikasi otomatis
            assertEquals("sp_r1", recent[0].id)
            assertTrue(
                "Dedicated refreshHttpClient must use longer timeouts than 2.5s Home card client",
                repo.refreshHttpClient.callTimeoutMillis >= 10_000 &&
                    repo.refreshHttpClient.connectTimeoutMillis >= 8_000 &&
                    repo.httpClient.callTimeoutMillis == 2_500,
            )
        } finally {
            dir.deleteRecursively()
        }
    }
}
