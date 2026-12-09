package com.xeno.mupa.v50

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.LyricsWord
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.local.db.LyricsCacheEntity
import com.xeno.mupa.data.lyrics.LyricsDocument
import com.xeno.mupa.data.lyrics.LyricsProvider
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.data.lyrics.LyricsSyncQuality
import com.xeno.mupa.data.lyrics.OfflineLyricsStore
import com.xeno.mupa.data.lyrics.syncQuality
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MupaV50OfflineTest {

    private class FakeCacheDao : LyricsCacheDao {
        private val map = LinkedHashMap<String, LyricsCacheEntity>()
        override suspend fun getByKey(cacheKey: String): LyricsCacheEntity? = map[cacheKey]
        override suspend fun upsert(entry: LyricsCacheEntity) { map[entry.cacheKey] = entry }
        override suspend fun deleteOlderThan(cutoffMs: Long) { map.entries.removeIf { it.value.cachedAtEpochMs < cutoffMs } }
        override suspend fun count(): Int = map.size
        override suspend fun deleteOldest(deleteCount: Int) {}
        override suspend fun deleteAll() { map.clear() }
    }

    @Test
    fun offlineLyricsStorePersistsWordSyncedLyricsPermanentlyAndDeletesCleanly() {
        val tempRoot = Files.createTempDirectory("mupa_v50_lyrics_test").toFile()
        try {
            val dir = File(tempRoot, "lyrics")
            val meta = File(tempRoot, "meta.json")
            val store = OfflineLyricsStore(dir, meta)

            val doc = LyricsDocument(
                lines = listOf(
                    LyricsLine(
                        timestampMs = 1_000L,
                        text = "Hello world",
                        wordTimings = listOf(
                            LyricsWord(1_000L, 1_500L, "Hello"),
                            LyricsWord(1_550L, 2_100L, "world"),
                        ),
                    ),
                ),
                rawText = "[00:01.00] <00:01.00>Hello <00:01.55>world",
                isSynced = true,
                providerId = "youlyplus",
                providerLabel = "YouLyPlus",
            )

            store.save("trk_1", doc)
            assertTrue(store.hasLyrics("trk_1"))
            assertTrue("trk_1" in store.offlineLyricsTrackIds.value)

            // Re-open fresh instance to verify persistence across process restarts
            val reopened = OfflineLyricsStore(dir, meta)
            val loaded = reopened.read("trk_1")
            assertNotNull(loaded)
            assertEquals(1, loaded!!.lines.size)
            assertTrue(loaded.isSynced)
            assertEquals(LyricsSyncQuality.WORD_SYNCED, loaded.syncQuality())
            assertTrue(loaded.providerLabel.startsWith("Offline"))

            reopened.delete("trk_1")
            assertFalse(reopened.hasLyrics("trk_1"))
            assertNull(reopened.read("trk_1"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun lyricsRepositoryServesPermanentOfflineLyricsFirstWithoutTouchingNetwork() = runBlocking {
        val tempRoot = Files.createTempDirectory("mupa_v50_repo_test").toFile()
        try {
            val store = OfflineLyricsStore(File(tempRoot, "lyrics"), File(tempRoot, "meta.json"))
            val savedDoc = LyricsDocument(
                lines = listOf(LyricsLine(timestampMs = 5_000L, text = "Offline chorus")),
                rawText = "[00:05.00] Offline chorus",
                isSynced = true,
                providerId = "lrclib",
                providerLabel = "LRCLIB",
            )
            store.save("song_offline_99", savedDoc)

            var networkCalled = false
            val failingProvider = object : LyricsProvider {
                override val providerId: String = "net"
                override val providerLabel: String = "Net"
                override val priority: Int = 20
                override suspend fun fetch(request: LyricsRequest): Result<LyricsDocument> {
                    networkCalled = true
                    return Result.failure(StreamingError.Network("Airplane mode"))
                }
            }

            val repo = LyricsRepository(
                cacheDao = FakeCacheDao(),
                localProvider = failingProvider,
                externalProviders = listOf(failingProvider),
                offlineLyricsStore = store,
            )

            val res = repo.getLyrics(
                LyricsRequest(
                    trackId = "song_offline_99",
                    title = "Some Track",
                    artistName = "Some Artist",
                    durationMs = 180_000L,
                    sourceType = AudioSourceType.STREAMING,
                ),
            )
            assertTrue(res.isSuccess)
            assertFalse("Network must not be called when permanent offline lyrics exist", networkCalled)
            assertEquals("Offline chorus", res.getOrThrow().lines.first().text)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun offlineArtistGroupingSplitsCollaborationsAndComputesOriginAndLyricsCounts() {
        val tracks = listOf(
            Track(id = "dl_1", title = "Song A", artistName = "Coldplay, Rihanna", sourceType = AudioSourceType.STREAMING),
            Track(id = "loc_1", title = "Song B", artistName = "Coldplay", sourceType = AudioSourceType.LOCAL),
            Track(id = "loc_2", title = "Song C", artistName = "Unknown Artist", sourceType = AudioSourceType.LOCAL),
        )
        val buckets = OfflineArtistGrouping.groupArtists(
            tracks = tracks,
            downloadedTrackIds = setOf("dl_1"),
            offlineLyricsTrackIds = setOf("dl_1", "loc_1"),
            trackSizes = mapOf("dl_1" to 4_000_000L),
        )

        assertEquals(2, buckets.size)
        val coldplay = buckets.first { it.artist.name == "Coldplay" }
        assertEquals(2, coldplay.tracks.size)
        assertEquals(1, coldplay.downloadedCount)
        assertEquals(1, coldplay.localFolderCount)
        assertEquals(2, coldplay.lyricsCount)
        assertEquals("Unduhan · Folder", coldplay.sourceBadge)
        assertEquals(4_000_000L, coldplay.totalBytes)

        val rihanna = buckets.first { it.artist.name == "Rihanna" }
        assertEquals(1, rihanna.tracks.size)
        assertEquals("Unduhan", rihanna.sourceBadge)
    }

    @Test
    fun extractContentLengthFromUrlParsesClenWithoutExtraRoundTrip() {
        val url = "https://rr3---sn-abc.googlevideo.com/videoplayback?expire=1700&clen=3456789&mime=audio%2Fmp4"
        assertEquals(3_456_789L, OfflineDownloadRepository.extractContentLengthFromUrl(url))
        assertNull(OfflineDownloadRepository.extractContentLengthFromUrl("https://cdn.example.com/song.m4a"))
    }
}
