package com.xeno.mupa.streaming.aggregator

import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.aggregator.providers.DeezerCatalogProvider

/** Lagu yang disebut indeks lirik (Genius / LRCLIB) untuk potongan lirik yang diketik pengguna. */
internal data class LyricSeed(val title: String, val artist: String) {
    val searchQuery: String get() = "$title $artist"
}

/** Peringkat Deezer minimal agar hasil lirik boleh tetap di dekat puncak saat kueri juga judul lagu lain. */
private const val WELL_KNOWN_TRACK_RANK = 500_000

private val BRACKETED = Regex("""[(\[]([^)\]]*)[)\]]""")
private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")

private fun words(text: String): List<String> =
    text.lowercase().replace("'", "").replace("’", "").split(NOT_WORD).filter { it.isNotEmpty() }

private fun List<String>.hasWord(word: String): Boolean =
    any { it == word || (word.length >= 5 && it.length >= 4 && editDistanceBounded(it, word, 1) <= 1) }

/**
 * Benar bila [track] memang lagu yang dimaksud [seed]: judulnya memuat seluruh kata judul dan artisnya sama.
 * Tanpa ini, lagu yang tidak ada di katalog diganti lagu lain yang kebetulan berbagi satu kata.
 */
internal fun matchesLyricSeed(track: Track, seed: LyricSeed): Boolean {
    val artistWords = words(track.artistName)
    if (words(seed.artist).none { it in artistWords }) return false
    val titleWords = words(track.title)
    // LRCLIB sering menulis "Artis - Judul"; Genius menaruh judul terjemahan di dalam kurung.
    val prefix = "${seed.artist} - "
    val seedTitle = if (seed.title.startsWith(prefix, ignoreCase = true)) seed.title.drop(prefix.length) else seed.title
    val translations = if (hasNonLatinScript(seedTitle)) BRACKETED.findAll(seedTitle).map { it.groupValues[1] } else emptySequence()
    val candidates = listOf(BRACKETED.replace(seedTitle, " ")) + translations
    return candidates.map(::words).any { it.isNotEmpty() && titleWords.containsAll(it) }
}

/** Benar bila [query] menyebut judul sekaligus artis [track], jadi bukan potongan lirik. */
internal fun namesTitleAndArtist(query: String, track: Track): Boolean {
    val titleWords = words(track.title)
    val artistWords = words(track.artistName)
    val queryWords = words(query)
    return queryWords.any { titleWords.hasWord(it) } &&
        queryWords.any { !titleWords.hasWord(it) && artistWords.hasWord(it) } &&
        queryWords.all { titleWords.hasWord(it) || artistWords.hasWord(it) }
}

/** Menyusun hasil katalog [base] dan hasil lirik [lyric] sesuai maksud [query]; tidak ada lagu yang dibuang. */
internal fun orderWithLyricMatches(
    query: String,
    base: List<Track>,
    lyric: List<Track>,
    pinLyric: Boolean,
): List<Track> {
    if (pinLyric) return lyric + base
    val best = base.firstOrNull() ?: return lyric
    if (namesTitleAndArtist(query, best)) return base + lyric
    if (SmartQueueFilter.normalizeTitle(best.title) != SmartQueueFilter.normalizeTitle(query)) {
        return listOf(best) + lyric + base.drop(1)
    }
    // Kueri sama persis dengan sebuah judul: hanya lagu lirik yang terkenal yang boleh menyela daftar judul itu.
    val (known, obscure) = lyric.partition { DeezerCatalogProvider.getTrackPopularityRank(it) >= WELL_KNOWN_TRACK_RANK }
    return listOf(best) + known + base.drop(1) + obscure
}
