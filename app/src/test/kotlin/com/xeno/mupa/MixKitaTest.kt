package com.xeno.mupa

import android.graphics.Bitmap
import com.xeno.mupa.core.model.MusicScene
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.kita.Base45
import com.xeno.mupa.data.kita.CardSong
import com.xeno.mupa.data.kita.MixKitaMaker
import com.xeno.mupa.data.kita.MixKitaRepository
import com.xeno.mupa.data.kita.MixKitaRepository.Result
import com.xeno.mupa.data.kita.QrCode
import com.xeno.mupa.data.kita.SongOwner
import com.xeno.mupa.data.kita.TasteCard
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class MixKitaTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val both = listOf("Hati-Hati di Jalan" to "Tulus", "Evaluasi" to "Hindia", "To the Bone" to "Pamungkas")
    private val ana = both + (1..14).map { "Lagu Ana nomor $it" to "Penyanyi Ana $it" }
    private val raka = both.reversed() + (1..14).map { "夜に駆ける $it" to "Artis Raka $it" }

    private fun plays(songs: List<Pair<String, String>>, prefix: String) = songs.flatMapIndexed { i, (title, artist) ->
        List(40 - i) { BackupPlayEventRecord("$prefix$i", title, artist, artworkUrl = "/sampul/$prefix$i.png", startedAtMs = now - 86_400_000L, durationSec = 180) }
    }

    private fun repo(name: String, songs: List<Pair<String, String>>, file: File = folder.newFile().apply { delete() }, isOnline: Boolean = true) =
        MixKitaRepository(
            file = file,
            name = { name },
            plays = { plays(songs, name) },
            skipped = { emptySet() },
            search = { query ->
                if (!isOnline) throw IOException("tanpa internet")
                (ana + raka).filter { (t, a) -> "$t $a" == query }.flatMap { (t, a) ->
                    listOf(Track("salah", "$t (Live)", a), Track("lain", t, "Orang Lain"), Track("cari_$t", t, a))
                }
            },
            now = { now },
        )

    private fun codeOf(repo: MixKitaRepository) = runBlocking { repo.myCode()!! }

    private fun mix(repo: MixKitaRepository, code: String) = runBlocking { repo.mixWith(code) }

    @Test
    fun base45_matchesTheStandard_andSurvivesAnyBytes() {
        assertEquals("BB8", Base45.encode("AB".toByteArray()))
        assertEquals("%69 VD92EX0", Base45.encode("Hello!!".toByteArray()))
        repeat(50) { n ->
            val bytes = Random(n).nextBytes(n)
            assertArrayEquals(bytes, Base45.decode(Base45.encode(bytes)))
        }
    }

    @Test
    fun theCode_fitsAndComesBackFromAPicture() {
        val code = codeOf(repo("Ana 🎧", ana))
        assertTrue("panjang ${code.length}", code.length <= TasteCard.MAX_CODE)
        val qr = QrCode.draw(code)
        assertTrue("sisi ${qr.width}", qr.width <= 77)
        // Seperti di layar teman: diperbesar, dengan tepi putih.
        val side = (qr.width + 8) * 6
        val photo = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        for (y in 0 until side) for (x in 0 until side) {
            val cx = x / 6 - 4
            val cy = y / 6 - 4
            if (cx in 0 until qr.width && cy in 0 until qr.height) photo.setPixel(x, y, qr.getPixel(cx, cy))
        }
        assertEquals(code, QrCode.read(photo))
        val luminance = ByteArray(side * side) { i -> if (photo.getPixel(i % side, i / side) == android.graphics.Color.BLACK) 20 else -20 }
        assertEquals(code, QrCode.read(luminance, side, side, side))
        val card = TasteCard.decode(code)!!
        assertEquals("Ana 🎧", card.name)
        assertEquals("Tulus", card.songs.first().artist)
        assertTrue("lagu ${card.songs.size}", card.songs.size >= 12)
    }

    @Test
    fun bothPhones_getTheSameMixAndTheSameNumber() {
        val a = repo("Ana", ana)
        val r = repo("Raka", raka)
        val onAna = (mix(a, codeOf(r)) as Result.Ready).mix
        val onRaka = (mix(r, codeOf(a)) as Result.Ready).mix
        assertEquals(onAna.percent, onRaka.percent)
        assertEquals(onAna.songs.map { it.track.title }, onRaka.songs.map { it.track.title })
        val flipped = onRaka.songs.map { if (it.owner == SongOwner.MINE) SongOwner.THEIRS else if (it.owner == SongOwner.THEIRS) SongOwner.MINE else it.owner }
        assertEquals(onAna.songs.map { it.owner }, flipped)
        assertEquals("Raka", onAna.friend)
        assertEquals("Ana", onRaka.friend)
        assertEquals(3, onAna.sharedSongs)
        assertTrue(onAna.songs.take(3).all { it.owner == SongOwner.BOTH })
        assertEquals(setOf("Tulus", "Hindia", "Pamungkas"), onAna.sharedArtists.toSet())
        assertTrue(onAna.songs.size > 20)
    }

    @Test
    fun friendSongs_areTheExactSong_notALiveVersionOrAnotherArtist() {
        val a = repo("Ana", ana)
        val mixed = (mix(a, codeOf(repo("Raka", raka))) as Result.Ready).mix
        assertTrue(mixed.songs.none { it.track.id == "salah" || it.track.id == "lain" })
        assertTrue(mixed.songs.filter { it.owner == SongOwner.THEIRS }.all { it.track.id.startsWith("cari_") })
        assertTrue(mixed.songs.filter { it.owner != SongOwner.THEIRS }.all { it.track.id.startsWith("Ana") })
    }

    @Test
    fun remixes_withAlmostTheSameName_areNotMixedUp() {
        val song = CardSong("MONTAGEM TENTA (Ultra Slowed)", "merunes")
        val found = listOf("MONTAGEM TENTA (Hardstyle - Ultra Slowed)", "MONTAGEM TENTA", "Montagem Tenta - Ultra Slowed").map { Track(it, it, "merunes") }
        assertEquals("Montagem Tenta - Ultra Slowed", MixKitaMaker.pick(song, found)?.title)
    }

    @Test
    fun percent_growsWithSimilarTaste() {
        fun card(genres: Map<MusicScene, Int>, artists: IntRange) = TasteCard("x", genres, artists.map { CardSong("Lagu $it", "Artis $it") })
        val rock = mapOf(MusicScene.ROCK_METAL to 80, MusicScene.GLOBAL_POP to 20)
        val same = card(rock, 1..10)
        val close = card(mapOf(MusicScene.ROCK_METAL to 60, MusicScene.GLOBAL_POP to 40), 8..17)
        val far = card(mapOf(MusicScene.KPOP to 100), 30..39)
        assertEquals(100, MixKitaMaker.percent(same, card(rock, 1..10)))
        assertEquals(0, MixKitaMaker.percent(same, far))
        val middle = MixKitaMaker.percent(same, close)
        assertTrue("$middle", middle in 50..85)
        assertEquals(middle, MixKitaMaker.percent(close, same))
    }

    @Test
    fun wrongCodes_areExplained_andNeverCrash() {
        val a = repo("Ana", ana)
        listOf("", "https://contoh.id", "MUPA1:", "MUPA1:!!!", "MUPA1:ABCDEF123", codeOf(a).dropLast(40)).forEach { assertEquals(it, Result.NotACode, mix(a, it)) }
        assertEquals(Result.OwnCode, mix(a, codeOf(a)))
        assertEquals(Result.NoHistory, mix(repo("Baru", ana.take(3)), codeOf(a)))
        assertNull(runBlocking { repo("Baru", ana.take(3)).myCode() })
        assertEquals(Result.NotFound, mix(repo("Ana", (1..14).map { "Lagu Ana nomor $it" to "Penyanyi Ana $it" }, isOnline = false), codeOf(repo("Raka", raka.drop(3)))))
    }

    @Test
    fun mixesStayAfterRestart_oneperFriend() {
        val file = folder.newFile().apply { delete() }
        val a = repo("Ana", ana, file)
        repeat(2) { mix(a, codeOf(repo("Raka", raka))) }
        val again = repo("Ana", ana, file)
        runBlocking { again.load() }
        assertEquals(a.mixes.value, again.mixes.value)
        assertNotNull(again.mixes.value.single())
        runBlocking { again.remove(again.mixes.value.single()) }
        assertTrue(runBlocking { repo("Ana", ana, file).apply { load() } }.mixes.value.isEmpty())
    }
}
