package com.xeno.mupa.data.lyrics

import android.content.Context
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.playback.MupaAudioEnergyBridge
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Mesin LyricsAutoSync 100% Pure Kotlin (v4.7.0):
 * - Membandingkan selubung energi pita vokal PCM (300 Hz – 3.4 kHz) terhadap jadwal aktif baris lirik
 *   menggunakan cross-correlation bertahap (-4.0 s .. +4.0 s, langkah 100 ms) dengan prior penstabil.
 * - Menyimpan offset sinkronisasi per-track di SharedPreferences (LRU maks 500 lagu).
 */
object MupaLyricsAutoSyncEngine {

    data class AutoSyncResult(
        val offsetMs: Long,
        val changed: Boolean,
        val confidence: Float,
        val statusMessage: String,
    )

    fun estimateOptimalOffset(
        samples: List<MupaAudioEnergyBridge.TrackEnergySample>,
        lines: List<LyricsLine>,
        currentOffsetMs: Long = 0L,
        searchRangeMs: Long = 4_000L,
        stepMs: Long = 100L,
    ): AutoSyncResult {
        val lyricIntervals = buildLyricIntervals(lines)
        if (lyricIntervals.isEmpty()) {
            return AutoSyncResult(currentOffsetMs, false, 0f, "Lirik belum tersinkron")
        }
        if (samples.size < 36) {
            return AutoSyncResult(currentOffsetMs, false, 0f, "Putar 3 dtk lagi lalu ketuk Auto")
        }

        val spanMs = (samples.last().trackPositionMs - samples.first().trackPositionMs).coerceAtLeast(0L)
        if (spanMs < 2_200L) {
            return AutoSyncResult(currentOffsetMs, false, 0f, "Putar 3 dtk lagi lalu ketuk Auto")
        }

        val mean = samples.sumOf { it.vocalRms.toDouble() } / samples.size
        val variance = samples.sumOf { s ->
            val d = s.vocalRms - mean
            d * d
        } / samples.size
        val std = sqrt(variance).coerceAtLeast(1e-5)

        // Normalisasi aktivitas vokal ke rentang [-1, +1] agar instrumental tenang memberi skor negatif
        val normalizedVocal = FloatArray(samples.size) { idx ->
            val z = ((samples[idx].vocalRms - mean) / std).toFloat()
            z.coerceIn(-2.0f, 2.5f)
        }

        fun evaluate(offsetCandidateMs: Long): Float {
            var score = 0f
            var activeCount = 0
            for (i in samples.indices) {
                val effectivePos = samples[i].trackPositionMs + offsetCandidateMs
                val inLyric = isInsideAnyInterval(effectivePos, lyricIntervals)
                if (inLyric) {
                    score += normalizedVocal[i]
                    activeCount++
                } else {
                    score -= normalizedVocal[i] * 0.55f
                }
            }
            if (activeCount == 0 || activeCount == samples.size) return -999f
            val avg = score / samples.size
            // Prior Gaussian halus agar jika skor hampir sama, tidak menggeser lirik yang sudah pas
            val shiftSec = abs(offsetCandidateMs - currentOffsetMs) / 1000.0
            val priorBonus = (0.04 * exp(-(shiftSec * shiftSec) / 4.5)).toFloat()
            return avg + priorBonus
        }

        val baselineScore = evaluate(currentOffsetMs)
        var bestOffset = currentOffsetMs
        var bestScore = baselineScore

        val minOff = (currentOffsetMs - searchRangeMs).coerceAtLeast(-12_000L)
        val maxOff = (currentOffsetMs + searchRangeMs).coerceAtMost(12_000L)
        var candidate = minOff
        while (candidate <= maxOff) {
            val s = evaluate(candidate)
            if (s > bestScore) {
                bestScore = s
                bestOffset = candidate
            }
            candidate += stepMs
        }

        val gain = (bestScore - baselineScore).coerceAtLeast(0f)
        val snapped = ((bestOffset / 50.0).roundToLong() * 50L).coerceIn(-15_000L, 15_000L)
        if (gain < 0.09f || abs(snapped - currentOffsetMs) < 100L) {
            return AutoSyncResult(
                offsetMs = currentOffsetMs,
                changed = false,
                confidence = if (baselineScore > 0f) baselineScore.coerceIn(0f, 1f) else 0f,
                statusMessage = "Sudah pas",
            )
        }

        val formatted = String.format(java.util.Locale.US, "%+.2fs", snapped / 1000f)
        return AutoSyncResult(
            offsetMs = snapped,
            changed = true,
            confidence = gain.coerceIn(0f, 1f),
            statusMessage = "Auto $formatted",
        )
    }

    private data class LyricInterval(val startMs: Long, val endMs: Long)

    private fun buildLyricIntervals(lines: List<LyricsLine>): List<LyricInterval> {
        if (lines.isEmpty()) return emptyList()
        val raw = ArrayList<LyricInterval>(lines.size)
        for (i in lines.indices) {
            val line = lines[i]
            val text = line.text.trim()
            if (text.isBlank() || text == "♪" || text == "...") continue
            val start = line.timestampMs
            val nextStart = lines.getOrNull(i + 1)?.timestampMs
            val rawEnd = line.endTimestampMs
                ?: if (nextStart != null && nextStart > start) minOf(nextStart - 80L, start + 5_500L) else start + 3_500L
            val end = rawEnd.coerceAtLeast(start + 450L)
            raw.add(LyricInterval(start, end))
        }
        if (raw.size <= 1) return raw
        // Urutkan & gabungkan interval yang tumpang tindih (duet / vokal latar) agar binary search selalu eksak
        raw.sortBy { it.startMs }
        val merged = ArrayList<LyricInterval>(raw.size)
        var cur = raw[0]
        for (i in 1 until raw.size) {
            val next = raw[i]
            if (next.startMs <= cur.endMs) {
                cur = LyricInterval(cur.startMs, maxOf(cur.endMs, next.endMs))
            } else {
                merged.add(cur)
                cur = next
            }
        }
        merged.add(cur)
        return merged
    }

    private fun isInsideAnyInterval(posMs: Long, intervals: List<LyricInterval>): Boolean {
        var lo = 0
        var hi = intervals.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val iv = intervals[mid]
            when {
                posMs < iv.startMs -> hi = mid - 1
                posMs > iv.endMs -> lo = mid + 1
                else -> return true
            }
        }
        return false
    }
}

/**
 * Penyimpanan ringan offset lirik per-lagu (SharedPreferences, maks 500 lagu).
 */
object MupaLyricsOffsetStore {
    private const val PREFS_NAME = "mupa_lyrics_offsets_v1"
    private const val MAX_ENTRIES = 500

    fun load(context: Context, trackId: String): Long {
        if (trackId.isBlank()) return 0L
        return context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong(trackId, 0L)
            .coerceIn(-15_000L, 15_000L)
    }

    fun save(context: Context, trackId: String, offsetMs: Long) {
        if (trackId.isBlank()) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val clamped = offsetMs.coerceIn(-15_000L, 15_000L)
        val editor = prefs.edit()
        if (clamped == 0L) {
            editor.remove(trackId)
        } else {
            val all = prefs.all
            if (all.size >= MAX_ENTRIES && !all.containsKey(trackId)) {
                all.keys.take(50).forEach { editor.remove(it) }
            }
            editor.putLong(trackId, clamped)
        }
        editor.apply()
    }
}
