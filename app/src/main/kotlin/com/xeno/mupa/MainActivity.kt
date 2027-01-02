package com.xeno.mupa

import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.ui.undo.MupaUndoHost
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.data.pulse.MupaPulseReporter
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
import com.xeno.mupa.ui.screens.MobileDownloadDialog
import com.xeno.mupa.ui.update.MupaUpdatePromptSheet
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val openNowPlayingSignal = mutableIntStateOf(0)
    private val shortcut = mutableStateOf<MupaShortcut?>(null)

    private fun readShortcut(intent: android.content.Intent?) {
        when (val opened = MupaShortcuts.consume(intent)) {
            null -> Unit
            MupaShortcut.RESUME -> widgetAutoPlaySignal.intValue += 1
            else -> shortcut.value = opened
        }
    }
    private val openUpdateSheetSignal = mutableIntStateOf(0)
    private val widgetAutoPlaySignal = mutableIntStateOf(0)

    override fun onStart() {
        super.onStart()
        MupaAppLifecycle.onForeground()
        MupaApplication.onWindowShown()
    }

    override fun onStop() {
        super.onStop()
        MupaAppLifecycle.onBackground()
        MupaApplication.onWindowHidden(applicationContext)
        // Catat satu snapshot kuota terakhir sebelum UI tidur agar statistik tetap akurat dengan 0 wakeup background
        quietly { MupaDataUsageTracker.sampleNow(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readShortcut(intent)
        if (intent.getBooleanExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingSignal.intValue += 1
        }
        if (intent.getBooleanExtra(MupaUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false)) {
            openUpdateSheetSignal.intValue += 1
        }
        if (intent.getBooleanExtra(com.xeno.mupa.widget.MupaWidgetUpdater.EXTRA_WIDGET_AUTO_PLAY, false)) {
            widgetAutoPlaySignal.intValue += 1
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        readShortcut(intent)
        if (intent?.getBooleanExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, false) == true) {
            openNowPlayingSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(MupaUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false) == true) {
            openUpdateSheetSignal.intValue += 1
        }
        if (intent?.getBooleanExtra(com.xeno.mupa.widget.MupaWidgetUpdater.EXTRA_WIDGET_AUTO_PLAY, false) == true) {
            widgetAutoPlaySignal.intValue += 1
        }

        var keepSplash = true
        splash.setKeepOnScreenCondition { keepSplash }
        // v5.6.1: Animasi exit native Android 12–16 (ikon OS meluruh halus 200ms tanpa kedipan)
        splash.setOnExitAnimationListener { splashViewProvider ->
            val view = splashViewProvider.view
            view.animate()
                .alpha(0f)
                .scaleX(1.06f)
                .scaleY(1.06f)
                .setDuration(200L)
                .withEndAction { splashViewProvider.remove() }
                .start()
        }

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

            LaunchedEffect(uiState.isReady, uiState.preferences.appLanguage) {
                if (!uiState.isReady) return@LaunchedEffect
                // Bahasa aplikasi diterapkan saat layar utama disusun.
                delay(1_000L)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { MupaShortcuts.publish(applicationContext) }
            }

            // v5.6.2: Cold-start auto-play saat tombol Play widget ditekan ketika proses aplikasi sudah mati
            LaunchedEffect(widgetAutoPlaySignal.intValue, uiState.isReady, playerState.currentTrack) {
                if (widgetAutoPlaySignal.intValue > 0 && uiState.isReady && playerState.currentTrack != null) {
                    widgetAutoPlaySignal.intValue = 0
                    if (!playerState.isPlaying) {
                        playerViewModel.togglePlayPause()
                    }
                }
            }

            val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
            LaunchedEffect(
                uiState.preferences.flagshipHyperEngineEnabled,
                uiState.preferences.isPerformanceMode,
                uiState.preferences.secretFlagshipActive,
                uiState.preferences.overdriveZeroCrossfade,
                isThermalSaver,
            ) {
                FlagshipHyperEngine.applyWindowRefreshRate(
                    activity = this@MainActivity,
                    enabled = uiState.preferences.flagshipHyperEngineEnabled &&
                        !uiState.preferences.isPerformanceMode &&
                        !isThermalSaver,
                    forceLock120Hz = uiState.preferences.secretFlagshipActive &&
                        uiState.preferences.overdriveZeroCrossfade,
                )
            }

            // v2.6 Mupa Pulse (Secure & 100x KV-Optimized): tunda 2.2 dtk pasca start agar cold start 0 rebutan thread
            val nowPlayingLabel = playerState.currentTrack?.let { tr ->
                if (playerState.isPlaying) "${tr.title} · ${tr.artistName}" else "Jeda: ${tr.title}"
            }.orEmpty()
            LaunchedEffect(uiState.preferences.profileDisplayName, uiState.preferences.profileAvatarPath, nowPlayingLabel) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    delay(2_200L)
                    while (true) {
                        MupaPulseReporter.syncForeground(
                            context = applicationContext,
                            profileName = uiState.preferences.profileDisplayName,
                            avatarPath = uiState.preferences.profileAvatarPath,
                            nowPlayingLabel = nowPlayingLabel,
                        )
                        delay(15_000L)
                    }
                }
            }

            // v2.5 Launch-Time Auto-Update Check (0 server 24/7, cache 15 mnt, Smart 3x Notifikasi)
            var pendingUpdateRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
            LaunchedEffect(uiState.isReady) {
                if (!uiState.isReady) return@LaunchedEffect
                // v7.3.8 Overdraw Diet: lepas windowBackground setelah frame UI siap (0 kilatan putih saat cold start)
                quietly { window.setBackgroundDrawable(null) }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                    com.xeno.mupa.performance.MupaLiveIslandLyricsManager.shouldAutoRequestNotificationPermission(applicationContext)
                ) {
                    androidx.core.app.ActivityCompat.requestPermissions(
                        this@MainActivity,
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        1044,
                    )
                }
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

            val hasActiveTrack = playerState.currentTrack != null
            val resolvedAppearance = remember(uiState.appearance, hasActiveTrack, playerState.ultraDynamicPalette) {
                uiState.appearance.copy(
                    dynamicCoverAccent = if (hasActiveTrack) {
                        playerState.ultraDynamicPalette.toDynamicCoverAccent()
                    } else {
                        uiState.appearance.dynamicCoverAccent
                    },
                    ultraDynamicPalette = if (hasActiveTrack) {
                        playerState.ultraDynamicPalette
                    } else {
                        uiState.appearance.ultraDynamicPalette
                    },
                )
            }
            val onRetryLyricsStable = remember(playerViewModel) {
                { playerViewModel.fetchLyricsForCurrentTrack(forceRefresh = true) }
            }

            androidx.compose.runtime.CompositionLocalProvider(
                com.xeno.mupa.ui.player.LocalPlaybackProgressFlow provides playerViewModel.playbackProgress,
                com.xeno.mupa.core.designsystem.theme.LocalMupaMascotEnabled provides uiState.preferences.mascotEnabled,
                com.xeno.mupa.core.designsystem.theme.LocalMupaHapticEnabled provides uiState.preferences.hapticEnabled,
            ) {
            MupaTheme(appearance = resolvedAppearance) {
                // v2.8 Laptop Keyboard Shortcuts (hanya menangkap tombol yang tidak dipakai TextField/Search!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (ev.key) {
                                Key.Spacebar -> {
                                    playerViewModel.togglePlayPause()
                                    true
                                }
                                Key.DirectionRight -> {
                                    if (ev.isCtrlPressed) {
                                        playerViewModel.skipNext()
                                    } else {
                                        val nextPos = playerViewModel.currentPlaybackPositionMs() + 10_000L
                                        playerViewModel.seekTo(nextPos)
                                    }
                                    true
                                }
                                Key.DirectionLeft -> {
                                    if (ev.isCtrlPressed) {
                                        playerViewModel.skipPrevious()
                                    } else {
                                        val prevPos = (playerViewModel.currentPlaybackPositionMs() - 10_000L).coerceAtLeast(0L)
                                        playerViewModel.seekTo(prevPos)
                                    }
                                    true
                                }
                                Key.N -> {
                                    playerViewModel.skipNext()
                                    true
                                }
                                Key.P -> {
                                    playerViewModel.skipPrevious()
                                    true
                                }
                                Key.M -> {
                                    val am = getSystemService(AUDIO_SERVICE) as? android.media.AudioManager
                                    am?.adjustStreamVolume(
                                        android.media.AudioManager.STREAM_MUSIC,
                                        android.media.AudioManager.ADJUST_TOGGLE_MUTE,
                                        android.media.AudioManager.FLAG_SHOW_UI,
                                    )
                                    true
                                }
                                else -> false
                            }
                        },
                ) {
                MupaApp(
                    uiState = uiState,
                    playerState = playerState,
                    openNowPlayingSignal = openNowPlayingSignal.intValue,
                    shortcut = shortcut.value,
                    onShortcutOpened = { shortcut.value = null },
                    onExitApp = { finish() },
                    onPlayTracks = playerViewModel::playQueue,
                    onPlayFromSearch = playerViewModel::playFromSearch,
                    onStartSimilarRadio = playerViewModel::startSimilarRadioFromCurrent,
                    onPlayShuffled = playerViewModel::playShuffled,
                    onActiveSourceChange = appViewModel::setActiveSource,
                    onImportLocalFiles = appViewModel::importLocalFiles,
                    onImportLocalFolder = appViewModel::importLocalFolder,
                    onGlassStyleChange = appViewModel::setGlassStyle,
                    onCrystalGlassTuningChange = appViewModel::setCrystalGlassTuning,
                    onThemePresetChange = appViewModel::setThemePreset,
                    onMascotEnabledChange = appViewModel::setMascotEnabled,
                    onAppIconStyleChange = { style ->
                        appViewModel.setAppIconStyle(style)
                        com.xeno.mupa.ui.theme.MupaAppIconSwitcher.applyIcon(applicationContext, style)
                    },
                    onFullPlayerStyleChange = appViewModel::setFullPlayerStyle,
                    onTopSheetStyleChange = appViewModel::setTopSheetStyle,
                    onSearchRegionChange = appViewModel::setSearchRegion,
                    onAppLanguageChange = { lang ->
                        appViewModel.setAppLanguage(lang)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            quietly {
                                val lm = applicationContext.getSystemService(android.app.LocaleManager::class.java)
                                lm?.applicationLocales = android.os.LocaleList.forLanguageTags(lang.bcp47Tag)
                            }
                        }
                    },
                    onOledModeChange = appViewModel::setOledMode,
                    onAuroraEnabledChange = appViewModel::setAuroraEnabled,
                    onPerformanceModeChange = appViewModel::setPerformanceMode,
                    onStripArtistNameChange = appViewModel::setStripArtistName,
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
                    onUpdateProfileIdentity = appViewModel::setProfileIdentity,
                    onPickProfileAvatarUri = appViewModel::setProfileAvatarUri,
                    onClearProfileAvatar = appViewModel::clearProfileAvatar,
                    onToggleFollowArtist = appViewModel::toggleFollowArtist,
                    onPlayNext = playerViewModel::playNext,
                    onAddToQueue = playerViewModel::addToQueue,
                    onOpenEditFavoriteArtists = appViewModel::openEditFavoriteArtists,
                    onCloseEditFavoriteArtists = appViewModel::closeEditFavoriteArtists,
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onResumePlayback = playerViewModel::resumePlayback,
                    onSeekTo = playerViewModel::seekTo,
                    onSkipNext = playerViewModel::skipNext,
                    onSkipPrevious = { playerViewModel.skipPrevious(allowRestart = true) },
                    onSwipeSkipPrevious = { playerViewModel.skipPrevious(allowRestart = false) },
                    onToggleShuffle = playerViewModel::toggleShuffle,
                    onCycleRepeat = playerViewModel::cycleRepeatMode,
                    onToggleFavorite = playerViewModel::toggleFavoriteCurrent,
                    onToggleDownloadCurrent = playerViewModel::toggleDownloadCurrentTrack,
                    onOpenOverlay = playerViewModel::openOverlay,
                    onCloseOverlay = playerViewModel::closeOverlay,
                    onOpenCinema = playerViewModel::openCinemaMode,
                    onCloseCinema = playerViewModel::closeCinemaMode,
                    onRetryLyrics = onRetryLyricsStable,
                    onSelectLyricsProvider = playerViewModel::selectLyricsProvider,
                    onImportLyricsUri = playerViewModel::importLyricsFromUri,
                    positionProvider = playerViewModel::currentPlaybackPositionMs,
                    onAdjustLyricsOffset = playerViewModel::adjustLyricsOffset,
                    onResetLyricsOffset = playerViewModel::resetLyricsOffset,
                    onAutoSyncLyricsOffset = playerViewModel::autoSyncLyricsOffset,
                    onCycleSleepTimer = playerViewModel::cycleSleepTimer,
                    onSetSleepTimerMinutes = playerViewModel::setSleepTimerMinutes,
                    onSetSleepTimerEndOfTrack = playerViewModel::setSleepTimerEndOfTrack,
                    onAdjustSleepTimer = playerViewModel::adjustSleepTimer,
                    onToggleSleepTimerPaused = playerViewModel::toggleSleepTimerPaused,
                    onCyclePlaybackSpeed = playerViewModel::cyclePlaybackSpeed,
                    onSetPlaybackSpeed = playerViewModel::setPlaybackSpeed,
                    onSetPlaybackPitch = playerViewModel::setPlaybackPitch,
                    onApplySpeedAndPitch = playerViewModel::applySpeedAndPitch,
                    onSubBassPunchChange = playerViewModel::setSubBassPunchDb,
                    onVolumeBoostChange = playerViewModel::setVolumeBoostPercent,
                    onSelectEqPreset = playerViewModel::selectEqPreset,
                    onEqBandChange = playerViewModel::updateEqBand,
                    onResetEq = playerViewModel::resetEq,
                    onUpdateAudioFxConfig = playerViewModel::updateAudioFxConfig,
                    onApplyFxScenePreset = playerViewModel::applyFxScenePreset,
                    onResetAudioFx = playerViewModel::resetAudioFx,
                    onCopyAudioProfileFrom = playerViewModel::copyAudioProfileFrom,
                    onResetAndDeleteActiveAudioProfile = playerViewModel::resetAndDeleteActiveAudioProfile,
                    onTogglePerSongTuning = playerViewModel::togglePerSongTuning,
                    onAutoEqQueryChange = playerViewModel::onAutoEqQueryChange,
                    onApplyAutoEqEntry = playerViewModel::applyAutoEqEntry,
                    onSelectQueueIndex = playerViewModel::selectQueueIndex,
                    onMoveQueueItem = playerViewModel::moveQueueItem,
                    onRemoveQueueItem = playerViewModel::removeQueueItem,
                    onClearUpcomingQueue = playerViewModel::clearUpcomingQueue,
                    onOptimizeQueueByBpm = playerViewModel::optimizeQueueByBpm,
                    onToggleSmartPicker = playerViewModel::toggleSmartPicker,
                    onClearManualQueue = playerViewModel::clearManualQueue,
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
                    onRepairMissingArtworks = appViewModel::repairMissingArtworks,
                )

                MupaUndoHost(Modifier.align(Alignment.BottomCenter))

                val pulseBanner by MupaPulseReporter.activeBanner.collectAsStateWithLifecycle()
                LaunchedEffect(pulseBanner?.id) {
                    if (pulseBanner != null) {
                        delay(6_500L)
                        MupaPulseReporter.dismissBanner()
                    }
                }
                pulseBanner?.let { msg ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(ComposeColor(0xEE141822))
                                .border(1.dp, ComposeColor(0xFF34D399).copy(alpha = 0.50f), RoundedCornerShape(20.dp))
                                .clickable { MupaPulseReporter.dismissBanner() }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = msg.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ComposeColor.White,
                            )
                            Text(
                                text = msg.body,
                                fontSize = 13.sp,
                                color = ComposeColor(0xD9F4F4F7),
                            )
                        }
                    }
                }

                val mobileDownloadRequest by appViewModel.mobileDownloadRequest.collectAsStateWithLifecycle()
                mobileDownloadRequest?.let { request ->
                    MobileDownloadDialog(
                        request = request,
                        onChoose = { choice, remember -> appViewModel.answerMobileDownload(choice, remember) },
                        onCancel = { appViewModel.answerMobileDownload(null) },
                    )
                }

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
    }
}
