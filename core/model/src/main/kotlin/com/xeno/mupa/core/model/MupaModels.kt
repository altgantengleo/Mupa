package com.xeno.mupa.core.model

enum class AudioSourceType {
    LOCAL,
    STREAMING,
}

enum class GlassStyle {
    SOLID,
    CRYSTAL,
    LIQUID_PLUS,
}

enum class MupaThemePreset(
    val displayName: String,
    val description: String,
) {
    FROSTED("Frosted", "Nuansa salju sejuk, slate & kaca buram"),
    LIQUID("Liquid", "Estetika iOS obsidian & kilau kristal jernih"),
    AMBER("Amber", "Warna utama Mupa 2.1 — koral khas & arang hangat"),
}

data class Artist(
    val id: String,
    val name: String,
    val artworkUrl: String? = null,
    val genre: String? = null,
    val sourceType: AudioSourceType = AudioSourceType.STREAMING,
)

data class Album(
    val id: String,
    val title: String,
    val artistName: String,
    val artworkUrl: String? = null,
    val year: Int? = null,
)

data class Track(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val accentColorArgb: Long? = null,
    val sourceType: AudioSourceType = AudioSourceType.STREAMING,
    val originalFileName: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val dateAddedEpochMs: Long = 0L,
    val lastPlayedEpochMs: Long = 0L,
)

data class Playlist(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val tracks: List<Track> = emptyList(),
    val isSystemGenerated: Boolean = false,
)

data class LyricsLine(
    val timestampMs: Long,
    val endTimestampMs: Long? = null,
    val text: String,
    val wordTimings: List<LyricsWord> = emptyList(),
)

data class LyricsWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val attachToPrevious: Boolean = false,
)

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val favoriteArtistIds: Set<String> = emptySet(),
    val glassStyle: GlassStyle = GlassStyle.SOLID,
    val themePreset: MupaThemePreset = MupaThemePreset.AMBER,
    val isOledMode: Boolean = false,
    val isAuroraEnabled: Boolean = true,
    val isPerformanceMode: Boolean = false,
    val stripArtistName: Boolean = true,
    val activeSource: AudioSourceType = AudioSourceType.STREAMING,
    val crossfadeSeconds: Int = 5,
    val superCrossfadeEnabled: Boolean = false,
    /** 0 = Rendah (Aman), 1 = Sedang, 2 = Cepat */
    val playerSwipeSensitivity: Int = 1,
    val splashScreenEnabled: Boolean = true,
    val flagshipHyperEngineEnabled: Boolean = false,
    val dataSaverEnabled: Boolean = false,
    val larpModeEnabled: Boolean = false,
    val mupaEngineHiddenInSettings: Boolean = false,
    val secretFlagshipUnlocked: Boolean = false,
    val secretFlagshipActive: Boolean = false,
    val overdriveAudioPrefetch: Boolean = true,
    val overdriveZeroCrossfade: Boolean = true,
    val overdriveSearchBoost: Boolean = true,
    val overdriveNetworkLock: Boolean = true,
    val profileDisplayName: String = "Pendengar Mupa",
    val profileAccentIndex: Int = 0,
    val profileAvatarPath: String? = null,
)
