package com.xeno.mupa

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningDay
import com.xeno.mupa.data.stats.ListeningMonthTotal
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.TrackListeningStat
import com.xeno.mupa.data.stats.forYear
import com.xeno.mupa.data.stats.headlineOf
import com.xeno.mupa.data.stats.replayYear
import com.xeno.mupa.data.stats.replayYears
import com.xeno.mupa.ui.screens.AccountScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [34], qualifiers = "w393dp-h852dp-420dpi")
class YearReplayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun day(date: LocalDate, vararg songs: Pair<String, Int>) = ListeningDay(
        epochDay = date.toEpochDay().toInt(),
        plays = songs.sumOf { it.second },
        seconds = songs.sumOf { it.second } * 180L,
        tracks = songs.map { (name, plays) -> TrackListeningStat(Track(name, "Lagu $name", "Artis $name"), plays) },
    )

    private fun stats(vararg days: ListeningDay) = ListeningStatsSnapshot(
        totalPlays = days.sumOf { it.plays },
        totalMinutes = (days.sumOf { it.seconds } / 60).toInt(),
        days = days.toList(),
        monthTotals = days.groupBy { LocalDate.ofEpochDay(it.epochDay.toLong()).toString().take(7) }
            .mapValues { (_, d) -> ListeningMonthTotal(d.sumOf { it.plays }, d.sumOf { it.seconds }) },
    )

    private val lastYear = day(LocalDate.of(2026, 12, 31), "lama" to 9, "dua" to 1)
    private val newYear = day(LocalDate.of(2027, 1, 1), "baru" to 20)

    @Test
    fun january_keepsLastYear_andFebruaryMovesOn() {
        val both = stats(lastYear, newYear)
        assertEquals(2026, both.replayYear(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, both.replayYear(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, both.replayYear(LocalDate.of(2027, 1, 31)))
        assertEquals(listOf(2026), both.replayYears(LocalDate.of(2027, 1, 31)))
        assertEquals(2027, both.replayYear(LocalDate.of(2027, 2, 1)))
        assertEquals(listOf(2027, 2026), both.replayYears(LocalDate.of(2027, 2, 1)))
    }

    @Test
    fun emptyYears_fallBackToTheLastOneWithMusic() {
        assertEquals(2026, stats(lastYear).replayYear(LocalDate.of(2027, 3, 1)))
        assertEquals(2027, stats().replayYear(LocalDate.of(2027, 1, 5)))
        // Baru mulai memakai Mupa di bulan Januari.
        assertEquals(2027, stats(newYear).replayYear(LocalDate.of(2027, 1, 5)))
    }

    @Test
    fun eachYear_onlyTellsItsOwnStory() {
        val both = stats(lastYear, newYear)
        val old = both.forYear(2026)
        assertEquals(10, old.totalPlays)
        assertEquals(30, old.totalMinutes)
        assertEquals(listOf("lama", "dua"), old.topTracks.map { it.track.id })
        assertEquals("Artis lama", old.topArtists.first().artistName)
        assertEquals(9, old.obsessionSingleDayPlays)
        assertEquals(1, old.longestStreakDays)
        // 31 Desember 2026 hari Kamis.
        assertEquals(listOf(0, 0, 0, 30, 0, 0, 0), old.weekdayMinutes)

        val new = both.forYear(2027)
        assertEquals(listOf("baru"), new.topTracks.map { it.track.id })
        assertEquals(60, new.totalMinutes)
        assertEquals("Artis baru", both.headlineOf(2027).topArtist)
        assertEquals(0, both.forYear(2020).totalPlays)
        assertTrue(both.forYear(2020).topTracks.isEmpty())
    }

    /** Lewat penyimpanan sungguhan: tahun lama sudah diringkas, tetapi ceritanya masih utuh. */
    @Test
    fun archivedYear_canStillBeOpened() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf("mupa_listening_stats.json", "mupa_listening_archive.json").forEach { File(context.filesDir, it).delete() }
        fun plays(year: Int, count: Int, hour: Int, name: String) = (0 until count).map { i ->
            val at = LocalDateTime.of(year, 3, 1, hour, 0).plusDays(i / 10L).plusMinutes(i % 10 * 4L)
            val favorite = i % 10 < 6
            BackupPlayEventRecord(
                trackId = if (favorite) name else "$name${i % 10}",
                title = if (favorite) "Lagu $name" else "Lagu $name ${i % 10}",
                artistName = "Artis $name",
                startedAtMs = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                durationSec = 120,
            )
        }
        val repo = ListeningStatsRepository(context)
        Thread.sleep(200)
        repo.restorePlayEventsFromBackup(plays(2024, 1_000, 7, "pagi") + plays(2025, 2_500, 20, "malam"), replaceExisting = true)
        val all = repo.stats.value
        assertEquals(2_500, all.historyPlays)

        val old = all.forYear(2024)
        assertEquals(1_000, old.totalPlays)
        assertEquals(2_000, old.totalMinutes)
        assertEquals("pagi", old.topTracks.first().track.id)
        assertEquals(600, old.topTracks.first().playCount)
        assertEquals("Artis pagi", old.topArtists.single().artistName)
        assertEquals(7, old.peakHour)
        assertEquals(100, old.longestStreakDays)
        assertEquals(20, all.forYear(2025).peakHour)
        assertEquals(5_000, all.forYear(2025).totalMinutes)

        val saved = File(context.filesDir, "mupa_listening_archive.json")
        repeat(200) { if (!saved.exists()) Thread.sleep(20) }
        val reopened = ListeningStatsRepository(context)
        repeat(300) { if (reopened.stats.value.totalPlays == 0) Thread.sleep(20) }
        assertEquals(7, reopened.stats.value.forYear(2024).peakHour)
    }

    @Test
    fun accountCard_showsTheYear_andOpensAnOldOne() {
        val today = LocalDate.now()
        val now = if (today.monthValue == 1) today.year - 1 else today.year
        val shown = stats(day(LocalDate.of(now - 1, 5, 2), "lama" to 9), day(LocalDate.of(now, 1, 1), "baru" to 20))
        composeRule.setContent {
            MupaTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AccountScreen(
                        preferences = UserPreferences(),
                        favoriteArtists = emptyList(),
                        totalTracksCount = 2,
                        favoriteTracksCount = 0,
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                        onEditFavoriteArtists = {},
                        listeningStats = shown,
                    )
                }
            }
        }
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("acc_mupa_wrapped_banner")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("KILAS BALIK · $now", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("60 menit · Artis baru", useUnmergedTree = true).assertIsDisplayed()
        val view = composeRule.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        File("build/poster").apply { mkdirs() }.resolve("kilas_balik_tahun.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 90, it) }

        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("Kilas Balik ${now - 1}").performClick()
        repeat(100) {
            Thread.sleep(10)
            composeRule.mainClock.advanceTimeBy(20)
        }
        composeRule.onNodeWithTag("wrapped_story_root").assertExists()
        // Bagian kedua menyebut menit tahun itu saja: 9 lagu x 3 menit.
        composeRule.mainClock.advanceTimeBy(5_000)
        composeRule.onNodeWithText("27").assertExists()
    }
}
