package com.xeno.mupa

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.local.db.LyricsCacheEntity
import com.xeno.mupa.data.lyrics.LrcLibLyricsProvider
import com.xeno.mupa.data.lyrics.LrcParser
import com.xeno.mupa.data.lyrics.LyricsDocument
import com.xeno.mupa.data.lyrics.LyricsProvider
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.data.lyrics.MupaLyricsAutoSyncEngine
import com.xeno.mupa.data.lyrics.OfflineLyricsStore
import com.xeno.mupa.data.lyrics.TtmlLyricsParser
import com.xeno.mupa.playback.MupaAudioEnergyBridge
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MupaV722LyricsBugsFixTest {

    @Test
    fun enhancedLrcPreservesLeadingWordBeforeFirstInlineTag() {
        val parsed = LrcParser.parseDetailed("[00:10.00]Hello <00:10.50>world <00:11.00>again")
        assertTrue(parsed.isSynced)
        assertEquals(1, parsed.lines.size)
        assertEquals("Hello world again", parsed.lines[0].text)
        assertEquals(3, parsed.lines[0].wordTimings.size)
        assertEquals("Hello", parsed.lines[0].wordTimings[0].text)
        assertEquals(10_000L, parsed.lines[0].wordTimings[0].startMs)
        assertEquals("world", parsed.lines[0].wordTimings[1].text)
    }

    @Test
    fun ttmlNestedBackgroundSpansDoNotTruncate() {
        val ttml = """
            <tt xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body><div>
                <p begin="00:05.000" end="00:09.000">
                  <span begin="00:05.000" end="00:06.000">Lead</span>
                  <span ttm:role="x-bg">
                    <span begin="00:06.100" end="00:06.800">yeah</span>
                    <span begin="00:06.900" end="00:07.800">oh</span>
                  </span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()
        val parsed = TtmlLyricsParser.parse(ttml)
        assertTrue(parsed.isSynced)
        val lead = parsed.lines.first { !it.isBackgroundVocal }
        val bg = parsed.lines.first { it.isBackgroundVocal }
        assertEquals("Lead", lead.text)
        assertEquals("yeah oh", bg.text)
        assertEquals(2, bg.wordTimings.size)
    }

    @Test
    fun lrclibTitleOnlyRejectsLargeDurationMismatch() {
        val json = Json { ignoreUnknownKeys = true }
        val wrongSlowed = json.parseToJsonElement(
            """{"trackName":"Stay","artistName":"Other Artist","duration":265,"syncedLyrics":"[00:01.00]Wrong version"}""",
        ).jsonObject
        val result = LrcLibLyricsProvider.selectBestCandidate(
            candidates = listOf(wrongSlowed),
            targetDurationMs = 231_000L,
            expectedTitle = "Stay",
            expectedArtist = "",
        )
        assertNull("Title-only fallback must reject >12s duration mismatch", result)
    }

    @Test
    fun offlineLyricsStoreValidatesLinesHashAndDeletesAllTranslationLangs() {
        val dir = createTempDirectory("mupa_offline_lyrics_test").toFile()
        try {
            val store = OfflineLyricsStore(
                lyricsDir = File(dir, "lyrics"),
                metaIndexFile = File(dir, "meta.json"),
            )
            val linesV1 = listOf(
                LyricsLine(1_000L, 3_000L, "First verse line"),
                LyricsLine(4_000L, 6_000L, "Second verse line"),
            )
            val linesV2SameCount = listOf(
                LyricsLine(1_000L, 3_000L, "Different song line A"),
                LyricsLine(4_000L, 6_000L, "Different song line B"),
            )
            val docV1 = LyricsDocument(linesV1, "[00:01.00]First verse line\n[00:04.00]Second verse line", true, "lrclib", "LRCLIB")
            store.save("t1", docV1)
            store.saveTranslation("t1", linesV1, "id", listOf("Baris satu", "Baris dua"))
            store.saveTranslation("t1", linesV1, "en", listOf("Line one", "Line two"))
            store.saveRomaji("t1", linesV1, listOf("rom1", "rom2"))

            // Same hash works
            assertEquals(listOf("Baris satu", "Baris dua"), store.readTranslation("t1", 2, "id"))
            // Different hash with same line count MUST be rejected
            val badHash = OfflineLyricsStore.computeLinesHash(linesV2SameCount)
            assertNull(store.readTranslation("t1", 2, "id", expectedLinesHash = badHash))
            assertNull(store.readRomaji("t1", 2, expectedLinesHash = badHash))

            // Delete removes ALL language files including .tr_en.json
            store.delete("t1")
            assertFalse(store.hasTranslation("t1", "id"))
            assertFalse(store.hasTranslation("t1", "en"))
            assertFalse(store.hasRomaji("t1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun repositoryForceRefreshAndManualImportUpdateOfflineStore() = runTest {
        val dir = createTempDirectory("mupa_repo_offline_test").toFile()
        try {
            val store = OfflineLyricsStore(File(dir, "lyrics"), File(dir, "meta.json"))
            val dao = FakeLyricsCacheDao()
            val req = LyricsRequest("mol_1", "My Ordinary Life", "The Living Tombstone", durationMs = 231_000L)
            val oldDoc = LyricsDocument(
                lines = LrcParser.parse("[00:01.00]Old bad lyric"),
                rawText = "[00:01.00]Old bad lyric",
                isSynced = true,
                providerId = "lrclib",
                providerLabel = "LRCLIB",
            )
            store.save(req.trackId, oldDoc)

            val freshDoc = LyricsDocument(
                lines = LrcParser.parse("[00:01.00]Fresh synced lyric"),
                rawText = "[00:01.00]Fresh synced lyric",
                isSynced = true,
                providerId = "youlyplus",
                providerLabel = "YouLyPlus",
            )
            val emptyLocal = object : LyricsProvider {
                override val providerId = "local"
                override val providerLabel = "Lokal"
                override val priority = 10
                override suspend fun fetch(request: LyricsRequest) = Result.failure<LyricsDocument>(StreamingError.Unavailable("none"))
            }
            val freshExternal = object : LyricsProvider {
                override val providerId = "youlyplus"
                override val providerLabel = "YouLyPlus"
                override val priority = 15
                override suspend fun fetch(request: LyricsRequest) = Result.success(freshDoc)
            }
            val repo = LyricsRepository(dao, emptyLocal, listOf(freshExternal), offlineLyricsStore = store)

            // forceRefresh MUST update offlineLyricsStore
            repo.observeLyricsResolution(req, forceRefresh = true).toList()
            assertEquals("Fresh synced lyric", store.read(req.trackId)?.lines?.firstOrNull()?.text)

            // importManualLyrics MUST update offlineLyricsStore
            val imp = repo.importManualLyrics(req, "[00:02.00]Imported custom line", "custom.lrc")
            assertTrue(imp.isSuccess)
            assertEquals("Imported custom line", store.read(req.trackId)?.lines?.firstOrNull()?.text)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun autoSyncMergesOverlappingDuetIntervalsAndFixesFlatAudioConfidence() {
        val duetLines = listOf(
            LyricsLine(timestampMs = 1_000L, endTimestampMs = 6_000L, text = "Lead long line"),
            LyricsLine(timestampMs = 2_000L, endTimestampMs = 3_000L, text = "Bg short echo"),
            LyricsLine(timestampMs = 8_000L, endTimestampMs = 11_000L, text = "Next chorus"),
        )
        // Flat silence must NOT report confidence 1.0f
        val flatSamples = (0..100).map { i ->
            MupaAudioEnergyBridge.TrackEnergySample(trackPositionMs = i * 100L, vocalRms = 0.05f, fullRms = 0.05f)
        }
        val flatRes = MupaLyricsAutoSyncEngine.estimateOptimalOffset(flatSamples, duetLines, currentOffsetMs = 0L)
        assertFalse(flatRes.changed)
        assertTrue("Flat audio confidence should be low, got ${flatRes.confidence}", flatRes.confidence <= 0.1f)

        // Check overlapping duet vocal energy at 4500ms (inside outer 1000..6000, outside inner 2000..3000)
        val shiftedSamples = (0..120).map { i ->
            val pos = i * 100L
            val shifted = pos + 1_000L
            val singing = (shifted in 1_000L..6_000L) || (shifted in 8_000L..11_000L)
            MupaAudioEnergyBridge.TrackEnergySample(pos, if (singing) 0.5f else 0.02f, 0.5f)
        }
        val res = MupaLyricsAutoSyncEngine.estimateOptimalOffset(shiftedSamples, duetLines, currentOffsetMs = 0L)
        assertNotNull(res)
        assertTrue("Expected positive shift detection on overlapping duet lines, got $res", res.changed && res.offsetMs in 700L..1_300L)
    }

    private class FakeLyricsCacheDao : LyricsCacheDao {
        private val map = LinkedHashMap<String, LyricsCacheEntity>()
        override suspend fun getByKey(cacheKey: String): LyricsCacheEntity? = map[cacheKey]
        override suspend fun upsert(entry: LyricsCacheEntity) { map[entry.cacheKey] = entry }
        override suspend fun deleteOlderThan(cutoffMs: Long) {
            map.entries.removeAll { it.value.cachedAtEpochMs < cutoffMs }
        }
        override suspend fun count(): Int = map.size
        override suspend fun deleteOldest(deleteCount: Int) {
            map.values.sortedBy { it.cachedAtEpochMs }.take(deleteCount).forEach { map.remove(it.cacheKey) }
        }
        override suspend fun deleteAll() { map.clear() }
    }
}
