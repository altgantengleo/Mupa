package com.xeno.mupa.data.streaming

import com.xeno.mupa.core.model.SmartQueueFilter
import com.xeno.mupa.core.model.Track
import kotlin.math.exp

/**
 * Mupa v4.1.0 — Mesin Racikan Beranda On-Device (terinspirasi Mochy HomeRecommender + Taste Graph):
 * - Exponential Recency Decay (`exp(-ageDays / 14.0)`): lagu & artis minggu ini berbobot jauh lebih kuat.
 * - Skip & Artist Avoidance: membuang lagu yang cepat di-skip dan artis yang sering di-skip (>= 3x).
 * - Freshness & Diversity Mix: menjaga rasio ~70% lagu baru + ~30% lagu akrab & batas maksimal lagu per artis.
 */
object MupaHomeTasteEngine {

    /**
     * Bobot peluruhan waktu (half-life ~10 hari):
     * - Hari ini (0d) -> 1.0
     * - 14 hari lalu  -> ~0.37
     * - 45 hari lalu  -> ~0.04
     * Ditambah faktor durasi dengar aktual (skip < 15 dtk hampir 0, dengar penuh >= 90 dtk mendapat bonus 1.25x).
     */
    fun computeRecencyWeight(ageDays: Double, listenedSeconds: Int): Double {
        if (ageDays > 90.0) return 0.0
        val decay = exp(-ageDays.coerceAtLeast(0.0) / 14.0)
        val engagement = when {
            listenedSeconds <= 0 -> 0.55
            listenedSeconds < 15 -> 0.15
            listenedSeconds < 45 -> 0.65
            listenedSeconds >= 120 -> 1.25
            else -> 1.0
        }
        return decay * engagement
    }

    /**
     * Meracik satu rak Home yang bersih, beragam, dan personal:
     * - Buang lagu dalam `skippedTrackIds` & artis dalam `avoidArtistNamesLower` & `excludedArtistsLower`.
     * - Dedup berdasarkan kunci kanonis `SmartQueueFilter.canonicalTrackKey`.
     * - Batasi maksimal `maxPerArtist` lagu per artis (1 untuk "Mirip Artis", 2 untuk "Karena Kamu Suka").
     * - Jaga keseimbangan ~70% lagu segar (belum ada di `heardTrackKeys`) dan ~30% lagu akrab bila tersedia.
     */
    fun curateShelf(
        candidates: List<Track>,
        skippedTrackIds: Set<String> = emptySet(),
        avoidArtistNamesLower: Set<String> = emptySet(),
        heardTrackKeys: Set<String> = emptySet(),
        excludedArtistsLower: Set<String> = emptySet(),
        maxPerArtist: Int = 2,
        limit: Int = 10,
        freshRatio: Float = 0.70f,
    ): List<Track> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        val seenKeys = HashSet<String>()
        val clean = ArrayList<Track>(candidates.size)

        for (track in candidates) {
            if (track.title.isBlank()) continue
            if (track.id in skippedTrackIds) continue
            if (SmartQueueFilter.isAlternateVersionTitle(track.title)) continue
            val primaryArtist = SmartQueueFilter.extractPrimaryArtist(track.artistName)
            if (primaryArtist.isNotEmpty() && (primaryArtist in avoidArtistNamesLower || primaryArtist in excludedArtistsLower)) {
                continue
            }
            val key = SmartQueueFilter.canonicalTrackKey(track, preserveOfficialVariants = false)
            if (!seenKeys.add(key)) continue
            clean.add(track)
        }

        if (clean.isEmpty()) return emptyList()

        val fresh = ArrayList<Track>()
        val familiar = ArrayList<Track>()
        for (t in clean) {
            val key = SmartQueueFilter.canonicalTrackKey(t, preserveOfficialVariants = false)
            if (key in heardTrackKeys) familiar.add(t) else fresh.add(t)
        }

        val targetFresh = (limit * freshRatio).toInt().coerceIn(1, limit)
        val out = ArrayList<Track>(limit)
        val artistCounts = HashMap<String, Int>()

        fun tryAdd(track: Track): Boolean {
            val artistKey = SmartQueueFilter.extractPrimaryArtist(track.artistName).ifEmpty { track.artistName.lowercase() }
            val count = artistCounts[artistKey] ?: 0
            if (count >= maxPerArtist) return false
            artistCounts[artistKey] = count + 1
            out.add(track)
            return true
        }

        // 1. Ambil hingga targetFresh lagu baru dulu
        for (t in fresh) {
            if (out.size >= targetFresh) break
            tryAdd(t)
        }
        // 2. Isi porsi akrab agar rak tetap terasa klik
        for (t in familiar) {
            if (out.size >= limit) break
            tryAdd(t)
        }
        // 3. Jika masih kurang dari limit, penuhi dari sisa lagu baru lalu akrab
        if (out.size < limit) {
            val usedIds = out.mapTo(HashSet()) { it.id }
            for (t in fresh) {
                if (out.size >= limit) break
                if (t.id !in usedIds) tryAdd(t)
            }
            for (t in familiar) {
                if (out.size >= limit) break
                if (t.id !in usedIds) tryAdd(t)
            }
        }
        return out
    }
}
