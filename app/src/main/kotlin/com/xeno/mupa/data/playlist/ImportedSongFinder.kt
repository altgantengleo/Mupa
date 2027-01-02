package com.xeno.mupa.data.playlist

import com.xeno.mupa.core.model.SongIndex
import com.xeno.mupa.core.model.SongPicker
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withTimeoutOrNull

/** Mencari lagu dari layanan lain di katalog Mupa. Dipakai impor akun Spotify dan impor lewat link. */
internal class ImportedSongFinder(private val catalog: MultiProviderCatalogAggregator) {
    /** Null bila tidak ada katalog yang punya lagunya; penggantinya tidak pernah ditebak. */
    suspend fun find(title: String, artist: String, durationMs: Long): Track? {
        val wanted = Track(id = "", title = title, artistName = artist, durationMs = durationMs)
        val words = title.replace(BRACKET_NOISE, " ").replace(ENDING_NOISE, "").trim()
        val mainArtist = artist.replace(CHANNEL_ENDING, "").split(ARTIST_SEPARATOR).first().trim()
        if (words.isEmpty()) return null
        if (mainArtist.isNotEmpty()) search("$words $mainArtist", wanted, searchedArtist = true, 6_000L)?.let { return it }
        return search(words, wanted, searchedArtist = false, 4_500L)
    }

    private suspend fun search(query: String, wanted: Track, searchedArtist: Boolean, timeoutMs: Long): Track? {
        var results = emptyList<Track>()
        withTimeoutOrNull(timeoutMs) {
            // Begitu satu katalog punya rekaman yang sama, yang lain tidak perlu ditunggu.
            catalog.searchTracksProgressive(query, limit = 10).firstOrNull {
                results = it
                SongIndex(it).find(wanted, strict = true) != null
            }
        }
        return SongPicker.pick(wanted, results, searchedArtist)
    }

    private companion object {
        private val BRACKET_NOISE =
            Regex("""[(\[](?:feat|ft|with|prod|from|official|lyrics?|audio|video|hd|4k|(?:\d{4} )?remaster(?:ed)?)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
        private val ENDING_NOISE = Regex("""\s+-\s+(?:from|(?:\d{4} )?remaster(?:ed)?)\b.*$""", RegexOption.IGNORE_CASE)
        private val CHANNEL_ENDING = Regex("""\s+-\s+Topic$""", RegexOption.IGNORE_CASE)
        private val ARTIST_SEPARATOR = Regex("""[,&]|\s(?:feat|ft)\.?\s""", RegexOption.IGNORE_CASE)
    }
}
