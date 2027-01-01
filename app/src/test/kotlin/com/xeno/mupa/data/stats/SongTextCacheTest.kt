package com.xeno.mupa.data.stats

import com.xeno.mupa.core.model.ArtistGenre
import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MupaTasteClassifier
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongTextCacheTest {
    private var guesses = 0
    private val cache = SongTextCache { title, artist, album ->
        guesses++
        MupaTasteClassifier.classifyScene(title, artist, album)
    }

    @After
    fun clean() = GenreIndex.replaceAll(emptyMap())

    @Test
    fun `recounting the same history guesses each song only once`() {
        repeat(50) {
            cache.scene("Close Eyes", "DVRST", null)
            cache.scene("Location", "Khalid", "American Teen")
        }
        assertEquals(2, guesses)
    }

    @Test
    fun `a genre the user or catalog changes is used right away`() {
        assertEquals(MusicScene.UNKNOWN, cache.scene("Location", "Khalid", null))
        GenreIndex.replaceAll(mapOf("khalid" to ArtistGenre(MusicScene.RNB_SOUL, pinned = true)))
        assertEquals(MusicScene.RNB_SOUL, cache.scene("Location", "Khalid", null))
        GenreIndex.replaceAll(emptyMap())
        assertEquals(MusicScene.UNKNOWN, cache.scene("Location", "Khalid", null))
    }

    @Test
    fun `remembered answers equal fresh ones`() {
        val songs = listOf(
            Track(id = "1", title = "Shallow (Remastered 2018)", artistName = "Lady Gaga & Bradley Cooper"),
            Track(id = "2", title = "Shallow", artistName = "Lady Gaga, Bradley Cooper"),
            Track(id = "3", title = "Hati-Hati di Jalan", artistName = "Tulus - Topic"),
            Track(id = "4", title = "夜に駆ける", artistName = "YOASOBI", albumTitle = "THE BOOK"),
        )
        repeat(2) {
            for (song in songs) {
                assertEquals(SmartQueueFilter.canonicalTrackKey(song), cache.trackKey(song))
                assertEquals(SmartQueueFilter.extractPrimaryArtist(song.artistName), cache.primaryArtist(song.artistName))
                assertEquals(
                    MupaTasteClassifier.classifyScene(song.title, song.artistName, song.albumTitle),
                    cache.scene(song.title, song.artistName, song.albumTitle),
                )
            }
        }
    }

    @Test
    fun `background playback saves listening time far less often`() {
        assertTrue(listenedFlushMs(isForeground = false) >= 6 * listenedFlushMs(isForeground = true))
        // Di bawah batas satu kali simpan (120 detik) supaya tidak ada detik yang terpotong.
        assertTrue(listenedFlushMs(isForeground = false) < 120_000L)
    }
}
