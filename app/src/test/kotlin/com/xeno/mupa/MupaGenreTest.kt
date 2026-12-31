package com.xeno.mupa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.ArtistGenre
import com.xeno.mupa.core.model.CatalogGenreResolver
import com.xeno.mupa.core.model.CatalogSongGenre
import com.xeno.mupa.core.model.GenreIndex
import com.xeno.mupa.core.model.MupaTasteClassifier.classifyScene
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.data.genre.GenreStore
import com.xeno.mupa.data.genre.GenreUpdater
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.providers.ItunesCatalogProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MupaGenreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val now = System.currentTimeMillis()

    @Before
    @After
    fun clean() {
        listOf("mupa_genres.json", "mupa_listening_stats.json", "mupa_listening_archive.json", "mupa_taste_signals.json")
            .forEach { File(context.filesDir, it).delete() }
        GenreStore.load(context)
    }

    private fun songs(artist: String, genre: String, vararg titles: String, id: String = artist) =
        titles.map { CatalogSongGenre(it, id, artist, genre) }

    private fun resolve(artist: String, results: List<CatalogSongGenre>, vararg heard: String) =
        CatalogGenreResolver.resolve(artist, results, heard.toList(), now)

    @Test
    fun unknownSongs_areNeverCalledPop() {
        assertEquals(MusicScene.UNKNOWN, classifyScene("Lagu Acak", "Artis Tak Dikenal"))
        assertEquals(MusicScene.UNKNOWN, classifyScene("Location", "Khalid"))
    }

    @Test
    fun wordsInTitles_noLongerDecideTheGenre() {
        assertEquals(MusicScene.EDM_ELECTRONIC, classifyScene("One More Time", "Daft Punk"))
        assertEquals(MusicScene.UNKNOWN, classifyScene("Future Nostalgia", "Dua Lipa"))
        assertEquals(MusicScene.UNKNOWN, classifyScene("Rock Your Body", "Justin Timberlake"))
        assertEquals(MusicScene.PHONK_DRIFT, classifyScene("Close Eyes", "DVRST"))
        assertEquals(MusicScene.HIPHOP_TRAP, classifyScene("Praise The Lord", "A\$AP Rocky"))
    }

    @Test
    fun catalogNames_mapToTheRightScene() {
        mapOf(
            "Hard Rock" to MusicScene.ROCK_METAL,
            "Hardcore Rap" to MusicScene.HIPHOP_TRAP,
            "Indo Pop" to MusicScene.INDO_GALAU_INDIE,
            "Indie Pop" to MusicScene.INDIE_ALTERNATIVE,
            "J-Pop" to MusicScene.JP_ANIME,
            "K-Pop" to MusicScene.KPOP,
            "R&B/Soul" to MusicScene.RNB_SOUL,
            "Dance" to MusicScene.EDM_ELECTRONIC,
            "Pop" to MusicScene.GLOBAL_POP,
            "Soundtrack" to null,
            null to null,
        ).forEach { (name, scene) -> assertEquals("$name", scene, CatalogGenreResolver.sceneFor(name)) }
    }

    @Test
    fun indonesianPop_isRecognisedFromItsTitles() {
        val noah = resolve("NOAH", songs("Noah", "Pop", "Separuh Aku", "Yang Terdalam", "Menunggumu"))
        assertEquals(MusicScene.INDO_GALAU_INDIE, noah.scene)
        assertEquals(MusicScene.GLOBAL_POP, resolve("Dua Lipa", songs("Dua Lipa", "Pop", "Levitating", "Houdini")).scene)
        // Band rock berbahasa Indonesia tetap rock.
        assertEquals(MusicScene.ROCK_METAL, resolve("X", songs("X", "Rock", "Cinta Kita", "Hujan Malam")).scene)
    }

    @Test
    fun phonkArtists_areRefinedFromElectronic() {
        assertEquals(MusicScene.PHONK_DRIFT, resolve("Kordhell", songs("Kordhell", "Electronic", "Killers From The Northside")).scene)
        assertEquals(MusicScene.EDM_ELECTRONIC, resolve("Zedd", songs("Zedd", "Electronic", "Clarity")).scene)
    }

    @Test
    fun sameNamedArtists_areSeparatedByTheSongsActuallyHeard() {
        val both = songs("LiSA", "Anime", "Gurenge", "Homura", id = "1") + songs("LISA", "K-Pop", "MONEY", "Rockstar", id = "2")
        assertEquals(MusicScene.JP_ANIME, resolve("LiSA", both, "Gurenge").scene)
        assertEquals(MusicScene.KPOP, resolve("LISA", both, "MONEY").scene)
        assertNull("tidak menebak", resolve("LISA", both, "Judul Lain").scene)
    }

    @Test
    fun oneSong_canDifferFromItsArtist() {
        GenreStore.putAll(mapOf("queen" to resolve("Queen", songs("Queen", "Rock", "Bohemian Rhapsody", "We Will Rock You") + songs("Queen", "Dance", "Another One Bites the Dust (Remix)"))))
        assertEquals(MusicScene.ROCK_METAL, classifyScene("Bohemian Rhapsody", "Queen"))
        assertEquals(MusicScene.EDM_ELECTRONIC, classifyScene("Another One Bites the Dust", "Queen"))
    }

    @Test
    fun correction_winsOverTheCatalog_andSurvivesRestart() {
        GenreStore.pin("Fourtwnty", MusicScene.COUNTRY)
        GenreStore.putAll(mapOf("fourtwnty" to ArtistGenre(MusicScene.GLOBAL_POP, checkedAtMs = now)))
        GenreIndex.replaceAll(emptyMap())
        GenreStore.load(context)
        assertEquals(MusicScene.COUNTRY, classifyScene("Zona Nyaman", "Fourtwnty"))
        GenreStore.pin("Fourtwnty", null)
        assertEquals(MusicScene.INDO_GALAU_INDIE, classifyScene("Zona Nyaman", "Fourtwnty"))
    }

    @Test
    fun lookup_startsWithTheMostPlayed_andSkipsWhatIsKnown() {
        GenreStore.putAll(mapOf("queen" to ArtistGenre(MusicScene.ROCK_METAL, checkedAtMs = now), "khalid" to ArtistGenre(null, checkedAtMs = now - 31 * GenreUpdater.DAY_MS)))
        val plays = List(2) { play("Khalid", 1) } + List(5) { play("NOAH", 1) } + List(9) { play("Queen", 1) } + play("Artis tidak dikenal", 1)
        assertEquals(listOf("noah", "khalid"), GenreUpdater.pendingArtists(plays, now).map { it.key })
    }

    @Test
    fun itunesResponse_keepsGenrePerSong() {
        val raw = """{"results":[{"trackName":"Numb","artistId":42,"artistName":"Linkin Park","primaryGenreName":"Hard Rock"},{"artistName":"Tanpa judul"}]}"""
        assertEquals(listOf(CatalogSongGenre("Numb", "42", "Linkin Park", "Hard Rock")), ItunesCatalogProvider.parseSongGenres(raw))
    }

    private var played = 0

    private fun play(artist: String, daysAgo: Int, seconds: Int = 180, title: String = "Lagu $artist") = BackupPlayEventRecord(
        trackId = "$artist-$title", title = title, artistName = artist, startedAtMs = now - daysAgo * GenreUpdater.DAY_MS - 1_000L * ++played, durationSec = seconds,
    )

    private fun tasteOf(plays: List<BackupPlayEventRecord>): ListeningStatsRepository {
        val repo = ListeningStatsRepository(context)
        Thread.sleep(200)
        repo.restorePlayEventsFromBackup(plays, replaceExisting = true)
        return repo
    }

    @Test
    fun taste_countsOnlyKnownGenres_andFollowsNewAnswers() {
        val repo = tasteOf(List(3) { play("Khalid", it) } + play("Linkin Park", 1))
        val before = repo.stats.value.tasteProfile
        assertEquals(listOf(MusicScene.ROCK_METAL), before.topGenres.map { it.scene })
        assertTrue("${before.knownGenreShare}", before.knownGenreShare < 0.5f)

        GenreStore.putAll(mapOf("khalid" to ArtistGenre(MusicScene.RNB_SOUL, checkedAtMs = now)))
        val deadline = System.currentTimeMillis() + 10_000
        while (repo.stats.value.tasteProfile.topGenres.firstOrNull()?.scene != MusicScene.RNB_SOUL) {
            assertTrue("selera tidak dihitung ulang", System.currentTimeMillis() < deadline)
            Thread.sleep(20)
        }
        assertEquals(1f, repo.stats.value.tasteProfile.knownGenreShare, 0.001f)
        assertEquals(listOf("Khalid"), repo.stats.value.tasteProfile.topGenreArtists)
        assertEquals("riwayat tidak berubah", 4, repo.stats.value.totalPlays)
    }

    @Test
    fun oldAndSkippedGenres_loseStrength() {
        val taste = tasteOf(
            List(10) { play("Linkin Park", 80) } + List(4) { play("Avicii", 1) } +
                List(4) { play("Drake", 1) } + List(9) { play("Drake", 1, seconds = 5) },
        ).stats.value.tasteProfile
        assertEquals(1.0, taste.genreAffinity.getValue("edm_electronic"), 0.001)
        assertTrue("rock lama memudar", taste.genreAffinity.getValue("rock_metal") < 0.3)
        assertEquals("hip-hop selalu dilewati", 0.0, taste.genreAffinity.getValue("hiphop_trap"), 0.001)
    }
}
