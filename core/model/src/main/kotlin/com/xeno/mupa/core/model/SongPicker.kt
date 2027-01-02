package com.xeno.mupa.core.model

import kotlin.math.abs

/**
 * Memilih hasil pencarian yang memang lagu yang dicari, untuk lagu dari layanan lain yang hanya dikenal judul, artis, dan
 * panjangnya. Lebih longgar dari [SameSong], karena hasilnya sudah disaring oleh pencarian: salah ketik dan tulisan dalam
 * aksara lain diterima asal panjangnya cocok.
 *
 * Diukur pada 425 lagu tangga lagu delapan negara. Tanpa batas seperti ini, lagu yang tidak ada di katalog diam-diam
 * diganti versi karaoke, music box, atau lagu orang lain.
 */
object SongPicker {
    private const val LIKELY = 0.6

    /**
     * Null bila tidak ada yang meyakinkan. [searchedArtist]: nama artisnya ikut dicari, jadi mesin pencarinya sendiri yang
     * tahu bahwa 米津玄師 adalah Kenshi Yonezu. Pencarian judul saja juga menemukan lagu ulangan orang lain.
     */
    fun pick(wanted: Track, results: List<Track>, searchedArtist: Boolean): Track? {
        SongIndex(results).find(wanted)?.let { return it }
        val readings = SongIdentity.of(wanted)
        return results.associateWith { likeness(wanted, readings, it, searchedArtist) }
            .maxByOrNull { it.value }
            ?.takeIf { it.value >= 1 + LIKELY }
            ?.key
    }

    private fun likeness(wanted: Track, readings: List<SongIdentity>, result: Track, searchedArtist: Boolean): Double {
        val lengthKnown = wanted.durationMs > 0L && result.durationMs > 0L
        if (lengthKnown && abs(wanted.durationMs - result.durationMs) > SameSong.SAME_LENGTH_MS) return 0.0
        val best = readings.maxOf { x -> SongIdentity.of(result).maxOf { y -> likeness(x, y, searchedArtist) } }
        return if (lengthKnown || best == 2.0) best else 0.0
    }

    private fun likeness(x: SongIdentity, y: SongIdentity, searchedArtist: Boolean): Double {
        if (x.versions != y.versions) return 0.0
        val title = when {
            x.titles.any { it in y.titles } -> 1.0
            // Judulnya tidak bisa dibandingkan, jadi keterangan seperti "(DOME TOUR 2026)" jangan sampai lolos.
            isOtherScript(x.allWords, y.allWords) -> if (x.notes.containsAll(y.notes)) LIKELY else 0.0
            else -> sharedLetters(x.allWords, y.allWords)
        }
        val artist = when {
            x.artists.any { it in y.artists } -> 1.0
            isOtherScript(x.artistLine, y.artistLine) -> if (searchedArtist) 1.0 else 0.0
            else -> sharedLetters(x.artistLine, y.artistLine)
        }
        return title + artist
    }

    private fun isOtherScript(a: String, b: String): Boolean = a.all(::isLatin) != b.all(::isLatin)

    /** Bagian pasangan huruf yang sama, 0..1. */
    private fun sharedLetters(a: String, b: String): Double {
        if (a.length < 2 || b.length < 2) return 0.0
        val left = b.windowed(2).toMutableList()
        return 2.0 * a.windowed(2).count(left::remove) / (a.length + b.length - 2)
    }
}
