package com.xeno.mupa

import com.xeno.mupa.data.brain.MupaBrainLearner
import com.xeno.mupa.data.brain.MupaBrainRanker
import com.xeno.mupa.data.brain.MupaBrainSignal
import com.xeno.mupa.data.brain.MupaBrainState
import com.xeno.mupa.data.brain.MupaBrainSurface
import com.xeno.mupa.data.brain.MupaDailyMixGenerator
import com.xeno.mupa.data.brain.MupaRankCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaBrainEngineTest {

    @Test
    fun quickSkipBelow15PercentDoesNotCountPlayOrPolluteAffinity() {
        val state = MupaBrainState()
        val now = 1_700_000_000_000L
        val counted = MupaBrainLearner.applySignal(
            state = state,
            signal = MupaBrainSignal(
                trackId = "t1",
                title = "Skipped Track",
                artistDisplay = "Random Artist",
                playedFraction = 0.08,
            ),
            nowMs = now,
            coArtistKey = null,
        )
        assertFalse(counted)
        assertEquals(0, state.totalPlays)
        assertTrue(state.artistAffinity.isEmpty())
    }

    @Test
    fun crossing50And90PercentCountsPlayAndRaisesActRActivation() {
        val state = MupaBrainState()
        val now = 1_700_000_000_000L
        val counted = MupaBrainLearner.applySignal(
            state = state,
            signal = MupaBrainSignal(
                trackId = "t_fav",
                title = "Night Drive",
                artistDisplay = "Tulus",
                genreTag = "INDIE",
                playedFraction = 0.95,
            ),
            nowMs = now - 3_600_000L, // 1 hour ago
            coArtistKey = null,
        )
        assertTrue(counted)
        assertEquals(1, state.totalPlays)
        assertTrue((state.artistAffinity["tulus"]?.score ?: 0.0) > 0.15)
        // Repeat listen makes ACT-R activation strictly positive
        MupaBrainLearner.applySignal(
            state = state,
            signal = MupaBrainSignal(
                trackId = "t_fav",
                title = "Night Drive",
                artistDisplay = "Tulus",
                genreTag = "INDIE",
                playedFraction = 0.92,
            ),
            nowMs = now - 600_000L,
            coArtistKey = null,
        )
        assertTrue(MupaBrainRanker.baseLevelActivation(state, "t_fav", now) > 0.5)
    }

    @Test
    fun coListeningBuildsDailyMixAndSpreadsConsecutiveArtists() {
        val state = MupaBrainState()
        val base = 1_700_000_000_000L
        val session = listOf(
            Triple("t1", "Song A", "Tulus"),
            Triple("t2", "Song B", "Hindia"),
            Triple("t3", "Song C", "Nadin Amizah"),
        )
        var prevKey: String? = null
        session.forEachIndexed { idx, (id, title, artist) ->
            val sig = MupaBrainSignal(
                trackId = id,
                title = title,
                artistDisplay = artist,
                artworkUrl = "https://img/$id.jpg",
                playedFraction = 0.90,
            )
            MupaBrainLearner.applySignal(state, sig, base + idx * 180_000L, prevKey)
            prevKey = sig.artistKey
        }

        val mixes = MupaDailyMixGenerator.generate(state, base + 600_000L, maxMixes = 4)
        assertTrue("Expected at least 1 Daily Mix from co-listened artists", mixes.isNotEmpty())
        assertTrue(mixes.first().artistNames.size >= 2)
        assertTrue(mixes.first().seedTrackIds.size >= 2)

        // Verify spreadArtists prevents consecutive duplicate artists in AUTO_QUEUE
        val queueCandidates = listOf(
            MupaRankCandidate("a1", "Tulus"),
            MupaRankCandidate("a2", "Tulus"),
            MupaRankCandidate("a3", "Tulus"),
            MupaRankCandidate("b1", "Hindia"),
            MupaRankCandidate("c1", "Nadin Amizah"),
        )
        val ranked = MupaBrainRanker.rankIndices(state, queueCandidates, MupaBrainSurface.AUTO_QUEUE, base + 600_000L)
        assertEquals(5, ranked.size)
        // First two picks should not be the same artist
        assertTrue(queueCandidates[ranked[0]].artistKey != queueCandidates[ranked[1]].artistKey)
    }

    @Test
    fun dislikeCooldownSinksThenSecondDislikeEscalatesToPermanentBlock() {
        val state = MupaBrainState()
        val now = 1_700_000_000_000L
        MupaBrainLearner.applySignal(
            state,
            MupaBrainSignal("t1", "Track 1", "Artist X", playedFraction = 0.9),
            now,
            null,
        )
        MupaBrainLearner.applySignal(
            state,
            MupaBrainSignal("t2", "Track 2", "Artist Y", playedFraction = 0.9),
            now,
            null,
        )

        val firstEscalated = MupaBrainLearner.applyDislike(state, "Artist X", now + 1000L)
        assertFalse(firstEscalated)
        assertTrue(MupaBrainRanker.isInDislikeCooldown(state, "artist x", now + 2000L))

        val candidates = listOf(
            MupaRankCandidate("t1", "Artist X"),
            MupaRankCandidate("t2", "Artist Y"),
        )
        val rankedAfterDislike = MupaBrainRanker.rankIndices(state, candidates, MupaBrainSurface.HOME_PICKS, now + 2000L)
        assertEquals("t2", candidates[rankedAfterDislike.first()].trackId)

        // Second dislike within cooldown escalates to permanent block -> hard dropped from ranking
        val secondEscalated = MupaBrainLearner.applyDislike(state, "Artist X", now + 5000L)
        assertTrue(secondEscalated)
        val rankedAfterBlock = MupaBrainRanker.rankIndices(state, candidates, MupaBrainSurface.HOME_PICKS, now + 6000L)
        assertEquals(1, rankedAfterBlock.size)
        assertEquals("t2", candidates[rankedAfterBlock.first()].trackId)
    }
}
