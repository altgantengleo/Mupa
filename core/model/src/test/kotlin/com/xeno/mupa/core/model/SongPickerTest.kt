package com.xeno.mupa.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Semua contoh diambil dari tangga lagu sungguhan yang dicari di Deezer. */
class SongPickerTest {
    private fun song(title: String, artist: String, seconds: Int) =
        Track(id = "$title|$artist|$seconds", title = title, artistName = artist, durationMs = seconds * 1_000L)

    private fun picked(wanted: Track, vararg results: Track, searchedArtist: Boolean = true): Track? =
        SongPicker.pick(wanted.copy(id = ""), results.toList(), searchedArtist)

    @Test
    fun theSongItself_winsOverEverythingThatLooksLikeIt() {
        val original = song("Mikrokosmos", "BTS", 224)
        assertEquals(
            original,
            picked(
                song("Mikrokosmos", "BTS", 224),
                song("Mikrokosmos (Instrumental)", "Molotov Cocktail Piano", 225),
                song("MikroKosmos Beat (In the Style of BTS of K-Pop) (Karaoke)", "Kpop Type Beat Maker", 229),
                original,
                song("Mikrokosmos (BTS Music Box)", "Sweet Music", 102),
            ),
        )
    }

    @Test
    fun karaokeMusicBoxAndOtherArtists_neverReplaceAMissingSong() {
        assertNull(picked(song("Lemon", "米津玄師", 255), song("Lemon -3KEY(karaoke)", "Karaoke Manekineko", 255)))
        assertNull(picked(song("怪獣", "サカナクション", 252), song("Kaizyuu (Karaoke) [Sakanakushon]", "Karaoke Manekineko", 251)))
        assertNull(picked(song("夜の踊り子", "サカナクション", 302), song("Yoru No Odoriko (Music Box)", "Orgel Sound J-Pop", 218)))
        assertNull(picked(song("新宝島", "サカナクション", 306), song("新宝島 (原曲歌手:サカナクション)[ガイド無しカラオケ]", "歌っちゃ王", 302)))
        assertNull(picked(song("Five", "嵐", 267), song("Wrong Side of Heaven", "Five Finger Death Punch", 271)))
        assertNull(picked(song("空心 (Live)", "黃霄雲 & 劉端端", 295), song("空心 (Live)", "冯提莫", 257)))
    }

    @Test
    fun anotherVersion_isNotTheSongThatWasAskedFor() {
        assertNull(picked(song("For All We Know (1990 Remix)", "Carpenters", 152), song("For All We Know", "Carpenters", 153)))
        assertNull(picked(song("人生を語らず", "吉田拓郎", 300), song("人生を語らず", "吉田拓郎", 376)))
    }

    @Test
    fun namesInAnotherScript_areTrusted_onlyWhenTheArtistWasSearchedToo() {
        val wanted = song("IRIS OUT", "米津玄師", 151)
        val original = song("IRIS OUT", "Kenshi Yonezu", 151)
        assertEquals(original, picked(wanted, original))
        assertNull("pencarian judul saja juga menemukan lagu ulangan", picked(wanted, song("IRIS OUT", "NIZEYONE", 151), searchedArtist = false))

        val translated = song("Mayonaka no Door~stay with me", "Miki Matsubara", 312)
        assertEquals(translated, picked(song("真夜中のドア〜stay with me", "松原みき", 312), translated))
        assertEquals("satu huruf pun cukup", song("seek", "阿密特", 176), picked(song("找", "阿密特", 176), song("seek", "阿密特", 176)))
        assertNull("bukan rekaman yang sama", picked(song("找", "阿密特", 176), song("seek (DOME TOUR 2026)", "阿密特", 176)))
    }

    @Test
    fun smallSpellingDifferences_areAccepted_whenTheLengthFits() {
        val spelledOtherwise = song("Hey Tati Tati (Versión Afro House Extended)", "Afro Nation", 188)
        val wanted = song("Hey Taty Taty (Versión Afro House Extended)", "Afro Nation", 188)
        assertEquals(spelledOtherwise, picked(wanted, spelledOtherwise))
        assertNull(picked(wanted, spelledOtherwise.copy(durationMs = 200_000)))
    }

    @Test
    fun withoutALength_onlyAnExactMatchCounts() {
        val original = song("Espresso", "Sabrina Carpenter", 175)
        assertEquals(original, picked(song("Espresso", "Sabrina Carpenter", 0), original))
        assertNull(picked(song("Expresso", "Sabrina Carpenter", 0), original))
        assertNull(picked(song("IRIS OUT", "米津玄師", 0), song("IRIS IN", "Kenshi Yonezu", 151)))
    }
}
