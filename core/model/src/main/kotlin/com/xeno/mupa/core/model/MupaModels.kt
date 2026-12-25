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

enum class TopSheetStyle(
    val displayName: String,
    val description: String,
) {
    FADE_BLACK("Fade Hitam", "Gradasi gelap ringkas di bilah status — super hemat baterai"),
    BLUR("Blur", "Efek blur progresif lembut di bilah status"),
    ;

    companion object {
        fun fromPersistedName(name: String?): TopSheetStyle =
            entries.firstOrNull { it.name == name } ?: FADE_BLACK
    }
}

enum class HapticIntensity(
    val label: String,
    val levelIndex: Int,
) {
    LOW("Low", 0),
    MID("Mid", 1),
    HIGH("High", 2),
    ;

    companion object {
        fun fromIndex(index: Int): HapticIntensity = when (index.coerceIn(0, 2)) {
            0 -> LOW
            2 -> HIGH
            else -> MID
        }
    }
}

enum class MupaThemePreset(
    val displayName: String,
    val description: String,
) {
    AMBER("Amber", "Warna utama Mupa — koral hangat & arang obsidian"),
    LIQUID("Liquid", "Estetika iOS obsidian & kilau kristal jernih"),
    FROSTED("Frosted", "Nuansa salju sejuk, slate & kaca buram"),
    TERMINAL_CRT("TTY://CRT", "Terminal fosfor hijau, sudut tajam, font monospace & lirik TTY0"),
    MANGA_INK("Manga Ink", "Panel komik hitam-putih tegas, border 1.5dp & halftone"),
    ANALOG_WALKMAN("Walkman", "Titanium brushed, aksen LCD amber & film grain Hi-Fi"),
    MIYU_EDITION("Miyu Edition", "Edisi resmi maskot Miyu — obsidian, silver & koral"),
    ;

    companion object {
        fun fromPersistedName(name: String?): MupaThemePreset = when (name) {
            "PURE_INK" -> MANGA_INK
            "NEON_MATCHA" -> TERMINAL_CRT
            "SAKURA_DUSK", "MIDNIGHT_INDIGO", "CRIMSON_VINYL" -> MIYU_EDITION
            else -> entries.firstOrNull { it.name == name } ?: AMBER
        }
    }
}

enum class MupaAppIconStyle(
    val displayName: String,
    val description: String,
) {
    CLASSIC("Mupa Klasik", "Ikon 'm' ikonik berlatar obsidian"),
    MIYU_DARK("Miyu Dark", "Maskot anime Miyu ':3' berlatar gelap"),
    MIYU_CORAL("Miyu Coral", "Maskot anime Miyu ':3' berlatar koral"),
    ;

    companion object {
        fun fromPersistedName(name: String?): MupaAppIconStyle =
            entries.firstOrNull { it.name == name } ?: CLASSIC
    }
}

enum class FullPlayerStyle(
    val displayName: String,
    val description: String,
) {
    MUPA_AURA("Mupa Aura", "Gaya khas Mupa — sampul berbingkai presisi dengan aura Ultra Dynamic"),
    FULL_BLEED("Full Bleed", "Sampul penuh tepi-ke-tepi meleleh mulus ke panel kontrol"),
    VINYL_TURNTABLE("Vinyl Turntable", "Piringan hitam raksasa di sisi kiri dengan kilau statis & tonearm progresif 120 Hz"),
    ;

    companion object {
        /** Migrasi aman: preferensi/backup lama ("MUPA_MINIMAL", "CASSETTE_DECK", atau nilai tidak dikenal) otomatis kembali ke MUPA_AURA. */
        fun fromPersistedName(name: String?): FullPlayerStyle =
            entries.firstOrNull { it.name == name } ?: MUPA_AURA
    }
}

enum class SearchRegion(
    val code: String,
    val displayName: String,
    val shortBadge: String,
    val hl: String,
    val gl: String,
    val itunesCountry: String,
    val chartQueryHint: String,
) {
    INDONESIA("ID", "Indonesia", "ID", "id", "ID", "ID", "lagu hits indonesia populer"),
    GLOBAL("GLOBAL", "Global", "Global", "en", "US", "US", "global top hits"),
    CHINA("CN", "China", "CN", "zh-CN", "TW", "CN", "mandopop chinese top hits"),
    JAPAN("JP", "Jepang", "JP", "ja", "JP", "JP", "jpop japan top hits"),
    KOREA("KR", "Korea", "KR", "ko", "KR", "KR", "kpop korea top hits"),
    UNITED_STATES("US", "Amerika Serikat", "US", "en", "US", "US", "us pop billboard hits"),
    UNITED_KINGDOM("GB", "Inggris", "UK", "en", "GB", "GB", "uk top chart hits"),
    MALAYSIA("MY", "Malaysia", "MY", "ms", "MY", "MY", "lagu malaysia populer"),
    INDIA("IN", "India", "IN", "hi", "IN", "IN", "bollywood hindi top hits"),
}

object MupaSearchRegionConfig {
    @Volatile
    var activeRegion: SearchRegion = SearchRegion.INDONESIA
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
    val isSecondaryVoice: Boolean = false,
    val isBackgroundVocal: Boolean = false,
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
    val followedArtistIds: Set<String> = emptySet(),
    val glassStyle: GlassStyle = GlassStyle.SOLID,
    val crystalFrostIntensity: Float = 0.50f,
    val crystalTintIntensity: Float = 0.50f,
    val crystalGlareProtection: Float = 0.50f,
    val themePreset: MupaThemePreset = MupaThemePreset.AMBER,
    val fullPlayerStyle: FullPlayerStyle = FullPlayerStyle.MUPA_AURA,
    val topSheetStyle: TopSheetStyle = TopSheetStyle.FADE_BLACK,
    val searchRegion: SearchRegion = SearchRegion.INDONESIA,
    val isOledMode: Boolean = false,
    val isAuroraEnabled: Boolean = true,
    val isPerformanceMode: Boolean = false,
    val stripArtistName: Boolean = true,
    val activeSource: AudioSourceType = AudioSourceType.STREAMING,
    val crossfadeSeconds: Int = 5,
    val superCrossfadeEnabled: Boolean = false,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: HapticIntensity = HapticIntensity.MID,
    /** 0 = Rendah (Aman), 1 = Sedang, 2 = Cepat */
    val playerSwipeSensitivity: Int = 1,
    val splashScreenEnabled: Boolean = true,
    val flagshipHyperEngineEnabled: Boolean = false,
    val dataSaverEnabled: Boolean = false,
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
    val listenBrainzToken: String = "",
    val listenBrainzUsername: String = "",
    val listenBrainzScrobbleEnabled: Boolean = true,
    val mascotEnabled: Boolean = true,
    val appIconStyle: MupaAppIconStyle = MupaAppIconStyle.CLASSIC,
    val appLanguage: MupaAppLanguage = MupaAppLanguage.ID,
)

enum class MupaAppLanguage(
    val bcp47Tag: String,
    val nativeLabel: String,
    val shortBadge: String,
) {
    ID("id", "Indonesia", "ID"),
    EN("en", "English", "EN"),
    ZH_CN("zh-CN", "简体中文", "简中");

    companion object {
        fun fromPersistedName(raw: String?): MupaAppLanguage =
            entries.firstOrNull { it.name == raw || it.bcp47Tag.equals(raw, ignoreCase = true) } ?: ID
    }
}
