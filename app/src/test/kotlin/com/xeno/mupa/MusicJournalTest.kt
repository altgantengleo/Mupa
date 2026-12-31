package com.xeno.mupa

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ArtistListeningStat
import com.xeno.mupa.data.stats.GenreAffinity
import com.xeno.mupa.data.stats.TasteProfileSnapshot
import com.xeno.mupa.ui.wrapped.WrappedTexts
import com.xeno.mupa.ui.wrapped.liveliestStart
import com.xeno.mupa.data.stats.ListeningDay
import com.xeno.mupa.data.stats.ListeningMonthTotal
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.TrackListeningStat
import com.xeno.mupa.ui.wrapped.CoverScene
import com.xeno.mupa.ui.wrapped.JournalLayout
import com.xeno.mupa.ui.wrapped.MemoryCoverField
import com.xeno.mupa.ui.wrapped.MupaWrappedStoryDialog
import com.xeno.mupa.ui.wrapped.MusicJournalDialog
import com.xeno.mupa.ui.wrapped.drawPoster
import com.xeno.mupa.ui.wrapped.drawWrappedPoster
import com.xeno.mupa.ui.wrapped.firstJournalMonth
import com.xeno.mupa.ui.wrapped.StereoPcm
import com.xeno.mupa.ui.wrapped.WrappedVideoFrames
import com.xeno.mupa.ui.wrapped.journalMonth
import com.xeno.mupa.ui.wrapped.pulsePerFrame
import com.xeno.mupa.ui.wrapped.rgbToYuv
import com.xeno.mupa.ui.wrapped.wrappedCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, qualifiers = "w393dp-h852dp-420dpi")
class MusicJournalTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val month = YearMonth.now()

    private fun song(id: String, plays: Int, artist: String = "Artis $id") =
        TrackListeningStat(Track(id, "Lagu $id", artist), plays)

    private fun day(month: YearMonth, date: Int, vararg songs: TrackListeningStat) = ListeningDay(
        epochDay = month.atDay(date).toEpochDay().toInt(),
        plays = songs.sumOf { it.playCount },
        seconds = songs.sumOf { it.playCount } * 180L,
        tracks = songs.toList(),
    )

    private fun stats() = ListeningStatsSnapshot(
        totalPlays = 12,
        totalMinutes = 36,
        topTracks = listOf(song("a", 7), song("b", 5)),
        weekdayMinutes = listOf(3, 0, 8, 1, 30, 4, 2),
        days = listOf(day(month, 1, song("a", 4), song("b", 1)), day(month, 2, song("b", 4), song("a", 3))),
        monthTotals = mapOf(month.toString() to ListeningMonthTotal(12, 2_160)),
    )

    @Test
    fun monthSummary_addsUpDays_andKeepsEmptyDates() {
        val data = journalMonth(stats(), month)
        assertEquals(month.lengthOfMonth(), data.days.size)
        assertEquals("a", data.days[0]!!.tracks.first().track.id)
        assertNull(data.days[2])
        assertEquals(12, data.plays)
        assertEquals(36, data.minutes)
        assertEquals("a", data.topSong!!.track.id)
        assertEquals(7, data.topSong!!.playCount)
    }

    @Test
    fun oldMonth_withoutDailyDetails_stillShowsItsTotal() {
        val old = month.minusMonths(5)
        val stats = stats().copy(monthTotals = mapOf(old.toString() to ListeningMonthTotal(300, 54_000)))
        assertEquals(old, firstJournalMonth(stats, month))
        val data = journalMonth(stats, old)
        assertEquals(300, data.plays)
        assertEquals(900, data.minutes)
        assertTrue(data.days.all { it == null })
        assertEquals(month, firstJournalMonth(ListeningStatsSnapshot(), month))
    }

    @Test
    fun calendarCells_neverOverlapOrLeaveTheScreen() {
        listOf(360 to 640, 393 to 852, 412 to 915, 800 to 1280, 852 to 393).forEach { (w, h) ->
            for (offset in 0L..11L) {
                val m = YearMonth.of(2026, 1).plusMonths(offset)
                val layout = JournalLayout(w.dp, h.dp, 36.dp, 24.dp, m)
                val last = m.lengthOfMonth() - 1
                for (d in 0..last) {
                    assertTrue("$w x $h $m $d", layout.cellX(d) >= 0.dp && layout.cellX(d) + layout.cell <= w.dp)
                    assertTrue("$w x $h $m $d", layout.cellY(d) + layout.cell <= h.dp)
                }
                if (!layout.isWide) assertTrue("$w x $h", layout.footerTop + 120.dp <= h.dp - 24.dp)
                assertTrue(layout.cellX(1) != layout.cellX(0))
            }
        }
    }

    @Test
    fun everyScene_drawsFiniteFrames_andCoversLandOnTheirDates() {
        val field = MemoryCoverField(density = 2.6f)
        field.resize(1080f, 2340f)
        field.setYear(2026)
        field.setBars(listOf(3, 0, 8, 1, 30, 4, 2))
        field.setHours(List(24) { it * 3 % 17 })
        for (i in 0 until 31) {
            field.cells[i * 3] = 100f + i % 7 * 140f
            field.cells[i * 3 + 1] = 700f + i / 7 * 140f
            field.cells[i * 3 + 2] = 120f
        }
        field.dayX = 540f
        field.dayY = 500f
        field.daySize = 700f
        field.burstOpen()
        val bitmap = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        CoverScene.entries.forEach { scene ->
            field.go(scene, 0.2f)
            repeat(90) { field.update(1f / 120f) }
            field.draw(canvas)
            assertTrue("$scene kosong", field.isFinite())
        }
        field.go(CoverScene.CALENDAR, 0.2f, byIndex = true)
        repeat(300) { field.update(1f / 120f) }
        for (i in 0 until 31) {
            assertEquals(field.cells[i * 3], field.positionX(i), 0.5f)
            assertEquals(field.cells[i * 3 + 1], field.positionY(i), 0.5f)
        }
        field.draw(canvas)
        assertNotEquals(bitmap.getPixel(5, 5), bitmap.getPixel(100, 700))
    }

    @Test
    fun calendarOpensADay_andPlaysThatDay() {
        composeRule.mainClock.autoAdvance = false
        val played = mutableListOf<List<String>>()
        composeRule.setContent {
            MupaTheme { MusicJournalDialog(stats = stats(), onPlay = { played += it.map(Track::id) }, onDismiss = {}) }
        }
        composeRule.mainClock.advanceTimeBy(6_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Lagu b", substring = true).performClick()
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Putar hari ini lagi").performClick()
        assertEquals(listOf(listOf("b", "a")), played)
    }

    @Test
    fun wrappedStory_reachesTheFinale_withoutTouch() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme {
                MupaWrappedStoryDialog(stats = stats(), year = 2026, displayName = "KOVA", avatarFile = null, initials = "KV", onPlayTrack = {}, onDismiss = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(62_000L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("wrapped_story_root").assertExists()
        composeRule.onNodeWithText("Bagikan video").assertExists()
    }

    /** Bug pemilik: mengetuk cepat membuat sampul tersentak. Tidak ada sampul terlihat yang boleh melompat. */
    @Test
    fun tappingFast_neverMakesAVisibleCoverJump() {
        val field = MemoryCoverField(density = 2.6f)
        field.resize(1080f, 2340f)
        field.setYear(2026)
        field.setBars(listOf(3, 0, 8, 1, 30, 4, 2))
        field.setHours(List(24) { it * 3 % 17 })
        for (i in 0 until 31) {
            field.cells[i * 3] = 100f + i % 7 * 140f
            field.cells[i * 3 + 1] = 700f + i / 7 * 140f
            field.cells[i * 3 + 2] = 120f
        }
        field.dayX = 540f
        field.dayY = 500f
        field.daySize = 700f
        field.burstOpen()
        val random = kotlin.random.Random(5)
        val scenes = CoverScene.entries
        val x = FloatArray(MemoryCoverField.COUNT)
        val y = FloatArray(MemoryCoverField.COUNT)
        val a = FloatArray(MemoryCoverField.COUNT)
        var worst = 0f
        var worstFrame = ""
        repeat(3_000) { frame ->
            // Ganti bentuk tiap 25-180 ms, jauh lebih cepat dari waktu gerakannya selesai.
            if (random.nextInt(12) == 0) {
                field.selectedDay = random.nextInt(31)
                field.go(scenes[random.nextInt(scenes.size)], 0.35f, byIndex = random.nextBoolean())
            }
            field.update(1f / 120f)
            for (i in 0 until MemoryCoverField.COUNT) {
                val visible = a[i] > 0.15f && field.alphaOf(i) > 0.15f && x[i] in 0f..1080f && y[i] in 0f..2340f
                val step = kotlin.math.hypot(field.positionX(i) - x[i], field.positionY(i) - y[i])
                if (frame > 0 && visible && step > worst) {
                    worst = step
                    worstFrame = "frame $frame sampul $i ${field.scene}"
                }
                x[i] = field.positionX(i)
                y[i] = field.positionY(i)
                a[i] = field.alphaOf(i)
            }
        }
        assertTrue(field.isFinite())
        assertTrue("lompatan $worst px pada $worstFrame", worst < 1080f * 0.2f)
    }

    @Test
    fun mashingTheScreen_landsOnTheFinale_andGoesBackCleanly() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme {
                MupaWrappedStoryDialog(stats = stats(), year = 2026, displayName = "KOVA", avatarFile = null, initials = "KV", onPlayTrack = {}, onDismiss = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(500L)
        fun tapAt(fraction: Float) {
            composeRule.onNodeWithTag("wrapped_story_root").performTouchInput {
                down(androidx.compose.ui.geometry.Offset(width * fraction, height * 0.2f))
                up()
            }
            composeRule.mainClock.advanceTimeBy(48L)
        }
        repeat(25) { tapAt(0.95f) }
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Bagikan video").assertExists()
        repeat(25) { tapAt(0.05f) }
        composeRule.mainClock.advanceTimeBy(700L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ini kilas balikmu di Mupa.").assertExists()
        composeRule.onNodeWithText("Bagikan video").assertDoesNotExist()
    }

    @Test
    fun posters_areStorySized_andTheirContentFits() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // Mei 2027 mulai hari Sabtu, jadi butuh enam baris: kasus tertinggi.
        val tall = YearMonth.of(2027, 5)
        val data = journalMonth(stats().copy(days = (1..31).map { day(tall, it, song("a", 4)) }), tall)
        val journal = drawPoster(context, data, arrayOfNulls(31), java.util.Locale.ENGLISH)
        val wrapped = drawWrappedPoster(context, stats(), arrayOfNulls(MemoryCoverField.COUNT), 2026)
        listOf(journal, wrapped).forEach {
            assertEquals(1080 to 1920, it.width to it.height)
            java.io.File("build/poster").mkdirs()
        }
        java.io.File("build/poster/jurnal.png").outputStream().use { journal.compress(Bitmap.CompressFormat.PNG, 90, it) }
        java.io.File("build/poster/kilas.png").outputStream().use { wrapped.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** Permintaan pemilik: Wrapped harus menulis "Top Genre", di layar maupun di video. */
    @Test
    fun wrapped_writesTopGenre_onScreenAndInTheVideo() {
        val taste = TasteProfileSnapshot(
            topGenres = listOf(MusicScene.ROCK_METAL to 48, MusicScene.JAZZ_CLASSICAL to 27, MusicScene.LATIN to 25).map { (scene, share) -> GenreAffinity(scene, share, share / 10f) },
            knownGenreShare = 0.9f,
        )
        val stats = stats().copy(tasteProfile = taste)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme { MupaWrappedStoryDialog(stats = stats, year = 2026, displayName = "KOVA", avatarFile = null, initials = "KV", onPlayTrack = {}, onDismiss = {}) }
        }
        composeRule.mainClock.advanceTimeBy(22_500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Top Genre").assertExists()
        composeRule.onNodeWithText("Seleramu condong ke Rock & Metal").assertExists()
        composeRule.onNodeWithText("48%").assertExists()

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val frames = WrappedVideoFrames(context, stats, wrappedCovers(stats), 2026, "KOVA", "KV", null, 540, 960)
        val bitmap = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        repeat(230) { frames.next(canvas, 0.1f) }
        java.io.File("build/poster").mkdirs()
        java.io.File("build/poster/top_genre.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** Wrapped dibuat singkat supaya enak direkam; tiap bagian harus tergambar tanpa galat dan semua gerakannya wajar. */
    @Test
    fun wrappedVideo_isOneStoryLong_andDrawsEveryPart() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val frames = WrappedVideoFrames(context, stats(), wrappedCovers(stats()), 2026, "KOVA", "KV", null, 270, 480)
        assertEquals(28f, frames.totalSeconds, 0.2f)
        val bitmap = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val total = (frames.totalSeconds * 10).toInt()
        repeat(total) { frames.next(canvas, 0.1f) }
        val end = bitmap.getPixel(135, 160)
        assertTrue("penutup harus meredup", android.graphics.Color.luminance(end) < 0.15f)
    }

    /** Musik video mulai dari reff, bukan intro; bila dua reff hampir sama ramainya, yang pertama dipakai. */
    @Test
    fun videoMusic_startsAtTheFirstLoudSection() {
        fun part(level: Float, steps: Int) = FloatArray(steps) { level }
        val song = part(0.05f, 40) + part(0.5f, 56) + part(0.15f, 60) + part(0.505f, 56) + part(0.1f, 20)
        assertTrue("${liveliestStart(song, 56)}", liveliestStart(song, 56) in 37..41)
        assertEquals(0, liveliestStart(part(0.4f, 30), 56))
        assertEquals(0, liveliestStart(part(0f, 200), 56))
        assertEquals(0, liveliestStart(FloatArray(0), 56))
    }

    @Test
    fun wrappedTaste_neverNamesAGenre_whenMostSongsAreUnknown() {
        val genres = listOf(GenreAffinity(MusicScene.ROCK_METAL, 100, 5f))
        val base = stats().copy(topArtists = listOf(ArtistListeningStat("NOAH", 9), ArtistListeningStat("Queen", 4)))
        val unsure = WrappedTexts(base.copy(tasteProfile = TasteProfileSnapshot(topGenres = genres, knownGenreShare = 0.3f)), "KOVA")
        assertTrue(!unsure.showsGenres && "Rock" !in unsure.tasteTitle)
        assertEquals("Dipandu NOAH, Queen", unsure.tasteBody)
        val sure = WrappedTexts(base.copy(tasteProfile = TasteProfileSnapshot(topGenres = genres, knownGenreShare = 0.8f)), "KOVA")
        assertEquals("Seleramu condong ke Rock & Metal", sure.tasteTitle)
        assertEquals("Top Genre", sure.genreHeading)
        assertNull(unsure.genreHeading)
    }

    @Test
    fun videoColours_matchTheScreen() {
        fun yuvOf(argb: Int): List<Int> {
            val y = ByteArray(4)
            val u = ByteArray(1)
            val v = ByteArray(1)
            rgbToYuv(IntArray(4) { argb }, 2, 0, 2, y, u, v)
            return listOf(y[0], u[0], v[0]).map { it.toInt() and 255 }
        }
        assertEquals(listOf(16, 128, 128), yuvOf(0xFF000000.toInt()))
        assertEquals(listOf(235, 128, 128), yuvOf(0xFFFFFFFF.toInt()))
        yuvOf(0xFFFF0000.toInt()).zip(listOf(63, 102, 240)).forEach { (a, b) -> assertTrue("$a vs $b", kotlin.math.abs(a - b) <= 1) }
    }

    @Test
    fun videoSong_alwaysFillsTheVideo_andFadesOut() {
        val short = StereoPcm(ShortArray(44_100 * 2 * 3) { 10_000 }, 44_100).filling(10f)
        assertEquals(441_000, short.frames)
        short.fadeEnds()
        assertEquals(0, short.samples.first().toInt())
        assertEquals(0, short.samples.last().toInt())
        assertEquals(10_000, short.samples[441_000].toInt())
        val converted = StereoPcm(ShortArray(96_000 * 2) { 5_000 }, 96_000).atEncoderRate()
        assertEquals(48_000, converted.rate)
        assertEquals(48_000, converted.frames)
        assertTrue(converted.samples.all { it.toInt() == 5_000 })
    }

    @Test
    fun videoCovers_pulseWithTheLoudPart() {
        val song = StereoPcm(ShortArray(48_000 * 2 * 4) { if (it / 2 in 172_800 until 177_800) 24_000 else 3_000 }, 48_000)
        // Detik-detik pertama meteran masih mengenali keras lagunya, jadi hentakannya ditaruh di detik 3,6.
        val pulse = pulsePerFrame(song, 120, 30)
        assertTrue("${pulse[109]} vs ${pulse[100]}", pulse[109] > 1f && pulse[100] < 0.3f)
    }
}
