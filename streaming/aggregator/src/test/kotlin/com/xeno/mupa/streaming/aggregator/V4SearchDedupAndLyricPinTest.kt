package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.domain.ResolvedStream
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.StreamingAudioProvider
import com.xeno.mupa.streaming.api.StreamingError
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V4SearchDedupAndLyricPinTest {

    private fun track(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = 240_000L,
        sourceType = AudioSourceType.STREAMING,
    )

    @Test
    fun canonicalKeyDeduplicatesCollaborationsTopicsAndDiacritics() {
        val dz = track("dz_1", "Die With A Smile", "Lady Gaga")
        val it = track("it_1", "Die With A Smile (feat. Bruno Mars)", "Lady Gaga & Bruno Mars")
        val ytm = track("abc12345678", "Die With A Smile", "Lady Gaga, Bruno Mars")

        val k1 = SmartQueueFilter.canonicalTrackKey(dz, preserveOfficialVariants = true)
        val k2 = SmartQueueFilter.canonicalTrackKey(it, preserveOfficialVariants = true)
        val k3 = SmartQueueFilter.canonicalTrackKey(ytm, preserveOfficialVariants = true)
        assertEquals(k1, k2)
        assertEquals(k1, k3)

        val coldplayClean = track("dz_2", "Viva La Vida", "Coldplay")
        val coldplayTopic = track("xyz12345678", "Viva La Vida (Official Video)", "Coldplay - Topic")
        assertEquals(
            SmartQueueFilter.canonicalTrackKey(coldplayClean, preserveOfficialVariants = true),
            SmartQueueFilter.canonicalTrackKey(coldplayTopic, preserveOfficialVariants = true),
        )

        val accented = track("dz_3", "Déjà Vu", "Olivia Rodrigo")
        val plain = track("it_3", "Deja Vu", "Olivia Rodrigo")
        assertEquals(
            SmartQueueFilter.canonicalTrackKey(accented, preserveOfficialVariants = true),
            SmartQueueFilter.canonicalTrackKey(plain, preserveOfficialVariants = true),
        )
    }

    @Test
    fun canonicalKeyPreservesOfficialMusicVariantsInSearch() {
        val original = track("dz_10", "MONTAGEM XONADA", "MXZI")
        val slowed = track("dz_11", "MONTAGEM XONADA (Slowed)", "MXZI")
        val inst = track("dz_12", "Hero (Inst.)", "Mili")
        val vocal = track("dz_13", "Hero", "Mili")

        assertNotEquals(
            SmartQueueFilter.canonicalTrackKey(original, preserveOfficialVariants = true),
            SmartQueueFilter.canonicalTrackKey(slowed, preserveOfficialVariants = true),
        )
        assertNotEquals(
            SmartQueueFilter.canonicalTrackKey(inst, preserveOfficialVariants = true),
            SmartQueueFilter.canonicalTrackKey(vocal, preserveOfficialVariants = true),
        )
    }

    @Test
    fun unavailableSingleTrackDoesNotTripProviderCircuitBreaker() = runBlocking {
        var calls = 0
        val primary = object : StreamingAudioProvider {
            override val providerId: String = "primary_test"
            override val priority: Int = 10
            override val supportsDirectTrackId: Boolean = true
            override suspend fun resolveAudio(request: StreamLookupRequest): Result<ResolvedStream> {
                calls += 1
                return if (request.trackId == "missing") {
                    Result.failure(StreamingError.Unavailable("Lagu tidak tersedia"))
                } else {
                    Result.success(ResolvedStream(url = "https://example.com/ok.m4a", mimeType = "audio/mp4"))
                }
            }
        }
        val registry = ProviderRegistry(providers = listOf(primary), hedgeDelayMs = 0L)
        repeat(5) {
            registry.resolve(StreamLookupRequest("missing", "Missing Song", "Artist"))
        }
        val ok = registry.resolve(StreamLookupRequest("valid", "Valid Song", "Artist"))
        assertTrue(ok.isSuccess)
        assertEquals(6, calls)
    }

    @Test
    fun nicheExactMatchOutranksViralPartialMatchAndSupportsUnicodeQueries() {
        val agg = MultiProviderCatalogAggregator(providers = emptyList())
        val nicheExact = track("yt_niche_1", "Starlight", "Nora")
        val viralPartial = track("dz_viral_1", "Starlight", "Muse")
        com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider.recordTrackPopularityRankForTest(
            viralPartial.id,
            950_000,
        )

        val nicheScore = agg.relevanceScoreForTest(nicheExact, "starlight nora")
        val viralScore = agg.relevanceScoreForTest(viralPartial, "starlight nora")
        assertTrue(
            "Lagu niche exact ($nicheScore) wajib mengalahkan lagu viral partial ($viralScore)",
            nicheScore > viralScore,
        )

        val jpTrack = track("x8VYWazR5mE", "夜に駆ける", "YOASOBI")
        val krTrack = track("kr_bam", "밤양갱", "BIBI")
        assertTrue("Query Jepang wajib ter-score", agg.textRelevanceScore(jpTrack, "夜に駆ける") >= 300)
        assertTrue("Query Korea wajib ter-score", agg.textRelevanceScore(krTrack, "밤양갱") >= 300)
    }
}
