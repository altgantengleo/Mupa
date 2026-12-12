package com.xeno.mupa

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.lyrics.LyricsDocument
import com.xeno.mupa.data.lyrics.OfflineLyricsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class MupaV58ResilienceAndFavoritesTest {

    private fun track(
        id: String,
        title: String,
        artist: String = "yung kai",
        source: AudioSourceType = AudioSourceType.STREAMING,
    ) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = 200_000L,
        sourceType = source,
    )

    @Test
    fun favoritesDuplicationGuardPreventsCrossIdDuplicatesAndAllowsVariants() {
        val dir = Files.createTempDirectory("mupa_fav_test").toFile()
        try {
            val file = File(dir, "mupa_favorites.json")
            val repo = FavoritesRepository(file, localLibraryRepository = null)

            // 1. Tambah lagu asli
            assertTrue(repo.toggleFavorite(track("yt_1", "blue", "yung kai")))
            assertEquals(1, repo.favorites.value.size)

            // 2. Lagu sama dengan ID berbeda & format "Artis - Judul (Official Audio)" terdeteksi duplikat -> unfavorite bersih!
            assertTrue(repo.isTrackFavorited(track("dz_999", "yung kai - blue (Official Audio)", "yung kai")))
            assertFalse(repo.toggleFavorite(track("dz_999", "yung kai - blue (Official Audio)", "yung kai")))
            assertEquals(0, repo.favorites.value.size)

            // 3. Batch import Spotify/YouTube melewati duplikat lintas-ID tapi tetap izinkan versi berbeda (Slowed)
            val added = repo.addFavoritesBatch(
                listOf(
                    track("yt_1", "blue", "yung kai"),
                    track("sp_2", "blue (Lyrics)", "yung kai"),
                    track("yt_3", "blue - slowed", "yung kai"),
                ),
            )
            assertEquals(2, added)
            assertEquals(2, repo.favorites.value.size)

            // 4. Multi-unfavorite menghapus banyak lagu sekaligus
            val removed = repo.removeFavoritesBatch(setOf("yt_1", "yt_3"))
            assertEquals(2, removed)
            assertEquals(0, repo.favorites.value.size)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun offlineLyricsStoreSavesReadsAndCleansTranslationAndRomaji() {
        val dir = Files.createTempDirectory("mupa_lyrics_v58_test").toFile()
        try {
            val store = OfflineLyricsStore(
                lyricsDir = File(dir, "lyrics"),
                metaIndexFile = File(dir, "meta.json"),
            )
            val lines = listOf(
                LyricsLine(timestampMs = 1_000L, text = "君の名前を呼ぶよ"),
                LyricsLine(timestampMs = 5_000L, text = "夜空の星の下で"),
            )
            val doc = LyricsDocument(
                lines = lines,
                rawText = "[00:01.00]君の名前を呼ぶよ\n[00:05.00]夜空の星の下で",
                isSynced = true,
                providerId = "lrclib",
                providerLabel = "LRCLIB",
            )
            store.save("yt_jp_1", doc)
            store.saveTranslation("yt_jp_1", lines, "id", listOf("Aku memanggil namamu", "Di bawah bintang langit malam"))
            store.saveRomaji("yt_jp_1", lines, listOf("kimi no namae wo yobu yo", "yozora no hoshi no shita de"))

            assertTrue(store.hasTranslation("yt_jp_1", "id"))
            assertTrue(store.hasRomaji("yt_jp_1"))

            val trById = store.readTranslation("yt_jp_1", lines.size, "id")
            val trByLines = store.readTranslationByLines(lines, "id")
            val rmByLines = store.readRomajiByLines(lines)

            assertNotNull(trById)
            assertEquals("Aku memanggil namamu", trById!![0])
            assertEquals(trById, trByLines)
            assertNotNull(rmByLines)
            assertEquals("kimi no namae wo yobu yo", rmByLines!![0])

            // Hapus trek -> file terjemahan & romaji ikut bersih
            store.delete("yt_jp_1")
            assertFalse(store.hasTranslation("yt_jp_1", "id"))
            assertFalse(store.hasRomaji("yt_jp_1"))
            assertNull(store.readTranslationByLines(lines, "id"))
            assertNull(store.readRomajiByLines(lines))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun spotifyFavoriteDay1RedVelvetMatchesYouTubeAndBilingualVariants() {
        val tmpFile = File.createTempFile("mupa_fav_rv", ".json")
        try {
            val repo = FavoritesRepository(tmpFile, localLibraryRepository = null)
            val spotifyFav = Track(
                id = "sp_rv_day1",
                title = "Day 1",
                artistName = "Red Velvet",
                sourceType = AudioSourceType.STREAMING,
            )
            assertEquals(1, repo.addFavoritesBatch(listOf(spotifyFav)))

            val ytmTopic = Track(
                id = "yt_abc123",
                title = "Day 1",
                artistName = "Red Velvet - Topic",
                sourceType = AudioSourceType.STREAMING,
            )
            val bilingual = Track(
                id = "dz_98765",
                title = "Day 1 (하루)",
                artistName = "Red Velvet (레드벨벳)",
                sourceType = AudioSourceType.STREAMING,
            )
            val slowed = Track(
                id = "yt_slowed",
                title = "Day 1 (Slowed)",
                artistName = "Red Velvet",
                sourceType = AudioSourceType.STREAMING,
            )

            assertTrue(repo.isTrackFavorited(ytmTopic))
            assertTrue(repo.isTrackFavorited(bilingual))
            assertFalse("Versi slowed tidak boleh dianggap favorit lagu asli", repo.isTrackFavorited(slowed))
        } finally {
            tmpFile.delete()
        }
    }
}
