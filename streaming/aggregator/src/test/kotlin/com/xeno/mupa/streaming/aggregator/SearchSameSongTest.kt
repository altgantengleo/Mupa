package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.CatalogProvider
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Hasil Cari dari beberapa katalog: satu lagu satu baris, dan lagu yang berbeda tidak saling menyembunyikan. */
class SearchSameSongTest {
    private class Catalog(override val providerId: String, override val catalogPriority: Int, private vararg val songs: Track) : CatalogProvider {
        override suspend fun searchTracks(query: String, limit: Int) = Result.success(songs.toList())
        override suspend fun searchArtists(query: String, limit: Int) = Result.success(emptyList<Artist>())
        override suspend fun getArtistTopTracks(artistId: String, artistName: String) = Result.success(emptyList<Track>())
    }

    private fun song(id: String, title: String, artist: String, seconds: Int) =
        Track(id = id, title = title, artistName = artist, durationMs = seconds * 1_000L, artworkUrl = "https://img/$id", sourceType = AudioSourceType.STREAMING)

    private fun search(query: String, vararg catalogs: Catalog): List<Track> = runBlocking {
        MultiProviderCatalogAggregator(catalogs.toList()).observeSearchRichProgressive(query).last().tracks
    }

    @Test
    fun oneSong_isOneRow_howeverTheCatalogsWriteIt() {
        val rows = search(
            "smokin out the window",
            Catalog("deezer", 10, song("dz_1", "Smokin Out The Window", "Bruno Mars, Anderson .Paak, Silk Sonic", 197)),
            Catalog("itunes", 20, song("it_1", "Smokin Out the Window", "Silk Sonic", 197)),
            Catalog("ytm", 30, song("aaaaaaaaaaa", "Smokin Out The Window", "Silk Sonic - Topic", 198)),
        )
        assertEquals(rows.toString(), 1, rows.size)
    }

    @Test
    fun namedVersions_areNotHidden() {
        val rows = search(
            "espresso",
            Catalog(
                "deezer", 10,
                song("dz_1", "Espresso", "Sabrina Carpenter", 175),
                song("dz_2", "Espresso (Decaf Version)", "Sabrina Carpenter", 191),
                song("dz_3", "Espresso (Double Shot Version)", "Sabrina Carpenter", 167),
                song("dz_4", "Espresso (On Vacation Version)", "Sabrina Carpenter", 177),
            ),
            Catalog("itunes", 20, song("it_1", "Espresso", "Sabrina Carpenter", 175)),
        )
        assertEquals("lagu aslinya tetap paling atas", "Espresso", rows.first().title)
        assertEquals(
            setOf("Espresso", "Espresso (Decaf Version)", "Espresso (Double Shot Version)", "Espresso (On Vacation Version)"),
            rows.map { it.title }.toSet(),
        )
        assertEquals(rows.toString(), 4, rows.size)
    }

    @Test
    fun differentSongs_withTheArtistInTheTitle_areBothShown() {
        val rows = search(
            "yung kai",
            Catalog(
                "ytm", 30,
                song("aaaaaaaaaaa", "yung kai - blue", "yung kai", 214),
                song("bbbbbbbbbbb", "yung kai - wildflower", "yung kai", 180),
                song("ccccccccccc", "yung kai - do you think you could love me", "yung kai", 171),
            ),
            Catalog("deezer", 10, song("dz_1", "blue", "yung kai", 214)),
        )
        assertEquals(rows.toString(), 3, rows.size)
    }

    @Test
    fun aMusicVideoWithAnIntro_isOneRow_butItsSoundIsNotUsedForTheSong() {
        CrossProviderTrackMatcher.clearCache()
        val rows = search(
            "thriller",
            Catalog("deezer", 10, song("dz_900", "Thriller", "Michael Jackson", 357)),
            Catalog("ytm", 30, song("ddddddddddd", "Thriller", "Michael Jackson", 420)),
        )
        assertEquals(1, rows.size)
        assertNull(CrossProviderTrackMatcher.getCachedStreamId("dz_900"))
    }
}
