package com.xeno.mupa.ui.player

import androidx.compose.runtime.Immutable
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.TrackAudioFeatures
import kotlin.math.roundToInt

@Immutable
data class MupaSongDnaSnapshot(
    val bpm: Int,
    val isBpmEstimated: Boolean,
    val energyPercent: Int,
    val dynamicsPercent: Int,
    val tasteMatchPercent: Int,
    val vibeLabel: String,
    val vibeSubtitle: String,
    val codecLabel: String,
    val bitrateLabel: String,
    val sampleRateLabel: String,
    val replayGainLabel: String,
    val transportLabel: String,
)

/**
 * Kalkulator DNA Lagu 100% Pure Kotlin (v5.6.0):
 * Menggabungkan telemetri akustik live (`TrackAudioFeatures` + `MupaMediaSessionBridge`),
 * ReplayGain 2.0, transport QUIC/Offline, dan kecocokan dengan `TasteProfileSnapshot` pengguna.
 */
object MupaSongDnaCalculator {

    fun compute(
        track: Track,
        stats: ListeningStatsSnapshot,
        isDownloadedOffline: Boolean = false,
        featuresOverride: TrackAudioFeatures? = null,
        audioStatsOverride: MupaMediaSessionBridge.StreamAudioStats? = null,
        replayGainLabelOverride: String? = null,
        transportLabelOverride: String? = null,
    ): MupaSongDnaSnapshot {
        val features = featuresOverride ?: MupaCrossfadeConfig.getTrackFeatures(track.id)
        val audioStats = audioStatsOverride ?: MupaMediaSessionBridge.latestAudioStats
        val rgLabel = replayGainLabelOverride ?: MupaMediaSessionBridge.latestReplayGainLabel

        val realBpm = features?.bpm?.takeIf { it in 55f..210f }?.roundToInt()
        val estimatedBpm = estimateBpm(track)
        val bpm = realBpm ?: estimatedBpm

        val energy = ((features?.energy ?: estimateEnergy(track, bpm)).coerceIn(0.12f, 0.98f) * 100f).roundToInt()
        val loudnessDb = features?.loudnessDb ?: -9.5f
        // Dinamika tinggi saat loudnessDb tidak terlalu terkompresi (-14 dB = 90%, -5 dB = 42%)
        val dynamics = (((-loudnessDb - 3.5f) / 11.5f).coerceIn(0.28f, 0.96f) * 100f).roundToInt()

        val tasteMatch = computeTasteMatchPercent(track, stats)
        val (vibeLabel, vibeSubtitle) = classifyVibe(bpm = bpm, energyPercent = energy, title = track.title)

        val codecLabel = when {
            audioStats.mimeType.contains("flac", true) -> "FLAC Lossless"
            audioStats.mimeType.contains("opus", true) || audioStats.codecs.contains("opus", true) -> "Opus"
            audioStats.mimeType.contains("mp4a", true) || audioStats.mimeType.contains("aac", true) || audioStats.codecs.contains("mp4a", true) -> "AAC"
            audioStats.mimeType.contains("mpeg", true) -> "MP3"
            track.sourceType == AudioSourceType.LOCAL -> mupaText(id = "Audio Lokal", en = "Local Audio", zh = "本地音频")
            else -> "Opus / AAC"
        }
        val bitrateLabel = if (audioStats.bitrateBps > 10_000) {
            "${audioStats.bitrateBps / 1000} kbps"
        } else if (track.sourceType == AudioSourceType.LOCAL) {
            mupaText(id = "Lokal", en = "Local", zh = "本地")
        } else {
            mupaText(id = "Adaptif", en = "Adaptive", zh = "自适应")
        }
        val sampleRateLabel = if (audioStats.sampleRateHz > 0) {
            String.format(java.util.Locale.US, "%.1f kHz", audioStats.sampleRateHz / 1000f)
        } else {
            "48.0 kHz"
        }
        val transportLabel = transportLabelOverride ?: when {
            track.sourceType == AudioSourceType.LOCAL -> mupaText(
                id = "Penyimpanan Lokal",
                en = "Local Storage",
                zh = "本地存储",
            )
            isDownloadedOffline -> mupaText(
                id = "Offline Tersimpan (0 ms)",
                en = "Saved Offline (0 ms)",
                zh = "已离线缓存 (0 ms)",
            )
            else -> MupaMediaSessionBridge.streamingTransportLabel
        }

        return MupaSongDnaSnapshot(
            bpm = bpm,
            isBpmEstimated = realBpm == null,
            energyPercent = energy,
            dynamicsPercent = dynamics,
            tasteMatchPercent = tasteMatch,
            vibeLabel = vibeLabel,
            vibeSubtitle = vibeSubtitle,
            codecLabel = codecLabel,
            bitrateLabel = bitrateLabel,
            sampleRateLabel = sampleRateLabel,
            replayGainLabel = rgLabel,
            transportLabel = transportLabel,
        )
    }

    internal fun classifyVibe(bpm: Int, energyPercent: Int, title: String): Pair<String, String> {
        val lower = title.lowercase()
        return when {
            lower.contains("acoustic") || lower.contains("unplugged") || lower.contains("piano") ->
                "Acoustic Warm" to mupaText(
                    id = "Intim, organik, & jernih",
                    en = "Intimate, organic & clear",
                    zh = "细腻、自然且通透",
                )
            bpm >= 124 && energyPercent >= 72 ->
                "High Energy" to mupaText(
                    id = "Ritme cepat & dorongan bass kuat",
                    en = "Fast rhythm & punchy bass",
                    zh = "节奏明快，低音澎湃",
                )
            energyPercent >= 68 ->
                "Euphoric" to mupaText(
                    id = "Terang, megah, & penuh energi",
                    en = "Bright, grand & energetic",
                    zh = "明亮开阔，充满活力",
                )
            bpm <= 92 && energyPercent <= 48 ->
                "Midnight Chill" to mupaText(
                    id = "Tenang, lembut, & cocok larut malam",
                    en = "Calm, soft & late-night ready",
                    zh = "轻柔舒缓，适合深夜",
                )
            else ->
                "Smooth Groove" to mupaText(
                    id = "Seimbang & nyaman diputar berulang",
                    en = "Balanced & easy to replay",
                    zh = "均衡耐听，适合循环",
                )
        }
    }

    internal fun computeTasteMatchPercent(track: Track, stats: ListeningStatsSnapshot): Int {
        val taste = stats.tasteProfile
        var score = 62
        val normArtist = track.artistName.trim().lowercase()
        val normTitle = track.title.trim().lowercase()

        if (taste.recencyTopArtistNames.any { it.equals(normArtist, ignoreCase = true) || normArtist.contains(it, ignoreCase = true) }) {
            score += 24
        } else if (stats.topArtists.any { it.artistName.equals(normArtist, ignoreCase = true) }) {
            score += 18
        }

        if (stats.recentlyPlayed.any { it.id == track.id || it.title.equals(normTitle, ignoreCase = true) }) {
            score += 12
        }

        if (taste.skippedTrackIds.contains(track.id) || taste.avoidArtistNamesLower.contains(normArtist)) {
            score -= 22
        }

        val topGenreTag = taste.topGenres.firstOrNull()?.scene?.tag?.lowercase().orEmpty()
        if (topGenreTag.isNotEmpty() && (normTitle.contains(topGenreTag) || normArtist.contains(topGenreTag))) {
            score += 6
        }

        return score.coerceIn(35, 99)
    }

    private fun estimateBpm(track: Track): Int {
        val lower = track.title.lowercase()
        return when {
            lower.contains("slowed") || lower.contains("ballad") || lower.contains("lullaby") -> 76
            lower.contains("acoustic") || lower.contains("piano") -> 84
            lower.contains("remix") || lower.contains("phonk") || lower.contains("club") -> 132
            else -> {
                val hash = (track.id.hashCode() and 0x7fffffff)
                92 + (hash % 36)
            }
        }
    }

    private fun estimateEnergy(track: Track, bpm: Int): Float {
        val bpmFactor = ((bpm - 70f) / 70f).coerceIn(0f, 1f)
        val lower = track.title.lowercase()
        val boost = when {
            lower.contains("acoustic") || lower.contains("slowed") -> -0.22f
            lower.contains("remix") || lower.contains("rock") || lower.contains("phonk") -> 0.18f
            else -> 0f
        }
        return (0.34f + bpmFactor * 0.44f + boost).coerceIn(0.18f, 0.94f)
    }
}
