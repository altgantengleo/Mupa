package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider
import com.xeno.mupa.streaming.api.CatalogProvider
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Kartu teratas di Cari, untuk kueri yang tidak ditulis dengan huruf Latin. */
class SearchTopResultTest {
    private fun search(query: String, song: Track, artist: String): RichSearchBundle = runBlocking {
        DeezerCatalogProvider.recordTrackPopularityRankForTest(song.id, 900_000)
        val catalog = object : CatalogProvider {
            override val providerId = "deezer"
            override suspend fun searchTracks(query: String, limit: Int) = Result.success(listOf(song))
            override suspend fun searchArtists(query: String, limit: Int) = Result.success(listOf(Artist("dz_a", artist)))
            override suspend fun getArtistTopTracks(artistId: String, artistName: String) = Result.success(emptyList<Track>())
        }
        MultiProviderCatalogAggregator(listOf(catalog)).observeSearchRichProgressive(query).last()
    }

    private fun song(id: String, title: String, artist: String) =
        Track(id = id, title = title, artistName = artist, durationMs = 250_000L, sourceType = AudioSourceType.STREAMING)

    @Test
    fun anArtistName_showsTheArtist_notTheirMostPlayedSong() {
        val result = search("米津玄師", song("dz_801", "感電", "米津玄師"), artist = "米津玄師")
        assertEquals("米津玄師", result.topArtist?.name)
        assertNull(result.topTrack)
    }

    @Test
    fun aSongTitle_showsTheSong() {
        val result = search("感電", song("dz_802", "感電", "米津玄師"), artist = "感電")
        assertEquals("感電", result.topTrack?.title)
        assertNull(result.topArtist)
    }
}
