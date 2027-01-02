package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.SongIndex
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.groupSongs
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore

/**
 * Satu lagu di hasil Cari beserta semua salinannya, yang urutannya paling atas di katalognya lebih dulu. [catalogs] dan
 * [bestPosition] hanya menghitung katalog resmi.
 */
internal class SearchRow(private val copies: List<Track>, val catalogs: Int, val bestPosition: Int) {
    val track: Track = copies.mergedSong()

    /** Lagu katalog yang punya rekaman yang sama di YouTube bisa langsung diputar tanpa dicari lagi. */
    fun rememberStreams() {
        val (catalogSongs, streams) = copies.partition { it.isCatalogSong() }
        for (song in catalogSongs) {
            val stream = streams.sameRecordingAs(song) ?: continue
            if (CrossProviderTrackMatcher.getCachedStreamId(song.id) != stream.id) {
                CrossProviderTrackMatcher.cacheVerifiedMapping(song.id, stream.id)
            }
        }
    }
}

/**
 * Hasil semua katalog untuk satu pencarian, satu baris per lagu. Dikelompokkan ulang dari hasil mentah setiap kali ada
 * katalog yang menjawab, jadi lagu mana yang disatukan tidak bergantung pada katalog mana yang lebih cepat.
 */
internal class SearchRows {
    private class Found(val track: Track) {
        val catalogs = HashSet<String>(2)
        var bestPosition = Int.MAX_VALUE
    }

    private val found = LinkedHashMap<String, Found>()
    private var rows: List<SearchRow>? = null

    /** [catalog] null bila urutannya tidak berarti apa-apa, misalnya pencarian tambahan. */
    fun add(tracks: List<Track>, catalog: String?) {
        tracks.forEachIndexed { position, track ->
            val song = found.getOrPut(track.id) { Found(track) }
            if (catalog != null && catalog != UNOFFICIAL_CATALOG) {
                song.catalogs += catalog
                song.bestPosition = minOf(song.bestPosition, position)
            }
        }
        rows = null
    }

    fun rows(): List<SearchRow> = rows ?: found.values.map { it.track }.groupSongs().map { copies ->
        val songs = copies.map { found.getValue(it.id) }.sortedBy { it.bestPosition }
        SearchRow(songs.map { it.track }, songs.flatMapTo(HashSet()) { it.catalogs }.size, songs.first().bestPosition)
    }.also { rows = it }

    private companion object {
        /** Audius menerima unggahan siapa saja, jadi kehadirannya bukan bukti lagu itu resmi atau terkenal. */
        const val UNOFFICIAL_CATALOG = "audius"
    }
}

/**
 * Satu baris untuk semua salinan satu lagu. Nama, sampul, dan panjangnya dari salinan katalog yang pertama, karena judul
 * video sering berisi nama artis. ID-nya dari YouTube bila rekamannya sama, karena bisa langsung diputar. Video musik
 * dengan intro tidak dipakai, supaya yang terdengar tetap lagunya.
 */
internal fun List<Track>.mergedSong(): Track {
    val song = firstOrNull { it.isCatalogSong() } ?: firstOrNull { !it.isUpload() } ?: first()
    return song.copy(
        id = if (song.isCatalogSong()) filterNot { it.isCatalogSong() }.sameRecordingAs(song)?.id ?: song.id else song.id,
        artworkUrl = song.artworkUrl.orFirst(this) { it.artworkUrl },
        albumTitle = song.albumTitle.orFirst(this) { it.albumTitle },
        durationMs = if (song.durationMs > 0L) song.durationMs else firstOrNull { it.durationMs > 0L }?.durationMs ?: 0L,
    )
}

private inline fun String?.orFirst(tracks: List<Track>, pick: (Track) -> String?): String? =
    this?.takeIf { it.isNotBlank() } ?: tracks.firstNotNullOfOrNull { track -> pick(track)?.takeIf { it.isNotBlank() } }

private fun List<Track>.sameRecordingAs(song: Track): Track? =
    SongIndex(filter { VerifiedStreamIdStore.isYouTubeVideoId(it.id) }).find(song, strict = true)

private fun Track.isCatalogSong(): Boolean = id.startsWith("dz_") || id.startsWith("it_")

private fun Track.isUpload(): Boolean = id.startsWith("au_")
