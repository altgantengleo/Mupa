package com.xeno.mupa.ui.player

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import kotlin.math.abs

/**
 * Mesin Antrean Pintar 100% Offline (v5.7.0):
 * - Memilih & menyusun lagu lanjutan HANYA dari kolam yang benar-benar siap putar offline
 *   (lagu Folder Lokal + lagu Unduhan), bebas lagu awan yang belum diunduh.
 * - Skor berbasis kesamaan Artis/Kolaborator, Album/Folder, kedekatan BPM, Favorit,
 *   penalti lagu baru diputar & sering di-skip, plus anti-monopoli artis berturut-turut.
 */
object OfflineSmartQueueEngine {

    fun isPlayableOffline(track: Track, downloadedIds: Set<String>): Boolean {
        return track.sourceType == AudioSourceType.LOCAL || track.id in downloadedIds
    }

    fun filterPlayableOffline(tracks: List<Track>, downloadedIds: Set<String>): List<Track> {
        if (tracks.isEmpty()) return emptyList()
        return tracks.filter { isPlayableOffline(it, downloadedIds) }
    }

    fun pickSmartOfflineTracks(
        seed: Track,
        offlinePool: List<Track>,
        existingQueue: List<Track>,
        recentTrackIds: Set<String> = emptySet(),
        skippedTrackIds: Set<String> = emptySet(),
        favoriteTrackIds: Set<String> = emptySet(),
        trackBpms: Map<String, Float> = emptyMap(),
        limit: Int = 6,
    ): List<Track> {
        if (offlinePool.isEmpty() || limit <= 0) return emptyList()

        val existingIds = HashSet<String>(existingQueue.size + 1).apply {
            add(seed.id)
            existingQueue.forEach { add(it.id) }
        }
        val existingFingerprints = HashSet<String>(existingQueue.size + 1).apply {
            add(trackFingerprint(seed))
            existingQueue.forEach { add(trackFingerprint(it)) }
        }

        val seedPrimaryArtist = normalizeKey(primaryArtist(seed.artistName))
        val seedArtistTokens = artistTokens(seed.artistName)
        val seedAlbum = normalizeKey(seed.albumTitle.orEmpty())
        val seedBpm = trackBpms[seed.id]

        val seenCandidates = HashSet<String>()
        val scored = ArrayList<Pair<Track, Double>>(offlinePool.size)

        for (candidate in offlinePool) {
            if (candidate.id in existingIds) continue
            val fp = trackFingerprint(candidate)
            if (fp in existingFingerprints || !seenCandidates.add(fp)) continue

            var score = 1.0
            val candPrimaryArtist = normalizeKey(primaryArtist(candidate.artistName))
            val candArtistTokens = artistTokens(candidate.artistName)
            val candAlbum = normalizeKey(candidate.albumTitle.orEmpty())

            if (seedPrimaryArtist.isNotEmpty() && candPrimaryArtist == seedPrimaryArtist) {
                score += 3.4
            } else if (seedArtistTokens.isNotEmpty() && candArtistTokens.any { it in seedArtistTokens }) {
                score += 2.1
            }

            if (seedAlbum.isNotEmpty() && candAlbum == seedAlbum) {
                score += 2.4
            }

            val candBpm = trackBpms[candidate.id]
            if (seedBpm != null && candBpm != null) {
                val diff = abs(seedBpm - candBpm)
                score += when {
                    diff <= 10f -> 2.0
                    diff <= 22f -> 1.0
                    diff > 45f -> -0.6
                    else -> 0.0
                }
            }

            if (candidate.isFavorite || candidate.id in favoriteTrackIds) {
                score += 1.6
            }
            if (candidate.playCount > 0) {
                score += (candidate.playCount.coerceAtMost(12) * 0.12)
            }
            if (candidate.id in recentTrackIds) {
                score -= 3.0
            }
            if (candidate.id in skippedTrackIds) {
                score -= 5.0
            }

            scored.add(candidate to score)
        }

        if (scored.isEmpty()) return emptyList()
        scored.sortByDescending { it.second }

        // Interleave agar variatif: maksimal 1 artis sama berturut-turut bila ada kandidat lain
        val remaining = scored.map { it.first }.toMutableList()
        val ordered = ArrayList<Track>(minOf(limit, remaining.size))
        var lastArtist = seedPrimaryArtist

        while (ordered.size < limit && remaining.isNotEmpty()) {
            val pickIdx = remaining.indexOfFirst { cand ->
                val a = normalizeKey(primaryArtist(cand.artistName))
                a.isEmpty() || a != lastArtist
            }.takeIf { it >= 0 } ?: 0
            val picked = remaining.removeAt(pickIdx)
            ordered.add(picked)
            lastArtist = normalizeKey(primaryArtist(picked.artistName))
        }
        return ordered
    }

    private fun primaryArtist(raw: String): String {
        return raw.split(",", "&", "feat.", "ft.", "featuring", " x ", " X ", "·", "/")
            .firstOrNull()
            .orEmpty()
    }

    private fun artistTokens(raw: String): Set<String> {
        return raw.split(",", "&", "feat.", "ft.", "featuring", " x ", " X ", "·", "/")
            .map { normalizeKey(it) }
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun trackFingerprint(track: Track): String {
        return "${normalizeKey(track.title)}|${normalizeKey(primaryArtist(track.artistName))}"
    }

    private fun normalizeKey(raw: String): String {
        return raw.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
