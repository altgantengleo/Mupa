package com.xeno.mupa.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.local.LocalImportRules
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.ui.MupaAppUiState
import com.xeno.mupa.ui.player.MupaEqualizerOverlay
import com.xeno.mupa.ui.screens.AccountScreen
import com.xeno.mupa.ui.screens.AttributionScreen
import com.xeno.mupa.ui.screens.HomeScreen
import com.xeno.mupa.ui.screens.HomeViewModel
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryViewModel
import com.xeno.mupa.ui.screens.SearchScreen
import com.xeno.mupa.ui.screens.SearchViewModel
import com.xeno.mupa.ui.screens.SettingsScreen
import kotlinx.coroutines.flow.MutableStateFlow

fun NavHostController.navigateToTopLevel(destination: MupaTopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun MupaNavHost(
    navController: NavHostController,
    uiState: MupaAppUiState,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayFromSearch: (Track) -> Unit = { onPlayTracks(listOf(it), 0) },
    onPlayShuffled: (List<Track>, QueueSource) -> Unit = { tracks, _ -> onPlayTracks(tracks, 0) },
    onActiveSourceChange: (AudioSourceType) -> Unit,
    onImportLocalFiles: (List<android.net.Uri>) -> Unit,
    onImportLocalFolder: (android.net.Uri) -> Unit,
    onGlassStyleChange: (GlassStyle) -> Unit,
    onThemePresetChange: (MupaThemePreset) -> Unit = {},
    onMascotEnabledChange: (Boolean) -> Unit = {},
    onAppIconStyleChange: (com.xeno.mupa.core.model.MupaAppIconStyle) -> Unit = {},
    onFullPlayerStyleChange: (FullPlayerStyle) -> Unit = {},
    onTopSheetStyleChange: (TopSheetStyle) -> Unit = {},
    onSearchRegionChange: (SearchRegion) -> Unit = {},
    onOledModeChange: (Boolean) -> Unit,
    onAuroraEnabledChange: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onCrossfadeSecondsChange: (Int) -> Unit = {},
    onSuperCrossfadeEnabledChange: (Boolean) -> Unit = {},
    onHapticEnabledChange: (Boolean) -> Unit = {},
    onHapticIntensityChange: (com.xeno.mupa.core.model.HapticIntensity) -> Unit = {},
    onConnectListenBrainzToken: (String) -> Unit = {},
    onDisconnectListenBrainz: () -> Unit = {},
    onListenBrainzScrobbleChange: (Boolean) -> Unit = {},
    onPlayerSwipeSensitivityChange: (Int) -> Unit = {},
    onSplashScreenEnabledChange: (Boolean) -> Unit = {},
    onFlagshipHyperEngineChange: (Boolean) -> Unit = {},
    onDataSaverEnabledChange: (Boolean) -> Unit = {},
    onMupaEngineHiddenChange: (Boolean) -> Unit = {},
    onUnlockSecretFlagship: (String) -> Boolean = { false },
    onSecretFlagshipActiveChange: (Boolean) -> Unit = {},
    onRemoveSecretFlagship: () -> Unit = {},
    onOverdriveFlagsChange: (Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onOptimizeHyperEngineNow: () -> Unit = {},
    homeScrollToTopSignal: Int = 0,
    searchScrollToTopSignal: Int = 0,
    libraryScrollToTopSignal: Int = 0,
    accountScrollToTopSignal: Int = 0,
    onUpdateProfileIdentity: (String, Int) -> Unit = { _, _ -> },
    onPickProfileAvatarUri: (android.net.Uri) -> Unit = {},
    onClearProfileAvatar: () -> Unit = {},
    onToggleFollowArtist: (Artist) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onEditFavoriteArtists: () -> Unit,
    continueTrack: Track? = null,
    continueQueue: List<Track> = emptyList(),
    continueIndex: Int = 0,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    eqPreset: EqPreset = EqPreset.FLAT,
    eqGainsDb: List<Float> = EqPreset.FLAT.gainsDb,
    onSelectEqPreset: (EqPreset) -> Unit = {},
    onEqBandChange: (Int, Float) -> Unit = { _, _ -> },
    onResetEq: () -> Unit = {},
    audioFxConfig: com.xeno.mupa.playback.fx.MupaAudioFxConfig = com.xeno.mupa.playback.fx.MupaAudioFxConfig(),
    activeOutputRouteName: String = "Speaker HP",
    playbackSpeed: Float = 1.0f,
    onUpdateAudioFxConfig: (com.xeno.mupa.playback.fx.MupaAudioFxConfig) -> Unit = {},
    onApplyFxScenePreset: (com.xeno.mupa.playback.fx.MupaFxScenePreset) -> Unit = {},
    onResetAudioFx: () -> Unit = {},
    onRescanLocalFolders: () -> Unit = {},
    onClearAudioCache: () -> Unit = {},
    onClearImageAndLyricsCache: () -> Unit = {},
    onExportBackupUri: (android.net.Uri) -> Unit = {},
    onImportBackupUri: (android.net.Uri) -> Unit = {},
    onRepairMissingArtworks: () -> Unit = {},
    externalArtistToOpen: Artist? = null,
    onExternalArtistConsumed: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val tabOrder = MupaTopLevelDestination.entries.associate { it.route to it.ordinal }
    val stripArtist = uiState.preferences.stripArtistName
    val pendingArtistToOpen = remember { MutableStateFlow<Artist?>(null) }
    LaunchedEffect(externalArtistToOpen) {
        if (externalArtistToOpen != null) {
            pendingArtistToOpen.value = externalArtistToOpen
            onExternalArtistConsumed()
        }
    }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) onImportLocalFiles(uris)
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) onImportLocalFolder(treeUri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExportBackupUri(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackupUri(uri)
    }

    val launchFileImport: () -> Unit = {
        pickFilesLauncher.launch(LocalImportRules.SUPPORTED_MIME_TYPES)
    }
    val launchFolderImport: () -> Unit = {
        pickFolderLauncher.launch(null)
    }

    val subRoutes = setOf(
        MupaRoutes.SETTINGS,
        MupaRoutes.ATTRIBUTION,
        MupaRoutes.EQUALIZER,
    )

    NavHost(
        navController = navController,
        startDestination = MupaTopLevelDestination.HOME.route,
        modifier = modifier,
        enterTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in subRoutes) {
                // Buka Pengaturan / Atribusi / Equalizer: luncur halus dari kanan + fade + skala tenang
                slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                    initialOffsetX = { fullWidth -> (fullWidth * 0.28f).toInt() },
                ) + fadeIn(
                    animationSpec = MupaMotion.standardTween(220),
                ) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                )
            } else {
                val from = tabOrder[initialState.destination.route] ?: 0
                val to = tabOrder[targetRoute] ?: 0
                val direction = if (to >= from) 1 else -1
                slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationMediumMs),
                    initialOffsetX = { fullWidth -> (fullWidth / 12) * direction },
                ) + fadeIn(
                    animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
                )
            }
        },
        exitTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in subRoutes) {
                // Layar sebelumnya mundur lembut ke kiri dengan paralaks saat sub-layar dibuka
                slideOutHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                    targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                ) + fadeOut(
                    animationSpec = MupaMotion.standardTween(200),
                ) + scaleOut(
                    targetScale = 0.96f,
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                )
            } else {
                val from = tabOrder[initialState.destination.route] ?: 0
                val to = tabOrder[targetRoute] ?: 0
                val direction = if (to >= from) -1 else 1
                slideOutHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationMediumMs),
                    targetOffsetX = { fullWidth -> (fullWidth / 12) * direction },
                ) + fadeOut(
                    animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs),
                )
            }
        },
        popEnterTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in subRoutes) {
                // Kembali dari Pengaturan / Atribusi / Equalizer: layar asal masuk lembut dari kiri
                slideInHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(320),
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
                ) + fadeIn(
                    animationSpec = MupaMotion.standardTween(220),
                ) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = MupaMotion.emphasizedTween(320),
                )
            } else {
                fadeIn(animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs))
            }
        },
        popExitTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in subRoutes) {
                // v2.4 Predictive-Back-friendly: luncur keluar halus dengan depth scale lembut (tanpa overshoot)
                slideOutHorizontally(
                    animationSpec = MupaMotion.emphasizedTween(280),
                    targetOffsetX = { fullWidth -> (fullWidth * 0.24f).toInt() },
                ) + fadeOut(
                    animationSpec = MupaMotion.standardTween(180),
                ) + scaleOut(
                    targetScale = 0.94f,
                    animationSpec = MupaMotion.emphasizedTween(280),
                )
            } else {
                fadeOut(animationSpec = MupaMotion.standardTween(MupaMotion.DurationShortMs))
            }
        },
    ) {
        composable(MupaTopLevelDestination.HOME.route) {
            val vm: HomeViewModel = hiltViewModel()
            val homeState by vm.uiState.collectAsStateWithLifecycle()
            HomeScreen(
                uiState = homeState,
                stripArtistName = stripArtist,
                contentPadding = contentPadding,
                onPlayTrack = onPlayTracks,
                onReshuffleMix = vm::reshuffleMix,
                onRetry = vm::retry,
                onSelectMood = vm::selectMood,
                onRefreshRecommendations = vm::refreshRecommendations,
                onOpenArtist = { artist ->
                    pendingArtistToOpen.value = artist
                    navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                },
                onImportLocalFiles = launchFileImport,
                onImportLocalFolder = launchFolderImport,
                onToggleSource = onActiveSourceChange,
                onPlaySingleRadio = onPlayFromSearch,
                onToggleFavoriteTrack = vm::toggleFavoriteTrack,
                onToggleDownloadTrack = vm::toggleDownloadTrack,
                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                onCreatePlaylistWithTrack = vm::createPlaylistWithTrack,
                onCreateOfflinePlaylist = vm::createOfflinePlaylist,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                continueTrack = continueTrack,
                continueQueue = continueQueue,
                continueIndex = continueIndex,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                isDeviceOffline = uiState.isDeviceOffline,
                scrollToTopSignal = homeScrollToTopSignal,
            )
        }
        composable(MupaTopLevelDestination.SEARCH.route) {
            val vm: SearchViewModel = hiltViewModel()
            val searchState by vm.uiState.collectAsStateWithLifecycle()
            val pendingArtist by pendingArtistToOpen.collectAsStateWithLifecycle()
            LaunchedEffect(pendingArtist) {
                val target = pendingArtist ?: return@LaunchedEffect
                pendingArtistToOpen.value = null
                vm.openArtist(target)
            }
            SearchScreen(
                uiState = searchState,
                stripArtistName = stripArtist,
                currentPlayingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onQueryChange = vm::onQueryChange,
                onSelectScope = vm::onSelectScope,
                onSelectSmartFilter = vm::onSelectSmartFilter,
                onToggleSpotifyOnlyFilter = vm::onToggleSpotifyOnlyFilter,
                onSelectSearchRegion = vm::onSelectSearchRegion,
                onToggleSource = vm::onToggleSource,
                onSwitchSource = vm::onSwitchSource,
                onSubmitQuery = vm::onSubmitQuery,
                onTriggerMaxSearch = vm::triggerMaxSearch,
                onRemoveRecent = vm::onRemoveRecent,
                onRemoveRecentTrack = vm::onRemoveRecentTrack,
                onClearAllRecent = vm::onClearAllRecent,
                onPlayTrack = { tracks, idx ->
                    tracks.getOrNull(idx)?.let { vm.recordRecentTrack(it) }
                    onPlayTracks(tracks, idx)
                },
                onPlayFromSearch = { track ->
                    vm.recordRecentTrack(track)
                    onPlayFromSearch(track)
                },
                onPlayShuffled = onPlayShuffled,
                onOpenArtist = vm::openArtist,
                onOpenRelease = vm::openRelease,
                onToggleSaveRelease = vm::toggleSaveRelease,
                onCloseDetail = vm::closeDetail,
                onRetry = vm::retry,
                onImportLocalFiles = launchFileImport,
                favoriteArtists = uiState.followedArtists,
                followedArtistIds = uiState.preferences.followedArtistIds,
                onToggleFollowArtist = onToggleFollowArtist,
                onToggleFavoriteTrack = vm::toggleFavoriteTrack,
                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                onCreatePlaylistWithTrack = vm::createPlaylistWithTrack,
                onToggleDownloadTrack = vm::toggleDownloadTrack,
                onDownloadTracks = vm::downloadTracks,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                scrollToTopSignal = searchScrollToTopSignal,
            )
        }
        composable(MupaTopLevelDestination.LIBRARY.route) {
            val vm: LibraryViewModel = hiltViewModel()
            val libraryState by vm.uiState.collectAsStateWithLifecycle()
            LibraryScreen(
                uiState = libraryState,
                stripArtistName = stripArtist,
                currentPlayingTrackId = currentPlayingTrackId,
                contentPadding = contentPadding,
                onSwitchSource = vm::switchSource,
                onOpenCategory = vm::openCategory,
                onCloseCategory = vm::closeCategory,
                onSelectSort = vm::selectSort,
                onSetFavoritesOnly = vm::setFavoritesOnly,
                onImportLocalFiles = launchFileImport,
                onImportLocalFolder = launchFolderImport,
                onRescanFolders = vm::rescanFolders,
                onRemoveFolder = vm::removeFolder,
                onResetLocalLibrary = vm::resetLocalLibrary,
                onRemoveLocalTrack = vm::removeLocalTrack,
                onToggleFavoriteTrack = vm::toggleLocalFavorite,
                onRemoveFavoritesBatch = vm::removeFavoritesBatch,
                onAddTracksToPlaylist = vm::addTracksToPlaylist,
                onCreatePlaylist = vm::createPlaylist,
                onDeletePlaylist = vm::deletePlaylist,
                onRenamePlaylist = vm::renamePlaylist,
                onTogglePinPlaylist = vm::togglePinPlaylist,
                onSetPlaylistCover = vm::setPlaylistCustomCover,
                onMoveTrackInPlaylist = vm::moveTrackInPlaylist,
                onTogglePinCollection = vm::togglePinCollection,
                onRemoveSavedCollection = vm::removeSavedCollection,
                onCloneSavedCollection = vm::cloneSavedCollectionToPlaylist,
                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                onRemoveTrackFromPlaylist = vm::removeTrackFromPlaylist,
                onCreatePlaylistWithTrack = vm::createPlaylistWithTrack,
                onCreateOfflinePlaylist = { name, tracks -> vm.createOfflinePlaylist(name, tracks) },
                onPlaylistAddQueryChange = vm::onPlaylistAddQueryChange,
                onClearPlaylistAddSearch = vm::clearPlaylistAddSearch,
                onImportPlaylistFromLink = vm::importPlaylistFromLink,
                onClearPlaylistImportFeedback = vm::clearPlaylistImportFeedback,
                onToggleDownloadTrack = vm::toggleDownloadTrack,
                onDownloadTracks = vm::downloadTracks,
                onDownloadMissingOfflineLyrics = vm::downloadMissingOfflineLyrics,
                onClearAllDownloads = vm::clearAllDownloads,
                onCancelDownload = vm::cancelDownload,
                onRetryFailedDownloads = vm::retryFailedDownloads,
                onDismissFailedDownloads = vm::dismissFailedDownloads,
                onBatchArtistQueryChange = vm::onBatchArtistQueryChange,
                onSelectBatchArtist = vm::selectBatchArtist,
                onClearBatchArtistSelection = vm::clearBatchArtistSelection,
                onSelectFilterChip = vm::selectFilterChip,
                onToggleGridView = vm::toggleGridView,
                onPlayTrack = onPlayTracks,
                onPlayShuffled = onPlayShuffled,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onOpenArtist = { artist ->
                    pendingArtistToOpen.value = artist
                    navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                },
                onRetry = vm::retry,
                scrollToTopSignal = libraryScrollToTopSignal,
            )
        }
        composable(MupaTopLevelDestination.ACCOUNT.route) {
            AccountScreen(
                preferences = uiState.preferences,
                favoriteArtists = uiState.favoriteArtists,
                followedArtists = uiState.followedArtists,
                totalTracksCount = uiState.totalTracksCount,
                favoriteTracksCount = uiState.favoriteTracksCount,
                contentPadding = contentPadding,
                onEditFavoriteArtists = onEditFavoriteArtists,
                onOpenSettings = { navController.navigate(MupaRoutes.SETTINGS) },
                listeningStats = uiState.listeningStats,
                onUpdateProfileIdentity = onUpdateProfileIdentity,
                onPickProfileAvatarUri = onPickProfileAvatarUri,
                onClearProfileAvatar = onClearProfileAvatar,
                onOpenEqualizer = { navController.navigate(MupaRoutes.EQUALIZER) },
                onOpenAttribution = { navController.navigate(MupaRoutes.ATTRIBUTION) },
                onPlayTrack = onPlayTracks,
                onOpenArtist = { artist ->
                    pendingArtistToOpen.value = artist
                    navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                },
                scrollToTopSignal = accountScrollToTopSignal,
            )
        }
        composable(MupaRoutes.SETTINGS) {
            SettingsScreen(
                preferences = uiState.preferences,
                hardwareProfile = uiState.hardwareProfile,
                connectedFoldersCount = uiState.connectedFoldersCount,
                audioCacheBytes = uiState.audioCacheBytes,
                statusMessage = uiState.settingsStatusMessage,
                onBack = { navController.popBackStack() },
                onGlassStyleChange = onGlassStyleChange,
                onThemePresetChange = onThemePresetChange,
                onMascotEnabledChange = onMascotEnabledChange,
                onAppIconStyleChange = onAppIconStyleChange,
                onFullPlayerStyleChange = onFullPlayerStyleChange,
                onTopSheetStyleChange = onTopSheetStyleChange,
                onSearchRegionChange = onSearchRegionChange,
                onOledModeChange = onOledModeChange,
                onUltraDynamicChange = onAuroraEnabledChange,
                onPerformanceModeChange = onPerformanceModeChange,
                onStripArtistNameChange = onStripArtistNameChange,
                onOpenEqualizer = { navController.navigate(MupaRoutes.EQUALIZER) },
                eqPresetLabel = eqPreset.label,
                eqGainsDb = eqGainsDb,
                audioFxConfig = audioFxConfig,
                activeOutputRouteName = activeOutputRouteName,
                playbackSpeed = playbackSpeed,
                onUpdateAudioFxConfig = onUpdateAudioFxConfig,
                onApplyFxScenePreset = onApplyFxScenePreset,
                onResetAudioFx = onResetAudioFx,
                onCrossfadeSecondsChange = onCrossfadeSecondsChange,
                onSuperCrossfadeEnabledChange = onSuperCrossfadeEnabledChange,
                onHapticEnabledChange = onHapticEnabledChange,
                onHapticIntensityChange = onHapticIntensityChange,
                onConnectListenBrainzToken = onConnectListenBrainzToken,
                onDisconnectListenBrainz = onDisconnectListenBrainz,
                onListenBrainzScrobbleChange = onListenBrainzScrobbleChange,
                onPlayerSwipeSensitivityChange = onPlayerSwipeSensitivityChange,
                onSplashScreenEnabledChange = onSplashScreenEnabledChange,
                onFlagshipHyperEngineChange = onFlagshipHyperEngineChange,
                onDataSaverEnabledChange = onDataSaverEnabledChange,
                onMupaEngineHiddenChange = onMupaEngineHiddenChange,
                onUnlockSecretFlagship = onUnlockSecretFlagship,
                onSecretFlagshipActiveChange = onSecretFlagshipActiveChange,
                onRemoveSecretFlagship = onRemoveSecretFlagship,
                onOverdriveFlagsChange = onOverdriveFlagsChange,
                onOptimizeHyperEngineNow = onOptimizeHyperEngineNow,
                onClearAudioCache = onClearAudioCache,
                onImportLocalFolder = launchFolderImport,
                onRescanLocalFolders = onRescanLocalFolders,
                onExportBackup = { exportBackupLauncher.launch("mupa-backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("*/*")) },
                onClearImageAndLyricsCache = onClearImageAndLyricsCache,
                artworkRepairProgress = uiState.artworkRepairProgress,
                onRepairMissingArtworks = onRepairMissingArtworks,
                onOpenAttribution = { navController.navigate(MupaRoutes.ATTRIBUTION) },
            )
        }
        composable(MupaRoutes.ATTRIBUTION) {
            AttributionScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(MupaRoutes.EQUALIZER) {
            MupaEqualizerOverlay(
                activePreset = eqPreset,
                bandGainsDb = eqGainsDb,
                onSelectPreset = onSelectEqPreset,
                onBandGainChange = onEqBandChange,
                onReset = onResetEq,
                onClose = { navController.popBackStack() },
            )
        }
    }
}
