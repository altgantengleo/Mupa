package com.xeno.mupa

import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.brain.MupaDailyMixCluster
import com.xeno.mupa.data.mix.DailyMix
import com.xeno.mupa.data.mix.DailyMixMaker
import com.xeno.mupa.data.mix.DailyMixRepository
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.ui.mix.MixMotion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class DailyMixTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val zone = ZoneId.systemDefault()
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2027, 1, day, hour, minute).atZone(zone).toInstant().toEpochMilli()
    private val noon = at(20, 12)

    private fun cluster(n: Int, vararg artists: String) = MupaDailyMixCluster("mix_$n", "Daily Mix $n", "", artists.toList(), emptyList(), emptyList())

    private fun plays(artist: String, song: Int, times: Int, daysAgo: Int, seconds: Int = 180, source: String = "STREAMING") = List(times) {
        BackupPlayEventRecord("$artist-$song", "Nada $artist $song", artist, null, "https://a/$artist$song", source, noon - daysAgo * 86_400_000L - it * 600_000L, seconds)
    }

    private val history = ('A'..'E').flatMap { a -> (1..8).flatMap { plays("Artis$a", it, 9 - it, daysAgo = 2) } } +
        ('A'..'E').flatMap { a -> (20..22).flatMap { plays("Artis$a", it, 3, daysAgo = 60) } }
    private val fresh = (1..8).flatMap { a -> (1..4).map { Track("baru-$a-$it", "Segar $a $it", "Temuan$a", artworkUrl = "https://b/$a$it") } }
    private val five = cluster(1, "ArtisA", "ArtisB", "ArtisC", "ArtisD", "ArtisE")

    private fun make(version: Int = 0, plays: List<BackupPlayEventRecord> = history, used: MutableSet<String> = HashSet()) =
        DailyMixMaker.fromHistory(five, plays, noon, used, version = version)

    @Test
    fun fullMix_has28Songs_inThePlannedShares() {
        val used = HashSet<String>()
        val mix = DailyMixMaker.withFresh(make(used = used), fresh, used, keepOrder = false)
        assertEquals(DailyMixMaker.SIZE, mix.tracks.size)
        assertEquals(DailyMixMaker.SIZE, mix.tracks.map { SmartQueueFilter.canonicalTrackKey(it) }.toSet().size)
        assertEquals(10, mix.tracks.count { it.artistName.startsWith("Temuan") })
        assertEquals(DailyMixMaker.FORGOTTEN, mix.tracks.count { it.id.substringAfter('-').toIntOrNull() in 20..22 })
        assertTrue(mix.hasFresh)
        // Empat sampul kartu = empat lagu pertama, semuanya dikenal dan bersampul.
        assertTrue(mix.tracks.take(4).all { it.artistName.startsWith("Artis") && it.artworkUrl != null })
        val repeats = mix.tracks.drop(4).zipWithNext().count { (a, b) -> a.artistName == b.artistName }
        assertEquals("artis yang sama berurutan", 0, repeats)
    }

    @Test
    fun skippedAvoidedAndLocalSongs_neverEnter() {
        val extra = plays("ArtisA", 90, 9, 1, source = "LOCAL") + plays("ArtisB", 91, 9, 1) + plays("ArtisC", 92, 9, 1, seconds = 5)
        val mix = DailyMixMaker.fromHistory(five, history + extra, noon, HashSet(), skippedTrackIds = setOf("ArtisB-91"), avoidArtists = setOf("artisd"))
        assertTrue(mix.tracks.none { it.id in setOf("ArtisA-90", "ArtisB-91", "ArtisC-92") || it.artistName == "ArtisD" })
    }

    @Test
    fun oneSong_isInOnlyOneMix() {
        val used = HashSet<String>()
        val first = make(used = used)
        val second = DailyMixMaker.fromHistory(cluster(2, "ArtisA", "ArtisB"), history, noon, used)
        assertTrue(first.tracks.map { it.id }.intersect(second.tracks.map { it.id }.toSet()).isEmpty())
    }

    @Test
    fun reason_namesTheArtistHeardMost_orStaysEmpty() {
        val mix = make(plays = history + plays("ArtisC", 1, 40, 1))
        assertEquals("ArtisC", mix.reasonArtist)
        assertEquals("", make(plays = plays("ArtisA", 1, 1, 1)).reasonArtist)
    }

    @Test
    fun addingFreshWhileOpen_keepsEverySongInPlace() {
        val used = HashSet<String>()
        val mix = make(used = used)
        val done = DailyMixMaker.withFresh(mix, fresh, used, keepOrder = true)
        assertEquals(mix.tracks, done.tracks.take(mix.tracks.size))
    }

    @Test
    fun dayChangesAtFour() {
        assertEquals(DailyMixMaker.dayOf(at(20, 23)), DailyMixMaker.dayOf(at(21, 3, 59)))
        assertEquals(DailyMixMaker.dayOf(at(20, 23)) + 1, DailyMixMaker.dayOf(at(21, 4)))
    }

    private var clock = noon
    private var online = true
    private var searches = 0
    private val clusters = MutableStateFlow(listOf(five))
    private val hidden = MutableStateFlow(emptySet<String>())
    private var heard = history

    private fun repo(file: File) = DailyMixRepository(
        file = file,
        clusters = clusters,
        clustersNow = { clusters.value },
        hiddenArtists = hidden,
        history = { DailyMixRepository.History(heard) },
        findFresh = {
            searches++
            fresh
        },
        mayUseNetwork = { online },
        now = { clock },
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun DailyMixRepository.now(): List<DailyMix> = runBlocking { mixes.first() }

    @Test
    fun sameSongsAllDay_evenAfterRestartAndNewPlays() {
        val file = folder.newFile("mix.json").apply { delete() }
        val first = repo(file).now().single()
        assertEquals(28, first.tracks.size)
        heard = history + plays("ArtisE", 8, 60, 0)
        clock = at(21, 3)
        val again = repo(file)
        clusters.value = listOf(five.copy(artistNames = listOf("ArtisE")))
        assertEquals(first.tracks, again.now().single().tracks)
        assertEquals("satu pencarian per hari", 1, searches)
        clock = at(21, 5)
        again.onHomeShown()
        assertNotEquals(first.tracks, again.now().single().tracks)
    }

    @Test
    fun openMix_isNotReplacedAtFour_untilClosed() {
        val repo = repo(folder.newFile("a.json").apply { delete() })
        val before = repo.now().single()
        repo.onOpened(before.id)
        clock = at(21, 5)
        repo.onHomeShown()
        assertEquals(before, repo.now().single())
        repo.onClosed()
        assertEquals(DailyMixMaker.dayOf(clock), repo.now().single().day)
    }

    @Test
    fun offlineMix_isCompletedLater_withoutSearchingAgainAndAgain() {
        online = false
        val repo = repo(folder.newFile("b.json").apply { delete() })
        assertEquals(18, repo.now().single().tracks.size)
        assertEquals(0, searches)
        online = true
        repeat(5) { repo.onHomeShown() }
        assertEquals(28, repo.now().single().tracks.size)
        assertEquals(1, searches)
    }

    @Test
    fun refresh_changesTheMix_andHiddenArtistsDisappear() {
        val repo = repo(folder.newFile("c.json").apply { delete() })
        val before = repo.now().single()
        repo.refresh(before.id)
        val after = repo.now().single()
        assertNotEquals(before.tracks, after.tracks)
        assertEquals(28, after.tracks.size)
        assertEquals(null, repo.refreshing.value)
        hidden.value = setOf("artisa")
        assertTrue(repo.now().single().tracks.none { it.artistName == "ArtisA" })
    }

    @Test
    fun brokenFile_startsOver() {
        val file = folder.newFile("d.json").apply { writeText("{rusak") }
        assertEquals(28, repo(file).now().single().tracks.size)
    }

    // ---- Gerakan

    private fun motion() = MixMotion(3f).apply {
        width = 1080f
        height = 2340f
        cardX = 60f
        cardY = 1500f
        cardWidth = 504f
        cardHeight = 618f
        rowX = 84f
        for (r in 0 until 7) rowY[r] = 1000f + r * 186f
    }

    private fun MixMotion.run(maxFrames: Int = 480): Int {
        repeat(maxFrames) { if (!step(1f / 120f)) return it + 1 }
        return maxFrames
    }

    @Test
    fun coversStartOnTheCard_landOnTheRows_andReturnHome() {
        val m = motion()
        m.openFromCard(12)
        assertEquals(60f + 504f * 0.75f, m.x(1), 0.1f)
        assertEquals(1f, m.crop(0), 0f)
        val open = m.run()
        assertTrue("membuka $open frame", open < 300)
        for (i in 0 until 7) {
            assertEquals(84f, m.x(i), 1f)
            assertEquals(1000f + i * 186f, m.y(i), 1f)
            assertEquals(48f / 104f, m.scale(i), 0.01f)
        }
        m.close()
        val close = m.run()
        assertTrue("menutup $close frame", close < 200)
        assertEquals(60f + 504f * 0.25f, m.x(0), 1f)
        assertEquals(0f, m.page, 0.01f)
    }

    /** Permintaan pemilik: daftar boleh digeser saat sampul masih terbang, tanpa sampul tertinggal di belakang. */
    @Test
    fun scrollingMidFlight_keepsLandedCoversOnTheirRows() {
        val m = motion()
        val still = motion()
        listOf(m, still).forEach { it.openFromCard(12) }
        repeat(90) { listOf(m, still).forEach { it.step(1f / 120f) } }
        repeat(30) { frame ->
            for (r in 0 until 7) m.rowY[r] -= 25f
            m.followScroll(-25f)
            listOf(m, still).forEach { it.step(1f / 120f) }
            // Terhadap barisnya, geraknya harus sama persis dengan daftar yang tidak digeser.
            for (r in 0 until 7) {
                assertEquals("baris $r tertinggal", still.y(r) - still.rowY[r], m.y(r) - m.rowY[r], 0.5f)
                assertEquals("baris $r berkedip di frame $frame", still.rowAlpha(r), m.rowAlpha(r), 0.001f)
            }
        }
        // Baris yang keluar lewat atas membawa sampulnya ke atas, bukan jatuh ke bawah.
        val before = m.y(0)
        m.rowY[0] = Float.NaN
        m.firstRow = 1
        repeat(20) { m.step(1f / 120f) }
        assertTrue(m.y(0) <= before)
    }

    @Test
    fun rowsAppearOnlyUnderTheirCover() {
        val m = motion()
        m.openFromCard(12)
        repeat(480) {
            m.step(1f / 120f)
            for (r in 0 until 7) if (m.rowAlpha(r) > 0.05f) {
                assertTrue("baris $r", abs(m.y(r) - m.rowY[r]) < 40f && abs(m.x(r) - m.rowX) < 40f)
            }
        }
    }

    @Test
    fun rapidTaps_neverMakeCoversJump() {
        val m = motion()
        m.openFromCard(12)
        val random = Random(9)
        val x = FloatArray(12) { m.x(it) }
        val y = FloatArray(12) { m.y(it) }
        var worst = 0f
        repeat(4_000) {
            if (random.nextInt(14) == 0) if (m.isOpen) m.close() else m.reopen()
            m.step(1f / 120f)
            for (i in 0 until 12) {
                if (m.alpha(i) > 0.15f) worst = maxOf(worst, hypot(m.x(i) - x[i], m.y(i) - y[i]))
                x[i] = m.x(i)
                y[i] = m.y(i)
                assertFalse(x[i].isNaN() || y[i].isNaN())
            }
        }
        assertTrue("lompatan $worst px", worst < 1080f * 0.12f)
    }
}
