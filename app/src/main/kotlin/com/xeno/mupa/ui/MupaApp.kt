package com.xeno.mupa.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.clip
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.os.Build
import com.xeno.mupa.core.designsystem.component.MupaProgressiveTopStatusBar
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.component.mupaBackdropSource
import com.xeno.mupa.core.designsystem.component.rememberMupaBackdropState
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.haptic.rememberMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaHomeTopBlurAlpha
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.LocalPlayerChromeInsets
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.PlayerChromeInsets
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.navigation.MupaFloatingBottomBar
import com.xeno.mupa.navigation.MupaNavHost
import com.xeno.mupa.navigation.MupaTopLevelDestination
import com.xeno.mupa.navigation.navigateToTopLevel
import com.xeno.mupa.ui.components.MupaSplashOverlay
import com.xeno.mupa.ui.onboarding.ArtistOnboardingScreen
import com.xeno.mupa.ui.onboarding.ArtistOnboardingViewModel
import com.xeno.mupa.ui.player.MupaPlayerMorphMath
import com.xeno.mupa.ui.player.MupaPlayerOverlayHost
import com.xeno.mupa.ui.player.MupaPlayerSheetState
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.PlayerOverlayPane
import com.xeno.mupa.ui.player.rememberMupaPlayerSheetState

@Composable
fun MupaApp(
    uiState: MupaAppUiState,
    playerState: MupaPlayerUiState,
    openNowPlayingSignal: Int = 0,
    shortcut: com.xeno.mupa.MupaShortcut? = null,
    onShortcutOpened: () -> Unit = {},
    onExitApp: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayFromSearch: (Track) -> Unit = { onPlayTracks(listOf(it), 0) },
    onStartSimilarRadio: (Track) -> Unit = onPlayFromSearch,
    onPlayShuffled: (List<Track>, com.xeno.mupa.core.model.QueueSource) -> Unit = { tracks, _ -> onPlayTracks(tracks, 0) },
    onActiveSourceChange: (com.xeno.mupa.core.model.AudioSourceType) -> Unit = {},
    onImportLocalFiles: (List<android.net.Uri>) -> Unit = {},
    onImportLocalFolder: (android.net.Uri) -> Unit = {},
    onGlassStyleChange: (GlassStyle) -> Unit,
    onCrystalGlassTuningChange: (Float, Float, Float, Boolean) -> Unit = { _, _, _, _ -> },
    onThemePresetChange: (com.xeno.mupa.core.model.MupaThemePreset) -> Unit = {},
    onMascotEnabledChange: (Boolean) -> Unit = {},
    onAppIconStyleChange: (com.xeno.mupa.core.model.MupaAppIconStyle) -> Unit = {},
    onFullPlayerStyleChange: (com.xeno.mupa.core.model.FullPlayerStyle) -> Unit = {},
    onTopSheetStyleChange: (TopSheetStyle) -> Unit = {},
    onSearchRegionChange: (com.xeno.mupa.core.model.SearchRegion) -> Unit = {},
    onAppLanguageChange: (com.xeno.mupa.core.model.MupaAppLanguage) -> Unit = {},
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
    onUpdateProfileIdentity: (String, Int) -> Unit = { _, _ -> },
    onPickProfileAvatarUri: (android.net.Uri) -> Unit = {},
    onClearProfileAvatar: () -> Unit = {},
    onToggleFollowArtist: (com.xeno.mupa.core.model.Artist) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    onOpenEditFavoriteArtists: () -> Unit,
    onCloseEditFavoriteArtists: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onResumePlayback: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSwipeSkipPrevious: () -> Unit = onSkipPrevious,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownloadCurrent: () -> Unit = {},
    onOpenOverlay: (PlayerOverlayPane) -> Unit,
    onCloseOverlay: () -> Unit,
    onOpenCinema: () -> Unit = {},
    onCloseCinema: () -> Unit = {},
    onRetryLyrics: () -> Unit = {},
    onSelectLyricsProvider: (String) -> Unit = {},
    onImportLyricsUri: (android.net.Uri) -> Unit = {},
    positionProvider: () -> Long = { playerState.positionMs },
    onAdjustLyricsOffset: (Long) -> Unit,
    onResetLyricsOffset: () -> Unit,
    onAutoSyncLyricsOffset: () -> Unit = {},
    onCycleSleepTimer: () -> Unit,
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onAdjustSleepTimer: (Int) -> Unit = {},
    onToggleSleepTimerPaused: () -> Unit = {},
    onCyclePlaybackSpeed: () -> Unit = {},
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onSetPlaybackPitch: (Float) -> Unit = {},
    onApplySpeedAndPitch: (Float, Float) -> Unit = { _, _ -> },
    onSubBassPunchChange: (Float) -> Unit = {},
    onVolumeBoostChange: (Int) -> Unit = {},
    onSelectEqPreset: (com.xeno.mupa.playback.eq.EqPreset) -> Unit,
    onEqBandChange: (Int, Float) -> Unit,
    onResetEq: () -> Unit,
    onUpdateAudioFxConfig: (com.xeno.mupa.playback.fx.MupaAudioFxConfig) -> Unit = {},
    onApplyFxScenePreset: (com.xeno.mupa.playback.fx.MupaFxScenePreset) -> Unit = {},
    onResetAudioFx: () -> Unit = {},
    onCopyAudioProfileFrom: (String) -> Unit = {},
    onResetAndDeleteActiveAudioProfile: () -> Unit = {},
    onTogglePerSongTuning: () -> Unit = {},
    onAutoEqQueryChange: (String) -> Unit = {},
    onApplyAutoEqEntry: (com.xeno.mupa.data.audio.AutoEqHeadphoneEntry) -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearUpcomingQueue: () -> Unit = {},
    onOptimizeQueueByBpm: () -> Unit = {},
    onToggleSmartPicker: () -> Unit = {},
    onClearManualQueue: () -> Unit = {},
    onRescanLocalFolders: () -> Unit = {},
    onClearAudioCache: () -> Unit = {},
    onClearImageAndLyricsCache: () -> Unit = {},
    onExportBackupUri: (android.net.Uri) -> Unit = {},
    onImportBackupUri: (android.net.Uri) -> Unit = {},
    onRepairMissingArtworks: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showSplashIntro by rememberSaveable { mutableStateOf(true) }

    if (!uiState.isReady) {
        // Sistem Android SplashScreen menahan frame sampai DataStore siap,
        // sehingga jika Splash Screen OFF tidak ada kilatan animasi sama sekali.
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    LaunchedEffect(uiState.preferences.splashScreenEnabled) {
        if (!uiState.preferences.splashScreenEnabled) {
            showSplashIntro = false
        }
    }

    // Onboarding Artis Favorit wajib saat pertama kali dibuka
    if (!uiState.preferences.onboardingCompleted) {
        val onboardingVm: ArtistOnboardingViewModel = hiltViewModel()
        val onboardingState by onboardingVm.uiState.collectAsStateWithLifecycle()

        ArtistOnboardingScreen(
            uiState = onboardingState,
            isEditMode = false,
            onQueryChange = onboardingVm::onQueryChange,
            onToggleArtist = onboardingVm::toggleArtist,
            onRetry = onboardingVm::retry,
            onSubmit = {
                onboardingVm.submitSelection(isEditMode = false) {}
            },
            onNavigateBackOrExit = onExitApp,
            modifier = modifier,
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentDestination = MupaTopLevelDestination.entries.firstOrNull {
        it.route == currentRoute
    }
    var lastTopLevelDestination by remember { mutableStateOf(MupaTopLevelDestination.HOME) }
    if (currentDestination != null) {
        lastTopLevelDestination = currentDestination
    }
    val showBottomBar = currentDestination != null
    var homeScrollToTopSignal by remember { mutableIntStateOf(0) }
    var searchScrollToTopSignal by remember { mutableIntStateOf(0) }
    var libraryScrollToTopSignal by remember { mutableIntStateOf(0) }
    var accountScrollToTopSignal by remember { mutableIntStateOf(0) }
    var lastNavReselectElapsedMs by remember { mutableLongStateOf(0L) }
    var pendingPlayerArtistToOpen by remember { mutableStateOf<com.xeno.mupa.core.model.Artist?>(null) }

    val playerSheetState = rememberMupaPlayerSheetState()
    LaunchedEffect(shortcut) {
        if (shortcut != null) playerSheetState.collapse()
    }
    LaunchedEffect(openNowPlayingSignal) {
        if (openNowPlayingSignal > 0 && playerState.currentTrack != null) {
            playerSheetState.expand()
        }
    }
    // v8.1.1: cegah layar hitam permanen bila antrean dikosongkan / currentTrack menjadi null saat Full Player terbuka
    LaunchedEffect(playerState.currentTrack == null) {
        if (playerState.currentTrack == null && playerSheetState.progress > 0f) {
            playerSheetState.collapse()
        }
    }
    val density = LocalDensity.current

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val hasActiveTrack = playerState.currentTrack != null && showBottomBar
    val navBarTotal = if (showBottomBar) 64.dp + 12.dp else 0.dp
    val miniTotal = if (hasActiveTrack) MupaPlayerSheetState.MiniPlayerHeight + 8.dp else 0.dp
    val chromeHeight = navBarBottom + navBarTotal + miniTotal
    val chromeInsets = PlayerChromeInsets(
        topInset = statusBarTop,
        bottomChromeHeight = chromeHeight,
        bottomContentPadding = chromeHeight + 28.dp,
        hasMiniPlayer = hasActiveTrack,
    )
    // v8.3.0: jaga bottom padding 4 tab utama (Beranda/Cari/Pustaka/Akun) tetap stabil saat sub-route
    // (Pengaturan/Equalizer/Atribusi) dibuka agar halaman Akun tidak menyusut/meloncat ke atas saat animasi keluar.
    val topLevelMiniTotal = if (playerState.currentTrack != null) MupaPlayerSheetState.MiniPlayerHeight + 8.dp else 0.dp
    val topLevelChromeHeight = navBarBottom + (64.dp + 12.dp) + topLevelMiniTotal
    val screenContentPadding = PlayerChromeInsets(
        topInset = statusBarTop,
        bottomChromeHeight = topLevelChromeHeight,
        bottomContentPadding = topLevelChromeHeight + 28.dp,
        hasMiniPlayer = playerState.currentTrack != null,
    ).screenPaddingValues()
    val backdropState = rememberMupaBackdropState()
    val homeTopBlurAlpha = remember { mutableFloatStateOf(0f) }
    val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
    val isAppForeground by com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collectAsStateWithLifecycle()
    val bgColor = MaterialTheme.colorScheme.background
    val mupaHaptics = rememberMupaHaptics(
        enabled = uiState.preferences.hapticEnabled,
        intensity = uiState.preferences.hapticIntensity,
    )

    val languageFade = rememberLanguageFade(uiState.preferences.appLanguage, uiState.isReady)
    val mupaStrings = remember(languageFade.shown) {
        com.xeno.mupa.core.designsystem.theme.MupaStrings.forLanguage(languageFade.shown)
    }
    com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState.current = languageFade.shown

    CompositionLocalProvider(
        LocalPlayerChromeInsets provides chromeInsets,
        LocalMupaBackdropState provides backdropState,
        LocalMupaThermalSaver provides isThermalSaver,
        LocalMupaHomeTopBlurAlpha provides homeTopBlurAlpha,
        LocalMupaHaptics provides mupaHaptics,
        com.xeno.mupa.core.designsystem.theme.LocalMupaStrings provides mupaStrings,
        com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage provides languageFade.shown,
    ) {
        // v7.3.8 Overdraw Diet: jangan cat background ganda di outer Box karena inner Box (backing Haze/Backdrop)
        // sudah menutup 100% viewport dengan warna solid bgColor.
        Box(
            modifier = modifier.fillMaxSize().then(languageFade.modifier),
        ) {
            val appearance = LocalMupaAppearance.current
            val useHazeSource = appearance.shouldUseBlurEffect
            val isPlayerSheetDraggingOrOpen by remember { derivedStateOf { playerSheetState.progress > 0.001f } }
            val isPlayerSheetMostlyCollapsed by remember { derivedStateOf { playerSheetState.progress < 0.2f } }
            // v2.9 + v4.9.0 ADR-010 + v8.1.0 zero-Haze: satu capture MupaBackdropState tunggal untuk LIQUID_PLUS, CRYSTAL, & TopSheetStyle.BLUR!
            val isPlayerSheetFullyExpanded by remember { derivedStateOf { playerSheetState.progress > 0.96f } }
            val needsTopBlurBackdrop = uiState.preferences.topSheetStyle == TopSheetStyle.BLUR &&
                !appearance.isPerformanceMode &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            val activeBackdropCapture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                isAppForeground &&
                (useHazeSource || needsTopBlurBackdrop) &&
                !isPlayerSheetFullyExpanded &&
                !isThermalSaver
            // v8.3.0: pulse sinkronisasi 4-titik pasca reload/splash/resume/ganti tab agar mupaBackdropSource
            // pasti me-record ulang setelah LazyColumn & AsyncImage Beranda selesai dimuat (0% CPU setelah 1,5 dtk).
            var backdropSyncTick by remember { mutableIntStateOf(0) }
            LaunchedEffect(activeBackdropCapture, showSplashIntro, currentRoute, isAppForeground, uiState.isReady) {
                if (!activeBackdropCapture) return@LaunchedEffect
                val pulseDelaysMs = longArrayOf(120L, 230L, 450L, 700L)
                for (d in pulseDelaysMs) {
                    kotlinx.coroutines.delay(d)
                    backdropSyncTick = (backdropSyncTick + 1) and 0x7FFFFFFF
                }
            }
            // v7.3.8 Overdraw Diet: sembunyikan draw/hit-test seluruh layar belakang saat Full Player sudah menutup penuh.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (MupaPlayerMorphMath.hidesScreenBehind(playerSheetState.progress)) 0f else 1f
                    }
                    .mupaBackdropSource(
                        state = backdropState,
                        active = activeBackdropCapture,
                        syncTick = backdropSyncTick,
                    )
                    .background(bgColor),
            ) {
                // v8.3.0: pertahankan UltraDynamicBackground(headerOnly = true) tetap terpasang dan pudar halus
                // saat berpindah Beranda <-> Cari/Pustaka/Akun agar Aurora atas tidak pernah hilang/berkedip pas transisi!
                val targetHeaderAuraAlpha = if (currentDestination != MupaTopLevelDestination.HOME) 1f else 0f
                val headerAuraAlpha by animateFloatAsState(
                    targetValue = targetHeaderAuraAlpha,
                    animationSpec = MupaMotion.effectsDefaultSpring(),
                    label = "globalHeaderAuraAlpha",
                )
                if (!isPlayerSheetFullyExpanded) {
                    UltraDynamicBackground(
                        palette = LocalMupaAppearance.current.effectiveUltraDynamicPalette,
                        headerOnly = true,
                        modifier = Modifier.graphicsLayer { alpha = headerAuraAlpha },
                    )
                }

                MupaNavHost(
                    navController = navController,
                    uiState = uiState,
                    isPlayerOpen = { playerState.isCinemaMode || playerSheetState.isExpanded },
                    currentPlayingTrackId = playerState.currentTrack?.id,
                    contentPadding = screenContentPadding,
                    onPlayTracks = onPlayTracks,
                    onPlayFromSearch = onPlayFromSearch,
                    onPlayShuffled = onPlayShuffled,
                    onActiveSourceChange = onActiveSourceChange,
                    onImportLocalFiles = onImportLocalFiles,
                    onImportLocalFolder = onImportLocalFolder,
                    onGlassStyleChange = onGlassStyleChange,
                    onCrystalGlassTuningChange = onCrystalGlassTuningChange,
                    onThemePresetChange = onThemePresetChange,
                    onMascotEnabledChange = onMascotEnabledChange,
                    onAppIconStyleChange = onAppIconStyleChange,
                    onFullPlayerStyleChange = onFullPlayerStyleChange,
                    onTopSheetStyleChange = onTopSheetStyleChange,
                    onSearchRegionChange = onSearchRegionChange,
                    onAppLanguageChange = onAppLanguageChange,
                    onOledModeChange = onOledModeChange,
                    onAuroraEnabledChange = onAuroraEnabledChange,
                    onPerformanceModeChange = onPerformanceModeChange,
                    onStripArtistNameChange = onStripArtistNameChange,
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
                    homeScrollToTopSignal = homeScrollToTopSignal,
                    searchScrollToTopSignal = searchScrollToTopSignal,
                    libraryScrollToTopSignal = libraryScrollToTopSignal,
                    accountScrollToTopSignal = accountScrollToTopSignal,
                    onUpdateProfileIdentity = onUpdateProfileIdentity,
                    onPickProfileAvatarUri = onPickProfileAvatarUri,
                    onClearProfileAvatar = onClearProfileAvatar,
                    onToggleFollowArtist = onToggleFollowArtist,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onEditFavoriteArtists = onOpenEditFavoriteArtists,
                    isPlaying = playerState.showsPause,
                    isLoadingTrack = playerState.showsBuffering && playerState.showsPause,
                    onTogglePlayPause = onTogglePlayPause,
                    onResumePlayback = onResumePlayback,
                    shortcut = shortcut,
                    onShortcutOpened = onShortcutOpened,
                    continueTrack = playerState.currentTrack,
                    continueQueue = playerState.queue,
                    continueIndex = playerState.currentIndex,
                    onSkipNext = onSkipNext,
                    // Geser hero ke kanan berarti lagu sebelumnya, bukan mengulang lagu ini seperti tombolnya.
                    onSkipPrevious = onSwipeSkipPrevious,
                    eqPreset = playerState.eqPreset,
                    eqGainsDb = playerState.eqGainsDb,
                    eqSubBassDb = playerState.eqSubBassDb,
                    onSubBassPunchChange = onSubBassPunchChange,
                    volumeBoostPercent = playerState.volumeBoostPercent,
                    onVolumeBoostChange = onVolumeBoostChange,
                    onSelectEqPreset = onSelectEqPreset,
                    onEqBandChange = onEqBandChange,
                    onResetEq = onResetEq,
                    audioFxConfig = playerState.audioFxConfig,
                    activeAudioProfileKey = playerState.activeAudioProfileKey,
                    activeAudioProfileLabel = playerState.activeAudioProfileLabel,
                    activeAudioProfileKind = playerState.activeAudioProfileKind,
                    isActiveAudioProfileSaved = playerState.isActiveAudioProfileSaved,
                    savedAudioProfiles = playerState.savedAudioProfiles,
                    activeOutputRouteName = playerState.activeOutputRouteName,
                    activeOutputCodecLabel = playerState.activeOutputCodecLabel,
                    playbackSpeed = playerState.playbackSpeed,
                    playbackPitch = playerState.playbackPitch,
                    onSetPlaybackSpeed = onSetPlaybackSpeed,
                    onSetPlaybackPitch = onSetPlaybackPitch,
                    onApplySpeedAndPitch = onApplySpeedAndPitch,
                    isPerSongTuningEnabled = playerState.isPerSongTuningEnabled,
                    onTogglePerSongTuning = onTogglePerSongTuning,
                    autoEqQuery = playerState.autoEqQuery,
                    autoEqResults = playerState.autoEqResults,
                    isSearchingAutoEq = playerState.isSearchingAutoEq,
                    activeAutoEqName = playerState.activeAutoEqName,
                    onAutoEqQueryChange = onAutoEqQueryChange,
                    onApplyAutoEqEntry = onApplyAutoEqEntry,
                    onUpdateAudioFxConfig = onUpdateAudioFxConfig,
                    onApplyFxScenePreset = onApplyFxScenePreset,
                    onResetAudioFx = onResetAudioFx,
                    onCopyAudioProfileFrom = onCopyAudioProfileFrom,
                    onResetAndDeleteActiveAudioProfile = onResetAndDeleteActiveAudioProfile,
                    onRescanLocalFolders = onRescanLocalFolders,
                    onClearAudioCache = onClearAudioCache,
                    onClearImageAndLyricsCache = onClearImageAndLyricsCache,
                    onExportBackupUri = onExportBackupUri,
                    onImportBackupUri = onImportBackupUri,
                    onRepairMissingArtworks = onRepairMissingArtworks,
                    externalArtistToOpen = pendingPlayerArtistToOpen,
                    onExternalArtistConsumed = { pendingPlayerArtistToOpen = null },
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isPlayerSheetDraggingOrOpen) {
                                Modifier.graphicsLayer {
                                    val p = playerSheetState.progress
                                    val scale = 1f - 0.03f * p
                                    scaleX = scale
                                    scaleY = scale
                                }
                            } else {
                                Modifier
                            },
                        ),
                )

                // Banner melayang otomatis saat koneksi putus/kembali & beralih Lokal <-> Streaming
                val showTransientNotice = !uiState.connectivityNotice.isNullOrBlank()
                val showForcedCloudOfflinePill = !showTransientNotice &&
                    uiState.isDeviceOffline &&
                    uiState.preferences.activeSource == com.xeno.mupa.core.model.AudioSourceType.STREAMING &&
                    currentDestination != MupaTopLevelDestination.HOME &&
                    isPlayerSheetMostlyCollapsed

                AnimatedVisibility(
                    visible = showTransientNotice,
                    enter = slideInVertically(
                        animationSpec = MupaMotion.emphasizedTween(260),
                        initialOffsetY = { -it },
                    ) + fadeIn(animationSpec = MupaMotion.standardTween(180)),
                    exit = slideOutVertically(
                        animationSpec = MupaMotion.emphasizedTween(220),
                        targetOffsetY = { -it },
                    ) + fadeOut(animationSpec = MupaMotion.standardTween(160)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 10.dp, start = 20.dp, end = 20.dp),
                ) {
                    val notice = uiState.connectivityNotice.orEmpty()
                    Row(
                        modifier = Modifier
                            .background(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                                shape = com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill,
                            )
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                shape = com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill,
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (uiState.isDeviceOffline) Icons.Rounded.WifiOff else Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }

                // Indikator persisten saat pengguna memaksa Mode Awan padahal tidak ada koneksi internet
                AnimatedVisibility(
                    visible = showForcedCloudOfflinePill,
                    enter = slideInVertically(
                        animationSpec = MupaMotion.emphasizedTween(240),
                        initialOffsetY = { -it },
                    ) + fadeIn(animationSpec = MupaMotion.standardTween(180)),
                    exit = slideOutVertically(
                        animationSpec = MupaMotion.emphasizedTween(200),
                        targetOffsetY = { -it },
                    ) + fadeOut(animationSpec = MupaMotion.standardTween(160)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBarTop + 10.dp, start = 16.dp, end = 16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                color = Color(0xFF1F1616).copy(alpha = 0.95f),
                                shape = com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill,
                            )
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                shape = com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill,
                            )
                            .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Tidak ada internet", "No internet", "无网络连接"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = com.xeno.mupa.core.designsystem.theme.mupaTr("Tanpa internet · Mode Awan", "No internet · Cloud Mode", "无网络 · 云端模式"),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                        )
                        Text(
                            text = com.xeno.mupa.core.designsystem.theme.mupaTr("Ke Lokal", "Go Local", "切到本地"),
                            style = MaterialTheme.typography.labelSmall,
                            color = com.xeno.mupa.core.designsystem.theme.MupaPalette.LogoCharcoal,
                            modifier = Modifier
                                .clip(com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill)
                                .background(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = com.xeno.mupa.core.designsystem.theme.MupaRadii.Pill,
                                )
                                .clickable { onActiveSourceChange(com.xeno.mupa.core.model.AudioSourceType.LOCAL) }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Sibling Progressive Top Status Blur ala Mochy (v5.6.2, zero-Haze v8.1.0):
            // Di luar `mupaBackdropSource` -> 0 feedback loop, 0 extra capture, alpha-only anti-jank!
            val isHomeRoute = currentRoute == MupaTopLevelDestination.HOME.route
            val showTopStatusBlur by remember(isHomeRoute) {
                derivedStateOf {
                    val raw = if (isHomeRoute) homeTopBlurAlpha.floatValue else 1f
                    raw > 0.01f && playerSheetState.progress < 0.70f
                }
            }
            if (showTopStatusBlur) {
                val topSheetStyle = uiState.preferences.topSheetStyle
                val topStripHeight = statusBarTop + if (topSheetStyle == TopSheetStyle.BLUR) 4.dp else 12.dp
                MupaProgressiveTopStatusBar(
                    bgColor = bgColor,
                    topSheetStyle = topSheetStyle,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topStripHeight)
                        .testTag("mupa_top_status_scrim")
                        .graphicsLayer {
                            val raw = if (isHomeRoute) homeTopBlurAlpha.floatValue else 1f
                            val p = playerSheetState.progress
                            alpha = raw.coerceIn(0f, 1f) * (1f - p * 1.5f).coerceIn(0f, 1f)
                        },
                )
            }

            // Scrim gradasi bawah + Mini Player + Bottom Nav beranimasi halus saat masuk/keluar Pengaturan
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(
                    animationSpec = MupaMotion.emphasizedTween(320),
                    initialOffsetY = { (it * 0.35f).toInt() },
                ) + fadeIn(animationSpec = MupaMotion.standardTween(220)),
                exit = slideOutVertically(
                    animationSpec = MupaMotion.emphasizedTween(260),
                    targetOffsetY = { (it * 0.35f).toInt() },
                ) + fadeOut(animationSpec = MupaMotion.standardTween(180)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val appearance = LocalMupaAppearance.current
                    val bottomScrimBrush = remember(appearance.glassStyle, bgColor) {
                        when {
                            appearance.glassStyle == com.xeno.mupa.core.model.GlassStyle.SOLID ->
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.16f to bgColor.copy(alpha = 0.90f),
                                    0.45f to bgColor.copy(alpha = 0.97f),
                                    1.0f to bgColor.copy(alpha = 0.99f),
                                )
                            appearance.glassStyle == com.xeno.mupa.core.model.GlassStyle.CRYSTAL ->
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.45f to bgColor.copy(alpha = 0.30f),
                                    1.0f to bgColor.copy(alpha = 0.64f),
                                )
                            else ->
                                // iOS 26 Crystal Liquid Glass: biarkan sampul tembus hidup namun beri scrim bawah halus agar tab terbaca tegas
                                Brush.verticalGradient(
                                    0.0f to Color.Transparent,
                                    0.46f to bgColor.copy(alpha = 0.18f),
                                    1.0f to bgColor.copy(alpha = 0.48f),
                                )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(chromeHeight + 28.dp)
                            .graphicsLayer {
                                val p = playerSheetState.progress
                                alpha = (1f - p / 0.35f).coerceIn(0f, 1f)
                            }
                            .background(bottomScrimBrush),
                    )

                    MupaPlayerOverlayHost(
                        playerState = playerState,
                        sheetState = playerSheetState,
                        stripArtistName = uiState.preferences.stripArtistName,
                        bottomBarClearance = navBarBottom + 64.dp + 12.dp + 8.dp,
                        positionProvider = positionProvider,
                        onTogglePlayPause = onTogglePlayPause,
                        onSeekTo = onSeekTo,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSwipeSkipPrevious = onSwipeSkipPrevious,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleFavorite = onToggleFavorite,
                        onToggleDownloadCurrent = onToggleDownloadCurrent,
                        onOpenOverlay = onOpenOverlay,
                        onCloseOverlay = onCloseOverlay,
                        onOpenCinema = onOpenCinema,
                        onCloseCinema = onCloseCinema,
                        onRetryLyrics = onRetryLyrics,
                        onSelectLyricsProvider = onSelectLyricsProvider,
                        onImportLyricsUri = onImportLyricsUri,
                        onAdjustLyricsOffset = onAdjustLyricsOffset,
                        onResetLyricsOffset = onResetLyricsOffset,
                        onAutoSyncLyricsOffset = onAutoSyncLyricsOffset,
                        onCycleSleepTimer = onCycleSleepTimer,
                        onSetSleepTimerMinutes = onSetSleepTimerMinutes,
                        onSetSleepTimerEndOfTrack = onSetSleepTimerEndOfTrack,
                        onAdjustSleepTimer = onAdjustSleepTimer,
                        onToggleSleepTimerPaused = onToggleSleepTimerPaused,
                        onCyclePlaybackSpeed = onCyclePlaybackSpeed,
                        onSetPlaybackSpeed = onSetPlaybackSpeed,
                        onSetPlaybackPitch = onSetPlaybackPitch,
                        onApplySpeedAndPitch = onApplySpeedAndPitch,
                        onSubBassPunchChange = onSubBassPunchChange,
                        onVolumeBoostChange = onVolumeBoostChange,
                        onSelectEqPreset = onSelectEqPreset,
                        onEqBandChange = onEqBandChange,
                        onResetEq = onResetEq,
                        onTogglePerSongTuning = onTogglePerSongTuning,
                        onAutoEqQueryChange = onAutoEqQueryChange,
                        onApplyAutoEqEntry = onApplyAutoEqEntry,
                        onSelectQueueIndex = onSelectQueueIndex,
                        onMoveQueueItem = onMoveQueueItem,
                        onRemoveQueueItem = onRemoveQueueItem,
                        onClearUpcomingQueue = onClearUpcomingQueue,
                        onOptimizeQueueByBpm = onOptimizeQueueByBpm,
                        onToggleSmartPicker = onToggleSmartPicker,
                        onClearManualQueue = onClearManualQueue,
                        onOpenArtist = { artist ->
                            pendingPlayerArtistToOpen = artist
                            navController.navigateToTopLevel(MupaTopLevelDestination.SEARCH)
                        },
                        listeningStats = uiState.listeningStats,
                        onStartSimilarRadio = { seedTrack ->
                            onStartSimilarRadio(seedTrack)
                        },
                        swipeSensitivity = uiState.preferences.playerSwipeSensitivity,
                        fullPlayerStyle = uiState.preferences.fullPlayerStyle,
                        onSelectFullPlayerStyle = onFullPlayerStyleChange,
                        onToggleFullPlayerStyle = {
                            val entries = com.xeno.mupa.core.model.FullPlayerStyle.entries
                            val idx = entries.indexOf(uiState.preferences.fullPlayerStyle).coerceAtLeast(0)
                            val next = entries[(idx + 1) % entries.size]
                            onFullPlayerStyleChange(next)
                        },
                    )

                    val navSlidePx = with(density) { (navBarBottom + 88.dp).toPx() }
                    MupaFloatingBottomBar(
                        currentDestination = currentDestination ?: lastTopLevelDestination,
                        onSelectDestination = { destination ->
                            if (destination != currentDestination) {
                                navController.navigateToTopLevel(destination)
                            }
                        },
                        onReselectDestination = { destination ->
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastNavReselectElapsedMs >= 420L) {
                                lastNavReselectElapsedMs = now
                                when (destination) {
                                    MupaTopLevelDestination.HOME -> homeScrollToTopSignal += 1
                                    MupaTopLevelDestination.SEARCH -> searchScrollToTopSignal += 1
                                    MupaTopLevelDestination.LIBRARY -> libraryScrollToTopSignal += 1
                                    MupaTopLevelDestination.ACCOUNT -> accountScrollToTopSignal += 1
                                }
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                            .graphicsLayer {
                                val p = playerSheetState.progress
                                translationY = navSlidePx * MupaPlayerMorphMath.bottomNavSlideFraction(p)
                                alpha = MupaPlayerMorphMath.bottomNavAlpha(p)
                            },
                    )
                }
            }

            // Overlay beranimasi halus untuk Ubah Artis Favorit (tidak mereset tab Akun)
            AnimatedVisibility(
                visible = uiState.isEditingFavoriteArtists,
                enter = slideInVertically(
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                    initialOffsetY = { (it * 0.16f).toInt() },
                ) + fadeIn(animationSpec = MupaMotion.standardTween(220)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = MupaMotion.emphasizedTween(MupaMotion.DurationSheetMs),
                ),
                exit = slideOutVertically(
                    animationSpec = MupaMotion.emphasizedTween(280),
                    targetOffsetY = { (it * 0.16f).toInt() },
                ) + fadeOut(animationSpec = MupaMotion.standardTween(180)) + scaleOut(
                    targetScale = 0.97f,
                    animationSpec = MupaMotion.emphasizedTween(280),
                ),
                modifier = Modifier.fillMaxSize(),
            ) {
                val onboardingVm: ArtistOnboardingViewModel = hiltViewModel()
                val onboardingState by onboardingVm.uiState.collectAsStateWithLifecycle()

                ArtistOnboardingScreen(
                    uiState = onboardingState,
                    isEditMode = true,
                    onQueryChange = onboardingVm::onQueryChange,
                    onToggleArtist = onboardingVm::toggleArtist,
                    onRetry = onboardingVm::retry,
                    onSubmit = {
                        onboardingVm.submitSelection(isEditMode = true) {
                            onCloseEditFavoriteArtists()
                        }
                    },
                    onNavigateBackOrExit = onCloseEditFavoriteArtists,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Whole-App Look Texture Overlay (CRT Scanlines / Manga Halftone / Analog Grain — 120 Hz draw-phase)
            com.xeno.mupa.core.designsystem.component.MupaScreenLookOverlay(
                lookSpec = com.xeno.mupa.core.designsystem.theme.LocalMupaLookSpec.current,
                modifier = Modifier.fillMaxSize(),
            )

            // Splash screen animasi halus (Icon Mupa -> morph ke sampul lagu terakhir + progress bar terakhir)
            if (showSplashIntro && uiState.preferences.splashScreenEnabled) {
                val playbackProg by com.xeno.mupa.ui.player.LocalPlaybackProgressFlow.current.collectAsStateWithLifecycle()
                MupaSplashOverlay(
                    isAppReady = uiState.isReady,
                    lastTrack = playerState.currentTrack,
                    lastProgressFraction = playbackProg.progressFraction,
                    onFinished = { showSplashIntro = false },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
