package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.InternalFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import kotlin.math.ln
import kotlin.math.pow

/**
 * Parser ReplayGain 2.0 & Opus R128 100% Pure Kotlin (v5.5.0 — diadopsi dari Gramophone):
 * - Mendukung ID3 `TXXX` (`REPLAYGAIN_TRACK_GAIN/PEAK`, `REPLAYGAIN_ALBUM_GAIN/PEAK`, `REPLAYGAIN_REFERENCE_LOUDNESS`).
 * - Mendukung VorbisComment (`REPLAYGAIN_*` + Opus `R128_TRACK_GAIN`/`R128_ALBUM_GAIN` dengan penyesuaian `+5 dB` dari -23 ke -18 LUFS).
 * - Mendukung Apple `iTunNORM` SoundCheck & MP4 `InternalFrame`.
 * - Auto Album vs Track mode: pilih Album Gain bila lagu tetangga di antrean berasal dari album sama.
 * - Peak-safe clamp (`min(gain, 1 / peak)`) agar tidak pernah clipping tanpa butuh C++ NDK!
 */
@OptIn(UnstableApi::class)
object MupaReplayGainParser {

    data class ReplayGainTags(
        val trackGainDb: Float? = null,
        val trackPeak: Float? = null,
        val albumGainDb: Float? = null,
        val albumPeak: Float? = null,
        val referenceLoudnessLufs: Float? = null,
    ) {
        val isEmpty: Boolean
            get() = trackGainDb == null && albumGainDb == null
    }

    fun parseFromFormat(format: Format?): ReplayGainTags {
        val metadata = format?.metadata ?: return ReplayGainTags()
        return parseFromMetadata(metadata)
    }

    fun parseFromMetadata(metadata: Metadata): ReplayGainTags {
        val rawMap = LinkedHashMap<String, String>()
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is VorbisComment -> {
                    rawMap[entry.key.uppercase()] = entry.value.trim()
                }
                is TextInformationFrame -> {
                    val desc = entry.description?.uppercase()?.takeIf { it.isNotBlank() }
                    val valStr = entry.values.firstOrNull()?.trim().orEmpty()
                    if (desc != null && valStr.isNotEmpty()) {
                        rawMap[desc] = valStr
                    }
                }
                is InternalFrame -> {
                    val desc = entry.description.uppercase()
                    val text = entry.text.trim()
                    if (desc.isNotEmpty() && text.isNotEmpty()) {
                        rawMap[desc] = text
                    }
                }
            }
        }
        return parseFromKeyValueMap(rawMap)
    }

    fun parseFromKeyValueMap(rawMap: Map<String, String>): ReplayGainTags {
        if (rawMap.isEmpty()) return ReplayGainTags()
        val upper = rawMap.entries.associate { it.key.uppercase() to it.value.trim() }

        var trackGain = parseGainDb(upper["REPLAYGAIN_TRACK_GAIN"])
        var albumGain = parseGainDb(upper["REPLAYGAIN_ALBUM_GAIN"])
        val trackPeak = parsePeak(upper["REPLAYGAIN_TRACK_PEAK"])
        val albumPeak = parsePeak(upper["REPLAYGAIN_ALBUM_PEAK"])
        val refLufs = parseGainDb(upper["REPLAYGAIN_REFERENCE_LOUDNESS"])

        // Opus R128 tags (Q7.8 fixed-point dB referenced to -23 LUFS -> +5 dB aligns to RG2 -18 LUFS)
        if (trackGain == null) {
            upper["R128_TRACK_GAIN"]?.toIntOrNull()?.let { q78 ->
                trackGain = (q78 / 256f) + 5f
            }
        }
        if (albumGain == null) {
            upper["R128_ALBUM_GAIN"]?.toIntOrNull()?.let { q78 ->
                albumGain = (q78 / 256f) + 5f
            }
        }

        // Apple iTunNORM SoundCheck fallback
        if (trackGain == null) {
            upper["ITUNNORM"]?.let { norm ->
                trackGain = parseItunNormDb(norm)
            }
        }

        val refOffset = if (refLufs != null && refLufs in -30f..-5f) (-18f - refLufs) else 0f
        return ReplayGainTags(
            trackGainDb = trackGain?.plus(refOffset),
            trackPeak = trackPeak,
            albumGainDb = albumGain?.plus(refOffset),
            albumPeak = albumPeak,
            referenceLoudnessLufs = refLufs,
        )
    }

    /**
     * Hitung pengali gain linear yang aman terhadap clipping:
     * - Jika `preferAlbumMode == true` dan `albumGainDb != null`, pakai Album Gain & Album Peak.
     * - Batasi gain maksimum di `+6 dB` dan minimum `-15 dB` serta hormati `1f / peak` agar 0 clipping.
     */
    fun calculateSafeLinearGain(
        tags: ReplayGainTags,
        preferAlbumMode: Boolean,
        preampDb: Float = 0f,
    ): Float {
        if (tags.isEmpty) return 1f
        val useAlbum = preferAlbumMode && tags.albumGainDb != null
        val gainDb = ((if (useAlbum) tags.albumGainDb else tags.trackGainDb) ?: return 1f) + preampDb
        val clampedDb = gainDb.coerceIn(-15f, 6f)
        var linear = 10.0.pow(clampedDb.toDouble() / 20.0).toFloat()
        val peak = (if (useAlbum) tags.albumPeak else tags.trackPeak)
        if (peak != null && peak > 0.01f) {
            val maxSafeGain = (0.98f / peak).coerceAtLeast(0.1f)
            if (linear > maxSafeGain) linear = maxSafeGain
        }
        return linear.coerceIn(0.18f, 1.995f)
    }

    private fun parseGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.replace("dB", "", ignoreCase = true)
            .replace("LUFS", "", ignoreCase = true)
            .replace(',', '.')
            .trim()
        return cleaned.toFloatOrNull()
    }

    private fun parsePeak(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val v = raw.replace(',', '.').trim().toFloatOrNull() ?: return null
        return v.takeIf { it > 0f && it <= 4f }
    }

    /** Parsing standar Apple SoundCheck `iTunNORM` (ambil nilai lebih besar dari 2 kanal pertama). */
    private fun parseItunNormDb(raw: String): Float? {
        val tokens = raw.trim().split(Regex("""\s+"""))
        if (tokens.size < 2) return null
        val left = tokens[0].toLongOrNull(16) ?: return null
        val right = tokens[1].toLongOrNull(16) ?: return null
        val best = maxOf(left, right)
        if (best <= 0L) return null
        // Formula standar Apple SoundCheck: dB = -10 * log10(val / 1000.0)
        val db = -10.0 * (ln(best.toDouble() / 1000.0) / ln(10.0))
        return db.toFloat().takeIf { it.isFinite() }
    }
}
