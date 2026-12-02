package com.xeno.mupa.shared

import androidx.compose.ui.graphics.Color
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.StateFlow

enum class SharedTab(val label: String) {
    HOME("Beranda"),
    SEARCH("Cari"),
    LIBRARY("Pustaka"),
    ACCOUNT("Akun"),
}

enum class SharedThemePreset(
    val displayName: String,
    val description: String,
    val primary: Color,
    val secondary: Color,
    val background: Color,
    val surface1: Color,
    val surface2: Color,
    val surface3: Color,
    val previewStart: Color,
    val previewMid: Color,
    val previewEnd: Color,
) {
    FROSTED(
        displayName = "Frosted",
        description = "Nuansa salju sejuk, slate & kaca buram",
        primary = Color(0xFF8CD3FF),
        secondary = Color(0xFFD8F0FF),
        background = Color(0xFF10151D),
        surface1 = Color(0xFF171E29),
        surface2 = Color(0xFF1F2836),
        surface3 = Color(0xFF283344),
        previewStart = Color(0xFF18263A),
        previewMid = Color(0xFF283E5C),
        previewEnd = Color(0xFF131B29),
    ),
    LIQUID(
        displayName = "Liquid",
        description = "Estetika obsidian & kilau kristal jernih",
        primary = Color(0xFFEDF3FA),
        secondary = Color(0xFF8ED8FF),
        background = Color(0xFF0B0D12),
        surface1 = Color(0xFF13161D),
        surface2 = Color(0xFF1A1E27),
        surface3 = Color(0xFF232834),
        previewStart = Color(0xFF212838),
        previewMid = Color(0xFF141822),
        previewEnd = Color(0xFF1E2D3D),
    ),
    AMBER(
        displayName = "Amber",
        description = "Warna utama Mupa — koral khas & arang hangat",
        primary = Color(0xFFFF5A3C),
        secondary = Color(0xFFFFB067),
        background = Color(0xFF16161A),
        surface1 = Color(0xFF1D1D22),
        surface2 = Color(0xFF25252B),
        surface3 = Color(0xFF2E2E36),
        previewStart = Color(0xFF3E1C16),
        previewMid = Color(0xFF6B2A1E),
        previewEnd = Color(0xFF1D1D22),
    ),
}

enum class SharedFullPlayerStyle(val displayName: String, val subtitle: String) {
    MUPA_AURA("Mupa Aura", "Sampul berbingkai presisi dengan aura Ultra Dynamic"),
    FULL_BLEED("Full Bleed", "Sampul penuh tepi-ke-tepi meleleh mulus ke kontrol"),
}

enum class SharedSearchRegion(
    val code: String,
    val label: String,
    val defaultQuery: String,
) {
    INDONESIA("ID", "Indonesia", "lagu hits indonesia populer"),
    GLOBAL("US", "Global", "global top pop hits"),
    JAPAN("JP", "Jepang", "jpop hits"),
    KOREA("KR", "Korea", "kpop top hits"),
    MALAYSIA("MY", "Malaysia", "lagu malaysia populer"),
}

enum class SharedLarpPreset(
    val label: String,
    val subtitle: String,
    val speed: Float,
    val waveColor: Color,
) {
    SNOWMAN_WAVE("Snowman Wave", "0.92× · Gelombang hijau emerald", 0.92f, Color(0xFF34D399)),
    SLOWED_WARM("Slowed + Warm", "0.86× · Lambat & atmosferik", 0.86f, Color(0xFF60A5FA)),
    NIGHTCORE("Nightcore", "1.18× · Cepat & energik", 1.18f, Color(0xFFF472B6)),
    WARM_TAPE("Warm Tape", "0.97× · Nuansa kaset analog", 0.97f, Color(0xFFFBBF24)),
}

data class SharedTrack(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val artworkUrl: String? = null,
    val streamUrl: String = "",
    val durationMs: Long = 180_000L,
)

data class SharedLyricsLine(
    val timestampMs: Long,
    val text: String,
)

data class SharedUpdateManifest(
    val enabled: Boolean,
    val forceUpdate: Boolean,
    val latestVersion: String,
    val tag: String,
    val title: String,
    val changelog: List<String>,
    val iosIpaUrl: String?,
    val altStoreSourceUrl: String?,
    val androidArm64Url: String?,
    val releasePageUrl: String,
)

data class SharedPlaybackSnapshot(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 180_000L,
)

expect class PlatformAudioEngine() {
    val state: StateFlow<SharedPlaybackSnapshot>
    fun playTrack(track: SharedTrack, rate: Float = 1f)
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun setPlaybackRate(rate: Float)
    fun setOnTrackEnded(callback: () -> Unit)
    fun release()
}

expect fun createPlatformHttpClient(): HttpClient
expect fun openExternalUrl(url: String)
expect fun platformLaunchArgs(): List<String>
expect fun platformAppVersion(): String
expect fun isIosPlatform(): Boolean
