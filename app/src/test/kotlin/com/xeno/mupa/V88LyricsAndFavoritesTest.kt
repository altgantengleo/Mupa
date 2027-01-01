package com.xeno.mupa

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.favorites.favoritesInLibrary
import com.xeno.mupa.data.lyrics.LyricsDocument
import com.xeno.mupa.data.lyrics.MupaLyricsTranslator
import com.xeno.mupa.data.lyrics.OfflineLyricsStore
import com.xeno.mupa.ui.screens.LibraryUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V88LyricsAndFavoritesTest {
    private val lines = listOf(LyricsLine(0L, text = "Hello my love"), LyricsLine(1_000L, text = "Good night"))

    private fun <T> withStore(block: (OfflineLyricsStore) -> T): T {
        val dir = Files.createTempDirectory("lirik88").toFile()
        return try {
            block(OfflineLyricsStore(File(dir, "lyrics"), File(dir, "meta.json")))
        } finally {
            OfflineLyricsStore.activeInstance = null
            dir.deleteRecursively()
        }
    }

    @Test
    fun translationFollowsTheAppLanguage_withoutMixingLanguages() = withStore { store ->
        store.save("t1", LyricsDocument(lines = lines, rawText = "", isSynced = true, providerId = "p", providerLabel = "P"))
        store.saveTranslationByLines(lines, "id", listOf("Halo cintaku", "Selamat malam"))
        store.saveTranslationByLines(lines, "zh-CN", listOf("你好亲爱的", "晚安"))

        runBlocking {
            assertEquals("Selamat malam", MupaLyricsTranslator.translateLines(lines, "id").getOrThrow()[1])
            assertEquals("晚安", MupaLyricsTranslator.translateLines(lines, "zh-CN").getOrThrow()[1])
        }
        assertNull(store.readTranslationByLines(lines, "en"))
    }

    @Test
    fun translationOfASongThatIsNotSavedOffline_leavesNoFileBehind() = withStore { store ->
        store.saveTranslationByLines(lines, "en", listOf("a", "b"))
        assertFalse(store.hasTranslation("t1", "en"))
    }

    @Test
    fun libraryAndAccountCountTheSameFavorites() {
        val saved = Track("yt_1", "Lagu Sama", "Artis", sourceType = AudioSourceType.STREAMING, isFavorite = true)
        // Lagu yang sama dari provider lain: hatinya ikut menyala, tetapi bukan favorit kedua.
        val twin = saved.copy(id = "saavn_9")
        val other = Track("yt_2", "Lagu Lain", "Artis", sourceType = AudioSourceType.STREAMING)
        val library = listOf(saved, twin, other)

        val inLibrary = LibraryUiState(tracks = library, favoriteIds = setOf("yt_1")).favoriteTracks
        val inAccount = favoritesInLibrary(library, listOf(saved))
        assertEquals(listOf("yt_1"), inLibrary.map { it.id })
        assertEquals(inLibrary.map { it.id }, inAccount.map { it.id })
    }
}
