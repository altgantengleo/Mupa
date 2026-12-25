package com.xeno.mupa.core.domain

import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

interface MusicSource {
    val sourceId: String
    suspend fun getHomeRecommendations(
        seedArtistIds: Set<String>,
        source: AudioSourceType = AudioSourceType.STREAMING,
    ): Result<List<Playlist>>

    suspend fun searchTracks(
        query: String,
        source: AudioSourceType = AudioSourceType.STREAMING,
    ): Result<List<Track>>

    suspend fun getLibraryTracks(
        source: AudioSourceType = AudioSourceType.STREAMING,
    ): Result<List<Track>>
}

interface StreamProvider {
    val providerId: String
    suspend fun resolveStreamUrl(track: Track): Result<ResolvedStream>
}

data class ResolvedStream(
    val url: String,
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
    val expiresAtEpochMs: Long? = null,
    val headers: Map<String, String> = emptyMap(),
)

interface ArtistRepository {
    suspend fun getSuggestedArtists(query: String = ""): Result<List<Artist>>
    suspend fun getArtistsByIds(ids: Set<String>): Result<List<Artist>>
    suspend fun rememberArtist(artist: Artist) = Unit
}

interface PreferencesRepository {
    val userPreferences: Flow<UserPreferences>
    suspend fun setOnboardingCompleted(artistIds: Set<String>)
    suspend fun updateFavoriteArtists(artistIds: Set<String>)
    suspend fun updateFollowedArtists(artistIds: Set<String>) = Unit
    suspend fun setGlassStyle(style: GlassStyle)
    suspend fun setCrystalGlassTuning(
        frostIntensity: Float,
        tintIntensity: Float,
        glareProtection: Float,
    ) = Unit
    suspend fun setThemePreset(preset: MupaThemePreset) = Unit
    suspend fun setMascotEnabled(enabled: Boolean) = Unit
    suspend fun setAppIconStyle(style: com.xeno.mupa.core.model.MupaAppIconStyle) = Unit
    suspend fun setFullPlayerStyle(style: FullPlayerStyle) = Unit
    suspend fun setTopSheetStyle(style: TopSheetStyle) = Unit
    suspend fun setSearchRegion(region: SearchRegion) = Unit
    suspend fun setAppLanguage(language: com.xeno.mupa.core.model.MupaAppLanguage) = Unit
    suspend fun setOledMode(enabled: Boolean)
    suspend fun setAuroraEnabled(enabled: Boolean)
    suspend fun setPerformanceMode(enabled: Boolean)
    suspend fun setStripArtistName(enabled: Boolean)
    suspend fun setActiveSource(source: AudioSourceType)
    suspend fun setCrossfadeSeconds(seconds: Int) = Unit
    suspend fun setSuperCrossfadeEnabled(enabled: Boolean) = Unit
    suspend fun setHapticEnabled(enabled: Boolean) = Unit
    suspend fun setHapticIntensity(intensity: HapticIntensity) = Unit
    suspend fun setPlayerSwipeSensitivity(level: Int) = Unit
    suspend fun setSplashScreenEnabled(enabled: Boolean) = Unit
    suspend fun setFlagshipHyperEngineEnabled(enabled: Boolean) = Unit
    suspend fun setDataSaverEnabled(enabled: Boolean) = Unit
    suspend fun setMupaEngineHidden(hidden: Boolean) = Unit
    suspend fun setSecretFlagshipUnlocked(unlocked: Boolean, active: Boolean) = Unit
    suspend fun setSecretFlagshipActive(active: Boolean) = Unit
    suspend fun setOverdriveFlags(
        audioPrefetch: Boolean,
        zeroCrossfade: Boolean,
        searchBoost: Boolean,
        networkLock: Boolean,
    ) = Unit
    suspend fun setProfileIdentity(displayName: String, accentIndex: Int) = Unit
    suspend fun setProfileAvatarPath(path: String?) = Unit
    suspend fun setListenBrainzConfig(token: String, username: String, scrobbleEnabled: Boolean) = Unit
}
