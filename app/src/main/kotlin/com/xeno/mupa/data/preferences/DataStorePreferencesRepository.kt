package com.xeno.mupa.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStorePreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : PreferencesRepository {

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val glassStyleName = prefs[KEY_GLASS_STYLE] ?: GlassStyle.SOLID.name
            val glassStyle = GlassStyle.entries.firstOrNull { it.name == glassStyleName }
                ?: GlassStyle.SOLID
            val themeName = prefs[KEY_THEME_PRESET] ?: MupaThemePreset.AMBER.name
            val themePreset = MupaThemePreset.fromPersistedName(themeName)
            val fullStyleName = prefs[KEY_FULL_PLAYER_STYLE] ?: FullPlayerStyle.MUPA_AURA.name
            val fullPlayerStyle = FullPlayerStyle.fromPersistedName(fullStyleName)
            val topSheetStyle = TopSheetStyle.fromPersistedName(prefs[KEY_TOP_SHEET_STYLE])
            val searchRegionName = prefs[KEY_SEARCH_REGION] ?: SearchRegion.INDONESIA.name
            val searchRegion = SearchRegion.entries.firstOrNull { it.name == searchRegionName }
                ?: SearchRegion.INDONESIA
            MupaSearchRegionConfig.activeRegion = searchRegion
            val sourceName = prefs[KEY_ACTIVE_SOURCE] ?: AudioSourceType.STREAMING.name
            val activeSource = AudioSourceType.entries.firstOrNull { it.name == sourceName }
                ?: AudioSourceType.STREAMING

            UserPreferences(
                onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
                favoriteArtistIds = prefs[KEY_FAVORITE_ARTIST_IDS] ?: emptySet(),
                followedArtistIds = prefs[KEY_FOLLOWED_ARTIST_IDS] ?: emptySet(),
                glassStyle = glassStyle,
                crystalFrostIntensity = (prefs[KEY_CRYSTAL_FROST] ?: 0.50f).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                crystalTintIntensity = (prefs[KEY_CRYSTAL_TINT] ?: 0.50f).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                crystalGlareProtection = (prefs[KEY_CRYSTAL_GLARE] ?: 0.50f).let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                themePreset = themePreset,
                fullPlayerStyle = fullPlayerStyle,
                topSheetStyle = topSheetStyle,
                searchRegion = searchRegion,
                isOledMode = prefs[KEY_OLED_MODE] ?: false,
                isAuroraEnabled = prefs[KEY_ULTRA_DYNAMIC_ENABLED] ?: prefs[KEY_AURORA_ENABLED] ?: true,
                isPerformanceMode = prefs[KEY_PERFORMANCE_MODE] ?: false,
                stripArtistName = prefs[KEY_STRIP_ARTIST_NAME] ?: true,
                activeSource = activeSource,
                crossfadeSeconds = (prefs[KEY_CROSSFADE_SECONDS] ?: 5).coerceIn(0, 12),
                superCrossfadeEnabled = prefs[KEY_SUPER_CROSSFADE_ENABLED] ?: false,
                hapticEnabled = prefs[KEY_HAPTIC_ENABLED] ?: true,
                hapticIntensity = prefs[KEY_HAPTIC_INTENSITY]?.let { raw ->
                    runCatching { HapticIntensity.valueOf(raw) }.getOrNull()
                } ?: HapticIntensity.MID,
                playerSwipeSensitivity = (prefs[KEY_PLAYER_SWIPE_SENSITIVITY] ?: 1).coerceIn(0, 2),
                splashScreenEnabled = prefs[KEY_SPLASH_SCREEN_ENABLED] ?: true,
                flagshipHyperEngineEnabled = prefs[KEY_FLAGSHIP_HYPER_ENGINE] ?: MupaHyperEngineConfig.isEnabled,
                dataSaverEnabled = prefs[KEY_DATA_SAVER] ?: MupaHyperEngineConfig.isDataSaverEnabled,
                mupaEngineHiddenInSettings = prefs[KEY_MUPA_ENGINE_HIDDEN] ?: MupaHyperEngineConfig.isHiddenInSettings,
                secretFlagshipUnlocked = prefs[KEY_SECRET_FLAGSHIP_UNLOCKED] ?: MupaHyperEngineConfig.secretFlagshipUnlocked,
                secretFlagshipActive = prefs[KEY_SECRET_FLAGSHIP_ACTIVE] ?: MupaHyperEngineConfig.secretFlagshipActive,
                overdriveAudioPrefetch = prefs[KEY_OD_AUDIO_PREFETCH] ?: MupaHyperEngineConfig.overdriveAudioPrefetch,
                overdriveZeroCrossfade = prefs[KEY_OD_ZERO_CROSSFADE] ?: MupaHyperEngineConfig.overdriveZeroCrossfade,
                overdriveSearchBoost = prefs[KEY_OD_SEARCH_BOOST] ?: MupaHyperEngineConfig.overdriveSearchBoost,
                overdriveNetworkLock = prefs[KEY_OD_NETWORK_LOCK] ?: MupaHyperEngineConfig.overdriveNetworkLock,
                profileDisplayName = prefs[KEY_PROFILE_DISPLAY_NAME]?.takeIf { it.isNotBlank() } ?: "Pendengar Mupa",
                profileAccentIndex = (prefs[KEY_PROFILE_ACCENT_INDEX] ?: 0).coerceIn(0, 4),
                profileAvatarPath = prefs[KEY_PROFILE_AVATAR_PATH]?.takeIf { it.isNotBlank() },
                listenBrainzToken = prefs[KEY_LISTENBRAINZ_TOKEN]?.trim().orEmpty(),
                listenBrainzUsername = prefs[KEY_LISTENBRAINZ_USERNAME]?.trim().orEmpty(),
                listenBrainzScrobbleEnabled = prefs[KEY_LISTENBRAINZ_SCROBBLE] ?: true,
                mascotEnabled = prefs[KEY_MASCOT_ENABLED] ?: true,
                appIconStyle = com.xeno.mupa.core.model.MupaAppIconStyle.fromPersistedName(prefs[KEY_APP_ICON_STYLE]),
                appLanguage = com.xeno.mupa.core.model.MupaAppLanguage.fromPersistedName(prefs[KEY_APP_LANGUAGE]),
            )
        }

    override suspend fun setOnboardingCompleted(artistIds: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = true
            prefs[KEY_FAVORITE_ARTIST_IDS] = artistIds
        }
    }

    override suspend fun updateFavoriteArtists(artistIds: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_FAVORITE_ARTIST_IDS] = artistIds
        }
    }

    override suspend fun updateFollowedArtists(artistIds: Set<String>) {
        dataStore.edit { prefs ->
            prefs[KEY_FOLLOWED_ARTIST_IDS] = artistIds
        }
    }

    override suspend fun setGlassStyle(style: GlassStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_GLASS_STYLE] = style.name
        }
    }

    override suspend fun setCrystalGlassTuning(
        frostIntensity: Float,
        tintIntensity: Float,
        glareProtection: Float,
    ) {
        val safeFrost = if (frostIntensity.isFinite()) frostIntensity.coerceIn(0f, 1f) else 0.50f
        val safeTint = if (tintIntensity.isFinite()) tintIntensity.coerceIn(0f, 1f) else 0.50f
        val safeGlare = if (glareProtection.isFinite()) glareProtection.coerceIn(0f, 1f) else 0.50f
        dataStore.edit { prefs ->
            prefs[KEY_CRYSTAL_FROST] = safeFrost
            prefs[KEY_CRYSTAL_TINT] = safeTint
            prefs[KEY_CRYSTAL_GLARE] = safeGlare
        }
    }

    override suspend fun setThemePreset(preset: MupaThemePreset) {
        dataStore.edit { prefs ->
            prefs[KEY_THEME_PRESET] = preset.name
        }
    }

    override suspend fun setMascotEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_MASCOT_ENABLED] = enabled
        }
    }

    override suspend fun setAppIconStyle(style: com.xeno.mupa.core.model.MupaAppIconStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_ICON_STYLE] = style.name
        }
    }

    override suspend fun setFullPlayerStyle(style: FullPlayerStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_FULL_PLAYER_STYLE] = style.name
        }
    }

    override suspend fun setTopSheetStyle(style: TopSheetStyle) {
        dataStore.edit { prefs ->
            prefs[KEY_TOP_SHEET_STYLE] = style.name
        }
    }

    override suspend fun setSearchRegion(region: SearchRegion) {
        MupaSearchRegionConfig.activeRegion = region
        dataStore.edit { prefs ->
            prefs[KEY_SEARCH_REGION] = region.name
        }
    }

    override suspend fun setAppLanguage(language: com.xeno.mupa.core.model.MupaAppLanguage) {
        dataStore.edit { prefs ->
            prefs[KEY_APP_LANGUAGE] = language.name
        }
    }

    override suspend fun setOledMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_OLED_MODE] = enabled
        }
    }

    override suspend fun setAuroraEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_ULTRA_DYNAMIC_ENABLED] = enabled
            prefs[KEY_AURORA_ENABLED] = enabled
        }
    }

    override suspend fun setPerformanceMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_PERFORMANCE_MODE] = enabled
        }
    }

    override suspend fun setStripArtistName(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_STRIP_ARTIST_NAME] = enabled
        }
    }

    override suspend fun setActiveSource(source: AudioSourceType) {
        dataStore.edit { prefs ->
            prefs[KEY_ACTIVE_SOURCE] = source.name
        }
    }

    override suspend fun setCrossfadeSeconds(seconds: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_CROSSFADE_SECONDS] = seconds.coerceIn(0, 12)
        }
    }

    override suspend fun setSuperCrossfadeEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SUPER_CROSSFADE_ENABLED] = enabled
        }
    }

    override suspend fun setHapticEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_HAPTIC_ENABLED] = enabled
        }
    }

    override suspend fun setHapticIntensity(intensity: HapticIntensity) {
        dataStore.edit { prefs ->
            prefs[KEY_HAPTIC_INTENSITY] = intensity.name
        }
    }

    override suspend fun setPlayerSwipeSensitivity(level: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_PLAYER_SWIPE_SENSITIVITY] = level.coerceIn(0, 2)
        }
    }

    override suspend fun setSplashScreenEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SPLASH_SCREEN_ENABLED] = enabled
        }
    }

    override suspend fun setFlagshipHyperEngineEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_FLAGSHIP_HYPER_ENGINE] = enabled
        }
    }

    override suspend fun setDataSaverEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_DATA_SAVER] = enabled
        }
    }

    override suspend fun setMupaEngineHidden(hidden: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_MUPA_ENGINE_HIDDEN] = hidden
        }
    }

    override suspend fun setSecretFlagshipUnlocked(unlocked: Boolean, active: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SECRET_FLAGSHIP_UNLOCKED] = unlocked
            prefs[KEY_SECRET_FLAGSHIP_ACTIVE] = active
            if (unlocked && active) {
                prefs[KEY_FLAGSHIP_HYPER_ENGINE] = true
            }
        }
    }

    override suspend fun setSecretFlagshipActive(active: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_SECRET_FLAGSHIP_ACTIVE] = active
        }
    }

    override suspend fun setOverdriveFlags(
        audioPrefetch: Boolean,
        zeroCrossfade: Boolean,
        searchBoost: Boolean,
        networkLock: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_OD_AUDIO_PREFETCH] = audioPrefetch
            prefs[KEY_OD_ZERO_CROSSFADE] = zeroCrossfade
            prefs[KEY_OD_SEARCH_BOOST] = searchBoost
            prefs[KEY_OD_NETWORK_LOCK] = networkLock
        }
    }

    override suspend fun setProfileIdentity(displayName: String, accentIndex: Int) {
        val cleaned = displayName.trim().take(28).ifBlank { "Pendengar Mupa" }
        dataStore.edit { prefs ->
            prefs[KEY_PROFILE_DISPLAY_NAME] = cleaned
            prefs[KEY_PROFILE_ACCENT_INDEX] = accentIndex.coerceIn(0, 4)
        }
    }

    override suspend fun setProfileAvatarPath(path: String?) {
        dataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(KEY_PROFILE_AVATAR_PATH)
            } else {
                prefs[KEY_PROFILE_AVATAR_PATH] = path
            }
        }
    }

    override suspend fun setListenBrainzConfig(token: String, username: String, scrobbleEnabled: Boolean) {
        dataStore.edit { prefs ->
            val cleanToken = token.trim()
            val cleanUser = username.trim()
            if (cleanToken.isEmpty()) {
                prefs.remove(KEY_LISTENBRAINZ_TOKEN)
                prefs.remove(KEY_LISTENBRAINZ_USERNAME)
            } else {
                prefs[KEY_LISTENBRAINZ_TOKEN] = cleanToken
                prefs[KEY_LISTENBRAINZ_USERNAME] = cleanUser
            }
            prefs[KEY_LISTENBRAINZ_SCROBBLE] = scrobbleEnabled
        }
    }

    private companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_FAVORITE_ARTIST_IDS = stringSetPreferencesKey("favorite_artist_ids")
        val KEY_FOLLOWED_ARTIST_IDS = stringSetPreferencesKey("followed_artist_ids")
        val KEY_GLASS_STYLE = stringPreferencesKey("glass_style")
        val KEY_CRYSTAL_FROST = floatPreferencesKey("crystal_frost_intensity")
        val KEY_CRYSTAL_TINT = floatPreferencesKey("crystal_tint_intensity")
        val KEY_CRYSTAL_GLARE = floatPreferencesKey("crystal_glare_protection")
        val KEY_THEME_PRESET = stringPreferencesKey("theme_preset")
        val KEY_FULL_PLAYER_STYLE = stringPreferencesKey("full_player_style")
        val KEY_TOP_SHEET_STYLE = stringPreferencesKey("top_sheet_style")
        val KEY_SEARCH_REGION = stringPreferencesKey("search_region")
        val KEY_OLED_MODE = booleanPreferencesKey("oled_mode")
        val KEY_AURORA_ENABLED = booleanPreferencesKey("aurora_enabled")
        val KEY_ULTRA_DYNAMIC_ENABLED = booleanPreferencesKey("ultra_dynamic_enabled")
        val KEY_PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val KEY_STRIP_ARTIST_NAME = booleanPreferencesKey("strip_artist_name")
        val KEY_ACTIVE_SOURCE = stringPreferencesKey("active_source")
        val KEY_CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val KEY_SUPER_CROSSFADE_ENABLED = booleanPreferencesKey("super_crossfade_enabled")
        val KEY_HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val KEY_HAPTIC_INTENSITY = stringPreferencesKey("haptic_intensity")
        val KEY_PLAYER_SWIPE_SENSITIVITY = intPreferencesKey("player_swipe_sensitivity")
        val KEY_SPLASH_SCREEN_ENABLED = booleanPreferencesKey("splash_screen_enabled")
        val KEY_FLAGSHIP_HYPER_ENGINE = booleanPreferencesKey("flagship_hyper_engine_enabled")
        val KEY_DATA_SAVER = booleanPreferencesKey("mupa_data_saver_enabled")
        val KEY_MUPA_ENGINE_HIDDEN = booleanPreferencesKey("mupa_engine_hidden")
        val KEY_SECRET_FLAGSHIP_UNLOCKED = booleanPreferencesKey("mupa_secret_flagship_unlocked")
        val KEY_SECRET_FLAGSHIP_ACTIVE = booleanPreferencesKey("mupa_secret_flagship_active")
        val KEY_OD_AUDIO_PREFETCH = booleanPreferencesKey("mupa_od_audio_prefetch")
        val KEY_OD_ZERO_CROSSFADE = booleanPreferencesKey("mupa_od_zero_crossfade")
        val KEY_OD_SEARCH_BOOST = booleanPreferencesKey("mupa_od_search_boost")
        val KEY_OD_NETWORK_LOCK = booleanPreferencesKey("mupa_od_network_lock")
        val KEY_PROFILE_DISPLAY_NAME = stringPreferencesKey("profile_display_name")
        val KEY_PROFILE_ACCENT_INDEX = intPreferencesKey("profile_accent_index")
        val KEY_PROFILE_AVATAR_PATH = stringPreferencesKey("profile_avatar_path")
        val KEY_LISTENBRAINZ_TOKEN = stringPreferencesKey("listenbrainz_token")
        val KEY_LISTENBRAINZ_USERNAME = stringPreferencesKey("listenbrainz_username")
        val KEY_LISTENBRAINZ_SCROBBLE = booleanPreferencesKey("listenbrainz_scrobble_enabled")
        val KEY_MASCOT_ENABLED = booleanPreferencesKey("mascot_enabled")
        val KEY_APP_ICON_STYLE = stringPreferencesKey("app_icon_style")
        val KEY_APP_LANGUAGE = stringPreferencesKey("app_language")
    }
}
