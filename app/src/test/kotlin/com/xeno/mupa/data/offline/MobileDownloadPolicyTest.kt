package com.xeno.mupa.data.offline

import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.DownloadNetwork.METERED
import com.xeno.mupa.data.offline.DownloadNetwork.UNMETERED
import com.xeno.mupa.data.offline.MobileDownloadChoice.ASK
import com.xeno.mupa.data.offline.MobileDownloadChoice.USE_MOBILE
import com.xeno.mupa.data.offline.MobileDownloadChoice.WAIT_WIFI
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

class MobileDownloadPolicyTest {
    @get:Rule
    val dir = TemporaryFolder()

    private fun song(i: Int, durationMs: Long = 0L) = Track("s$i", "Lagu $i", "Artis", durationMs = durationMs)

    @Test
    fun asksOnlyForBulkOnMobileData_orOneSongWithDataSaver() {
        assertTrue(MobileDownloadPolicy.shouldAsk(ASK, METERED, 20, isDataSaverOn = false))
        assertFalse(MobileDownloadPolicy.shouldAsk(ASK, METERED, 1, isDataSaverOn = false))
        assertTrue(MobileDownloadPolicy.shouldAsk(ASK, METERED, 1, isDataSaverOn = true))
        assertFalse(MobileDownloadPolicy.shouldAsk(ASK, UNMETERED, 20, isDataSaverOn = true))
        assertFalse(MobileDownloadPolicy.shouldAsk(ASK, DownloadNetwork.OFFLINE, 20, isDataSaverOn = false))
        assertFalse(MobileDownloadPolicy.shouldAsk(WAIT_WIFI, METERED, 20, isDataSaverOn = false))
        assertFalse(MobileDownloadPolicy.shouldAsk(USE_MOBILE, METERED, 20, isDataSaverOn = true))
    }

    @Test
    fun oneTappedSong_stillDownloads_whenBulkIsSetToWaitForWifi() {
        assertFalse(MobileDownloadPolicy.needsUnmetered(WAIT_WIFI, 1, isDataSaverOn = false))
        assertTrue(MobileDownloadPolicy.needsUnmetered(WAIT_WIFI, 2, isDataSaverOn = false))
        assertTrue(MobileDownloadPolicy.needsUnmetered(ASK, 20, isDataSaverOn = false))
        assertFalse(MobileDownloadPolicy.needsUnmetered(USE_MOBILE, 20, isDataSaverOn = true))
    }

    @Test
    fun switchingFromWifiToMobile_stopsTheBulkQueue_andWifiContinuesIt() {
        val queue = OfflineDownloadQueue(File(dir.root, "q.json"), CoroutineScope(Dispatchers.Unconfined))
        (1..3).forEach { queue.add(song(it), showFeedback = false, needsUnmetered = true) }
        val current = queue.takeNext(UNMETERED)!!
        assertFalse(queue.currentMustWait(UNMETERED))
        assertTrue(queue.currentMustWait(METERED))
        queue.putBackFirst(current)
        assertNull(queue.takeNext(METERED))
        assertEquals(DownloadStatus.WAITING_WIFI, queue.statusOf("s1", METERED))
        assertEquals("s1", queue.takeNext(UNMETERED)!!.track.id)
    }

    @Test
    fun allowingMobileData_doesNotUnpauseAQueueTheUserPaused() {
        val queue = OfflineDownloadQueue(File(dir.root, "q.json"), CoroutineScope(Dispatchers.Unconfined))
        queue.add(song(1), showFeedback = false, needsUnmetered = true)
        queue.pause()
        queue.allowMetered()
        assertTrue(queue.paused.value)
        queue.resume()
        assertEquals("s1", queue.takeNext(METERED)!!.track.id)
    }

    @Test
    fun estimate_usesDuration_andFallsBackWhenUnknown() {
        assertEquals(64, MobileDownloadRequest(List(20) { song(it) }).estimatedMb)
        assertEquals(1, MobileDownloadRequest(listOf(song(1, durationMs = 20_000L))).estimatedMb)
    }
}
