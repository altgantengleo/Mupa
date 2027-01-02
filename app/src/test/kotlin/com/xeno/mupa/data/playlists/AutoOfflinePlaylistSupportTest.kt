package com.xeno.mupa.data.playlists

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.SongIndex
import com.xeno.mupa.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutoOfflinePlaylistSupportTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "KOVA",
        isFavorite: Boolean = false,
    ): Track = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = 180_000L,
        sourceType = AudioSourceType.STREAMING,
        isFavorite = isFavorite,
    )

    @Test
    fun identifiesAutoOfflinePlaylistIdsAccurately() {
        assertTrue(isAutoOfflinePlaylistId(AUTO_OFFLINE_FAVORITES_ID))
        assertTrue(isAutoOfflinePlaylistId(AUTO_OFFLINE_RECENT_ID))
        assertFalse(isAutoOfflinePlaylistId("user_pl_123"))
        assertFalse(isAutoOfflinePlaylistId(""))
    }

    @Test
    fun returnsEmptyWhenNoOfflineTracksExist() {
        val result = buildAutoOfflinePlaylists(
            offlineTracks = emptyList(),
            favorites = SongIndex(listOf(track(id = "t1", title = "title", artist = "artist"))),
        )
        assertTrue(result.isEmpty())
    }

    @Test
    fun matchesFavoritesByFlagExactIdAndCanonicalKeyAndDeduplicates() {
        val flagged = track(id = "yt_1", title = "Sunset Drive", artist = "Aki", isFavorite = true)
        val exactFav = track(id = "yt_2", title = "Night Pulse", artist = "Ren")
        val canonicalFav = track(id = "yt_3", title = "Blue", artist = "yung kai")
        val duplicateCanonical = track(id = "yt_3", title = "Blue", artist = "yung kai")
        val regular = track(id = "yt_4", title = "Rain Echo", artist = "Mina")

        // ID yang sama cukup, apa pun tulisan judulnya; ID lain cukup bila lagunya sama.
        val savedWithTheSameId = track(id = "yt_2", title = "Judul lama")
        val savedFromAnotherCatalog = track(id = "dz_9999", title = "Blue", artist = "yung kai")

        val playlists = buildAutoOfflinePlaylists(
            offlineTracks = listOf(flagged, exactFav, canonicalFav, duplicateCanonical, regular),
            favorites = SongIndex(listOf(savedWithTheSameId, savedFromAnotherCatalog)),
            favoritesLabel = "Offline Favorites",
            recentLabel = "Recent Downloads",
        )

        assertEquals(2, playlists.size)

        val favPlaylist = playlists[0]
        assertEquals(AUTO_OFFLINE_FAVORITES_ID, favPlaylist.id)
        assertEquals("Offline Favorites", favPlaylist.name)
        assertEquals(AudioSourceType.LOCAL, favPlaylist.sourceType)
        assertTrue(favPlaylist.isPinned)
        assertEquals(listOf("yt_1", "yt_2", "yt_3"), favPlaylist.tracks.map { it.id })

        val recentPlaylist = playlists[1]
        assertEquals(AUTO_OFFLINE_RECENT_ID, recentPlaylist.id)
        assertEquals("Recent Downloads", recentPlaylist.name)
        assertEquals(AudioSourceType.LOCAL, recentPlaylist.sourceType)
        assertFalse(recentPlaylist.isPinned)
        assertEquals(listOf("yt_1", "yt_2", "yt_3", "yt_4"), recentPlaylist.tracks.map { it.id })
    }

    @Test
    fun omitsFavoritesPlaylistWhenNoOfflineTrackIsFavoritedAndCapsRecentAt40() {
        val fiftyFive = (1..55).map { idx ->
            track(id = "dl_$idx", title = "Song $idx", artist = "Artist $idx")
        }

        val playlists = buildAutoOfflinePlaylists(
            offlineTracks = fiftyFive,
            favorites = SongIndex(listOf(track(id = "not_downloaded", title = "Elsewhere"))),
        )

        assertEquals(1, playlists.size)
        assertEquals(AUTO_OFFLINE_RECENT_ID, playlists[0].id)
        assertEquals(40, playlists[0].tracks.size)
        assertEquals("dl_1", playlists[0].tracks.first().id)
        assertEquals("dl_40", playlists[0].tracks.last().id)
    }

    @Test
    fun autoOfflinePlaylistPrefsPersistsAndEmitsStateChanges() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        AutoOfflinePlaylistPrefs.setEnabled(ctx, true)
        assertTrue(AutoOfflinePlaylistPrefs.isEnabled)
        assertTrue(AutoOfflinePlaylistPrefs.enabledFlow.value)

        AutoOfflinePlaylistPrefs.setEnabled(ctx, false)
        assertFalse(AutoOfflinePlaylistPrefs.isEnabled)
        assertFalse(AutoOfflinePlaylistPrefs.enabledFlow.value)

        val sp = ctx.getSharedPreferences("mupa_auto_offline_playlists", Context.MODE_PRIVATE)
        assertFalse(sp.getBoolean("auto_offline_playlists_enabled", true))

        // Restore default true so subsequent tests in same JVM see clean state
        AutoOfflinePlaylistPrefs.setEnabled(ctx, true)
        assertTrue(AutoOfflinePlaylistPrefs.isEnabled)
    }
}
