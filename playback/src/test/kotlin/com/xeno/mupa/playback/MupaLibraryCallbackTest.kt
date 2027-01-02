package com.xeno.mupa.playback

import android.net.Uri
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.MupaMediaCatalog.Contents
import com.xeno.mupa.playback.MupaMediaCatalog.Folder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class MupaLibraryCallbackTest {

    private val songs = listOf("a", "b", "c").map { Track(id = it, title = "Lagu $it", artistName = "Artis") }
    private val catalog = object : MupaMediaCatalog {
        override suspend fun sections() = listOf(Folder("favorites", "Favorit"))
        override fun prepareOfflineSongs() = Unit
        override fun applySavedSound() = Unit
        override suspend fun contents(folderId: String) = if (folderId == "favorites") Contents(tracks = songs) else null
        override suspend fun search(query: String) = songs.filter { it.title.endsWith(query) }
        override suspend fun somethingToPlay() = songs.reversed()
        override fun shareableArtwork(url: String?): Uri? = null
        override fun isFavorite(track: Track) = false
        override fun toggleFavorite(track: Track) = true
    }
    private val store = QueuePersistenceStore(File(kotlin.io.path.createTempDirectory("queue").toFile(), "queue.json"))
    private val scope = CoroutineScope(Dispatchers.IO)
    private var allowed = true
    private val callback = object : MupaLibraryCallback({ catalog }, { store }, scope) {
        override fun mayBrowse(session: MediaSession, controller: MediaSession.ControllerInfo) = allowed
    }
    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private val controller = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
        "com.example.car", 1, 1, MediaLibraryInfo.VERSION_INT, 4, false, android.os.Bundle.EMPTY, true,
    )

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        player = ExoPlayer.Builder(context).setLooper(Looper.getMainLooper()).build()
        session = MediaSession.Builder(context, player).build()
    }

    @After
    fun tearDown() {
        session.release()
        player.release()
        scope.cancel()
    }

    private fun <T> ListenableFuture<T>.await(): T = get(5, TimeUnit.SECONDS)

    private fun set(item: MediaItem) = callback.onSetMediaItems(session, controller, mutableListOf(item), 0, 0L)

    private fun song(folder: String, id: String) = MediaItem.Builder().setMediaId(MupaBrowseId.Song(folder, id).encode()).build()

    private fun voice(query: String) = MediaItem.Builder()
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).build()).build()

    /** Sambungan sungguhan, seperti layar Mupa ke pemutarnya: Media3 1.11 pernah menolak semua tombol. */
    @Test
    fun theAppCanControlItsOwnPlayer() {
        player.setMediaItems(songs.map { it.toQueueItem() }, 1, 0L)
        val own = MediaSession.Builder(RuntimeEnvironment.getApplication(), player).setId("sendiri").setCallback(callback).build()
        val pending = MediaController.Builder(RuntimeEnvironment.getApplication(), own.token).buildAsync()
        repeat(50) {
            shadowOf(Looper.getMainLooper()).idle()
            if (!pending.isDone) Thread.sleep(20)
        }
        val app = pending.await()
        val needed = listOf(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_CHANGE_MEDIA_ITEMS, Player.COMMAND_SET_REPEAT_MODE, Player.COMMAND_SET_VOLUME,
        )
        assertEquals(emptyList<Int>(), needed.filterNot(app::isCommandAvailable))
        assertTrue(app.isSessionCommandAvailable(MupaPlaybackService.COMMAND_TOGGLE_FAVORITE))
        assertTrue(app.isSessionCommandAvailable(MupaPlaybackService.COMMAND_TOGGLE_SHUFFLE))
        app.release()
        own.release()
    }

    @Test
    fun pickingASongPlaysItsWholeListFromThatSong() {
        val result = set(song("favorites", "b")).await()
        assertEquals(listOf("a", "b", "c"), result.mediaItems.map { it.mediaId })
        assertEquals(1, result.startIndex)
        assertEquals(MupaPlaybackService.STREAM_SCHEME, result.mediaItems[0].localConfiguration?.uri?.scheme)
    }

    @Test
    fun voiceRequestsPlayResultsOrSomethingWhenNoTitleIsGiven() {
        assertEquals(listOf("c"), set(voice("c")).await().mediaItems.map { it.mediaId })
        assertEquals(listOf("c", "b", "a"), set(voice("")).await().mediaItems.map { it.mediaId })
    }

    @Test
    fun unknownSongFailsInsteadOfClearingTheQueue() {
        listOf(song("favorites", "gone"), song("gone", "a"), voice("zzz")).forEach { item ->
            assertThrows(ExecutionException::class.java) { set(item).await() }
        }
    }

    @Test
    fun strangersCannotReadOrPlayTheLibrary() {
        allowed = false
        val error = assertThrows(ExecutionException::class.java) { set(song("favorites", "a")).await() }
        assertEquals(SecurityException::class.java, error.cause?.javaClass)
    }

    @Test
    fun songsFromMupaItselfPassThroughUnchanged() {
        allowed = false
        val own = songs.map { it.toQueueItem() }.toMutableList()
        val result = callback.onSetMediaItems(session, controller, own, 2, 1_000L).await()
        assertEquals(own, result.mediaItems)
        assertEquals(2, result.startIndex)
        assertEquals(1_000L, result.startPositionMs)
    }

    @Test
    fun resumptionRestoresSavedQueueAndPosition() {
        assertThrows(ExecutionException::class.java) { callback.onPlaybackResumption(session, controller).await() }
        store.save(songs, currentIndex = 1, positionMs = 42_000L)
        val result = callback.onPlaybackResumption(session, controller).await()
        assertEquals(listOf("a", "b", "c"), result.mediaItems.map { it.mediaId })
        assertEquals(1, result.startIndex)
        assertEquals(42_000L, result.startPositionMs)
    }
}
