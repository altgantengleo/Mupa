package com.xeno.mupa

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.data.stats.MupaDataUsageTracker
import com.xeno.mupa.data.update.GitHubReleaseInfo
import com.xeno.mupa.data.update.MupaGitHubUpdater
import com.xeno.mupa.data.update.MupaUpdateCheckResult
import com.xeno.mupa.data.update.MupaUpdateNotifier
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.performance.MupaAppLifecycle
import com.xeno.mupa.playback.MupaPlaybackService
import com.xeno.mupa.ui.MupaApp
import com.xeno.mupa.ui.MupaAppViewModel
import com.xeno.mupa.ui.player.MupaPlayerViewModel
import com.xeno.mupa.ui.update.MupaUpdatePromptSheet
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val openNowPlayingSignal = mutableIntStateOf(0)
    private val openUpdateSheetSignal = mutableIntStateOf(0)

    override fun onStart() {
        super.onStart()
        MupaAppLifecycle.onForeground()
    }

    override fun onStop() {
        super.onStop()
        MupaAppLifecycle.onBackground()
        // Catat satu snapshot kuota terakhir sebelum UI tidur agar statistik tetap akurat dengan 0 wakeup background
        runCatching { MupaDataUsageTracker.sampleNow(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingSignal.intValue += 1
        }
        if (intent.getBooleanExtra(MupaUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false)) {
            openUpdateSheetSignal.intValue += 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        if (intent?.getBooleanExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(MupaUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false) == true) {
            openUpdateSheetSignal.intValue += 1
        }

        var keepSplash = true
        splash.setKeepOnScreenCondition { keepSplash }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        setContent {
            val appViewModel: MupaAppViewModel = hiltViewModel()
            val playerViewModel: MupaPlayerViewModel = hiltViewModel()
            val uiState by appViewModel.uiState.collectAsStateWithLifecycle()
            val playerState by playerViewModel.uiState.collectAsStateWithLifecycle()

            keepSplash = !uiState.isReady

            LaunchedEffect(uiState.preferences.flagshipHyperEngineEnabled) {
                FlagshipHyperEngine.applyWindowRefreshRate(
                    activity = this@MainActivity,
                    enabled = uiState.preferences.flagshipHyperEngineEnabled,
                )
            }

            // v2.5 Launch-Time Auto-Update Check (0 server 24/7, cache 15 mnt, Smart 3x Notifikasi)
            var pendingUpdateRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
            LaunchedEffect(uiState.isReady) {
                if (!uiState.isReady) return@LaunchedEffect
                delay(1_800L)
                val channel = MupaGitHubUpdater.getChannel(applicationContext)
                val result = MupaGitHubUpdater.checkLatestRelease(channel = channel)
                if (result is MupaUpdateCheckResult.UpdateAvailable) {
                    MupaUpdateNotifier.maybeNotifyForRelease(applicationContext, result.release)
                    if (MupaGitHubUpdater.shouldShowStartupPrompt(applicationContext, result.release)) {
                        pendingUpdateRelease = result.release
                    }
                }
            }
            LaunchedEffect(openUpdateSheetSignal.intValue) {
                if (openUpdateSheetSignal.intValue <= 0) return@LaunchedEffect
                val channel = MupaGitHubUpdater.getChannel(applicationContext)
                val result = MupaGitHubUpdater.checkLatestRelease(channel = channel, forceNetwork = false)
                if (result is MupaUpdateCheckResult.UpdateAvailable) {
                    pendingUpdateRelease = result.release
                }
            }

            val resolvedAppearance = uiState.appearance.copy(
                dynamicCoverAccent = if (playerState.currentTrack != null) {
                    playerState.ultraDynamicPalette.toDynamicCoverAccent()
                } else {
                    uiState.appearance.dynamicCoverAccent
                },
                ultraDynamicPalette = if (playerState.currentTrack != null) {
                    playerState.ultraDynamicPalette
                } else {
                    uiState.appearance.ultraDynamicPalette
                },
            )

            MupaTheme(appearance = resolvedAppearance) {
                MupaApp(
                    uiState = uiState,
                    playerState = playerState,
                    openNowPlayingSignal = openNowPlayingSignal.intValue,
                    onExitApp = { finish() },
                    onPlayTracks = playerViewModel::playQueue,
                    onPlayFromSearch = playerViewModel::playFromSearch,
                    onPlayShuffled = playerViewModel::playShuffled,
                    onActiveSourceChange = appViewModel::setActiveSource,
                    onImportLocalFiles = appViewModel::importLocalFiles,
                    onImportLocalFolder = appViewModel::importLocalFolder,
                    onGlassStyleChange = appViewModel::setGlassStyle,
                    onThemePresetChange = appViewModel::setThemePreset,
                    onFullPlayerStyleChange = appViewModel::setFullPlayerStyle,
                    onSearchRegionChange = appViewModel::setSearchRegion,
                    onOledModeChange = appViewModel::setOledMode,
                    onAuroraEnabledChange = appViewModel::setAuroraEnabled,
                    onPerformanceModeChange = appViewModel::setPerformanceMode,
                    onStripArtistNameChange = appViewModel::setStripArtistName,
                    onCrossfadeSecondsChange = appViewModel::setCrossfadeSeconds,
                    onSuperCrossfadeEnabledChange = appViewModel::setSuperCrossfadeEnabled,
                    onPlayerSwipeSensitivityChange = appViewModel::setPlayerSwipeSensitivity,
                    onSplashScreenEnabledChange = appViewModel::setSplashScreenEnabled,
                    onFlagshipHyperEngineChange = appViewModel::setFlagshipHyperEngineEnabled,
                    onDataSaverEnabledChange = appViewModel::setDataSaverEnabled,
                    onLarpModeEnabledChange = appViewModel::setLarpModeEnabled,
                    onMupaEngineHiddenChange = appViewModel::setMupaEngineHidden,
                    onUnlockSecretFlagship = appViewModel::unlockSecretFlagshipWithCode,
                    onSecretFlagshipActiveChange = appViewModel::setSecretFlagshipActive,
                    onRemoveSecretFlagship = appViewModel::removeSecretFlagship,
                    onOverdriveFlagsChange = appViewModel::setOverdriveFlags,
                    onOptimizeHyperEngineNow = appViewModel::optimizeHyperEngineNow,
                    onUpdateProfileIdentity = appViewModel::setProfileIdentity,
                    onPickProfileAvatarUri = appViewModel::setProfileAvatarUri,
                    onClearProfileAvatar = appViewModel::clearProfileAvatar,
                    onToggleFollowArtist = appViewModel::toggleFollowArtist,
                    onPlayNext = playerViewModel::playNext,
                    onAddToQueue = playerViewModel::addToQueue,
                    onOpenEditFavoriteArtists = appViewModel::openEditFavoriteArtists,
                    onCloseEditFavoriteArtists = appViewModel::closeEditFavoriteArtists,
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onSeekTo = playerViewModel::seekTo,
                    onSkipNext = playerViewModel::skipNext,
                    onSkipPrevious = playerViewModel::skipPrevious,
                    onToggleShuffle = playerViewModel::toggleShuffle,
                    onCycleRepeat = playerViewModel::cycleRepeatMode,
                    onToggleFavorite = playerViewModel::toggleFavoriteCurrent,
                    onToggleDownloadCurrent = playerViewModel::toggleDownloadCurrentTrack,
                    onOpenOverlay = playerViewModel::openOverlay,
                    onCloseOverlay = playerViewModel::closeOverlay,
                    onOpenCinema = playerViewModel::openCinemaMode,
                    onCloseCinema = playerViewModel::closeCinemaMode,
                    onRetryLyrics = { playerViewModel.fetchLyricsForCurrentTrack(forceRefresh = true) },
                    onSelectLyricsProvider = playerViewModel::selectLyricsProvider,
                    onImportLyricsUri = playerViewModel::importLyricsFromUri,
                    positionProvider = playerViewModel::currentPlaybackPositionMs,
                    onAdjustLyricsOffset = playerViewModel::adjustLyricsOffset,
                    onResetLyricsOffset = playerViewModel::resetLyricsOffset,
                    onCycleSleepTimer = playerViewModel::cycleSleepTimer,
                    onSelectEqPreset = playerViewModel::selectEqPreset,
                    onEqBandChange = playerViewModel::updateEqBand,
                    onResetEq = playerViewModel::resetEq,
                    onSelectQueueIndex = playerViewModel::selectQueueIndex,
                    onMoveQueueItem = playerViewModel::moveQueueItem,
                    onRemoveQueueItem = playerViewModel::removeQueueItem,
                    onClearUpcomingQueue = playerViewModel::clearUpcomingQueue,
                    onOptimizeQueueByBpm = playerViewModel::optimizeQueueByBpm,
                    onRescanLocalFolders = appViewModel::rescanLocalFolders,
                    onClearAudioCache = appViewModel::clearAudioCache,
                    onClearImageAndLyricsCache = appViewModel::clearImageAndLyricsCache,
                    onExportBackupUri = { uri ->
                        appViewModel.exportBackupToUri(
                            uri = uri,
                            eqPreset = playerState.eqPreset,
                            eqGainsDb = playerState.eqGainsDb,
                        )
                    },
                    onImportBackupUri = { uri ->
                        appViewModel.importBackupFromUri(uri) { preset, gains ->
                            playerViewModel.selectEqPreset(preset)
                            gains.forEachIndexed { idx, gain -> playerViewModel.updateEqBand(idx, gain) }
                        }
                    },
                )

                pendingUpdateRelease?.let { release ->
                    MupaUpdatePromptSheet(
                        release = release,
                        onSnooze = { pendingUpdateRelease = null },
                        onDismiss = { pendingUpdateRelease = null },
                    )
                }
            }
        }
    }
}
