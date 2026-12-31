package com.xeno.mupa.data.stats

import com.xeno.mupa.core.model.MusicScene

/** Perhitungan yang dipakai bersama oleh statistik sepanjang waktu dan statistik satu tahun. */

internal fun explorationScoreOf(uniqueTracks: Int, plays: Int): Int =
    if (plays == 0) 50 else ((uniqueTracks.toFloat() / plays.toFloat()) * 100f).toInt().coerceIn(12, 99)

internal fun loyaltyScoreOf(topArtistPlays: Int?, plays: Int, explorationScore: Int): Int {
    val share = if (plays > 0 && topArtistPlays != null) topArtistPlays.toFloat() / plays.toFloat() else 0.35f
    return ((share * 140f) + (100 - explorationScore) * 0.45f).toInt().coerceIn(18, 99)
}

/** Bobot genre: durasi dengar nyata + bonus tuntas (>= 90 dtk), penalti jika cepat di-skip (< 15 dtk). */
internal fun genreWeight(durationSec: Int): Float = when {
    durationSec >= 90 -> 2.4f + (durationSec / 90f).coerceAtMost(4.0f)
    durationSec >= 25 -> 1.2f
    durationSec in 1..14 -> 0.25f
    else -> 0.8f
}

internal class GenreMix private constructor(val topGenres: List<GenreAffinity>, val energy: Int, val valence: Int) {
    companion object {
        fun of(scores: Map<MusicScene, Float>): GenreMix {
            val total = scores.values.sum().coerceAtLeast(0.01f)
            val top = scores.entries.sortedByDescending { it.value }.take(5).map { (scene, score) ->
                GenreAffinity(scene = scene, percentage = ((score / total) * 100f).toInt().coerceIn(1, 100), score = score)
            }
            if (top.isEmpty()) return GenreMix(top, energy = 62, valence = 54)
            val topTotal = top.sumOf { it.score.toDouble() }.coerceAtLeast(0.01)
            fun average(weight: (MusicScene) -> Int) = (top.sumOf { (weight(it.scene) * it.score).toDouble() } / topTotal).toInt().coerceIn(10, 99)
            return GenreMix(top, energy = average { it.energyWeight }, valence = average { it.valenceWeight })
        }
    }
}

internal data class ListenerPersona(val title: String, val tagline: String, val auraArgb: List<Long>)

/** Mesin Persona Musik Mupa Wrapped 3.3 berbasis kebiasaan nyata pengguna. */
internal fun personaOf(isEmpty: Boolean, peakHour: Int, loyaltyScore: Int, explorationScore: Int): ListenerPersona = when {
    isEmpty -> ListenerPersona(
        "Penjelajah Baru",
        "Putar beberapa lagu favoritmu untuk membangunkan aura Mupa Wrapped.",
        listOf(0xFFFF5A3C, 0xFFFFB067, 0xFF7C3AED),
    )
    peakHour >= 22 || peakHour <= 4 -> ListenerPersona(
        "Penjaga Tengah Malam",
        "Saat dunia mulai sunyi, telingamu justru paling hidup bersama musik.",
        listOf(0xFF7C3AED, 0xFF38BDF8, 0xFFF43F5E),
    )
    loyaltyScore >= 72 -> ListenerPersona(
        "Loyalis Garis Keras",
        "Sekali jatuh cinta pada satu artis atau lagu, kamu sanggup mengulangnya tanpa bosan.",
        listOf(0xFFFF5A3C, 0xFFEC4899, 0xFFF59E0B),
    )
    explorationScore >= 72 -> ListenerPersona(
        "Kolektor Eksploratif",
        "Selalu haus warna baru—daftar putarmu penuh kejutan dari lintas artis.",
        listOf(0xFF10B981, 0xFF06B6D4, 0xFF6366F1),
    )
    peakHour in 5..10 -> ListenerPersona(
        "Penggerak Fajar",
        "Ritme pagimu selalu dimulai dengan energi positif dan alunan jernih.",
        listOf(0xFFF59E0B, 0xFFFF5A3C, 0xFF38BDF8),
    )
    else -> ListenerPersona(
        "Kurator Senja",
        "Penikmat suasana sore hingga malam dengan selera kurasi yang seimbang dan hangat.",
        listOf(0xFFFF6B4A, 0xFFA855F7, 0xFF3B82F6),
    )
}
