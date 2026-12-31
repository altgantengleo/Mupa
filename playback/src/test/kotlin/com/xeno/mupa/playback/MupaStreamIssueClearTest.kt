package com.xeno.mupa.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class MupaStreamIssueClearTest {
    private fun afterReady(issue: MupaStreamIssue): MupaStreamIssue {
        MupaMediaSessionBridge.publishStreamIssue(issue)
        MupaMediaSessionBridge.clearStreamIssueOnceReady()
        return MupaMediaSessionBridge.streamIssue.value
    }

    @After
    fun reset() = MupaMediaSessionBridge.publishStreamIssue(MupaStreamIssue.NONE)

    @Test
    fun `loading and failed states end once the song plays again`() {
        listOf(
            MupaStreamIssue.RETRYING,
            MupaStreamIssue.WAITING_FOR_NETWORK,
            MupaStreamIssue.FAILED_NETWORK,
            MupaStreamIssue.FAILED_SOURCE,
        ).forEach { assertEquals(it.name, MupaStreamIssue.NONE, afterReady(it)) }
    }

    @Test
    fun `phone fallback notice stays while its song starts`() {
        assertEquals(MupaStreamIssue.PLAYING_FROM_PHONE, afterReady(MupaStreamIssue.PLAYING_FROM_PHONE))
    }
}
