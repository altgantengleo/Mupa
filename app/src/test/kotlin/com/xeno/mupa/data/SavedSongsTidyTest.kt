package com.xeno.mupa.data

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SameSong
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class SavedSongsTidyTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val favoritesFile get() = File(app.filesDir, "mupa_favorites.json")
    private val playlistsFile get() = File(app.filesDir, "mupa_user_playlists.json")
    private val backupDir get() = File(app.filesDir, "sebelum_v9")

    @Before
    fun clean() {
        listOf(favoritesFile, playlistsFile, backupDir).forEach { it.deleteRecursively() }
    }

    private fun song(id: String, title: String, artist: String, seconds: Int, source: AudioSourceType = AudioSourceType.STREAMING, date: Long = 0L) =
        Track(id = id, title = title, artistName = artist, durationMs = seconds * 1_000L, sourceType = source, dateAddedEpochMs = date)

    private fun Track.json() = """{"id":"$id","title":"$title","artistName":"$artistName","durationMs":$durationMs,""" +
        """"sourceType":"$sourceType","addedAtEpochMs":$dateAddedEpochMs}"""

    /** Isi berkas seperti yang ditinggalkan versi lama. */
    private fun saveOldData(favorites: List<Track>, playlist: List<Track>) {
        favoritesFile.writeText(favorites.joinToString(",", "[", "]") { it.json() })
        playlistsFile.writeText("""[{"id":"p1","name":"Santai","tracks":[${playlist.joinToString(",") { it.json() }}]}]""")
    }

    /** Mulai ulang aplikasi: baca berkas, rapikan, lalu baca lagi dari berkasnya. */
    private fun restartWithTidy(): Pair<List<Track>, List<Track>> {
        runBlocking { SavedSongsTidy(app.filesDir, FavoritesRepository(favoritesFile, null), UserPlaylistStore(app), null).runOnce() }
        return FavoritesRepository(favoritesFile, null).favorites.value to UserPlaylistStore(app).playlists.value.single().tracks
    }

    // Yang terbaru di atas, seperti di aplikasi.
    private val favorites = listOf(
        song("it_1", "Die With A Smile", "Bruno Mars & Lady Gaga", 252, date = 900),
        song("dz_2", "Those Eyes (Slowed)", "New West", 260, date = 800),
        song("dz_3", "Those Eyes", "New West", 220, date = 700),
        song("dz_1", "Die With A Smile", "Lady Gaga, Bruno Mars", 251, date = 600),
        song("content://media/7", "Die With A Smile", "Lady Gaga, Bruno Mars", 251, AudioSourceType.LOCAL, date = 500),
        song("abcdefghijk", "Lady Gaga, Bruno Mars - Die With A Smile (Official Music Video)", "Lady Gaga", 253, date = 400),
    )
    private val playlist = listOf(
        song("dz_5", "Espresso", "Sabrina Carpenter", 175),
        song("dz_6", "blue", "yung kai", 214),
        song("it_5", "Espresso", "Sabrina Carpenter", 176),
        song("dz_7", "blue (with MINNIE)", "yung kai", 213),
    )

    @Test
    fun copiesAreMerged_andOtherVersionsStay() {
        saveOldData(favorites, playlist)
        val (tidyFavorites, tidyPlaylist) = restartWithTidy()
        assertEquals(listOf("dz_2", "dz_3", "content://media/7", "abcdefghijk"), tidyFavorites.map { it.id })
        assertEquals(listOf(800L, 700L, 500L, 400L), tidyFavorites.map { it.dateAddedEpochMs })
        assertEquals(listOf("dz_5", "dz_6", "dz_7"), tidyPlaylist.map { it.id })
        (favorites + playlist).forEach { old ->
            assertTrue("${old.title} hilang", (tidyFavorites + tidyPlaylist).any { SameSong.isSameRecording(it, old) })
        }
    }

    @Test
    fun originalFilesAreKept_andItRunsOnlyOnce() {
        saveOldData(favorites, playlist)
        val originals = listOf(favoritesFile, playlistsFile).map { it.readText() }
        restartWithTidy()
        assertEquals(originals, listOf(favoritesFile, playlistsFile).map { File(backupDir, it.name).readText() })

        saveOldData(favorites, playlist)
        val (again, _) = restartWithTidy()
        assertEquals("seharusnya tidak jalan lagi", favorites.size, again.size)
    }

    @Test
    fun interruptedTidy_isFinishedNextTime_withoutReplacingTheBackup() {
        saveOldData(favorites, playlist)
        backupDir.mkdirs()
        File(backupDir, favoritesFile.name).writeText("berkas asli")
        val (tidyFavorites, _) = restartWithTidy()
        assertEquals(4, tidyFavorites.size)
        assertEquals("berkas asli", File(backupDir, favoritesFile.name).readText())
    }

    @Test
    fun withoutABackup_nothingIsChanged() {
        saveOldData(favorites, playlist)
        backupDir.writeText("bukan folder")
        val (sameFavorites, samePlaylist) = restartWithTidy()
        assertEquals(favorites.map { it.id }, sameFavorites.map { it.id })
        assertEquals(playlist.map { it.id }, samePlaylist.map { it.id })
    }

    @Test
    fun aSongAddedWhileTidying_doesNotStopIt() = runBlocking {
        saveOldData(favorites, playlist)
        val favorites = FavoritesRepository(favoritesFile, null)
        val playlists = UserPlaylistStore(app)
        val adding = launch(Dispatchers.Unconfined) {
            favorites.favorites.drop(1).first() // Favorit baru saja dirapikan, playlist belum
            playlists.addTrackToPlaylist("p1", song("dz_9", "Play Date", "Melanie Martinez", 5))
        }
        SavedSongsTidy(app.filesDir, favorites, playlists, null).runOnce()
        adding.join()
        assertEquals(
            listOf("dz_5" to 175_000L, "dz_6" to 214_000L, "dz_7" to 213_000L, "dz_9" to 0L),
            playlists.playlists.value.single().tracks.map { it.id to it.durationMs },
        )
        assertTrue(File(backupDir, "selesai").exists())
    }

    @Test
    fun theSameEntryTwice_becomesOne() {
        val twice = listOf(song("dz_5", "Espresso", "Sabrina Carpenter", 175), song("dz_6", "blue", "yung kai", 214))
        assertEquals(listOf("dz_5", "dz_6"), mergeCopies(twice + twice, emptySet(), newestFirst = false).map { it.id })
    }

    @Test
    fun theDownloadedCopyIsKept_atThePlaceAndDateOfTheOldest() {
        val cover = "https://img.example.test/a.jpg"
        val songs = listOf(
            song("dz_1", "Espresso", "Sabrina Carpenter", 0, date = 300),
            song("dz_2", "blue", "yung kai", 214, date = 200),
            song("it_1", "Espresso", "Sabrina Carpenter", 175, date = 100).copy(artworkUrl = cover),
        )
        val merged = mergeCopies(songs, downloadedIds = setOf("dz_1"), newestFirst = true)
        assertEquals(listOf("dz_2", "dz_1"), merged.map { it.id })
        assertEquals(songs[0].copy(durationMs = 175_000L, artworkUrl = cover, dateAddedEpochMs = 100), merged[1])
        assertEquals(listOf("dz_1", "dz_2"), mergeCopies(songs, emptySet(), newestFirst = false).map { it.id })
    }

    @Test
    fun listenedTimeSavedAsLength_isRepaired() = runBlocking {
        val memo = song("content://media/9", "Memo", "Aku", 5, AudioSourceType.LOCAL)
        saveOldData(
            favorites = listOf(song("dz_1", "Play Date", "Melanie Martinez", 5), song("dz_2", "blue", "yung kai", 12), memo),
            playlist = listOf(song("dz_2", "blue", "yung kai", 214), song("dz_3", "Espresso", "Sabrina Carpenter", 175)),
        )
        val favorites = FavoritesRepository(favoritesFile, null)
        val playlists = UserPlaylistStore(app)
        val tidy = SavedSongsTidy(app.filesDir, favorites, playlists, null)
        tidy.runOnce()
        assertEquals(listOf(0L, 214_000L, 5_000L), favorites.favorites.value.map { it.durationMs })

        tidy.rememberLength("dz_1", 179_000L)
        tidy.rememberLength("dz_3", 400_000L)
        assertEquals(listOf(179_000L, 214_000L, 5_000L), FavoritesRepository(favoritesFile, null).favorites.value.map { it.durationMs })
        assertEquals(listOf(214_000L, 175_000L), playlists.playlists.value.single().tracks.map { it.durationMs })
        assertFalse(File(app.filesDir, "mupa_favorites.json.rusak").exists())
    }
}
