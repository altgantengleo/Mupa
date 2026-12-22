package com.xeno.mupa

import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.data.local.db.LyricsCacheDao
import com.xeno.mupa.data.local.db.LyricsCacheEntity
import com.xeno.mupa.data.lyrics.KugouAndJapanLyricsProvider
import com.xeno.mupa.data.lyrics.LrcLibLyricsProvider
import com.xeno.mupa.data.lyrics.LrcParser
import com.xeno.mupa.data.lyrics.LrcRedBetterLyricsProvider
import com.xeno.mupa.data.lyrics.LyricsDocument
import com.xeno.mupa.data.lyrics.LyricsPlusLyricsProvider
import com.xeno.mupa.data.lyrics.LyricsProvider
import com.xeno.mupa.data.lyrics.LyricsRepository
import com.xeno.mupa.data.lyrics.LyricsRequest
import com.xeno.mupa.data.lyrics.NetEaseLyricsProvider
import com.xeno.mupa.data.lyrics.SimpMusicLyricsProvider
import com.xeno.mupa.data.lyrics.TtmlLyricsParser
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV811StabilityAndLyricsTest {

    @Test
    fun providerPrioritiesRankAppleFirstAndDemoteSimpMusic() {
        val client = OkHttpClient()
        val lrcRed = LrcRedBetterLyricsProvider(client)
        val youLyPlus = LyricsPlusLyricsProvider(client)
        val netEase = NetEaseLyricsProvider(client)
        val simpMusic = SimpMusicLyricsProvider(client)
        val kugou = KugouAndJapanLyricsProvider(client)
        val lrcLib = LrcLibLyricsProvider(client)

        assertTrue(lrcRed.priority < youLyPlus.priority)
        assertTrue(youLyPlus.priority < netEase.priority)
        assertTrue(netEase.priority < simpMusic.priority)
        assertTrue(simpMusic.priority < kugou.priority)
        assertTrue(kugou.priority < lrcLib.priority)
    }

    @Test
    fun repositoryPrefersAppleOverSimpMusicAndUpgradesStaleSimpMusicCache() = runTest {
        val dao = FakeLyricsCacheDao()
        val req = LyricsRequest("ytm_abc12345678", "Stay", "The Kid LAROI", durationMs = 141_000L)
        val wordRaw = "[00:10.00]<00:10.00>I <00:10.30>do <00:10.60>the <00:10.90>same"
        val simpDoc = LyricsDocument(LrcParser.parse(wordRaw), wordRaw, true, SimpMusicLyricsProvider.PROVIDER_ID, "SimpMusic")
        val appleDoc = LyricsDocument(LrcParser.parse(wordRaw), wordRaw, true, LrcRedBetterLyricsProvider.PROVIDER_ID, "Apple Music · TTML")

        // Pre-seed stale SimpMusic WORD_SYNCED cache
        dao.upsert(
            LyricsCacheEntity(
                cacheKey = LyricsRepository.buildCacheKey(req),
                rawLrc = wordRaw,
                isSynced = true,
                providerId = SimpMusicLyricsProvider.PROVIDER_ID,
                isNegative = false,
                cachedAtEpochMs = 1_000L,
            ),
        )

        val emptyLocal = fakeProvider("local", "Lokal", 10) { Result.failure(StreamingError.Unavailable("none")) }
        val simpProv = fakeProvider(SimpMusicLyricsProvider.PROVIDER_ID, "SimpMusic", 26) { Result.success(simpDoc) }
        val appleProv = fakeProvider(LrcRedBetterLyricsProvider.PROVIDER_ID, "Apple Music · TTML", 12) { Result.success(appleDoc) }

        val repo = LyricsRepository(dao, emptyLocal, listOf(simpProv, appleProv)) { 2_000L }
        val updates = repo.observeLyricsResolution(req, forceRefresh = false).toList()
        val winner = updates.last().bestDocument
        assertNotNull(winner)
        assertEquals(LrcRedBetterLyricsProvider.PROVIDER_ID, winner!!.providerId)
        assertEquals("Apple Music · TTML", winner.providerLabel)
    }

    @Test
    fun lrclibRejectsSubstringTrapWrongArtistAndLooseTitleOnly() {
        val wrongSong = Json.parseToJsonElement(
            """{"trackName":"Love Story","artistName":"Taylor Swift","duration":235.0,"syncedLyrics":"[00:01.00]Romeo"}""",
        ).jsonObject
        val wrongArtist = Json.parseToJsonElement(
            """{"trackName":"Stay","artistName":"Rihanna","duration":141.0,"syncedLyrics":"[00:01.00]Round and around"}""",
        ).jsonObject
        val longDiff = Json.parseToJsonElement(
            """{"trackName":"Stay","artistName":"The Kid LAROI","duration":170.0,"syncedLyrics":"[00:01.00]Extended"}""",
        ).jsonObject

        // "Love" must NOT match "Love Story"
        assertNull(
            LrcLibLyricsProvider.selectBestCandidate(
                candidates = listOf(wrongSong),
                targetDurationMs = 235_000L,
                expectedTitle = "Love",
                expectedArtist = "Taylor Swift",
            ),
        )
        // Wrong artist with different duration (>3s) must NOT pass (here test 10s diff)
        assertNull(
            LrcLibLyricsProvider.selectBestCandidate(
                candidates = listOf(wrongArtist),
                targetDurationMs = 152_000L,
                expectedTitle = "Stay",
                expectedArtist = "The Kid LAROI",
            ),
        )
        // >18s duration mismatch must be rejected
        assertNull(
            LrcLibLyricsProvider.selectBestCandidate(
                candidates = listOf(longDiff),
                targetDurationMs = 141_000L,
                expectedTitle = "Stay",
                expectedArtist = "The Kid LAROI",
            ),
        )
        // Title-only fallback must require exact normalized title
        assertNull(
            LrcLibLyricsProvider.selectBestCandidate(
                candidates = listOf(wrongSong),
                targetDurationMs = 235_000L,
                expectedTitle = "Love",
                expectedArtist = "",
            ),
        )
    }

    @Test
    fun simpMusicRejectsWrongArtistWhenDurationDiffers() {
        val provider = SimpMusicLyricsProvider(OkHttpClient())
        val wrongArtist = Json.parseToJsonElement(
            """{"videoId":"xxxxxxxxxxx","songTitle":"Stay","artistName":"Rihanna","durationSeconds":148}""",
        ).jsonObject
        val picked = provider.selectBestCandidate(
            candidates = listOf(wrongArtist),
            cleanTitle = "Stay",
            cleanArtist = "The Kid LAROI",
            expectedDurationMs = 141_000L,
        )
        assertNull(picked)
    }

    @Test
    fun ttmlParserHandlesNaNAndBackupCodecHandlesNonFiniteEq() {
        assertNull(TtmlLyricsParser.parseTtmlTimeMs("NaNs"))
        assertNull(TtmlLyricsParser.parseTtmlTimeMs("Infinity"))

        val json = MupaBackupCodec.exportJson(
            preferences = UserPreferences(),
            eqPreset = EqPreset.FLAT,
            eqGainsDb = listOf(Float.NaN, Float.POSITIVE_INFINITY, -3.0f, 2.0f, Float.NEGATIVE_INFINITY),
        )
        val restored = MupaBackupCodec.importJson(json).getOrThrow()
        assertTrue(restored.eqGainsDb.all { it.isFinite() })
    }

    private fun fakeProvider(
        id: String,
        label: String,
        prio: Int,
        fn: suspend (LyricsRequest) -> Result<LyricsDocument>,
    ) = object : LyricsProvider {
        override val providerId = id
        override val providerLabel = label
        override val priority = prio
        override suspend fun fetch(request: LyricsRequest) = fn(request)
    }

    private class FakeLyricsCacheDao : LyricsCacheDao {
        private val map = LinkedHashMap<String, LyricsCacheEntity>()
        override suspend fun getByKey(cacheKey: String) = map[cacheKey]
        override suspend fun upsert(entry: LyricsCacheEntity) { map[entry.cacheKey] = entry }
        override suspend fun deleteOlderThan(cutoffMs: Long) {
            map.entries.removeIf { it.value.cachedAtEpochMs < cutoffMs }
        }
        override suspend fun count() = map.size
        override suspend fun deleteOldest(deleteCount: Int) {
            map.values.sortedBy { it.cachedAtEpochMs }.take(deleteCount).forEach { map.remove(it.cacheKey) }
        }
        override suspend fun deleteAll() { map.clear() }
    }
}
