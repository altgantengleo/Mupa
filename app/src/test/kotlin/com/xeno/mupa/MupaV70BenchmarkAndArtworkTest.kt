package com.xeno.mupa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.artwork.MupaArtworkSelfHealer
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.playback.eq.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files
import kotlin.system.measureNanoTime

/**
 * Mupa v7.0.0 — Full-Spectrum Benchmark & Self-Healing Artwork Verification Suite:
 * 1. Stress benchmark 500 favorit & 2.500 riwayat putar (O(1) Favorites + 0ms Main-Thread Stats).
 * 2. Verifikasi deteksi path mati `/mupa_offline_covers/` & 4-tier Artwork Self-Healer helpers.
 * 3. Verifikasi `UserPlaylistStore` merge-upgrade artwork & atomic patching lintas repository.
 */
@RunWith(RobolectricTestRunner::class)
class MupaV70BenchmarkAndArtworkTest {

    @Test
    fun benchmark_favorites500_nonFavoriteLookupIsO1SubMillisecond() {
        val tmpDir = Files.createTempDirectory("mupa_v7_fav_bench").toFile()
        val storeFile = File(tmpDir, "mupa_favorites.json")
        val repo = FavoritesRepository(storeFile = storeFile, localLibraryRepository = null)

        val favorites500 = (1..500).map { i ->
            Track(
                id = "dz_${100_000 + i}",
                title = "Favorite Track Number $i (Official Audio)",
                artistName = "Artist Name $i",
                artworkUrl = "https://cdn-images.dzcdn.net/images/cover/fav_$i/500x500.jpg",
                sourceType = AudioSourceType.STREAMING,
            )
        }
        assertEquals(500, repo.addFavoritesBatch(favorites500))

        val nonFavProbe = Track(
            id = "dz_99999999",
            title = "Completely Unrelated Non-Favorite Song (Remix)",
            artistName = "Other Artist",
            sourceType = AudioSourceType.STREAMING,
        )
        val favProbe = favorites500[250]

        // Warm-up
        repeat(50) {
            assertFalse(repo.isTrackFavorited(nonFavProbe))
            assertTrue(repo.isTrackFavorited(favProbe))
        }

        val iterations = 1_000
        val elapsedNs = measureNanoTime {
            repeat(iterations) {
                assertFalse(repo.isTrackFavorited(nonFavProbe))
            }
        }
        val avgMicros = (elapsedNs.toDouble() / iterations) / 1_000.0
        println("[BENCH_V7] FavoritesRepository.isTrackFavorited(500 favs, miss): avg=${"%.2f".format(avgMicros)} us/call")
        assertTrue(
            "Expected O(1) lookup < 500 us/call on 500 favorites, got ${"%.2f".format(avgMicros)} us",
            avgMicros < 500.0,
        )
        tmpDir.deleteRecursively()
    }

    @Test
    fun benchmark_listeningStats2500Events_rapid30SkipsNonBlockingOnCallerThread() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ListeningStatsRepository(context)
        val now = System.currentTimeMillis()

        val heavyHistory = (0 until 2_500).map { idx ->
            BackupPlayEventRecord(
                trackId = "dz_${500_000 + (idx % 200)}",
                title = "Heavy History Song ${idx % 200}",
                artistName = "Heavy Artist ${idx % 50}",
                artworkUrl = if (idx % 10 == 0) {
                    "/data/user/0/com.xeno.mupa/files/mupa_offline_covers/dead_$idx.jpg"
                } else {
                    "https://cdn-images.dzcdn.net/images/cover/$idx/500x500.jpg"
                },
                startedAtMs = now - (2_500L - idx) * 60_000L,
                durationSec = 180,
            )
        }
        repo.restorePlayEventsFromBackup(heavyHistory, replaceExisting = true)

        val rapidTracks = (1..30).map { i ->
            Track(
                id = "yt_rapid_$i",
                title = "Rapid Skip Track $i",
                artistName = "Fast Artist $i",
                artworkUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            )
        }

        val callerNs = measureNanoTime {
            for (tr in rapidTracks) {
                repo.recordQuickSkip(tr)
                repo.addListenedSeconds(tr, 5)
                repo.recordTrackPlay(tr)
            }
        }
        val callerMs = callerNs / 1_000_000.0
        println("[BENCH_V7] ListeningStatsRepository(2500 events, 30 rapid skips x3 calls): callerMs=${"%.2f".format(callerMs)} ms")
        assertTrue(
            "Expected 90 rapid stats calls on 2,500-event account to stay non-blocking (< 80 ms on JVM/Robolectric), got ${"%.2f".format(callerMs)} ms",
            callerMs < 80.0,
        )

        // Verify atomic artwork patching heals dead /mupa_offline_covers/ entries in listening events
        val healedEvents = repo.updateTrackArtworks(
            mapOf("dz_500000" to "https://cdn-images.dzcdn.net/images/cover/healed/1000x1000.jpg"),
        )
        assertTrue("Expected dead listening event artworks for dz_500000 to be healed", healedEvents > 0)
    }

    @Test
    fun artworkSelfHealer_detectsDeadPrivatePathsAndParsesDeterministicSources() {
        val deadOfflineCover = "/data/user/0/com.xeno.mupa/files/mupa_offline_covers/c56efe655876820f9a7d6e863a0362c7306e5955.jpg"
        assertTrue(OfflineDownloadRepository.isPrivateOfflineCoverPath(deadOfflineCover))
        assertTrue(OfflineDownloadRepository.isLocalFilePathMissing(deadOfflineCover))
        assertTrue(MupaArtworkSelfHealer.isArtworkMissingOrDead(deadOfflineCover))
        assertTrue(MupaArtworkSelfHealer.isArtworkMissingOrDead(""))
        assertTrue(MupaArtworkSelfHealer.isArtworkMissingOrDead(null))

        assertFalse(MupaArtworkSelfHealer.isArtworkMissingOrDead("https://cdn-images.dzcdn.net/images/cover/abc/1000x1000.jpg"))
        assertFalse(MupaArtworkSelfHealer.isArtworkMissingOrDead("content://media/external/audio/albumart/42"))

        // Existing real local file must NOT be treated as missing
        val realFile = Files.createTempFile("mupa_live_cover", ".jpg").toFile()
        try {
            assertFalse(OfflineDownloadRepository.isLocalFilePathMissing(realFile.absolutePath))
            assertFalse(OfflineDownloadRepository.isLocalFilePathMissing("file://${realFile.absolutePath}"))
        } finally {
            realFile.delete()
        }

        // Deezer & YouTube deterministic extractors
        assertEquals("545599532", MupaArtworkSelfHealer.extractDeezerTrackId("dz_545599532"))
        assertNull(MupaArtworkSelfHealer.extractDeezerTrackId("ll9KIxC2ejs"))
        assertEquals(
            "https://i.ytimg.com/vi/ll9KIxC2ejs/hqdefault.jpg",
            MupaArtworkSelfHealer.buildDeterministicYouTubeArtworkUrl("ll9KIxC2ejs"),
        )
        assertNull(MupaArtworkSelfHealer.buildDeterministicYouTubeArtworkUrl("dz_545599532"))

        val sampleDeezerJson = """
            {
              "id": 545599532,
              "title": "Nandemonaiya - movie ver.",
              "album": {
                "cover_xl": "http://cdn-images.dzcdn.net/images/cover/yourname/1000x1000-000000-80-0-0.jpg",
                "cover_big": "https://cdn-images.dzcdn.net/images/cover/yourname/500x500.jpg"
              }
            }
        """.trimIndent()
        assertEquals(
            "https://cdn-images.dzcdn.net/images/cover/yourname/1000x1000-000000-80-0-0.jpg",
            MupaArtworkSelfHealer.parseDeezerCoverUrl(sampleDeezerJson),
        )
    }

    @Test
    fun userPlaylistStore_healsDeadOfflineBackupArtworkAndUpgradesOnReimport() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = UserPlaylistStore(context)

        val deadTrack = Track(
            id = "dz_545599532",
            title = "Nandemonaiya - movie ver.",
            artistName = "Radwimps",
            artworkUrl = "/data/user/0/com.xeno.mupa/files/mupa_offline_covers/c56efe655876820f9a7d6e863a0362c7306e5955.jpg",
            sourceType = AudioSourceType.STREAMING,
        )
        val liveTrack = Track(
            id = "dz_545599342",
            title = "Zenzenzense - movie ver.",
            artistName = "Radwimps",
            artworkUrl = "https://cdn-images.dzcdn.net/images/cover/existing/1000x1000.jpg",
            sourceType = AudioSourceType.STREAMING,
        )

        // 1. Impor awal dari cadangan lama dengan path cover lokal mati
        store.upsertImportedPlaylist(
            name = "Japan",
            tracks = listOf(deadTrack, liveTrack),
            source = AudioSourceType.LOCAL,
        )
        val before = store.playlists.value.first { it.name == "Japan" && it.sourceType == AudioSourceType.LOCAL }
        assertTrue(OfflineDownloadRepository.isLocalFilePathMissing(before.tracks.first { it.id == "dz_545599532" }.artworkUrl))

        // 2. Re-impor cadangan yang sudah diperbaiki wajib menimpa/upgrade artwork mati (tidak terbuang oleh distinctBy!)
        val repairedUrl = "https://cdn-images.dzcdn.net/images/cover/repaired_radwimps/1000x1000.jpg"
        store.upsertImportedPlaylist(
            name = "Japan",
            tracks = listOf(deadTrack.copy(artworkUrl = repairedUrl)),
            source = AudioSourceType.LOCAL,
        )
        val afterReimport = store.playlists.value.first { it.name == "Japan" && it.sourceType == AudioSourceType.LOCAL }
        assertEquals(repairedUrl, afterReimport.tracks.first { it.id == "dz_545599532" }.artworkUrl)

        // 3. Test atomic updateTrackArtworks pada lagu baru yang path-nya mati
        val deadTrack2 = Track(
            id = "dz_545599502",
            title = "Sparkle - movie ver.",
            artistName = "Radwimps",
            artworkUrl = "/data/user/0/com.xeno.mupa/files/mupa_offline_covers/dead2.jpg",
            sourceType = AudioSourceType.STREAMING,
        )
        store.addTrackToPlaylist(afterReimport.id, deadTrack2)
        val healedSlots = store.updateTrackArtworks(
            mapOf(
                "dz_545599502" to "https://cdn-images.dzcdn.net/images/cover/sparkle/1000x1000.jpg",
                "dz_545599342" to "https://should-not-overwrite-live.jpg",
            ),
        )
        assertEquals(1, healedSlots)
        val finalPl = store.playlists.value.first { it.id == afterReimport.id }
        assertEquals("https://cdn-images.dzcdn.net/images/cover/sparkle/1000x1000.jpg", finalPl.tracks.first { it.id == "dz_545599502" }.artworkUrl)
        assertEquals("https://cdn-images.dzcdn.net/images/cover/existing/1000x1000.jpg", finalPl.tracks.first { it.id == "dz_545599342" }.artworkUrl)

        // 4. Backup codec round-trip integrity check
        val exported = MupaBackupCodec.exportJson(
            preferences = UserPreferences(),
            eqPreset = EqPreset.FLAT,
            eqGainsDb = EqPreset.FLAT.gainsDb,
            playlists = listOf(finalPl),
        )
        val imported = MupaBackupCodec.importJson(exported).getOrThrow()
        assertEquals(1, imported.playlists.size)
        assertEquals(3, imported.playlists.first().tracks.size)
        assertTrue(imported.playlists.first().tracks.all { it.artworkUrl?.startsWith("https://") == true })
    }
}
