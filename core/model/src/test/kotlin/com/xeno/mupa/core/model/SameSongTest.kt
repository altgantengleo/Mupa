package com.xeno.mupa.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Judul, artis, dan durasi di sini nyata: dari playlist pemilik, Deezer, iTunes, dan YouTube Music. */
class SameSongTest {
    private var nextId = 0

    private fun song(title: String, artist: String, seconds: Int = 0, catalog: String = "dz") = Track(
        id = "${catalog}_${nextId++}",
        title = title,
        artistName = artist,
        durationMs = seconds * 1_000L,
        sourceType = if (catalog == "local") AudioSourceType.LOCAL else AudioSourceType.STREAMING,
    )

    /** Kedua arah, dan lewat indeks yang dipakai daftar panjang. */
    private fun isSame(a: Track, b: Track): Boolean {
        val direct = SameSong.matches(a, b)
        assertEquals("arah terbalik: ${a.title} | ${b.title}", direct, SameSong.matches(b, a))
        assertEquals("lewat indeks: ${a.title} | ${b.title}", direct, a in SongIndex(listOf(b)))
        assertEquals("lewat indeks terbalik: ${a.title} | ${b.title}", direct, b in SongIndex(listOf(a)))
        return direct
    }

    private fun assertSame(a: Track, b: Track) =
        assertTrue("seharusnya sama: ${a.title} · ${a.artistName} | ${b.title} · ${b.artistName}", isSame(a, b))

    private fun assertOther(a: Track, b: Track) =
        assertFalse("seharusnya beda: ${a.title} · ${a.artistName} | ${b.title} · ${b.artistName}", isSame(a, b))

    @Test
    fun `lagu yang sama dari katalog berbeda`() {
        assertSame(song("500 Miles", "Peter Paul and Mary", 166), song("500 Miles (2004 Remaster)", "Peter, Paul And Mary", 167, "it"))
        assertSame(song("APT.", "Rosé", 169), song("APT.", "ROSE", 170, "it"))
        assertSame(song("Those Eyes", "New West", 220, "it"), song("Those Eyes", "New West", 220))
        assertSame(song("Seven (feat. Latto)", "Jung Kook", 184), song("Seven (feat. Latto) (Explicit Ver.)", "Jung Kook, Latto", 183, "sp"))
        assertSame(song("Africa", "TOTO", 263), song("Africa (Single Version)", "Toto", 263, "it"))
        assertSame(song("All The Stars", "Kendrick Lamar", 235), song("All The Stars (From \"Black Panther: The Album\")", "Kendrick Lamar & SZA", 235, "it"))
        assertSame(song("TiK ToK", "Kesha", 199), song("TiK ToK", "Ke\$ha", 200, "it"))
        assertSame(song("Yellow", "Coldplay", 266), song("Yellow", "Coldplay - Topic", 267, "yt"))
        assertSame(song("Hati-Hati di Jalan", "Tulus", 242), song("TULUS - Hati-Hati di Jalan (Official Lyric Video)", "musikTULUS", 243, "yt"))
    }

    @Test
    fun `urutan dan penulisan artis tidak penting`() {
        assertSame(
            song("Smokin Out The Window", "Silk Sonic, Bruno Mars & Anderson .Paak", 197),
            song("Smokin Out the Window", "Bruno Mars, Anderson .Paak, Silk Sonic", 197, "yt"),
        )
        assertSame(song("Skate", "Silk Sonic", 203), song("Skate", "Bruno Mars, Anderson .Paak & Silk Sonic", 204, "it"))
        assertSame(song("EARFQUAKE", "Tyler, The Creator", 190), song("EARFQUAKE", "Tyler The Creator", 190, "it"))
        assertSame(song("Day 1", "Red Velvet"), song("Day 1 (하루)", "Red Velvet (레드벨벳)", catalog = "yt"))
        assertOther(song("Perfect", "Ed Sheeran", 263), song("Perfect", "Simple Plan", 277))
        assertOther(song("Here Comes the Sun", "F4", 287), song("Here Comes the Sun", "Marco Guzzetti", 287))
    }

    @Test
    fun `versi lain tetap lagu sendiri`() {
        // Tiga contoh dari rencana V9.0, semuanya ada di playlist pemilik.
        assertOther(song("School Rooftop (Bird Sounds)", "Hisohkah", 85), song("School Rooftop (Intro) [Slowed Down Version]", "Hisohkah", 126))
        val lalala = listOf("Douyin Remix" to 94, "Douyin Remix Slowed" to 106, "Douyin Remix Sped Up" to 84)
            .map { (note, seconds) -> song("LALALA PIPIPI ($note)", "KPHK", seconds) }
        val fish = listOf("fish" to 88, "fish (Slowed Down)" to 98, "fish (Sped Up)" to 76).map { (title, seconds) -> song(title, "d2s1", seconds) }
        for (versions in listOf(lalala, fish)) {
            for (a in versions) for (b in versions) if (a !== b) assertOther(a, b)
            assertEquals(versions, versions.distinctSongs())
        }

        assertOther(song("Old Doll", "Mad Father", 99), song("Old Doll (Slowed)", "Mad Father", 120))
        assertOther(song("blue", "yung kai", 214), song("blue - slowed", "yung kai", 214))
        assertOther(song("MONTAGEM TOMADA", "MXZI", 100), song("MONTAGEM TOMADA SLOWED", "MXZI", 100))
        assertOther(song("Fix You", "Coldplay", 295), song("Fix You (Live)", "Coldplay", 295))
        assertOther(song("Clocks (Live in Madrid, 2008)", "Coldplay", 280), song("Clocks (Live in Buenos Aires)", "Coldplay", 280))
        assertOther(song("golden hour (Remix)", "JVKE", 175), song("golden hour (Anton Powers Remix)", "JVKE", 177))
        assertOther(song("Boy's a Liar", "PinkPantheress", 131), song("Boy's a liar Pt. 2", "PinkPantheress", 131))
        assertOther(song("Espresso", "Sabrina Carpenter", 175), song("Espresso (On Vacation Version)", "Sabrina Carpenter", 175))
        assertOther(song("Spring Day", "BTS", 274), song("Spring Day (Japanese Ver.)", "BTS", 274))
        assertOther(song("Supernatural +3Key(原曲歌手:NewJeans)", "歌っちゃ王", 195), song("Supernatural -3Key(原曲歌手:NewJeans)", "歌っちゃ王", 195))
        assertOther(song("Gurenge", "LiSA", 236), song("Gurenge - From THE FIRST TAKE", "LiSA", 254))
        assertOther(song("晴天", "周杰伦", 269), song("晴天 Live版", "周杰伦", 269))
    }

    @Test
    fun `versi yang sama ditulis berbeda tetap sama`() {
        assertSame(song("Shinunoga E-Wa (Speed Up)", "Ren", 163), song("Shinunoga E-Wa - Sped Up", "Ren", 163, "it"))
        assertSame(song("Spring Day (Japanese ver.)", "BTS", 274), song("Spring Day -Japanese version-", "BTS", 275, "it"))
        assertSame(song("blue (acoustic / mini version)", "yung kai", 103), song("blue (acoustic) [mini version]", "yung kai", 103, "it"))
        assertSame(song("Dreams (Live)", "Fleetwood Mac", 278), song("Dreams (Live at Warner Brothers Studios)", "Fleetwood Mac", 279))
        assertSame(song("All Too Well (Pt. 2)", "A", 200), song("All Too Well, Part II", "A", 200))
    }

    @Test
    fun `artis tamu memisahkan rekaman yang didaftarkan sendiri oleh satu katalog`() {
        assertOther(song("blue", "yung kai", 214), song("blue (with MINNIE)", "yung kai", 213))
        assertOther(song("Location Unknown (feat. BEKA)", "HONNE", 329), song("Location Unknown (feat. NIKI)", "HONNE", 331, "it"))
        // Katalog lain sering tidak menulis tamunya, jadi panjang yang sama sudah cukup.
        assertSame(song("Those Eyes", "ARTY", 200), song("Those Eyes (feat. Griff Clawson)", "ARTY", 200, "it"))
        assertOther(song("Those Eyes", "New West", 220), song("Those Eyes (feat. Zeph)", "New West", 244, "it"))

        // Kalau keduanya ada, yang persis yang dipilih.
        val solo = song("blue", "yung kai", 214)
        val duet = song("blue (with MINNIE)", "yung kai", 213)
        assertEquals(duet, SongIndex(listOf(solo, duet)).find(song("blue (with MINNIE) (feat. MINNIE)", "yung kai", 214, "it")))
    }

    @Test
    fun `durasi membedakan rekaman hanya bila datanya akan digabung`() {
        val audio = song("Die For You", "The Weeknd", 260)
        val video = song("The Weeknd - Die For You (Official Music Video)", "The Weeknd", 300, "yt")
        assertSame(audio, video)
        assertFalse("klip 40 detik lebih panjang bukan rekaman yang sama", SameSong.isSameRecording(audio, video))
        assertTrue(SameSong.isSameRecording(audio, song("Die for You", "The Weeknd", 262, "it")))
        assertTrue("tanpa durasi, judul yang persis sama dipercaya", SameSong.isSameRecording(audio, song("Die for You", "The Weeknd")))
        assertOther(song("Interlude", "Jaden", 60), song("Interlude", "Jaden", 90))
        assertOther(song("Runaway", "AURORA", 250), song("Runaway (Lvl.2)", "AURORA", 214))
    }

    @Test
    fun `file di HP tanpa tag artis`() {
        assertSame(song("yung kai - blue", "<unknown>", 214, "local"), song("blue", "yung kai", 214))
        assertSame(song("blue - yung kai.mp3", "Artis Tidak Diketahui", 214, "local"), song("blue", "yung kai", 214))
        assertSame(song("yungkai blue", "", 214, "local"), song("blue", "yung kai", 214))
        assertSame(song("AUD-20240101-WA0003", "", 30, "local"), song("AUD-20240101-WA0003", "<unknown>", 30, "local"))
        assertOther(song("blue", "<unknown>", 214, "local"), song("blue", "yung kai", 214))
        assertOther(song("Track 01", "<unknown>", 214, "local"), song("Track 01", "<unknown>", 217, "local"))
        assertOther(song("Track 01", "<unknown>", 214, "local"), song("Track 01", "<unknown>", 0, "local"))
        assertOther(song("yung kai - blue (slowed)", "<unknown>", 214, "local"), song("blue", "yung kai", 214))
    }

    @Test
    fun `aksara selain Latin tetap terbaca`() {
        assertSame(song("アイドル", "YOASOBI", 213), song("YOASOBI「アイドル」 Official Music Video", "Ayase / YOASOBI", 214, "yt"))
        assertSame(song("좋은 날", "IU", 233), song("좋은 날 (Good Day)", "아이유(IU)", 234, "yt"))
        assertSame(song("golden hour", "JVKE", 209), song("golden hour 初光", "JVKE", 211))
        assertOther(song("ギフト", "レトロリロン", 200), song("夜に駆ける", "レトロリロン", 200))
        assertOther(song("ギフト", "レトロリロン", 200), song("ギフト (Live from the studio)", "レトロリロン", 200))
        assertOther(song("दिल", "Arijit", 200), song("दल", "Arijit", 200))
    }

    @Test
    fun `daftar besar memakai indeks dan urutannya tetap`() {
        val first = song("Skate", "Silk Sonic", 203)
        val list = listOf(first, song("Skate", "Bruno Mars, Anderson .Paak & Silk Sonic", 204, "it"), song("Skate (Live)", "Silk Sonic", 203))
        assertEquals(listOf(list[0], list[2]), list.distinctSongs())
        assertEquals(listOf(list[0], list[1]), SongIndex(list).findAll(song("Skate", "Silk Sonic", 203, "yt")))
        assertNull(SongIndex.EMPTY.find(first))
        assertNull("rekaman 30 detik lebih panjang", SongIndex(list).find(song("Skate", "Silk Sonic", 233, "yt"), strict = true))
    }

    @Test
    fun `kelompok tidak menyatukan dua versi lewat katalog lain`() {
        val plain = song("Those Eyes", "New West", 220)
        val duet = song("Those Eyes (feat. Zeph)", "New West", 221)
        val elsewhere = song("Those Eyes", "New West", 220, "it")
        val songs = listOf(plain, duet, elsewhere)
        for (first in songs) for (second in songs - first) {
            val order = listOf(first, second) + (songs - first - second)
            val groups = order.groupSongs()
            assertEquals("urutan ${order.map { it.id }}", setOf(setOf(plain, elsewhere), setOf(duet)), groups.map { it.toSet() }.toSet())
            assertEquals("yang datang duluan tetap di depan", first, groups.first().first())
        }
        val video = song("Those Eyes", "New West", 260, "yt")
        assertEquals(1, listOf(plain, video).groupSongs().size)
        assertEquals("klip yang lebih panjang tidak digabung ke data tersimpan", 2, listOf(plain, video).groupSongs(strict = true).size)
    }

    @Test
    fun `menambah lagu setelah indeks dipakai tetap ditemukan`() {
        val index = SongIndex()
        val first = song("Skate", "Silk Sonic", 203)
        assertTrue(index.addIfNew(first))
        assertFalse(index.addIfNew(song("Skate", "Silk Sonic - Topic", 204, "yt")))
        val second = song("Fly As Me", "Silk Sonic", 219)
        assertTrue(index.addIfNew(second))
        assertEquals(second, index.find(song("Fly as Me", "Bruno Mars, Silk Sonic", 219, "it")))
        assertEquals(2, index.size)
        assertOther(song("Allegro", "London Symphony Orchestra", 180), song("Allegro", "London Symphony Orchestra", 230))
    }
}
