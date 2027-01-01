package com.xeno.mupa.data.offline

import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class BrokenDownloadListTest {
    @get:Rule
    val dir = TemporaryFolder()

    @Test
    fun unreadableQueue_isKeptAside_insteadOfBeingOverwritten() {
        val file = File(dir.root, "queue.json")
        val cutOff = """{"waiting":[{"id":"s1","title":"Lag"""
        file.writeText(cutOff)

        val queue = OfflineDownloadQueue(file, CoroutineScope(Dispatchers.Unconfined))
        assertTrue(queue.tracks().isEmpty())
        queue.add(Track(id = "s2", title = "Lagu 2", artistName = "Artis", durationMs = 1_000L))

        assertEquals(cutOff, File(dir.root, "queue.json.rusak").readText())
        assertTrue(file.readText().contains("s2"))
    }
}
