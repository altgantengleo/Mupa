package com.xeno.mupa.playback

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class QueuePersistenceStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun savesAndRestoresQueueSnapshotCleanly() {
        val file = File(tempFolder.root, "mupa_queue.json")
        val store = QueuePersistenceStore(file)

        val tracks = listOf(
            Track("t1", "Evaluasi", "Hindia", durationMs = 214_000L, sourceType = AudioSourceType.STREAMING),
            Track("t2", "Bertaut", "Nadin Amizah", durationMs = 256_000L, sourceType = AudioSourceType.LOCAL),
        )
        store.save(
            tracks = tracks,
            currentIndex = 1,
            positionMs = 45_200L,
            mediaUrisByTrackId = mapOf("t2" to "content://media/external/audio/media/42"),
        )

        val loaded = store.load()!!
        assertEquals(2, loaded.items.size)
        assertEquals(1, loaded.currentIndex)
        assertEquals(45_200L, loaded.positionMs)
        assertEquals("content://media/external/audio/media/42", loaded.items[1].mediaUri)
    }

    private val queue = listOf("a", "b", "c").map { Track(it, "Lagu $it", "Artis") }

    private fun radioStore() = QueuePersistenceStore(File(tempFolder.root, "mupa_queue.json")).apply {
        save(
            queue, 0, 5_908L, mapOf("b" to "content://media/42"),
            source = QueueSource.Radio("a", "Lagu a", "Artis"), continuationToken = "lanjut", isShuffleEnabled = true, repeatMode = "ALL",
        )
    }

    @Test
    fun savingThePlaceKeepsTheRestOfTheQueue() {
        val store = radioStore()
        val before = store.load()!!
        store.savePlace(queue, 1, 61_000L)
        val after = store.load()!!
        assertEquals(before.copy(currentIndex = 1, positionMs = 61_000L, savedAtEpochMs = after.savedAtEpochMs), after)
    }

    @Test
    fun aQueueFromElsewhereDoesNotContinueTheOldRadio() {
        val store = radioStore()
        store.savePlace(listOf(queue[1], Track("z", "Lagu z", "Artis")), 1, 2_000L)
        val after = store.load()!!
        assertEquals(listOf("b", "z"), after.items.map { it.id })
        assertEquals("content://media/42", after.items[0].mediaUri)
        assertNull(after.continuationToken)
        assertEquals("LOCAL", after.source.kind)
        assertEquals("ALL", after.repeatMode)
    }

    @Test
    fun corruptJsonReturnsNullInsteadOfCrashing() {
        val file = File(tempFolder.root, "corrupt_queue.json")
        file.writeText("{not-valid-json")
        val store = QueuePersistenceStore(file)
        assertNull(store.load())
    }
}
