package com.xeno.mupa.data.backup

import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.stats.BackupPlayEventRecord
import com.xeno.mupa.data.stats.ListeningArchive
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.eq.FiveBandEqualizerProcessor
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupTrackItem(
    val id: String,
    val title: String,
    val artistName: String,
    val albumTitle: String? = null,
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val sourceType: String = AudioSourceType.STREAMING.name,
)

@Serializable
data class BackupPlaylistItem(
    val name: String,
    val sourceType: String = AudioSourceType.STREAMING.name,
    val tracks: List<BackupTrackItem> = emptyList(),
)

@Serializable
data class BackupSavedCollectionItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val collectionType: String = "Album",
    val releaseYear: String? = null,
    val isPinned: Boolean = false,
    val tracks: List<BackupTrackItem> = emptyList(),
)

@Serializable
data class MupaBackupPayload(
    val app: String = "mupa",
    val schemaVersion: Int = 2,
    val exportedAtEpochMs: Long = 0L,
    val favoriteArtistIds: List<String> = emptyList(),
    val followedArtistIds: List<String> = emptyList(),
    val glassStyle: String = GlassStyle.LIQUID_PLUS.name,
    val crystalFrostIntensity: Float = 0.50f,
    val crystalTintIntensity: Float = 0.50f,
    val crystalGlareProtection: Float = 0.50f,
    val themePreset: String = MupaThemePreset.LIQUID.name,
    val fullPlayerStyle: String = FullPlayerStyle.MUPA_AURA.name,
    val topSheetStyle: String = TopSheetStyle.FADE_BLACK.name,
    val searchRegion: String = SearchRegion.INDONESIA.name,
    val isOledMode: Boolean = false,
    val isAuroraEnabled: Boolean = true,
    val isPerformanceMode: Boolean = false,
    val stripArtistName: Boolean = true,
    val crossfadeSeconds: Int = 5,
    val superCrossfadeEnabled: Boolean = false,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: String = "MID",
    val playerSwipeSensitivity: Int = 1,
    val splashScreenEnabled: Boolean = true,
    val dataSaverEnabled: Boolean = false,
    val profileDisplayName: String = "Pendengar Mupa",
    val profileAccentIndex: Int = 0,
    val eqPreset: String = EqPreset.FLAT.name,
    val eqGainsDb: List<Float> = EqPreset.FLAT.gainsDb,
    val favoriteTracks: List<BackupTrackItem> = emptyList(),
    val playlists: List<BackupPlaylistItem> = emptyList(),
    val savedCollections: List<BackupSavedCollectionItem> = emptyList(),
    val listeningEvents: List<BackupPlayEventRecord> = emptyList(),
    val listeningArchive: ListeningArchive? = null,
    val smartPlaylists: List<SmartPlaylist> = emptyList(),
    val statsOnlyImport: Boolean = false,
    val replaceExistingStats: Boolean = false,
    val mascotEnabled: Boolean = true,
    val appIconStyle: String = com.xeno.mupa.core.model.MupaAppIconStyle.CLASSIC.name,
)

/**
 * Backup & Restore JSON lengkap Mupa (mendukung skema v1 & v2, anti-BOM, anti-truncation).
 * Secara ketat TIDAK pernah mengekspor token, cookie, kunci API, atau file audio mentah.
 */
object MupaBackupCodec {
    const val MAX_BACKUP_BYTES = 8 * 1024 * 1024

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    fun exportJson(
        preferences: UserPreferences,
        eqPreset: EqPreset,
        eqGainsDb: List<Float>,
        playlists: List<MupaUserPlaylist> = emptyList(),
        favoriteTracks: List<Track> = emptyList(),
        savedCollections: List<MupaSavedCollection> = emptyList(),
        listeningEvents: List<BackupPlayEventRecord> = emptyList(),
        listeningArchive: ListeningArchive? = null,
        smartPlaylists: List<SmartPlaylist> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis(),
    ): String {
        val payload = MupaBackupPayload(
            app = "mupa",
            schemaVersion = 4,
            exportedAtEpochMs = nowEpochMs,
            favoriteArtistIds = preferences.favoriteArtistIds.sorted(),
            followedArtistIds = preferences.followedArtistIds.sorted(),
            glassStyle = preferences.glassStyle.name,
            crystalFrostIntensity = preferences.crystalFrostIntensity.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
            crystalTintIntensity = preferences.crystalTintIntensity.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
            crystalGlareProtection = preferences.crystalGlareProtection.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
            themePreset = preferences.themePreset.name,
            fullPlayerStyle = preferences.fullPlayerStyle.name,
            topSheetStyle = preferences.topSheetStyle.name,
            searchRegion = preferences.searchRegion.name,
            isOledMode = preferences.isOledMode,
            isAuroraEnabled = preferences.isAuroraEnabled,
            isPerformanceMode = preferences.isPerformanceMode,
            stripArtistName = preferences.stripArtistName,
            crossfadeSeconds = preferences.crossfadeSeconds.coerceIn(0, 12),
            superCrossfadeEnabled = preferences.superCrossfadeEnabled,
            hapticEnabled = preferences.hapticEnabled,
            hapticIntensity = preferences.hapticIntensity.name,
            playerSwipeSensitivity = preferences.playerSwipeSensitivity.coerceIn(0, 2),
            splashScreenEnabled = preferences.splashScreenEnabled,
            dataSaverEnabled = preferences.dataSaverEnabled,
            profileDisplayName = preferences.profileDisplayName,
            profileAccentIndex = preferences.profileAccentIndex.coerceIn(0, 4),
            eqPreset = eqPreset.name,
            eqGainsDb = eqGainsDb.take(FiveBandEqualizerProcessor.BAND_COUNT).map {
                (if (it.isFinite()) it else 0f).coerceIn(FiveBandEqualizerProcessor.MIN_GAIN_DB, FiveBandEqualizerProcessor.MAX_GAIN_DB)
            },
            favoriteTracks = favoriteTracks.map { it.toBackupItem() },
            playlists = playlists.map { pl ->
                BackupPlaylistItem(
                    name = pl.name,
                    sourceType = pl.sourceType.name,
                    tracks = pl.tracks.map { it.toBackupItem() },
                )
            },
            savedCollections = savedCollections.map { col ->
                BackupSavedCollectionItem(
                    id = col.id,
                    title = col.title,
                    subtitle = col.subtitle,
                    artworkUrl = col.artworkUrl,
                    collectionType = col.collectionType,
                    releaseYear = col.releaseYear,
                    isPinned = col.isPinned,
                    tracks = col.tracks.map { it.toBackupItem() },
                )
            },
            listeningEvents = listeningEvents,
            listeningArchive = listeningArchive,
            smartPlaylists = smartPlaylists,
            mascotEnabled = preferences.mascotEnabled,
            appIconStyle = preferences.appIconStyle.name,
        )
        return json.encodeToString(payload)
    }

    data class RestoredPlaylist(
        val name: String,
        val sourceType: AudioSourceType,
        val tracks: List<Track>,
    )

    data class RestoredBackup(
        val preferences: UserPreferences,
        val eqPreset: EqPreset,
        val eqGainsDb: List<Float>,
        val favoriteTracks: List<Track> = emptyList(),
        val playlists: List<RestoredPlaylist> = emptyList(),
        val savedCollections: List<MupaSavedCollection> = emptyList(),
        val listeningEvents: List<BackupPlayEventRecord> = emptyList(),
        val listeningArchive: ListeningArchive? = null,
        val smartPlaylists: List<SmartPlaylist> = emptyList(),
        val statsOnlyImport: Boolean = false,
        val replaceExistingStats: Boolean = false,
    )

    fun importJson(rawJson: String): Result<RestoredBackup> {
        val cleaned = rawJson.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException(mupaText("Berkas cadangan kosong.", "The backup file is empty.", "备份文件为空。")))
        }
        if (cleaned.length > MAX_BACKUP_BYTES || cleaned.toByteArray(Charsets.UTF_8).size > MAX_BACKUP_BYTES) {
            return Result.failure(IllegalArgumentException(mupaText("Ukuran berkas cadangan melebihi batas 8 MB.", "The backup file is larger than 8 MB.", "备份文件超过 8 MB。")))
        }
        val payload = runCatching { json.decodeFromString<MupaBackupPayload>(cleaned) }
            .getOrElse { return Result.failure(IllegalArgumentException(mupaText("Berkas cadangannya rusak.", "The backup file is damaged.", "备份文件已损坏。"), it)) }

        if (!payload.app.equals("mupa", ignoreCase = true) || payload.schemaVersion !in 1..4) {
            return Result.failure(IllegalArgumentException(mupaText("Ini bukan berkas cadangan Mupa.", "This is not a Mupa backup file.", "这不是 Mupa 备份文件。")))
        }

        val glass = GlassStyle.entries.firstOrNull { it.name == payload.glassStyle } ?: GlassStyle.LIQUID_PLUS
        val themePreset = MupaThemePreset.fromPersistedName(payload.themePreset)
        val fullPlayerStyle = FullPlayerStyle.fromPersistedName(payload.fullPlayerStyle)
        val topSheetStyle = TopSheetStyle.fromPersistedName(payload.topSheetStyle)
        val searchRegion = SearchRegion.entries.firstOrNull { it.name == payload.searchRegion }
            ?: SearchRegion.INDONESIA
        val preset = EqPreset.entries.firstOrNull { it.name == payload.eqPreset } ?: EqPreset.FLAT
        val gains = List(FiveBandEqualizerProcessor.BAND_COUNT) { idx ->
            payload.eqGainsDb.getOrElse(idx) { 0f }
                .let { if (it.isFinite()) it else 0f }
                .coerceIn(FiveBandEqualizerProcessor.MIN_GAIN_DB, FiveBandEqualizerProcessor.MAX_GAIN_DB)
        }
        val favArtists = payload.favoriteArtistIds.filter { it.isNotBlank() }.toSet()
        val followedArtists = payload.followedArtistIds.filter { it.isNotBlank() }.toSet()
        val restoredFavTracks = payload.favoriteTracks
            .filter { it.id.isNotBlank() && it.title.isNotBlank() }
            .map { it.toDomainTrack(isFavorite = true) }
        val restoredPlaylists = payload.playlists
            .filter { it.name.isNotBlank() }
            .map { pl ->
                val src = runCatching { AudioSourceType.valueOf(pl.sourceType) }
                    .getOrDefault(AudioSourceType.STREAMING)
                RestoredPlaylist(
                    name = pl.name.trim(),
                    sourceType = src,
                    tracks = pl.tracks
                        .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                        .map { it.toDomainTrack(isFavorite = false) },
                )
            }

        return Result.success(
            RestoredBackup(
                preferences = UserPreferences(
                    onboardingCompleted = favArtists.size >= 2,
                    favoriteArtistIds = favArtists,
                    followedArtistIds = followedArtists,
                    glassStyle = glass,
                    crystalFrostIntensity = payload.crystalFrostIntensity.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                    crystalTintIntensity = payload.crystalTintIntensity.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                    crystalGlareProtection = payload.crystalGlareProtection.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.50f },
                    themePreset = themePreset,
                    fullPlayerStyle = fullPlayerStyle,
                    topSheetStyle = topSheetStyle,
                    searchRegion = searchRegion,
                    isOledMode = payload.isOledMode,
                    isAuroraEnabled = payload.isAuroraEnabled,
                    isPerformanceMode = payload.isPerformanceMode,
                    stripArtistName = payload.stripArtistName,
                    crossfadeSeconds = payload.crossfadeSeconds.coerceIn(0, 12),
                    superCrossfadeEnabled = payload.superCrossfadeEnabled,
                    hapticEnabled = payload.hapticEnabled,
                    hapticIntensity = runCatching {
                        com.xeno.mupa.core.model.HapticIntensity.valueOf(payload.hapticIntensity)
                    }.getOrDefault(com.xeno.mupa.core.model.HapticIntensity.MID),
                    playerSwipeSensitivity = payload.playerSwipeSensitivity.coerceIn(0, 2),
                    splashScreenEnabled = payload.splashScreenEnabled,
                    dataSaverEnabled = payload.dataSaverEnabled,
                    profileDisplayName = payload.profileDisplayName.takeIf { it.isNotBlank() } ?: "Pendengar Mupa",
                    profileAccentIndex = payload.profileAccentIndex.coerceIn(0, 4),
                    mascotEnabled = payload.mascotEnabled,
                    appIconStyle = com.xeno.mupa.core.model.MupaAppIconStyle.fromPersistedName(payload.appIconStyle),
                ),
                eqPreset = preset,
                eqGainsDb = gains,
                favoriteTracks = restoredFavTracks,
                playlists = restoredPlaylists,
                savedCollections = payload.savedCollections
                    .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                    .map { col ->
                        MupaSavedCollection(
                            id = col.id,
                            title = col.title,
                            subtitle = col.subtitle,
                            artworkUrl = col.artworkUrl,
                            collectionType = col.collectionType,
                            releaseYear = col.releaseYear,
                            savedAtEpochMs = System.currentTimeMillis(),
                            isPinned = col.isPinned,
                            tracks = col.tracks
                                .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                                .map { it.toDomainTrack(isFavorite = false) },
                        )
                    },
                listeningEvents = payload.listeningEvents.filter { it.trackId.isNotBlank() && it.title.isNotBlank() },
                listeningArchive = payload.listeningArchive?.takeIf { a ->
                    a.plays > 0 && a.months.values.all { it.plays >= 0 && it.seconds >= 0L }
                },
                smartPlaylists = payload.smartPlaylists.filter { it.isValid },
                statsOnlyImport = payload.statsOnlyImport,
                replaceExistingStats = payload.replaceExistingStats,
            ),
        )
    }

    private fun Track.toBackupItem(): BackupTrackItem = BackupTrackItem(
        id = id,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        sourceType = sourceType.name,
    )

    private fun BackupTrackItem.toDomainTrack(isFavorite: Boolean): Track {
        val src = runCatching { AudioSourceType.valueOf(sourceType) }
            .getOrDefault(AudioSourceType.STREAMING)
        return Track(
            id = id,
            title = title,
            artistName = artistName,
            albumTitle = albumTitle,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            sourceType = src,
            isFavorite = isFavorite,
        )
    }
}
