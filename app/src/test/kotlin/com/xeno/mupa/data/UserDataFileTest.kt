package com.xeno.mupa.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.OfflineDownloadQueue
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Berkas yang rusak tidak boleh ditimpa oleh penyimpanan berikutnya. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class UserDataFileTest {
    @get:Rule
    val dir = TemporaryFolder()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val cutOff = """[{"id":"p1","name":"Jalan Mal"""

    private fun waitUntil(what: String, done: () -> Boolean) {
        val until = System.currentTimeMillis() + 10_000L
        while (!done()) {
            assertTrue(what, System.currentTimeMillis() < until)
            Thread.sleep(20L)
        }
    }

    @Test
    fun unreadableQueue_isKeptAside() {
        val file = File(dir.root, "queue.json").apply { writeText(cutOff) }
        val queue = OfflineDownloadQueue(file, CoroutineScope(Dispatchers.Unconfined))
        assertTrue(queue.tracks().isEmpty())
        queue.add(Track(id = "s2", title = "Lagu 2", artistName = "Artis", durationMs = 1_000L))

        assertEquals(cutOff, File(dir.root, "queue.json.rusak").readText())
        assertTrue(file.readText().contains("s2"))
    }

    @Test
    fun unreadablePlaylists_areKeptAside() {
        val file = File(app.filesDir, "mupa_user_playlists.json").apply { writeText(cutOff) }
        UserPlaylistStore(app).createPlaylist("Baru", AudioSourceType.STREAMING)
        waitUntil("Playlist baru tersimpan") { file.readText().contains("Baru") }

        assertEquals(cutOff, File(app.filesDir, "mupa_user_playlists.json.rusak").readText())
    }

    @Test
    fun unreadableHistory_isKeptAside() {
        File(app.filesDir, "mupa_listening_stats.json").writeText(cutOff)
        ListeningStatsRepository(app)
        val kept = File(app.filesDir, "mupa_listening_stats.json.rusak")
        waitUntil("Riwayat disalin") { kept.exists() && kept.readText() == cutOff }
    }

    @Test
    fun failedWrite_leavesTheOldContent() {
        val file = File(dir.root, "data.json").apply { writeText("lama") }
        File(dir.root, "data.json.tmp").mkdir()
        trySaveWhole(file) { "baru" }
        assertEquals("lama", file.readText())
    }

    @Test
    fun write_replacesTheContentAndLeavesNoTemporaryFile() {
        val file = File(dir.root, "data.json").apply { writeText("lama") }
        writeWhole(file, "baru é 中")
        assertEquals("baru é 中", file.readText())
        assertFalse(File(dir.root, "data.json.tmp").exists())
    }
}
