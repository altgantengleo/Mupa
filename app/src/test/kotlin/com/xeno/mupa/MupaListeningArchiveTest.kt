package com.xeno.mupa

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.backup.MupaBackupCodec
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningArchive
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.playback.eq.EqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class MupaListeningArchiveTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val events = File(context.filesDir, "mupa_listening_stats.json")
    private val archive = File(context.filesDir, "mupa_listening_archive.json")
    private val now = System.currentTimeMillis()

    @Before
    fun clean() {
        events.delete()
        archive.delete()
        File(context.filesDir, "mupa_recent_tracks.json").delete()
    }

    /** Satu pemutaran per jam, 60 dtk, yang terakhir satu jam lalu. */
    private fun history(count: Int) = (0 until count).map { i ->
        BackupPlayEventRecord(
            trackId = "t${i % 40}",
            title = "Lagu ${i % 40}",
            artistName = "Artis ${i % 10}",
            startedAtMs = now - (count - i) * 3_600_000L,
            durationSec = 60,
        )
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("Waktu habis: $what", System.currentTimeMillis() < deadline)
            Thread.sleep(20)
        }
    }

    private fun repoWith(count: Int): ListeningStatsRepository {
        val repo = ListeningStatsRepository(context)
        Thread.sleep(200)
        repo.restorePlayEventsFromBackup(history(count), replaceExisting = true)
        waitFor("riwayat tersimpan") { events.exists() }
        return repo
    }

    @Test
    fun play2501_increasesTotal_andSurvivesRestart() {
        val repo = repoWith(2_500)
        assertEquals(2_500, repo.stats.value.totalPlays)

        repo.recordTrackPlay(Track(id = "baru", title = "Baru", artistName = "Artis"))
        waitFor("total 2501") { repo.stats.value.totalPlays == 2_501 }
        assertEquals(2_500, repo.stats.value.historyPlays)
        assertEquals(2_500, repo.stats.value.totalMinutes)
        waitFor("tersimpan") { archive.exists() && events.readText().contains("\"baru\"") }

        val reopened = ListeningStatsRepository(context)
        waitFor("dimuat ulang") { reopened.stats.value.totalPlays > 0 }
        assertEquals(2_501, reopened.stats.value.totalPlays)
    }

    @Test
    fun weeklyPlaysAndStreak_useRealDates() {
        val stats = repoWith(4_000).stats.value
        assertEquals(4_000, stats.totalPlays)
        assertTrue("minggu ini ${stats.weeklyPlays}", stats.weeklyPlays in 140..168)
        assertTrue("streak ${stats.streakDays}", stats.streakDays >= 166)
        assertEquals(stats.streakDays, stats.longestStreakDays)
    }

    @Test
    fun crashBetweenTheTwoWrites_doesNotCountTwice() {
        val repo = repoWith(2_500)
        val oldEvents = events.readText()
        repo.recordTrackPlay(Track(id = "baru", title = "Baru", artistName = "Artis"))
        waitFor("tersimpan") { archive.exists() && events.readText().contains("\"baru\"") }
        events.writeText(oldEvents)

        val reopened = ListeningStatsRepository(context)
        waitFor("dimuat ulang") { reopened.stats.value.totalPlays > 0 }
        assertEquals(2_500, reopened.stats.value.totalPlays)
    }

    @Test
    fun backupRoundTrip_keepsTotal_andRestoringTwiceDoesNotDuplicate() {
        val repo = repoWith(3_000)
        val raw = MupaBackupCodec.exportJson(
            preferences = UserPreferences(),
            eqPreset = EqPreset.FLAT,
            eqGainsDb = EqPreset.FLAT.gainsDb,
            listeningEvents = repo.exportPlayEventsForBackup(),
            listeningArchive = repo.exportArchiveForBackup(),
        )
        val restored = MupaBackupCodec.importJson(raw).getOrThrow()
        clean()
        val fresh = ListeningStatsRepository(context)
        Thread.sleep(200)
        repeat(2) {
            fresh.restorePlayEventsFromBackup(restored.listeningEvents, incomingArchive = restored.listeningArchive)
            assertEquals(3_000, fresh.stats.value.totalPlays)
        }
    }

    @Test
    fun oldBackup_bringsBackLostHistory_withoutDuplicates() {
        val all = history(3_000)
        val repo = ListeningStatsRepository(context)
        Thread.sleep(200)
        repo.restorePlayEventsFromBackup(all.takeLast(2_500), replaceExisting = true)
        repo.restorePlayEventsFromBackup(all.take(2_500))
        assertEquals(3_000, repo.stats.value.totalPlays)
        repo.restorePlayEventsFromBackup(all.take(2_500))
        assertEquals(3_000, repo.stats.value.totalPlays)
    }

    @Test
    fun journalDays_keepTopSongsAfterDetailsAreArchived() {
        val stats = repoWith(4_000).stats.value
        assertEquals(4_000, stats.days.sumOf { it.plays })
        assertEquals(4_000, stats.monthTotals.values.sumOf { it.plays })
        assertEquals(4_000L * 60, stats.days.sumOf { it.seconds })
        assertEquals(stats.days.map { it.epochDay }.sorted().distinct(), stats.days.map { it.epochDay })
        assertTrue(stats.days.all { it.tracks.isNotEmpty() })
        val oldest = stats.days[1]
        assertEquals(24, oldest.plays)
        assertEquals(ListeningArchive.MAX_DAY_TRACKS, oldest.tracks.size)

        waitFor("arsip tersimpan") { archive.exists() }
        val reopened = ListeningStatsRepository(context)
        waitFor("dimuat ulang") { reopened.stats.value.totalPlays == 4_000 }
        assertEquals(stats.days, reopened.stats.value.days)
    }

    @Test
    fun archiveFromBeforeTheJournal_stillLoads() {
        archive.writeText("""{"months":{"2026-01":{"plays":7,"seconds":420}},"firstEventMs":1,"lastEventMs":2}""")
        events.writeText("[]")
        val repo = ListeningStatsRepository(context)
        waitFor("dimuat") { repo.stats.value.totalPlays == 7 }
        assertEquals(7, repo.stats.value.monthTotals.getValue("2026-01").plays)
        assertTrue(repo.stats.value.days.isEmpty())
    }

    /** Grid Beranda dulu kosong sampai riwayat penuh selesai dibaca. */
    @Test
    fun recentSongs_areThereFromTheVeryFirstRead() {
        val first = repoWith(30)
        val recentFile = File(context.filesDir, "mupa_recent_tracks.json")
        waitFor("lagu terakhir tersimpan") { recentFile.exists() }
        val expected = first.stats.value.recentlyPlayed.map { it.id }
        assertTrue(expected.size >= 6)
        // Riwayat penuh sengaja dihilangkan: yang tampil harus dari daftar pendek.
        events.delete()
        assertEquals(expected, ListeningStatsRepository(context).stats.value.recentlyPlayed.map { it.id })
    }

    @Test
    fun aDamagedRecentFile_isIgnored() {
        File(context.filesDir, "mupa_recent_tracks.json").writeText("{rusak")
        assertTrue(ListeningStatsRepository(context).stats.value.recentlyPlayed.isEmpty())
    }
}
