package com.xeno.mupa.data.offline

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.DownloadNetwork.METERED
import com.xeno.mupa.data.offline.DownloadNetwork.OFFLINE
import com.xeno.mupa.data.offline.DownloadNetwork.UNMETERED
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OfflineDownloadQueueTest {
    @get:Rule
    val dir = TemporaryFolder()

    private val file by lazy { File(dir.root, "queue.json") }

    /** Unconfined: tulisan ke disk selesai sebelum pemanggilan kembali, seperti aplikasi dibuka ulang. */
    private fun open() = OfflineDownloadQueue(file, CoroutineScope(Dispatchers.Unconfined))
    private fun song(i: Int) = Track(id = "s$i", title = "Lagu $i", artistName = "Artis", durationMs = 1_000L * i)
    private fun OfflineDownloadQueue.ids() = tracks().map { it.id }

    @Test
    fun killedInTheMiddleOf20_resumesTheRestInOrderWithoutDuplicates() {
        val queue = open()
        (1..20).forEach { queue.add(song(it), showFeedback = true) }
        repeat(7) { queue.finish(queue.takeNext(UNMETERED)!!) }
        assertEquals("s8", queue.takeNext(UNMETERED)!!.track.id) // mati saat lagu ke-8

        val reopened = open()
        assertEquals((8..20).map { "s$it" }, reopened.ids())
        assertEquals(8_000L, reopened.tracks().first().durationMs)
        reopened.add(song(10), showFeedback = true)
        assertEquals(13, reopened.ids().size)
    }

    @Test
    fun restoredQueue_waitsForWifi_butNewDownloadsStillRunOnMobileData() {
        open().add(song(1), showFeedback = true)
        val queue = open()
        assertNull(queue.takeNext(METERED))
        assertEquals(DownloadStatus.WAITING_WIFI, queue.statusOf("s1", METERED))
        queue.add(song(2), showFeedback = true)
        val taken = queue.takeNext(METERED)!!
        assertEquals("s2", taken.track.id)
        assertEquals(DownloadStatus.DOWNLOADING, queue.statusOf("s2", METERED))
        queue.finish(taken)

        queue.resume()
        assertEquals("s1", queue.takeNext(METERED)!!.track.id)
    }

    @Test
    fun pausedState_survivesRestart_andKeepsTheInterruptedSongFirst() {
        val queue = open()
        (1..3).forEach { queue.add(song(it), showFeedback = true) }
        val current = queue.takeNext(UNMETERED)!!
        queue.pause()
        queue.putBackFirst(current)
        assertNull(queue.takeNext(UNMETERED))

        val reopened = open()
        assertTrue(reopened.paused.value)
        assertEquals(DownloadStatus.PAUSED, reopened.statusOf("s1", UNMETERED))
        reopened.resume()
        assertEquals("s1", reopened.takeNext(UNMETERED)!!.track.id)
    }

    @Test
    fun offline_nothingStartsAndNothingFails() {
        val queue = open()
        queue.add(song(1), showFeedback = true)
        assertNull(queue.takeNext(OFFLINE))
        assertEquals(DownloadStatus.WAITING_NETWORK, queue.statusOf("s1", OFFLINE))
        assertTrue(queue.failed.value.isEmpty())
    }

    @Test
    fun failedList_survivesRestart_andRetryClearsIt() {
        val queue = open()
        queue.add(song(1), showFeedback = true)
        queue.fail(queue.takeNext(UNMETERED)!!)
        val reopened = open()
        assertEquals(listOf("s1"), reopened.failed.value.map { it.id })
        assertTrue(reopened.ids().isEmpty())
        reopened.takeFailed().forEach { reopened.add(it, showFeedback = true) }
        assertTrue(open().failed.value.isEmpty())
        assertEquals(listOf("s1"), open().ids())
    }

    @Test
    fun cancelledThenAddedAgain_isNotTouchedByTheOldDownload() {
        val queue = open()
        queue.add(song(1), showFeedback = true)
        val old = queue.takeNext(UNMETERED)!!
        queue.remove("s1")
        queue.add(song(1), showFeedback = true)
        assertFalse(queue.isCurrent(old))
        queue.finish(old)
        queue.putBackFirst(old)
        assertEquals(listOf("s1"), queue.ids())
    }

    @Test
    fun damagedFile_startsEmptyInsteadOfCrashing() {
        file.writeText("{rusak")
        assertTrue(open().ids().isEmpty())
    }
}
