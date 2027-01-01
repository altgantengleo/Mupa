package com.xeno.mupa

import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.data.playlists.SmartField
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.data.playlists.SmartPlaylistEngine
import com.xeno.mupa.data.playlists.SmartRule
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.playback.eq.EqPreset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class SmartPlaylistTest {
    private val now = 1_800_000_000_000L
    private val day = SmartPlaylistEngine.DAY_MS

    private fun song(id: String, artist: String = "Artis $id", favoritedDaysAgo: Int? = null) = Track(
        id = id,
        title = "Lagu $id",
        artistName = artist,
        durationMs = 200_000L,
        dateAddedEpochMs = favoritedDaysAgo?.let { now - it * day } ?: 0L,
    )

    private fun plays(track: Track, count: Int, daysAgo: Int) = List(count) {
        BackupPlayEventRecord(track.id, track.title, track.artistName, startedAtMs = now - daysAgo * day - it * 1_000L)
    }

    private fun List<Track>.ids() = map { it.id }

    private val hot = song("hot")
    private val old = song("old")
    private val once = song("once")
    private val saved = song("saved")
    private val liked = song("liked", favoritedDaysAgo = 2)
    private val likedLongAgo = song("dulu", favoritedDaysAgo = 90)
    private val songs = SmartPlaylistEngine.library(
        plays = plays(hot, 6, 1) + plays(old, 8, 60) + plays(once, 1, 3) + plays(saved, 4, 5),
        favorites = listOf(liked, likedLongAgo),
        downloads = listOf(saved),
        nowMs = now,
    )

    @Test
    fun readyMadeLists_pickTheRightSongs() {
        assertEquals(listOf("hot", "saved"), SmartPlaylistEngine.mostPlayed(songs).ids())
        assertEquals(listOf("old", "dulu"), SmartPlaylistEngine.forgotten(songs, now).ids())
        assertEquals(listOf("liked", "dulu"), SmartPlaylistEngine.newFavorites(songs).ids())
        assertEquals(listOf("old", "hot", "liked", "dulu"), SmartPlaylistEngine.notDownloaded(songs).ids())
    }

    @Test
    fun customRules_mustAllMatch() {
        fun match(vararg rules: SmartRule) = SmartPlaylistEngine.matching(songs, rules.toList(), now).ids()
        assertEquals(listOf("old", "hot"), match(SmartRule(SmartField.PLAYS, number = 5)))
        assertEquals(listOf("hot"), match(SmartRule(SmartField.PLAYS, number = 5), SmartRule(SmartField.LAST_PLAYED, number = 7)))
        assertEquals(listOf("old"), match(SmartRule(SmartField.PLAYS, number = 5), SmartRule(SmartField.LAST_PLAYED, number = 30, not = true)))
        assertEquals(listOf("saved"), match(SmartRule(SmartField.DOWNLOADED)))
        assertEquals(listOf("once"), match(SmartRule(SmartField.ARTIST, text = "artis ONCE")))
    }

    @Test
    fun sameSongFromTwoProviders_isOneSong() {
        val other = hot.copy(id = "hot-lain")
        val merged = SmartPlaylistEngine.library(plays(hot, 2, 1) + plays(other, 3, 1), listOf(other), emptyList(), now)
        assertEquals(1, merged.size)
        assertEquals(5, merged.single().plays)
        assertTrue(merged.single().isFavorite)
    }

    @Test
    fun incompleteRules_areRejected() {
        fun valid(vararg rules: SmartRule) = SmartPlaylist("smart_c_1", "Uji", rules.toList()).isValid
        assertFalse(valid())
        assertFalse(valid(SmartRule(SmartField.ARTIST, text = " ")))
        assertFalse(valid(SmartRule(SmartField.GENRE, text = "TIDAK_ADA")))
        assertFalse(valid(*Array(4) { SmartRule(SmartField.DOWNLOADED) }))
        assertTrue(valid(SmartRule(SmartField.GENRE, text = "KPOP"), SmartRule(SmartField.DOWNLOADED, not = true)))
    }

    @Test
    fun backup_keepsRules_andOldBackupsStillOpen() {
        val mine = SmartPlaylist("smart_c_1", "K-Pop baru", listOf(SmartRule(SmartField.GENRE, text = "KPOP")))
        val text = MupaBackupCodec.exportJson(UserPreferences(), EqPreset.FLAT, EqPreset.FLAT.gainsDb, smartPlaylists = listOf(mine))
        assertEquals(listOf(mine), MupaBackupCodec.importJson(text).getOrThrow().smartPlaylists)
        assertTrue(MupaBackupCodec.importJson("""{"app":"mupa","schemaVersion":4}""").getOrThrow().smartPlaylists.isEmpty())
    }

    /** Lama didengar pernah terpakai sebagai panjang lagu, sehingga pencocokan menolak lagu yang benar. */
    @Test
    fun history_keepsTheRealSongLength() = runBlocking {
        val stats = ListeningStatsRepository(ApplicationProvider.getApplicationContext())
        val track = song("panjang").copy(sourceType = AudioSourceType.STREAMING)
        stats.recordTrackPlay(track)
        stats.addListenedSeconds(track, 5)
        val recent = withTimeout(10_000L) { stats.stats.first { s -> s.recentlyPlayed.any { it.id == "panjang" } } }
        assertEquals(200_000L, recent.recentlyPlayed.first { it.id == "panjang" }.durationMs)

        val unknown = BackupPlayEventRecord("lama", "Lagu lama", "Artis", startedAtMs = System.currentTimeMillis() - 60_000L, durationSec = 5)
        stats.restorePlayEventsFromBackup(listOf(unknown))
        assertEquals("catatan lama: lebih baik tidak tahu daripada salah", 0L, stats.stats.value.recentlyPlayed.first { it.id == "lama" }.durationMs)
    }
}
