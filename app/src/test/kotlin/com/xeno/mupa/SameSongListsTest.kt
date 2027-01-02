package com.xeno.mupa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SongIndex
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.auth.MupaYouTubeSyncRepository
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.spotify.MupaSpotifyImporter
import com.xeno.mupa.data.spotify.SpotifyLikedImportTarget
import com.xeno.mupa.data.spotify.SpotifyRemotePlaylist
import com.xeno.mupa.data.spotify.SpotifyRemoteTrack
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.api.CatalogProvider
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import com.xeno.mupa.ui.screens.LibraryUiState
import com.xeno.mupa.ui.undo.MupaUndo
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Lagu yang sama dari sumber berbeda tidak boleh ganda di daftar mana pun, dan lagu yang berbeda tidak boleh hilang. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SameSongListsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val favoritesFile = File(context.filesDir, "uji_favorit.json")

    @Before
    fun clean() {
        context.filesDir.listFiles().orEmpty().filter { it.isFile }.forEach { it.delete() }
    }

    @After
    fun signOut() = InnerTubeAuthConfig.clearSession()

    private fun song(id: String, title: String, artist: String, seconds: Int, source: AudioSourceType = AudioSourceType.STREAMING) =
        Track(id = id, title = title, artistName = artist, durationMs = seconds * 1_000L, sourceType = source)

    private fun favorites() = FavoritesRepository(favoritesFile, null)

    private fun FavoritesRepository.titles() = favorites.value.map { it.title }

    // --- Favorit ---

    @Test
    fun oneTap_turnsTheHeartOff_evenWhenBothAFileAndAStreamAreFavorites() {
        val repo = favorites()
        val file = song("content://media/1", "blue", "yung kai", 214, AudioSourceType.LOCAL)
        val stream = song("dz_1", "blue", "yung kai", 214)
        repo.addFavoritesBatch(listOf(file, stream))
        assertEquals(2, repo.favorites.value.size)

        val shown = song("abcdefghijk", "blue", "yung kai - Topic", 215)
        assertFalse(repo.toggleFavorite(shown))
        assertFalse("hatinya masih menyala", repo.isTrackFavorited(shown))

        MupaUndo.undo(MupaUndo.offer.value!!)
        assertEquals(listOf(file.id, stream.id), repo.favorites.value.map { it.id })
    }

    @Test
    fun sameSongFromAnotherSource_isNotAFavoriteTwice() {
        val repo = favorites()
        repo.addFavoritesBatch(
            listOf(
                song("dz_1", "Die With A Smile", "Lady Gaga, Bruno Mars", 251),
                song("dz_2", "Déjà Vu", "Beyoncé, JAY-Z", 240),
                song("dz_3", "I'm Gonna Be (500 Miles)", "The Proclaimers", 166),
                song("dz_4", "Smokin Out The Window", "Bruno Mars, Anderson .Paak, Silk Sonic", 197),
            ),
        )
        val again = listOf(
            song("it_1", "Die With A Smile", "Bruno Mars & Lady Gaga", 252),
            song("it_2", "Deja Vu (feat. JAY-Z)", "Beyonce", 240),
            song("it_3", "I'm Gonna Be (500 Miles) [2004 Remaster]", "The Proclaimers", 167),
            song("it_4", "Smokin Out The Window", "Silk Sonic, Bruno Mars & Anderson .Paak", 197),
        )
        assertEquals(0, repo.addFavoritesBatch(again))
        again.forEach { assertTrue("${it.title} tidak dikenali", repo.isTrackFavorited(it)) }
        assertEquals(4, repo.favorites.value.size)
    }

    @Test
    fun differentVersions_stayAndSurviveARestart() {
        val versions = listOf(
            song("dz_1", "Those Eyes", "New West", 220),
            song("dz_2", "Those Eyes (feat. Zeph)", "New West", 221),
            song("dz_3", "School Rooftop (Bird Sounds)", "hisohkah", 85),
            song("dz_4", "School Rooftop (Intro) [Slowed Down Version]", "hisohkah", 126),
            song("dz_5", "LALALA PIPIPI", "Shiloh Dynasty", 94),
            song("dz_6", "LALALA PIPIPI (Sped Up)", "Shiloh Dynasty", 84),
            song("dz_7", "LALALA PIPIPI (Slowed)", "Shiloh Dynasty", 106),
        )
        val records = versions.joinToString(",") {
            """{"id":"${it.id}","title":"${it.title}","artistName":"${it.artistName}","durationMs":${it.durationMs},"sourceType":"STREAMING","addedAtEpochMs":5}"""
        }
        favoritesFile.writeText("[$records]")
        assertEquals(versions.map { it.title }, favorites().titles())
        Thread.sleep(300)
        assertEquals("hilang dari file", versions.map { it.title }, favorites().titles())
    }

    // --- Playlist ---

    @Test
    fun importingAPlaylistAgain_throughAnotherCatalog_doesNotDoubleIt() {
        val store = UserPlaylistStore(context)
        val first = listOf(
            song("dz_1", "Die With A Smile", "Lady Gaga, Bruno Mars", 251),
            song("dz_2", "End of Beginning", "Djo", 159),
            song("dz_3", "Those Eyes", "New West", 220),
        )
        store.upsertImportedPlaylist("Santai", first)
        val again = store.upsertImportedPlaylist(
            "Santai",
            listOf(
                song("it_1", "Die With A Smile", "Bruno Mars & Lady Gaga", 252),
                song("it_2", "End Of Beginning", "Djo", 159),
                song("it_3", "Those Eyes (Slowed)", "New West", 260),
                song("it_4", "Espresso", "Sabrina Carpenter", 175),
            ),
        )
        assertEquals(listOf("dz_1", "dz_2", "dz_3", "it_3", "it_4"), again.tracks.map { it.id })
    }

    // --- Spotify ---

    private class FakeCatalog(private val songs: List<Track>) : CatalogProvider {
        override val providerId = "uji"
        override suspend fun searchTracks(query: String, limit: Int) = Result.success(songs.take(limit))
        override suspend fun searchArtists(query: String, limit: Int) = Result.success(emptyList<Artist>())
        override suspend fun getArtistTopTracks(artistId: String, artistName: String) = Result.success(emptyList<Track>())
    }

    private fun importSpotify(
        catalog: List<Track>,
        remote: List<SpotifyRemoteTrack>,
        store: UserPlaylistStore,
        favorites: FavoritesRepository,
        liked: Boolean = false,
    ) = runBlocking {
        MupaSpotifyImporter(OkHttpClient(), MultiProviderCatalogAggregator(listOf(FakeCatalog(catalog))), store, favorites)
            .matchAndSavePlaylists(
                listOf(SpotifyRemotePlaylist("pl", "Dari Spotify", isLiked = liked) to remote),
                SpotifyLikedImportTarget.MUPA_FAVORITES,
            ) { _, _, _ -> }
    }

    @Test
    fun spotifyImport_twiceWithDifferentSources_staysOneCopy() {
        val store = UserPlaylistStore(context)
        val favorites = favorites()
        val remote = listOf(
            SpotifyRemoteTrack("Die With A Smile", "Lady Gaga, Bruno Mars", durationMs = 251_000),
            SpotifyRemoteTrack("Déjà Vu (feat. Jay-Z)", "Beyoncé", durationMs = 240_000),
        )
        val deezer = listOf(
            song("dz_1", "Die With A Smile", "Lady Gaga, Bruno Mars", 251),
            song("dz_2", "Déjà Vu (feat. Jay-Z)", "Beyoncé", 240),
        )
        val itunes = listOf(
            song("it_1", "Die With A Smile", "Bruno Mars & Lady Gaga", 252),
            song("it_2", "Deja Vu", "Beyonce & JAY-Z", 240),
        )
        for (liked in listOf(false, true)) {
            importSpotify(deezer, remote, store, favorites, liked)
            importSpotify(itunes, remote, store, favorites, liked)
        }
        assertEquals(listOf("dz_1", "dz_2"), store.playlists.value.single().tracks.map { it.id })
        assertEquals(listOf("dz_1", "dz_2"), favorites.favorites.value.map { it.id })
    }

    @Test
    fun spotifyImport_picksTheRightSong_forTitlesWithoutLatinLetters() {
        val store = UserPlaylistStore(context)
        val titles = listOf("アイドル", "夜に駆ける", "群青", "怪物", "三原色", "祝福", "勇者", "たぶん")
        val catalog = titles.mapIndexed { i, title -> song("dz_$i", title, "YOASOBI", 200 + i) }
        val remote = titles.mapIndexed { i, title -> SpotifyRemoteTrack(title, "YOASOBI", durationMs = (200 + i) * 1_000L) }
        importSpotify(catalog, remote.reversed(), store, favorites())
        assertEquals(titles.reversed(), store.playlists.value.single().tracks.map { it.title })
    }

    @Test
    fun spotifyImport_reportsAMissingSong_insteadOfSavingAnotherOne() {
        val store = UserPlaylistStore(context)
        val catalog = listOf(
            song("dz_1", "Espresso", "Sabrina Carpenter", 175),
            song("dz_2", "Something Else Entirely", "Some Band", 200),
        )
        val summary = importSpotify(
            catalog,
            listOf(
                SpotifyRemoteTrack("Espresso", "Sabrina Carpenter", durationMs = 175_000),
                SpotifyRemoteTrack("Lagu Yang Tidak Ada", "Band Lokal", durationMs = 222_000),
            ),
            store,
            favorites(),
        )
        assertEquals(listOf("Espresso"), store.playlists.value.single().tracks.map { it.title })
        assertEquals(1, summary.totalMatchedTracks)
        assertEquals(1, summary.warnings.size)
    }

    // --- YouTube Music ---

    private fun youTubeRow(id: String, title: String, artist: String, length: String) =
        """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$artist"},{"text":" • "},{"text":"$length"}]}}}]}}"""

    @Test
    fun youTubeSync_neverTurnsAFavoriteOff() {
        InnerTubeAuthConfig.updateSession("SAPISID=uji/uji; __Secure-3PAPISID=uji/uji")
        val liked = """{"contents":[${youTubeRow("aaaaaaaaaaa", "blue", "yung kai", "3:34")},${youTubeRow("bbbbbbbbbbb", "Espresso", "Sabrina Carpenter", "2:55")}]}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = okio.Buffer().also { chain.request().body?.writeTo(it) }.readUtf8()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body((if ("FEmusic_liked_videos" in body) liked else "{}").toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val repo = favorites()
        repo.toggleFavorite(song("dz_1", "blue", "yung kai", 214))

        val summary = runBlocking {
            MupaYouTubeSyncRepository(InnerTubeProvider(client), repo, UserPlaylistStore(context)).syncLibraryFromYouTubeMusic()
        }.getOrThrow()

        assertEquals("favorit lama hilang", setOf("blue", "Espresso"), repo.titles().toSet())
        assertEquals(1, summary.likedAdded)
    }

    // --- Baru Diputar ---

    @Test
    fun recentlyPlayed_showsASongOnce_whicheverSourceItPlayedFrom() {
        val repo = ListeningStatsRepository(context)
        Thread.sleep(200)
        val now = System.currentTimeMillis()
        fun play(id: String, title: String, artist: String, hoursAgo: Int) =
            BackupPlayEventRecord(trackId = id, title = title, artistName = artist, startedAtMs = now - hoursAgo * 3_600_000L, durationSec = 60)
        repo.restorePlayEventsFromBackup(
            listOf(
                play("dz_1", "blue", "yung kai", 5),
                play("dz_2", "Espresso", "Sabrina Carpenter", 4),
                play("dz_3", "blue (Slowed)", "yung kai", 3),
                play("aaaaaaaaaaa", "blue", "yung kai - Topic", 2),
            ),
            replaceExisting = true,
        )
        val deadline = now + 10_000
        while (repo.stats.value.totalPlays != 4 && System.currentTimeMillis() < deadline) Thread.sleep(20)
        assertEquals(listOf("aaaaaaaaaaa", "dz_3", "dz_2"), repo.stats.value.recentlyPlayed.map { it.id })
        assertEquals("hitungan putar tidak berubah", 4, repo.stats.value.totalPlays)
    }

    // --- Unduhan ---

    @Test
    fun heartFilterInDownloads_findsASongLikedThroughAnotherCatalog() {
        val blue = song("dz_1", "blue", "yung kai", 214)
        val espresso = song("dz_2", "Espresso", "Sabrina Carpenter", 175)
        val state = LibraryUiState(
            offlineTracks = listOf(blue, espresso),
            favoriteSongs = SongIndex(listOf(song("it_9", "Blue", "yung kai", 215))),
            favoritesOnlyInList = true,
        )
        assertEquals(listOf(blue), state.downloadsMatching(""))
        assertEquals(emptyList<Track>(), state.downloadsMatching("espresso"))
        assertEquals(listOf(espresso), state.copy(favoritesOnlyInList = false).downloadsMatching("sabrina"))
    }
}
