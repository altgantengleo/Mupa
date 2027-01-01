package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider
import com.xeno.mupa.streaming.api.CatalogProvider
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hasil pencarian lirik tidak boleh menyusup ke "Lagu Teratas" saat pengguna mengetik judul lagu. */
class LyricMatchRelevanceTest {

    private fun track(id: String, title: String, artist: String) = Track(
        id = id,
        title = title,
        artistName = artist,
        durationMs = 200_000L,
        sourceType = AudioSourceType.STREAMING,
    )

    /** Katalog palsu: kueri yang diketik dijawab [results], pencarian lanjutan dijawab [seeds]. */
    private class FakeCatalog(
        private val typed: String,
        private val results: List<Track>,
        private val seeds: Map<String, List<Track>>,
    ) : CatalogProvider {
        override val providerId = "fake"

        override suspend fun searchTracks(query: String, limit: Int): Result<List<Track>> {
            if (query.equals(typed, ignoreCase = true)) return Result.success(results)
            val hit = seeds.entries.firstOrNull { query.contains(it.key, ignoreCase = true) }
            return Result.success(hit?.value.orEmpty())
        }

        override suspend fun searchArtists(query: String, limit: Int): Result<List<Artist>> =
            Result.success(emptyList())

        override suspend fun getArtistTopTracks(artistId: String, artistName: String): Result<List<Track>> =
            Result.success(emptyList())
    }

    private fun geniusClient(vararg hits: Triple<String, String, String>): OkHttpClient {
        fun section(type: String) = hits.filter { it.first == type }.joinToString(",") { (_, title, artist) ->
            """{"result":{"title":"$title","artist_names":"$artist"}}"""
        }
        val genius = """{"response":{"sections":[
            {"type":"song","hits":[${section("song")}]},
            {"type":"lyric","hits":[${section("lyric")}]}]}}"""
        return OkHttpClient.Builder().addInterceptor { chain ->
            val body = if (chain.request().url.host == "genius.com") genius else "[]"
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
    }

    private fun search(
        query: String,
        results: List<Track>,
        seeds: Map<String, List<Track>>,
        client: OkHttpClient,
    ): List<Track> = runBlocking {
        MultiProviderCatalogAggregator(
            providers = listOf(FakeCatalog(query, results, seeds)),
            suggestHttpClient = client,
        ).searchRich(query).getOrThrow().tracks
    }

    @Test
    fun titlePlusArtistQueryKeepsLyricNoiseOutOfTopSongs() {
        val wham = listOf(
            track("dz_1", "Last Christmas", "Wham!"),
            track("dz_2", "Last Christmas Party", "Wham!"),
            track("dz_3", "Last Christmas", "Backstreet Boys"),
            track("dz_4", "Christmas Time", "Wham!"),
            track("dz_5", "Last Christmas", "Ariana Grande"),
        )
        val valentine = track("dz_90", "Valentines Day", "VAS LEON")
        val tracks = search(
            "last christmas wham",
            wham,
            mapOf("valentines day" to listOf(valentine)),
            geniusClient(
                Triple("song", "Last Christmas", "Wham!"),
                Triple("lyric", "Valentines Day", "VAS LEON"),
            ),
        )
        assertEquals("dz_1", tracks.first().id)
        assertFalse("Lagu tak nyambung masuk 5 teratas: ${tracks.map { it.title }}", valentine in tracks.take(5))
    }

    @Test
    fun songMissingFromCatalogIsNotReplacedByAnUnrelatedOne() {
        val query = "ever since you left me alone tonight"
        val tracks = search(
            query,
            listOf(track("dz_1", "Alone Tonight", "Above & Beyond")),
            mapOf(
                "this is a society" to listOf(
                    track("dz_91", "Society", "Curtis Cha"),
                    track("dz_92", "This Is Our Society", "Faceless Strangers"),
                ),
            ),
            geniusClient(Triple("lyric", "This Is A Society", "ArtGang")),
        )
        assertTrue("Lagu pengganti asal comot: ${tracks.map { it.title }}", tracks.none { it.id in setOf("dz_91", "dz_92") })
    }

    @Test
    fun realLyricQueryStillPutsTheMatchedSongFirst() {
        val tracks = search(
            "call me on my cell phone late night",
            listOf(track("dz_51", "Late Night Phone", "Someone")),
            mapOf("hotline bling" to listOf(track("dz_50", "Hotline Bling", "Drake"))),
            geniusClient(Triple("lyric", "Hotline Bling", "Drake")),
        )
        assertEquals("dz_50", tracks.first().id)
    }

    @Test
    fun famousSongStaysNearTheTopWhenItsLyricIsAlsoAnotherTitle() {
        val hello = track("dz_60", "Hello", "Adele")
        val noise = track("dz_61", "Setlist Kamar", "Anak Kos")
        DeezerCatalogProvider.recordTrackPopularityRankForTest(hello.id, 900_000)
        val tracks = search(
            "hello from the other side",
            (1..6).map { track("dz_7$it", "Hello From The Other Side", "Band Kampus $it") },
            mapOf("adele" to listOf(hello), "setlist kamar" to listOf(noise)),
            geniusClient(Triple("lyric", "Hello", "Adele"), Triple("lyric", "Setlist Kamar", "Anak Kos")),
        )
        assertEquals(1, tracks.indexOf(hello))
        assertTrue("Lagu kurang dikenal tetap ada, tetapi di bawah", tracks.indexOf(noise) > 5)
    }

    @Test
    fun songWithNonLatinTitleIsStillFoundFromItsLyrics() {
        val tracks = search(
            "shizumu you ni tokete yuku you ni",
            listOf(track("dz_81", "You Ni", "Someone")),
            mapOf("YOASOBI" to listOf(track("dz_80", "夜に駆ける", "YOASOBI"))),
            geniusClient(Triple("lyric", "夜に駆ける (Racing Into The Night)", "YOASOBI (ヨアソビ)")),
        )
        assertEquals("dz_80", tracks.first().id)
    }

    @Test
    fun seedMatchingIgnoresArtistPrefixCaseAndVersionBrackets() {
        val lastChristmas = track("dz_1", "Last Christmas", "Wham!")
        assertTrue(matchesLyricSeed(lastChristmas, LyricSeed("Wham! - Last Christmas", "WHAM!")))
        assertFalse(matchesLyricSeed(track("dz_2", "Freedom (Live)", "Wham!"), LyricSeed("Last Christmas (Live)", "Wham!")))
        assertTrue(namesTitleAndArtist("last chrismas wham", lastChristmas))
        assertFalse(namesTitleAndArtist("last christmas", lastChristmas))
    }
}
