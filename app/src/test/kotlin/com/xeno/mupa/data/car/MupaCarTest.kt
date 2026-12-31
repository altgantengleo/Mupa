package com.xeno.mupa.data.car

import android.net.Uri
import com.xeno.mupa.core.model.Track
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MupaCarTest {

    @Test
    fun exactSongOnPhoneComesFirstAndDuplicatesAreDropped() {
        val exact = Track(id = "phone", title = "Bertaut", artistName = "Nadin Amizah")
        val partial = Track(id = "phone2", title = "Bertaut Rindu", artistName = "Tiara Andini")
        val sameOnline = Track(id = "web1", title = "Bertaut", artistName = "Nadin Amizah")
        val other = Track(id = "web2", title = "Bertaut", artistName = "Orang Lain")

        val found = MupaCarCatalog.orderSearch("bertaut", listOf(partial, exact), listOf(sameOnline, other))

        assertEquals(listOf("phone", "web2", "phone2"), found.map { it.id })
    }

    @Test
    fun onlySharedArtworkCanBeOpened() {
        val provider = Robolectric.setupContentProvider(MupaCarArtworkProvider::class.java)
        val cover = File.createTempFile("cover", ".jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        val shared = MupaCarArtworkProvider.share(cover.path)!!
        val read = provider.openFile(shared, "r")!!.use { java.io.FileInputStream(it.fileDescriptor).readBytes() }

        assertArrayEquals(byteArrayOf(1, 2, 3), read)
        assertEquals(shared, MupaCarArtworkProvider.share(cover.path))
        assertNull(MupaCarArtworkProvider.share(" "))
        assertThrows(FileNotFoundException::class.java) { provider.openFile(shared, "rw") }
        val guessed = Uri.Builder().scheme("content").authority(shared.authority).appendPath(cover.path).build()
        assertThrows(FileNotFoundException::class.java) { provider.openFile(guessed, "r") }
    }
}
