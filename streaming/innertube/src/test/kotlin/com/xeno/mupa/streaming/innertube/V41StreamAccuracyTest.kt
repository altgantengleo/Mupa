package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.StreamLookupRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V41StreamAccuracyTest {

    private fun track(id: String, title: String, artist: String, durMs: Long) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = durMs,
        sourceType = AudioSourceType.STREAMING,
    )

    @Test
    fun parsesBothColonAndIndonesianDotDurationFormats() {
        assertEquals(259_000L, InnerTubeParser.parseDurationTokenMs("4:19"))
        assertEquals(259_000L, InnerTubeParser.parseDurationTokenMs("4.19"))
        assertEquals(3_750_000L, InnerTubeParser.parseDurationTokenMs("1.02.30"))
        assertEquals(197_000L, InnerTubeParser.parseDurationTokenMs("3.17"))
    }

    @Test
    fun strictMatcherRejectsWrongArtistAndCoversForHymnForTheWeekend() {
        val req = StreamLookupRequest(
            trackId = "dz_114811546",
            title = "Hymn for the Weekend",
            artistName = "Coldplay",
            durationMs = 258_000L,
        )
        val candidates = listOf(
            track("V-Nq5qAP23A", "Hymn For The Weekend (Deep House)", "lowren", 220_000L),
            track("kMs4SRcwL00", "Hymn for the Weekend", "Cj Borika", 197_000L),
            track("1edEmbLIrko", "Hymn For The Weekend", "Release - Topic", 258_000L),
            track("0AoSvpPGy84", "Hymn for the Weekend (Arabic Version)", "YAD Oud", 91_000L),
            track("H3Kzh6RrnMc", "Hymn for the Weekend", "Coldplay", 259_000L),
        )
        val ranked = InnerTubeProvider.pickRankedStrictMatches(req, candidates, maxCandidates = 4)
        assertEquals(1, ranked.size)
        assertEquals("H3Kzh6RrnMc", ranked.first().id)

        // Bila hanya ada kandidat salah artis (Latin vs Latin), cross-script fallback HARUS kosong!
        val wrongOnly = candidates.filterNot { it.id == "H3Kzh6RrnMc" }
        assertTrue(InnerTubeProvider.pickRankedStrictMatches(req, wrongOnly, maxCandidates = 4).isEmpty())
        assertTrue(InnerTubeProvider.pickCrossScriptFallbackMatches(req, wrongOnly, maxCandidates = 3).isEmpty())
    }

    @Test
    fun crossScriptFallbackStillSupportsJapaneseAndKoreanNativeTitles() {
        val req = StreamLookupRequest(
            trackId = "dz_yoasobi",
            title = "Yoru ni Kakeru",
            artistName = "YOASOBI",
            durationMs = 261_000L,
        )
        val jpCandidates = listOf(
            track("x8VYWazR5mE", "夜に駆ける", "YOASOBI", 262_000L),
        )
        val matched = InnerTubeProvider.pickCrossScriptFallbackMatches(req, jpCandidates, maxCandidates = 2)
        assertEquals(1, matched.size)
        assertEquals("x8VYWazR5mE", matched.first().id)
    }

    @Test
    fun postResolveVideoDetailsGateBlocksMismatchAndAllowsOriginal() {
        val req = StreamLookupRequest(
            trackId = "dz_114811546",
            title = "Hymn for the Weekend",
            artistName = "Coldplay",
            durationMs = 258_000L,
        )
        val valid = InnerTubeParser.ParsedPlayerStream(
            stream = null,
            playabilityStatus = "OK",
            reason = null,
            hasCipheredAudioOnly = false,
            videoTitle = "Hymn for the Weekend",
            videoAuthor = "Coldplay - Topic",
            videoLengthSeconds = 259L,
        )
        val wrongCover = InnerTubeParser.ParsedPlayerStream(
            stream = null,
            playabilityStatus = "OK",
            reason = null,
            hasCipheredAudioOnly = false,
            videoTitle = "Hymn For The Weekend (Deep House)",
            videoAuthor = "lowren - Topic",
            videoLengthSeconds = 220L,
        )
        assertTrue(InnerTubeProvider.isPlayerVideoDetailsCompatible(req, valid))
        assertFalse(InnerTubeProvider.isPlayerVideoDetailsCompatible(req, wrongCover))
    }
}
