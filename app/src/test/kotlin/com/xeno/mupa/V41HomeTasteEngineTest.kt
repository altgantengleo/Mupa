package com.xeno.mupa

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.streaming.MupaHomeTasteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V41HomeTasteEngineTest {

    private fun track(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = 210_000L,
        sourceType = AudioSourceType.STREAMING,
    )

    @Test
    fun recencyWeightFavorsRecentFullPlaysOverOldOrQuickSkips() {
        val todayFull = MupaHomeTasteEngine.computeRecencyWeight(ageDays = 0.0, listenedSeconds = 180)
        val twoWeeksFull = MupaHomeTasteEngine.computeRecencyWeight(ageDays = 14.0, listenedSeconds = 180)
        val todayQuickSkip = MupaHomeTasteEngine.computeRecencyWeight(ageDays = 0.0, listenedSeconds = 8)
        val ancient = MupaHomeTasteEngine.computeRecencyWeight(ageDays = 100.0, listenedSeconds = 180)

        assertTrue(todayFull > twoWeeksFull * 2.0)
        assertTrue(todayFull > todayQuickSkip * 5.0)
        assertEquals(0.0, ancient, 0.0001)
    }

    @Test
    fun curateShelfFiltersSkippedAvoidArtistsEnforcesDiversityAndFreshRatio() {
        val heardTrack = track("t_heard", "Lagu Lama", "Artis A")
        val skippedTrack = track("t_skip", "Lagu DiSkip", "Artis B")
        val avoidArtistTrack = track("t_avoid", "Lagu Avoid", "Artis Dihindari")
        val candidates = listOf(
            heardTrack,
            skippedTrack,
            avoidArtistTrack,
            track("t_f1", "Fresh 1", "Artis C"),
            track("t_f2", "Fresh 2", "Artis C"),
            track("t_f3", "Fresh 3", "Artis D"),
            track("t_f4", "Fresh 4", "Artis E"),
            track("t_f5", "Fresh 5", "Artis F"),
        )
        val heardKeys = setOf(SmartQueueFilter.canonicalTrackKey(heardTrack, preserveOfficialVariants = false))
        val curated = MupaHomeTasteEngine.curateShelf(
            candidates = candidates,
            skippedTrackIds = setOf("t_skip"),
            avoidArtistNamesLower = setOf("artis dihindari"),
            heardTrackKeys = heardKeys,
            maxPerArtist = 1,
            limit = 4,
            freshRatio = 0.75f,
        )

        assertEquals(4, curated.size)
        assertFalse(curated.any { it.id == "t_skip" })
        assertFalse(curated.any { it.id == "t_avoid" })
        // Artis C hanya boleh muncul 1x karena maxPerArtist = 1
        assertEquals(1, curated.count { it.artistName == "Artis C" })
        // 3 lagu segar (75% dari 4) + 1 lagu akrab
        assertEquals(3, curated.count { it.id.startsWith("t_f") })
    }
}
