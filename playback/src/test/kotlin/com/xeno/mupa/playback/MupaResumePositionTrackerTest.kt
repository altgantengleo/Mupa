package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class MupaResumePositionTrackerTest {

    @Test
    fun seekingBackWhileWaitingForNetworkIsRespected() {
        val tracker = MupaResumePositionTracker()
        tracker.onProgress(180_000L)
        assertEquals(180_000L, tracker.onFailure(180_000L))

        tracker.onSeek(30_000L, isRecoveringTrack = true)

        assertEquals(30_000L, tracker.networkResumeMs(30_000L))
        assertEquals(30_000L, tracker.recoveryMs)
        assertEquals(30_000L, tracker.stallResumeMs(30_000L))
    }

    @Test
    fun transientZeroPositionStillResumesFromLastProgress() {
        val tracker = MupaResumePositionTracker()
        tracker.onProgress(90_000L)
        tracker.onProgress(0L)
        assertEquals(90_000L, tracker.onFailure(0L))
        assertEquals(90_000L, tracker.networkResumeMs(0L))
    }

    @Test
    fun seekOnAnotherTrackDoesNotChangeRecoveryPosition() {
        val tracker = MupaResumePositionTracker()
        tracker.onFailure(60_000L)
        tracker.onSeek(5_000L, isRecoveringTrack = false)
        assertEquals(60_000L, tracker.recoveryMs)
        tracker.onTrackChanged()
        assertEquals(0L, tracker.lastKnownMs)
    }
}
