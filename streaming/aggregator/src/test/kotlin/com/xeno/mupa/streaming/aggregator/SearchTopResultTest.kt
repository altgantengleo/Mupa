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

/** Lagu asli harus ada di atas. Angka popularitas dan urutannya diambil dari jawaban Deezer yang sebenarnya. */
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

    /** Lagu teratas dari yang ditawarkan katalog, ditulis "judul · artis" bersama popularitasnya di Deezer. */
    private fun topOf(query: String, vararg offered: Pair<String, Int>): String = runBlocking {
        val songs = offered.mapIndexed { i, (name, popularity) ->
            val (title, artist) = name.split(" · ")
            song("dz_9${query.hashCode() and 0xffff}$i", title, artist)
                .also { DeezerCatalogProvider.recordTrackPopularityRankForTest(it.id, popularity) }
        }
        val catalog = object : CatalogProvider {
            override val providerId = "deezer"
            override suspend fun searchTracks(query: String, limit: Int) = Result.success(songs)
            override suspend fun searchArtists(query: String, limit: Int) = Result.success(emptyList<Artist>())
            override suspend fun getArtistTopTracks(artistId: String, artistName: String) = Result.success(emptyList<Track>())
        }
        val search = MultiProviderCatalogAggregator(listOf(catalog))
        val best = search.applySmartFilter(search.searchTracksMerged(query, 10).getOrThrow(), query, SearchSmartFilter.OFFICIAL_CLEAN).first()
        "${best.title} · ${best.artistName}"
    }

    @Test
    fun aShortWordInsideAnArtistName_isNotTheArtist() = assertEquals(
        "Hati-Hati di Jalan · Tulus",
        topOf(
            "hati hati di jalan",
            "Hati-Hati di Jalan · Tulus" to 179_903,
            "Hati-hati Di Jalan · Emir Andi" to 100_000,
            "Hati Hati Di Jalan · Fadilla Nur" to 100_000,
        ),
    )

    @Test
    fun aGuestArtist_canBeSearched() = assertEquals(
        "We Found Love (feat. Calvin Harris) · Rihanna",
        topOf(
            "we found love calvin harris",
            "We Found Love (Originally By Rihanna Feat. Calvin Harris) · DJ Covers" to 33_383,
            "We Found Love (feat. Calvin Harris) · Rihanna" to 941_000,
        ),
    )

    @Test
    fun aRemaster_isTheSameSong() {
        assertEquals(
            "Let It Be (Remastered 2009) · The Beatles",
            topOf("let it be", "Let It Be · Miloš Karadaglić" to 320_623, "Let It Be (Remastered 2009) · The Beatles" to 892_844),
        )
        assertEquals(
            "Wonderwall (Remastered) · Oasis",
            topOf("wonderwall oasis", "Wonderwall Oasis · Astiyan" to 100_000, "Wonderwall (Remastered) · Oasis" to 814_296),
        )
    }

    @Test
    fun accents_canBeLeftOut() = assertEquals(
        "Empire State Of Mind · JAŸ-Z",
        topOf(
            "empire state of mind jay-z",
            "Empire State of Mind (Piano rendition of Jay-Z ft. Alicia Keys) · The Lullabeats" to 682_568,
            "Empire State Of Mind · JAŸ-Z" to 949_000,
        ),
    )

    /** "Lullaby" biasanya menandakan versi pengantar tidur, tetapi di sini itu judul lagunya. */
    @Test
    fun aSongNamedLikeAVersion_isNotHidden() = assertEquals(
        "Lullaby · The Cure",
        topOf(
            "lullaby the cure",
            "Just Like Heaven · The Cure" to 850_000,
            "Lovesong · The Cure" to 800_000,
            "Pictures Of You · The Cure" to 700_000,
            "Friday I'm In Love · The Cure" to 900_000,
            "Lullaby · The Cure" to 720_000,
        ),
    )

    @Test
    fun aVersionNobodyAskedFor_onlyFillsAShortList() = assertEquals(
        "Somebody That I Used To Know · Gotye",
        topOf(
            "somebody that i used to know gotye kimbra",
            "Somebody That I Used to Know (Gotye & Kimbra Instrumental Version) · Ring Alerts" to 10_319,
            "Somebody That I Used To Know · Gotye" to 948_994,
        ),
    )

    @Test
    fun aTitleThatOnlySpellsTheWord_staysBelowTheRealOne() = assertEquals(
        "Akad · Payung Teduh",
        topOf("akad", "A.K.A.D. (feat. Hbkn) · Gopnik McBlyat" to 15_081, "Akad · Payung Teduh" to 151_943),
    )
}
