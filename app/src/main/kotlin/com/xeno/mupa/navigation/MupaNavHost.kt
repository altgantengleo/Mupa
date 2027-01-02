package com.xeno.mupa.navigation

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.local.LocalImportRules
import com.xeno.mupa.ui.MupaAppViewModel
import com.xeno.mupa.ui.player.MupaEqualizerOverlay
import com.xeno.mupa.ui.player.MupaPlayerViewModel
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

/** Hitungan per tab; naik tiap tab yang sedang terbuka ditekan lagi, lalu layarnya menggulir ke atas. */
class TabScrollSignals {
    private val counts = MupaTopLevelDestination.entries.associateWith { mutableIntStateOf(0) }

    operator fun get(tab: MupaTopLevelDestination): Int = counts.getValue(tab).intValue

    fun send(tab: MupaTopLevelDestination) {
        counts.getValue(tab).intValue += 1
    }
}

private val TabOrder = MupaTopLevelDestination.entries.associate { it.route to it.ordinal }
private val SubRoutes = setOf(MupaRoutes.SETTINGS, MupaRoutes.ATTRIBUTION, MupaRoutes.EQUALIZER)

/**
 * Tiap layar mengambil sendiri keadaan yang dipakainya dari ViewModel. Dengan begitu daftar layar di bawah
 * tidak dibangun ulang setiap kali pemutar berubah.
 */
@Composable
fun MupaNavHost(
    navController: NavHostController,
    appViewModel: MupaAppViewModel,
    playerViewModel: MupaPlayerViewModel,
    contentPadding: PaddingValues,
    scrollToTop: TabScrollSignals,
    isPlayerOpen: () -> Boolean,
    shortcut: com.xeno.mupa.MupaShortcut?,
    onShortcutOpened: () -> Unit,
    externalArtistToOpen: Artist?,
    onExternalArtistConsumed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var opensFirstMix by remember { mutableStateOf(false) }
    var opensDownloads by remember { mutableStateOf(false) }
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
        if (uris.isNotEmpty()) appViewModel.importLocalFiles(uris)
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri ->
        if (treeUri != null) appViewModel.importLocalFolder(treeUri)
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val sound = playerViewModel.uiState.value
            appViewModel.exportBackupToUri(uri = uri, eqPreset = sound.eqPreset, eqGainsDb = sound.eqGainsDb)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            appViewModel.importBackupFromUri(uri) { preset, gains ->
                playerViewModel.selectEqPreset(preset)
                gains.forEachIndexed { band, gain -> playerViewModel.updateEqBand(band, gain) }
            }
        }
    }

    val launchFileImport: () -> Unit = {
        pickFilesLauncher.launch(LocalImportRules.SUPPORTED_MIME_TYPES)
    }
    val launchFolderImport: () -> Unit = {
        pickFolderLauncher.launch(null)
    }

    NavHost(
        navController = navController,
        startDestination = MupaTopLevelDestination.HOME.route,
        modifier = modifier,
        enterTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in SubRoutes) {
                MupaMotion.pushEnterTransition()
            } else {
                val from = TabOrder[initialState.destination.route] ?: 0
                val to = TabOrder[targetRoute] ?: 0
                val direction = if (to >= from) 1 else -1
                MupaMotion.tabDepthEnterTransition(direction)
            }
        },
        exitTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in SubRoutes) {
                MupaMotion.pushExitTransition()
            } else {
                val from = TabOrder[initialState.destination.route] ?: 0
                val to = TabOrder[targetRoute] ?: 0
                val direction = if (to >= from) -1 else 1
                MupaMotion.tabDepthExitTransition(direction)
            }
        },
        popEnterTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in SubRoutes) {
                MupaMotion.popEnterTransition()
            } else {
                fadeIn(animationSpec = MupaMotion.effectsDefaultSpring()) +
                    scaleIn(initialScale = 0.985f, animationSpec = MupaMotion.spatialDefaultSpring())
            }
        },
        popExitTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in SubRoutes) {
                MupaMotion.popExitTransition()
            } else {
                fadeOut(animationSpec = MupaMotion.effectsFastSpring())
            }
        },
    ) {
        composable(MupaTopLevelDestination.HOME.route) {
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
            val vm: HomeViewModel = hiltViewModel()
            val homeState by vm.uiState.collectAsStateWithLifecycle()
            val dayMemory by vm.dayMemory.collectAsStateWithLifecycle()
            var openedMemory by remember { mutableStateOf<java.time.LocalDate?>(null) }
            val context = LocalContext.current
            LifecycleResumeEffect(vm) {
                vm.onHomeShown()
                onPauseOrDispose {}
            }
            val kita: com.xeno.mupa.ui.kita.MixKitaViewModel = hiltViewModel()
            val kitaState by kita.state.collectAsStateWithLifecycle()
            com.xeno.mupa.ui.kita.BehindMixKita(kitaState.isOpen) { HomeScreen(
                uiState = homeState,
                stripArtistName = uiState.preferences.stripArtistName,
                contentPadding = contentPadding,
                onPlayTrack = playerViewModel::playQueue,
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
                onToggleSource = appViewModel::setActiveSource,
                onPlaySingleRadio = playerViewModel::playFromSearch,
                onToggleFavoriteTrack = vm::toggleFavoriteTrack,
                onToggleDownloadTrack = vm::toggleDownloadTrack,
                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                onCreatePlaylistWithTrack = vm::createPlaylistWithTrack,
                onCreateOfflinePlaylist = vm::createOfflinePlaylist,
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
                continueTrack = playerState.currentTrack,
                continueQueue = playerState.queue,
                continueIndex = playerState.currentIndex,
                onSkipNext = playerViewModel::skipNext,
                onSkipPrevious = { playerViewModel.skipPrevious(allowRestart = false) },
                isDeviceOffline = uiState.isDeviceOffline,
                scrollToTopSignal = scrollToTop[MupaTopLevelDestination.HOME],
                onRefreshMix = vm::refreshMix,
                onSaveMix = vm::saveMix,
                onDownloadTracks = vm::downloadTracks,
                onMixOpened = vm::onMixOpened,
                onMixClosed = vm::onMixClosed,
                isPlayerOpen = isPlayerOpen,
                isPlayingNow = playerState.showsPause,
                isLoadingNow = playerState.showsBuffering && playerState.showsPause,
                onPause = playerViewModel::togglePlayPause,
                onResume = playerViewModel::resumePlayback,
                dayMemory = dayMemory,
                onOpenDayMemory = { openedMemory = it.date },
                onHideDayMemory = { com.xeno.mupa.data.stats.DayMemoryCardPrefs.hideToday(context) },
                opensFirstMix = opensFirstMix,
                onFirstMixOpened = { opensFirstMix = false },
                onOpenMixKita = kita::open,
            ) }
            com.xeno.mupa.ui.kita.MixKitaHost(
                viewModel = kita,
                state = kitaState,
                playingTrackId = playerState.currentTrack?.id,
                contentPadding = contentPadding,
                scrollToTopSignal = scrollToTop[MupaTopLevelDestination.HOME],
                isPlayerOpen = isPlayerOpen,
                onPlay = playerViewModel::playQueue,
                onSave = vm::saveMix,
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
            )
            openedMemory?.let { date ->
                val stats by vm.listeningStats.collectAsStateWithLifecycle()
                com.xeno.mupa.ui.wrapped.MusicJournalDialog(
                    stats = stats,
                    onPlay = { queue -> playerViewModel.playQueue(queue, 0) },
                    onDismiss = {
                        openedMemory = null
                        com.xeno.mupa.data.stats.DayMemoryCardPrefs.hideToday(context)
                    },
                    openAt = date,
                )
            }
        }
        composable(MupaTopLevelDestination.SEARCH.route) {
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            val playingTrackId by rememberPlayingTrackId(playerViewModel)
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
                stripArtistName = uiState.preferences.stripArtistName,
                currentPlayingTrackId = playingTrackId,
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
                    playerViewModel.playQueue(tracks, idx)
                },
                onPlayFromSearch = { track ->
                    vm.recordRecentTrack(track)
                    playerViewModel.playFromSearch(track)
                },
                onPlayShuffled = playerViewModel::playShuffled,
                onOpenArtist = vm::openArtist,
                onOpenRelease = vm::openRelease,
                onToggleSaveRelease = vm::toggleSaveRelease,
                onCloseDetail = vm::closeDetail,
                onRetry = vm::retry,
                onImportLocalFiles = launchFileImport,
                favoriteArtists = uiState.followedArtists,
                followedArtistIds = uiState.preferences.followedArtistIds,
                onToggleFollowArtist = appViewModel::toggleFollowArtist,
                onToggleFavoriteTrack = vm::toggleFavoriteTrack,
                onAddTrackToPlaylist = vm::addTrackToPlaylist,
                onCreatePlaylistWithTrack = vm::createPlaylistWithTrack,
                onToggleDownloadTrack = vm::toggleDownloadTrack,
                onDownloadTracks = vm::downloadTracks,
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
                scrollToTopSignal = scrollToTop[MupaTopLevelDestination.SEARCH],
            )
        }
        composable(MupaTopLevelDestination.LIBRARY.route) {
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            val playingTrackId by rememberPlayingTrackId(playerViewModel)
            val vm: LibraryViewModel = hiltViewModel()
            val libraryState by vm.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(opensDownloads) {
                if (opensDownloads) {
                    vm.closeCategory()
                    vm.selectFilterChip(com.xeno.mupa.ui.screens.LibraryFilterChip.DOWNLOADS)
                    opensDownloads = false
                }
            }
            LibraryScreen(
                uiState = libraryState,
                stripArtistName = uiState.preferences.stripArtistName,
                currentPlayingTrackId = playingTrackId,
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
                onToggleFavoriteTrack = vm::toggleFavoriteTrack,
                onRemoveFavoritesBatch = vm::removeFavoritesBatch,
                onAddTracksToPlaylist = vm::addTracksToPlaylist,
                onCreatePlaylist = vm::createPlaylist,
                onDeletePlaylist = vm::deletePlaylist,
                onSaveSmartPlaylist = vm::saveSmartPlaylist,
                onDeleteSmartPlaylist = vm::deleteSmartPlaylist,
                onCountSmartMatches = vm::countSmartMatches,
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
                onToggleDownloadsPaused = vm::toggleDownloadsPaused,
                onRetryFailedDownloads = vm::retryFailedDownloads,
                onDismissFailedDownloads = vm::dismissFailedDownloads,
                onBatchArtistQueryChange = vm::onBatchArtistQueryChange,
                onSelectBatchArtist = vm::selectBatchArtist,
                onClearBatchArtistSelection = vm::clearBatchArtistSelection,
                onSelectFilterChip = vm::selectFilterChip,
                onToggleGridView = vm::toggleGridView,
                onPlayTrack = playerViewModel::playQueue,
                onPlayShuffled = playerViewModel::playShuffled,
                onPlayNext = playerViewModel::playNext,
                onAddToQueue = playerViewModel::addToQueue,
                onOpenArtist = { artist ->
                    pendingArtistToOpen.value = artist
                    navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                },
                onRetry = vm::retry,
                scrollToTopSignal = scrollToTop[MupaTopLevelDestination.LIBRARY],
            )
        }
        composable(MupaTopLevelDestination.ACCOUNT.route) {
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            AccountScreen(
                preferences = uiState.preferences,
                favoriteArtists = uiState.favoriteArtists,
                followedArtists = uiState.followedArtists,
                activeSourceTracks = uiState.activeSourceTracks,
                favoriteTracks = uiState.favoriteTracks,
                totalTracksCount = uiState.totalTracksCount,
                favoriteTracksCount = uiState.favoriteTracksCount,
                contentPadding = contentPadding,
                onEditFavoriteArtists = appViewModel::openEditFavoriteArtists,
                onToggleFollowArtist = appViewModel::toggleFollowArtist,
                onOpenSettings = { navController.navigate(MupaRoutes.SETTINGS) },
                listeningStats = uiState.listeningStats,
                onUpdateProfileIdentity = appViewModel::setProfileIdentity,
                onPickProfileAvatarUri = appViewModel::setProfileAvatarUri,
                onClearProfileAvatar = appViewModel::clearProfileAvatar,
                onOpenEqualizer = { navController.navigate(MupaRoutes.EQUALIZER) },
                onOpenAttribution = { navController.navigate(MupaRoutes.ATTRIBUTION) },
                onPlayTrack = playerViewModel::playQueue,
                onOpenArtist = { artist ->
                    pendingArtistToOpen.value = artist
                    navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                },
                scrollToTopSignal = scrollToTop[MupaTopLevelDestination.ACCOUNT],
            )
        }
        composable(MupaRoutes.SETTINGS) {
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current
            SettingsScreen(
                preferences = uiState.preferences,
                hardwareProfile = uiState.hardwareProfile,
                connectedFoldersCount = uiState.connectedFoldersCount,
                audioCacheBytes = uiState.audioCacheBytes,
                statusMessage = uiState.settingsStatusMessage,
                onBack = { navController.popBackStack() },
                onGlassStyleChange = appViewModel::setGlassStyle,
                onCrystalGlassTuningChange = appViewModel::setCrystalGlassTuning,
                onThemePresetChange = appViewModel::setThemePreset,
                onMascotEnabledChange = appViewModel::setMascotEnabled,
                onAppIconStyleChange = { style ->
                    appViewModel.setAppIconStyle(style)
                    com.xeno.mupa.ui.theme.MupaAppIconSwitcher.applyIcon(context.applicationContext, style)
                },
                onFullPlayerStyleChange = appViewModel::setFullPlayerStyle,
                onTopSheetStyleChange = appViewModel::setTopSheetStyle,
                onSearchRegionChange = appViewModel::setSearchRegion,
                onAppLanguageChange = { language ->
                    appViewModel.setAppLanguage(language)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        quietly {
                            context.applicationContext.getSystemService(android.app.LocaleManager::class.java)
                                ?.applicationLocales = android.os.LocaleList.forLanguageTags(language.bcp47Tag)
                        }
                    }
                },
                onOledModeChange = appViewModel::setOledMode,
                onUltraDynamicChange = appViewModel::setAuroraEnabled,
                onPerformanceModeChange = appViewModel::setPerformanceMode,
                onStripArtistNameChange = appViewModel::setStripArtistName,
                onOpenEqualizer = { navController.navigate(MupaRoutes.EQUALIZER) },
                eqPresetLabel = playerState.eqPreset.label,
                eqGainsDb = playerState.eqGainsDb,
                eqSubBassDb = playerState.eqSubBassDb,
                audioFxConfig = playerState.audioFxConfig,
                activeOutputRouteName = playerState.activeAudioProfileLabel,
                activeAudioProfileKey = playerState.activeAudioProfileKey,
                activeAudioProfileKind = playerState.activeAudioProfileKind,
                isActiveAudioProfileSaved = playerState.isActiveAudioProfileSaved,
                savedAudioProfiles = playerState.savedAudioProfiles,
                playbackSpeed = playerState.playbackSpeed,
                onUpdateAudioFxConfig = playerViewModel::updateAudioFxConfig,
                onApplyFxScenePreset = playerViewModel::applyFxScenePreset,
                onResetAudioFx = playerViewModel::resetAudioFx,
                onCopyAudioProfileFrom = playerViewModel::copyAudioProfileFrom,
                onResetAndDeleteActiveAudioProfile = playerViewModel::resetAndDeleteActiveAudioProfile,
                onCrossfadeSecondsChange = appViewModel::setCrossfadeSeconds,
                onSuperCrossfadeEnabledChange = appViewModel::setSuperCrossfadeEnabled,
                onHapticEnabledChange = appViewModel::setHapticEnabled,
                onHapticIntensityChange = appViewModel::setHapticIntensity,
                onConnectListenBrainzToken = appViewModel::connectListenBrainzToken,
                onDisconnectListenBrainz = appViewModel::disconnectListenBrainz,
                onListenBrainzScrobbleChange = appViewModel::setListenBrainzScrobbleEnabled,
                onPlayerSwipeSensitivityChange = appViewModel::setPlayerSwipeSensitivity,
                onSplashScreenEnabledChange = appViewModel::setSplashScreenEnabled,
                onFlagshipHyperEngineChange = appViewModel::setFlagshipHyperEngineEnabled,
                onDataSaverEnabledChange = appViewModel::setDataSaverEnabled,
                onMupaEngineHiddenChange = appViewModel::setMupaEngineHidden,
                onUnlockSecretFlagship = appViewModel::unlockSecretFlagshipWithCode,
                onSecretFlagshipActiveChange = appViewModel::setSecretFlagshipActive,
                onRemoveSecretFlagship = appViewModel::removeSecretFlagship,
                onOverdriveFlagsChange = appViewModel::setOverdriveFlags,
                onOptimizeHyperEngineNow = appViewModel::optimizeHyperEngineNow,
                onClearAudioCache = appViewModel::clearAudioCache,
                onImportLocalFolder = launchFolderImport,
                onRescanLocalFolders = appViewModel::rescanLocalFolders,
                onExportBackup = { exportBackupLauncher.launch("mupa-backup.json") },
                onImportBackup = { importBackupLauncher.launch(arrayOf("*/*")) },
                onClearImageAndLyricsCache = appViewModel::clearImageAndLyricsCache,
                artworkRepairProgress = uiState.artworkRepairProgress,
                onRepairMissingArtworks = appViewModel::repairMissingArtworks,
                onOpenAttribution = { navController.navigate(MupaRoutes.ATTRIBUTION) },
            )
        }
        composable(MupaRoutes.ATTRIBUTION) {
            AttributionScreen(
                onBack = { navController.popBackStack() },
            )
        }
        composable(MupaRoutes.EQUALIZER) {
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()
            MupaEqualizerOverlay(
                activePreset = playerState.eqPreset,
                bandGainsDb = playerState.eqGainsDb,
                onSelectPreset = playerViewModel::selectEqPreset,
                onBandGainChange = playerViewModel::updateEqBand,
                onReset = playerViewModel::resetEq,
                onClose = { navController.popBackStack() },
                subBassPunchDb = playerState.eqSubBassDb,
                onSubBassPunchChange = playerViewModel::setSubBassPunchDb,
                activeAudioProfileLabel = playerState.activeAudioProfileLabel,
                volumeBoostPercent = playerState.volumeBoostPercent,
                onVolumeBoostChange = playerViewModel::setVolumeBoostPercent,
                playbackSpeed = playerState.playbackSpeed,
                onPlaybackSpeedChange = playerViewModel::setPlaybackSpeed,
                playbackPitch = playerState.playbackPitch,
                onPlaybackPitchChange = playerViewModel::setPlaybackPitch,
                onApplySpeedAndPitch = playerViewModel::applySpeedAndPitch,
                isPerSongTuningEnabled = playerState.isPerSongTuningEnabled,
                onTogglePerSongTuning = playerViewModel::togglePerSongTuning,
                autoEqQuery = playerState.autoEqQuery,
                autoEqResults = playerState.autoEqResults,
                isSearchingAutoEq = playerState.isSearchingAutoEq,
                activeAutoEqName = playerState.activeAutoEqName,
                onAutoEqQueryChange = playerViewModel::onAutoEqQueryChange,
                onApplyAutoEqEntry = playerViewModel::applyAutoEqEntry,
                activeOutputRouteName = playerState.activeOutputRouteName,
                activeOutputCodecLabel = playerState.activeOutputCodecLabel,
            )
        }
    }

    // Sesudah NavHost, karena tujuan navigasi baru ada setelah grafiknya dipasang.
    LaunchedEffect(shortcut) {
        when (shortcut ?: return@LaunchedEffect) {
            com.xeno.mupa.MupaShortcut.RESUME -> Unit
            com.xeno.mupa.MupaShortcut.SEARCH -> navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
            com.xeno.mupa.MupaShortcut.MIX -> {
                opensFirstMix = true
                navController.navigateToTopLevel(MupaTopLevelDestination.HOME)
            }
            com.xeno.mupa.MupaShortcut.DOWNLOADS -> {
                opensDownloads = true
                navController.navigateToTopLevel(MupaTopLevelDestination.LIBRARY)
            }
        }
        onShortcutOpened()
    }
}

/** Hanya ikut berubah saat lagunya berganti, bukan pada setiap perubahan kecil pemutar. */
@Composable
private fun rememberPlayingTrackId(playerViewModel: MupaPlayerViewModel): State<String?> {
    val playerState = playerViewModel.uiState.collectAsStateWithLifecycle()
    return remember(playerState) { derivedStateOf { playerState.value.currentTrack?.id } }
}
