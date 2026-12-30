package com.xeno.mupa.playback

import android.net.TestUri
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.xeno.mupa.streaming.api.StreamingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class MupaMidSong403RecoveryTest {

    private val policy = MupaPlaybackRecoveryPolicy(dnsJitterFactorProvider = { 0.0 })
    private val refusedResolve = IOException("resolve", StreamingError.BotCheck())

    private fun fail(error: Throwable, playedMs: Long) =
        policy.onPlayerError("t", error, NetworkHealth.ONLINE, playWhenReady = true, bytesPlayed = playedMs)

    private fun http(code: Int, position: Long) = HttpDataSource.InvalidResponseCodeException(
        code,
        "HTTP $code",
        null,
        emptyMap(),
        DataSpec.Builder().setUri(TestUri.parse("https://rr1.googlevideo.com/videoplayback")).setPosition(position).build(),
        ByteArray(0),
    )

    @Test
    fun `refused byte is taken from a mid-stream 403 only`() {
        assertEquals(2_097_289L, refusedByteOffset(IOException("wrap", http(403, 2_097_289L))))
        assertNull(refusedByteOffset(http(403, 0L)))
        assertNull(refusedByteOffset(http(404, 2_097_289L)))
        assertNull(refusedByteOffset(refusedResolve))
    }

    @Test
    fun `song refused mid-way keeps its position and gets three slow retries when re-resolve is bot-checked`() {
        val first = fail(http(403, 2_097_289L), playedMs = 129_451L) as RecoveryAction.RetryTrack
        assertFalse(first.restartFromZero)
        assertFalse(first.evictAudioDiskCache)

        assertTrue(fail(refusedResolve, 129_451L) is RecoveryAction.RetryTrack)
        val slow = List(MupaPlaybackRecoveryPolicy.MAX_REFUSED_MID_SONG_SLOW_RETRIES) {
            fail(refusedResolve, 129_451L) as RecoveryAction.WaitForSignal
        }
        assertEquals(listOf(5_000L, 10_000L, 15_000L), slow.map { it.retry.delayMs })
        assertTrue(slow.all { it.retry.evictUrlCache && !it.retry.restartFromZero && !it.retry.evictAudioDiskCache })
        assertTrue(fail(refusedResolve, 129_451L) is RecoveryAction.TerminalFailure)
    }

    @Test
    fun `song that never played still gives up quickly`() {
        assertTrue(fail(http(403, 0L), 0L) is RecoveryAction.RetryTrack)
        assertTrue(fail(refusedResolve, 0L) is RecoveryAction.RetryTrack)
        assertTrue(fail(refusedResolve, 0L) is RecoveryAction.TerminalFailure)
    }
}
