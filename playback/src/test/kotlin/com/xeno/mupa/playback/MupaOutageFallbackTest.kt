package com.xeno.mupa.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.xeno.mupa.playback.MupaOutageFallback.Companion.DEAD_SIGNAL_DELAY_MS
import com.xeno.mupa.playback.MupaOutageFallback.Companion.NEXT_DELAY_MS
import com.xeno.mupa.playback.MupaOutageFallback.Companion.OFFLINE_DELAY_MS
import com.xeno.mupa.playback.MupaOutageFallback.Pick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class MupaOutageFallbackTest {
    private val queue = "abcdef".map { song(it.toString()) }.toMutableList()
    private var index = 0
    private var state = Player.STATE_IDLE
    private var wantsToPlay = true
    private var suppression = Player.PLAYBACK_SUPPRESSION_REASON_NONE
    private var position = -1L
    private var stuckAt = 61_000L

    private var now = 0L
    private var timer: Pair<Long, Runnable>? = null
    private var enabled = true
    private val onPhone = mutableSetOf<String>()
    private var extra: MediaItem? = null
    private var starts = 0
    private var holdAnswer: (() -> Unit)? = null
    private var isAnswerHeld = false

    private fun song(id: String) = MediaItem.Builder().setMediaId(id).build()

    private fun insert(at: Int, item: MediaItem): Any? {
        queue.add(at, item)
        if (at <= index) index++
        return null
    }

    private val player = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Player::class.java)) { _, method, args ->
        when (method.name) {
            "getMediaItemCount" -> queue.size
            "getMediaItemAt" -> queue[args[0] as Int]
            "getCurrentMediaItem" -> queue[index]
            "getCurrentMediaItemIndex" -> index
            "getPlaybackState" -> state
            "getPlayWhenReady" -> wantsToPlay
            "getPlaybackSuppressionReason" -> suppression
            "moveMediaItem" -> insert(args[1] as Int, queue.removeAt(args[0] as Int))
            "addMediaItem" -> insert(args[0] as Int, args[1] as MediaItem)
            "seekTo" -> { index = args[0] as Int; position = args[1] as Long; fallback.onTrackChanged(byItself = false); null }
            "prepare" -> { state = if (queue[index].mediaId in onPhone || queue[index] === extra) Player.STATE_READY else Player.STATE_IDLE; null }
            "play" -> null
            else -> error("tidak disangka: ${method.name}")
        }
    } as Player

    private val fallback: MupaOutageFallback = MupaOutageFallback(
        player = { player },
        isEnabled = { enabled },
        schedule = { delay, task -> timer = now + delay to task },
        unschedule = { timer = null },
        nowMs = { now },
        findOnDevice = { _, upcoming, answer ->
            val pick = upcoming.indexOfFirst { it.mediaId in onPhone }.takeIf { it >= 0 }?.let { Pick.Upcoming(it) } ?: extra?.let { Pick.Extra(it) }
            if (isAnswerHeld) holdAnswer = { answer(pick) } else answer(pick)
        },
        stuckPositionMs = { stuckAt },
        onStarted = { starts++ },
    )

    private fun pass(ms: Long) {
        now += ms
        timer?.takeIf { it.first <= now }?.let { timer = null; it.second.run() }
    }

    /** Lagu habis, pemutar maju sendiri ke lagu berikutnya yang tidak bisa dimuat. */
    private fun songEnds() {
        index++
        stuckAt = 0L
        state = Player.STATE_IDLE
        fallback.onTrackChanged(byItself = true)
        fallback.onWaiting(isOffline = true)
    }

    private fun ids() = queue.joinToString("") { it.mediaId }

    @Test
    fun `plays the next queue song on the phone after eight seconds and keeps every other song`() {
        onPhone += "d"
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS - 1)
        assertEquals("abcdef", ids())
        pass(1)
        assertEquals("adbcef", ids())
        assertEquals(1, index)
        assertEquals(1, starts)
        assertEquals("d", fallback.onDeviceId)
    }

    @Test
    fun `keeps going without waiting again until no song is left`() {
        onPhone += listOf("c", "d", "f")
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        repeat(2) {
            songEnds()
            pass(NEXT_DELAY_MS)
        }
        assertEquals("acdfbe", ids())
        assertEquals(3, starts)
        songEnds()
        pass(NEXT_DELAY_MS)
        assertEquals(3, starts)
        assertEquals("b", queue[index].mediaId)
    }

    @Test
    fun `takes another download when the queue has none`() {
        extra = song("x")
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        assertEquals("axbcdef", ids())
        assertEquals(1, index)
    }

    @Test
    fun `a dead signal waits longer, but a real cut shortens the wait`() {
        onPhone += "b"
        fallback.onWaiting(isOffline = false)
        pass(OFFLINE_DELAY_MS)
        assertEquals(0, starts)
        fallback.onWaiting(isOffline = false)
        pass(DEAD_SIGNAL_DELAY_MS - OFFLINE_DELAY_MS)
        assertEquals(1, starts)

        index = 0
        state = Player.STATE_IDLE
        fallback.onNetworkRestored()
        fallback.onWaiting(isOffline = false)
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        assertEquals(2, starts)
    }

    @Test
    fun `does nothing when paused, interrupted, playing again or turned off`() {
        onPhone += "b"
        fun waitIt(change: () -> Unit) {
            state = Player.STATE_IDLE
            fallback.onWaiting(isOffline = true)
            change()
            pass(OFFLINE_DELAY_MS)
            assertEquals(0, starts)
        }
        waitIt { wantsToPlay = false }
        wantsToPlay = true
        waitIt { suppression = Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS }
        suppression = Player.PLAYBACK_SUPPRESSION_REASON_NONE
        waitIt { state = Player.STATE_READY }
        waitIt { fallback.onNetworkRestored() }
        enabled = false
        waitIt { }
        assertEquals("abcdef", ids())
    }

    @Test
    fun `an answer that arrives after the user changed the song is ignored`() {
        onPhone += "d"
        isAnswerHeld = true
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        index = 2
        holdAnswer!!.invoke()
        assertEquals("abcdef", ids())
        assertEquals(0, starts)
    }

    @Test
    fun `cancel returns to the stuck song where it stopped and stays there`() {
        onPhone += "d"
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        fallback.decline()
        assertEquals("a", queue[index].mediaId)
        assertEquals(61_000L, position)
        fallback.onWaiting(isOffline = true)
        pass(DEAD_SIGNAL_DELAY_MS)
        assertEquals(1, starts)

        fallback.onNetworkRestored()
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        assertEquals(2, starts)
    }

    @Test
    fun `internet coming back leaves the current song alone`() {
        onPhone += "c"
        fallback.onWaiting(isOffline = true)
        pass(OFFLINE_DELAY_MS)
        assertTrue(fallback.isActive)
        fallback.onPlaying("c")
        assertTrue(fallback.isActive)
        fallback.onNetworkRestored()
        assertFalse(fallback.isActive)
        assertEquals("c", queue[index].mediaId)
        assertEquals("acbdef", ids())
    }
}
