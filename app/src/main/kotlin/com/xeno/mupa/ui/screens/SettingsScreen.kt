package com.xeno.mupa.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.data.pulse.MupaAdminBridge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.BuildConfig
import java.io.File
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaBrandMark
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaStatTile
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaWeeklyBarChart
import com.xeno.mupa.core.designsystem.component.mupaPress3D
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.lookSpec
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * Layar Pengaturan terpisah (Fase 2S — D & N7):
 * 5 grup: Tampilan, Pemutaran, Pustaka, Data, Tentang.
 * Setiap baris: judul 16sp, deskripsi maks 2 baris, kontrol kanan. Hanya kontrol yang benar-benar bekerja.
 */
private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
) {
    APPEARANCE("Tampilan & Tema", Icons.Rounded.Palette),
    AUDIO_LAB("Audio Lab", Icons.Rounded.GraphicEq),
    HAPTIC("Getaran & Haptik", Icons.Rounded.Vibration),
    LIBRARY("Pustaka & Lokal", Icons.Rounded.LibraryMusic),
    DATA("Data & Cadangan", Icons.Rounded.CloudSync),
    ENGINE("MupaEngine", Icons.Rounded.Bolt),
    ABOUT("Tentang & Lainnya", Icons.Rounded.Info),
    // Sub-halaman internal di bawah Audio Lab (tidak muncul sebagai tile duplikat di Hub utama)
    AUDIO_FX("Efek & Reverb", Icons.Rounded.Equalizer),
    PLAYBACK_TRANSITION("Transisi & Pemutaran", Icons.Rounded.Speed),
}

private fun SettingsCategory?.navigationDepth(): Int = when (this) {
    null -> 0
    SettingsCategory.AUDIO_FX, SettingsCategory.PLAYBACK_TRANSITION -> 2
    else -> 1
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    hardwareProfile: FlagshipHardwareProfile = FlagshipHardwareProfile(),
    connectedFoldersCount: Int,
    audioCacheBytes: Long,
    statusMessage: String?,
    onBack: () -> Unit,
    onGlassStyleChange: (GlassStyle) -> Unit,
    onThemePresetChange: (MupaThemePreset) -> Unit = {},
    onMascotEnabledChange: (Boolean) -> Unit = {},
    onAppIconStyleChange: (com.xeno.mupa.core.model.MupaAppIconStyle) -> Unit = {},
    onFullPlayerStyleChange: (FullPlayerStyle) -> Unit = {},
    onTopSheetStyleChange: (TopSheetStyle) -> Unit = {},
    onSearchRegionChange: (SearchRegion) -> Unit = {},
    onAppLanguageChange: (com.xeno.mupa.core.model.MupaAppLanguage) -> Unit = {},
    onOledModeChange: (Boolean) -> Unit,
    onUltraDynamicChange: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    eqPresetLabel: String = "Flat",
    eqGainsDb: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    audioFxConfig: com.xeno.mupa.playback.fx.MupaAudioFxConfig = com.xeno.mupa.playback.fx.MupaAudioFxConfig(),
    activeOutputRouteName: String = "Speaker HP",
    activeAudioProfileKey: String = "speaker",
    activeAudioProfileKind: String = "speaker",
    isActiveAudioProfileSaved: Boolean = false,
    savedAudioProfiles: List<com.xeno.mupa.ui.player.SavedAudioProfileOption> = emptyList(),
    playbackSpeed: Float = 1.0f,
    onUpdateAudioFxConfig: (com.xeno.mupa.playback.fx.MupaAudioFxConfig) -> Unit = {},
    onApplyFxScenePreset: (com.xeno.mupa.playback.fx.MupaFxScenePreset) -> Unit = {},
    onResetAudioFx: () -> Unit = {},
    onCopyAudioProfileFrom: (String) -> Unit = {},
    onResetAndDeleteActiveAudioProfile: () -> Unit = {},
    onCrossfadeSecondsChange: (Int) -> Unit = {},
    onSuperCrossfadeEnabledChange: (Boolean) -> Unit = {},
    onHapticEnabledChange: (Boolean) -> Unit = {},
    onHapticIntensityChange: (HapticIntensity) -> Unit = {},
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
    onClearAudioCache: () -> Unit,
    onImportLocalFolder: () -> Unit,
    onRescanLocalFolders: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearImageAndLyricsCache: () -> Unit,
    artworkRepairProgress: com.xeno.mupa.data.artwork.ArtworkRepairProgress? = null,
    onRepairMissingArtworks: () -> Unit = {},
    onOpenAttribution: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audioCacheMbText = remember(audioCacheBytes) {
        val mb = audioCacheBytes.toDouble() / (1024.0 * 1024.0)
        String.format(Locale.US, "%.1f MB terpakai", mb)
    }
    var boltTapCount by remember { mutableIntStateOf(0) }
    var lastBoltTapMs by remember { mutableStateOf(0L) }
    var showSecretCodeDialog by remember { mutableStateOf(false) }
    var secretCodeInput by remember { mutableStateOf("") }
    var secretCodeError by remember { mutableStateOf<String?>(null) }
    var activeCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }
    var showSearchRegionSheet by remember { mutableStateOf(false) }
    var showSignalPathSheet by remember { mutableStateOf(false) }
    var showSpotifyConnect by remember { mutableStateOf(false) }
    var showListenBrainzDialog by remember { mutableStateOf(false) }
    var listenBrainzTokenInput by remember(preferences.listenBrainzToken) { mutableStateOf(preferences.listenBrainzToken) }

    if (showSpotifyConnect) {
        com.xeno.mupa.ui.spotify.MupaSpotifyConnectDialog(
            onDismiss = { showSpotifyConnect = false },
        )
    }

    if (showListenBrainzDialog) {
        val isLbConnected = preferences.listenBrainzToken.isNotBlank() && preferences.listenBrainzUsername.isNotBlank()
        AlertDialog(
            onDismissRequest = { showListenBrainzDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(
                    text = "Integrasi ListenBrainz",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isLbConnected) {
                            "Terhubung sebagai @${preferences.listenBrainzUsername}. Scrobble otomatis & rak Weekly Exploration aktif di Beranda."
                        } else {
                            "Tempel User Token dari listenbrainz.org/settings untuk scrobble otomatis & rak Weekly Exploration di Beranda. Tanpa token, Mupa tetap memakai ListenBrainz Open Graph secara gratis."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = listenBrainzTokenInput,
                        onValueChange = { listenBrainzTokenInput = it },
                        singleLine = true,
                        label = { Text("User Token ListenBrainz") },
                        placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                MupaTextButton(
                    text = "Verifikasi & Simpan",
                    accent = true,
                    onClick = {
                        onConnectListenBrainzToken(listenBrainzTokenInput)
                        showListenBrainzDialog = false
                    },
                )
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isLbConnected) {
                        MupaTextButton(
                            text = "Putuskan",
                            onClick = {
                                onDisconnectListenBrainz()
                                listenBrainzTokenInput = ""
                                showListenBrainzDialog = false
                            },
                        )
                    }
                    MupaTextButton(
                        text = "Batal",
                        onClick = { showListenBrainzDialog = false },
                    )
                }
            },
        )
    }

    MupaFilterSheet(
        visible = showSearchRegionSheet,
        title = "Wilayah Pencarian",
        options = SearchRegion.entries.map { "${it.displayName} (${it.shortBadge})" },
        selectedIndex = SearchRegion.entries.indexOf(preferences.searchRegion).coerceAtLeast(0),
        onSelect = { idx ->
            SearchRegion.entries.getOrNull(idx)?.let(onSearchRegionChange)
        },
        onDismiss = { showSearchRegionSheet = false },
    )

    com.xeno.mupa.ui.screens.settings.SignalPathSheet(
        visible = showSignalPathSheet,
        outputRouteLabel = activeOutputRouteName,
        eqPresetLabel = eqPresetLabel,
        audioFxConfig = audioFxConfig,
        onDismiss = { showSignalPathSheet = false },
    )

    BackHandler(enabled = activeCategory != null) {
        activeCategory = when (activeCategory) {
            SettingsCategory.AUDIO_FX, SettingsCategory.PLAYBACK_TRANSITION -> SettingsCategory.AUDIO_LAB
            else -> null
        }
    }

    fun onBoltLogoTapped() {
        val now = android.os.SystemClock.elapsedRealtime()
        val nextCount = if (now - lastBoltTapMs <= 2_200L) boltTapCount + 1 else 1
        lastBoltTapMs = now
        if (nextCount >= 3) {
            boltTapCount = 0
            secretCodeInput = ""
            secretCodeError = null
            showSecretCodeDialog = true
        } else {
            boltTapCount = nextCount
        }
    }

    if (showSecretCodeDialog) {
        AlertDialog(
            onDismissRequest = { showSecretCodeDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            icon = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = MupaPalette.LogoCharcoal,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            title = {
                Text(
                    text = "Kode Akses MupaEngine",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Masukkan kode rahasia (FLAGSHIPMUPA atau UNLI) untuk membuka pengaturan MupaEngine ekstra.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = secretCodeInput,
                        onValueChange = {
                            secretCodeInput = it.uppercase().take(24)
                            secretCodeError = null
                        },
                        label = { Text("Kode akses") },
                        placeholder = { Text("Contoh: ...") },
                        singleLine = true,
                        isError = secretCodeError != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!secretCodeError.isNullOrBlank()) {
                        Text(
                            text = secretCodeError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                MupaPrimaryButton(
                    text = "Buka",
                    onClick = {
                        if (onUnlockSecretFlagship(secretCodeInput)) {
                            showSecretCodeDialog = false
                            onMupaEngineHiddenChange(false)
                        } else {
                            secretCodeError = "Kode salah. Periksa kembali kode aksesmu."
                        }
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = "Batal", onClick = { showSecretCodeDialog = false })
            },
        )
    }

    val themePrimary = MaterialTheme.colorScheme.primary
    val themePrimaryTint = themePrimary.copy(alpha = 0.14f)
    val glassLabel = when (preferences.glassStyle) {
        GlassStyle.SOLID -> "Solid"
        GlassStyle.CRYSTAL -> "Frosted"
        GlassStyle.LIQUID_PLUS -> "Liquid Glass"
    }
    val crossfadeLabel = if (preferences.crossfadeSeconds <= 0) "Mati" else "${preferences.crossfadeSeconds} dtk"
    val visibleCategories = remember(preferences.mupaEngineHiddenInSettings) {
        buildList {
            add(SettingsCategory.APPEARANCE)
            add(SettingsCategory.AUDIO_LAB)
            add(SettingsCategory.HAPTIC)
            add(SettingsCategory.LIBRARY)
            add(SettingsCategory.DATA)
            if (!preferences.mupaEngineHiddenInSettings) {
                add(SettingsCategory.ENGINE)
            }
            add(SettingsCategory.ABOUT)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Topbar adaptif: di Hub tampil "Pengaturan", di sub-halaman tampil nama kategori
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = {
                    if (activeCategory != null) {
                        activeCategory = when (activeCategory) {
                            SettingsCategory.AUDIO_FX, SettingsCategory.PLAYBACK_TRANSITION -> SettingsCategory.AUDIO_LAB
                            else -> null
                        }
                    } else {
                        onBack()
                    }
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = if (activeCategory != null) "Kembali ke Pengaturan" else "Kembali ke Akun",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
            Text(
                text = when (activeCategory) {
                    null -> mupaStrings.settingsTitle
                    SettingsCategory.APPEARANCE -> mupaStrings.settingsAppearance
                    SettingsCategory.AUDIO_LAB -> mupaStrings.settingsAudioLab
                    SettingsCategory.HAPTIC -> mupaStrings.settingsHaptic
                    SettingsCategory.LIBRARY -> mupaStrings.settingsLibrary
                    SettingsCategory.DATA -> mupaStrings.settingsData
                    SettingsCategory.ENGINE -> mupaStrings.settingsEngine
                    SettingsCategory.ABOUT -> mupaStrings.settingsAbout
                    SettingsCategory.AUDIO_FX -> mupaStrings.settingsAudioFx
                    SettingsCategory.PLAYBACK_TRANSITION -> mupaStrings.settingsTransition
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                MupaMotion.hierarchicalContentTransform(
                    forward = targetState.navigationDepth() >= initialState.navigationDepth(),
                )
            },
            label = "settingsCategoryTransition",
            modifier = Modifier.weight(1f),
        ) { currentCategory ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = MupaSpacing.ScreenHorizontal,
                    end = MupaSpacing.ScreenHorizontal,
                    top = 4.dp,
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!statusMessage.isNullOrBlank()) {
                    item(key = "settings_status") {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = themePrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(themePrimaryTint)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                if (currentCategory == null) {
                    // Hub Pengaturan Ringkas: kotak-kotak kategori rapi 2 kolom
                    val categoryRows = visibleCategories.chunked(2)
                    itemsIndexed(
                        items = categoryRows,
                        key = { idx, _ -> "settings_hub_row_$idx" },
                    ) { _, rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { cat ->
                                val summary = when (cat) {
                                    SettingsCategory.APPEARANCE -> "${preferences.themePreset.displayName} · $glassLabel"
                                    SettingsCategory.AUDIO_LAB -> if (audioFxConfig.hasAnyEffectEnabled) {
                                        "EQ · ${audioFxConfig.activeEffectCount} FX · Crossfade $crossfadeLabel"
                                    } else {
                                        "EQ · Reverb · Crossfade $crossfadeLabel"
                                    }
                                    SettingsCategory.HAPTIC -> if (preferences.hapticEnabled) {
                                        "Aktif · ${preferences.hapticIntensity.label}"
                                    } else {
                                        "Nonaktif"
                                    }
                                    SettingsCategory.LIBRARY -> if (preferences.listenBrainzUsername.isNotBlank()) {
                                        "Spotify · @${preferences.listenBrainzUsername} · ${preferences.searchRegion.displayName}"
                                    } else {
                                        "Spotify · ListenBrainz · ${preferences.searchRegion.displayName}"
                                    }
                                    SettingsCategory.DATA -> if (preferences.dataSaverEnabled) {
                                        "Hemat Kuota · Backup"
                                    } else {
                                        "Kuota, backup & cache"
                                    }
                                    SettingsCategory.ENGINE -> if (preferences.flagshipHyperEngineEnabled) {
                                        "${hardwareProfile.peakRefreshRateHz} Hz · Aktif"
                                    } else {
                                        "Performa perangkat"
                                    }
                                    SettingsCategory.ABOUT -> "Mupa by KOVA · v${BuildConfig.VERSION_NAME} & Pembaruan"
                                    SettingsCategory.AUDIO_FX -> "Reverb · Spatial · 8D · Limiter"
                                    SettingsCategory.PLAYBACK_TRANSITION -> "Crossfade $crossfadeLabel"
                                }
                                val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
                                val catTitle = when (cat) {
                                    SettingsCategory.APPEARANCE -> mupaStrings.settingsAppearance
                                    SettingsCategory.AUDIO_LAB -> mupaStrings.settingsAudioLab
                                    SettingsCategory.HAPTIC -> mupaStrings.settingsHaptic
                                    SettingsCategory.LIBRARY -> mupaStrings.settingsLibrary
                                    SettingsCategory.DATA -> mupaStrings.settingsData
                                    SettingsCategory.ENGINE -> mupaStrings.settingsEngine
                                    SettingsCategory.ABOUT -> mupaStrings.settingsAbout
                                    SettingsCategory.AUDIO_FX -> mupaStrings.settingsAudioFx
                                    SettingsCategory.PLAYBACK_TRANSITION -> mupaStrings.settingsTransition
                                }
                                SettingsCategoryBox(
                                    title = catTitle,
                                    subtitle = summary,
                                    icon = cat.icon,
                                    onClick = { activeCategory = cat },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Sub-halaman: Audio Lab (2×2 hub visual ala Mochy)
                if (currentCategory == SettingsCategory.AUDIO_LAB) {
                    item(key = "group_audio_lab_hub") {
                        com.xeno.mupa.ui.screens.settings.AudioLabHubContent(
                            eqPresetLabel = eqPresetLabel,
                            eqGainsDb = eqGainsDb,
                            audioFxConfig = audioFxConfig,
                            crossfadeLabel = crossfadeLabel,
                            superCrossfadeEnabled = preferences.superCrossfadeEnabled,
                            outputRouteLabel = activeOutputRouteName,
                            activeProfileKey = activeAudioProfileKey,
                            activeProfileKind = activeAudioProfileKind,
                            isProfileSaved = isActiveAudioProfileSaved,
                            savedProfiles = savedAudioProfiles,
                            playbackSpeed = playbackSpeed,
                            onOpenEqualizer = onOpenEqualizer,
                            onOpenAudioFx = { activeCategory = SettingsCategory.AUDIO_FX },
                            onOpenCrossfade = { activeCategory = SettingsCategory.PLAYBACK_TRANSITION },
                            onOpenSignalPath = { showSignalPathSheet = true },
                            onApplyScene = onApplyFxScenePreset,
                            onCopyProfileFrom = onCopyAudioProfileFrom,
                            onResetActiveProfile = onResetAndDeleteActiveAudioProfile,
                        )
                    }
                }

                // Sub-halaman: Efek & Reverb (Pure Kotlin 32-bit Float DSP)
                if (currentCategory == SettingsCategory.AUDIO_FX) {
                    item(key = "group_audio_fx") {
                        com.xeno.mupa.ui.screens.settings.AudioFxContent(
                            config = audioFxConfig,
                            activeDeviceLabel = activeOutputRouteName,
                            playbackSpeed = playbackSpeed,
                            onUpdateConfig = onUpdateAudioFxConfig,
                            onApplyScene = onApplyFxScenePreset,
                            onResetFx = onResetAudioFx,
                        )
                    }
                }

                // Sub-halaman: MupaEngine (terpisah seperti dulu)
                if (currentCategory == SettingsCategory.ENGINE && !preferences.mupaEngineHiddenInSettings) {
                    item(key = "group_mupa_engine") {
                        val isEngineOn = preferences.flagshipHyperEngineEnabled
                        val isOverdriveOn = isEngineOn && preferences.secretFlagshipUnlocked && preferences.secretFlagshipActive
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isOverdriveOn) "MupaEngine · Flagship Overdrive" else "MupaEngine · Flagship",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = themePrimary,
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(MupaRadii.Pill)
                                        .clickable {
                                            onMupaEngineHiddenChange(true)
                                            activeCategory = null
                                        }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = "Sembunyikan MupaEngine",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Sembunyikan",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.Card)
                                    .background(
                                        if (isEngineOn) {
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    themePrimary.copy(alpha = if (isOverdriveOn) 0.24f else 0.16f),
                                                    MaterialTheme.colorScheme.surfaceContainer,
                                                    MaterialTheme.colorScheme.tertiary.copy(alpha = if (isOverdriveOn) 0.16f else 0.10f),
                                                ),
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.surfaceContainer,
                                                    MaterialTheme.colorScheme.surfaceContainer,
                                                ),
                                            )
                                        },
                                    )
                                    .border(
                                        width = if (isEngineOn) 1.25.dp else 1.dp,
                                        color = if (isEngineOn) {
                                            themePrimary.copy(alpha = if (isOverdriveOn) 0.65f else 0.45f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = MupaRadii.Card,
                                    )
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    // Ketuk Logo Petir 3x untuk membuka input kode FLAGSHIPMUPA
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(themePrimary, MaterialTheme.colorScheme.tertiary),
                                                ),
                                            )
                                            .clickable { onBoltLogoTapped() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bolt,
                                            contentDescription = "Logo MupaEngine",
                                            tint = MupaPalette.LogoCharcoal,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hardwareProfile.isFlagshipDevice) "MupaEngine · Flagship Terdeteksi" else "MupaEngine · Perangkat Standar",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = if (hardwareProfile.isFlagshipDevice) themePrimary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = hardwareProfile.summaryLine,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                MupaSettingRow(
                                    title = "MupaEngine",
                                    subtitle = "Kunci ${hardwareProfile.peakRefreshRateHz} Hz, DNS 0ms, RAM Art 38%, Cache Audio 1.5 GB, 5× Prefetch & 256 KB Pre-Buffer",
                                    checked = isEngineOn,
                                    onCheckedChange = onFlagshipHyperEngineChange,
                                )

                                if (isEngineOn) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val chips = buildList {
                                            add("${hardwareProfile.peakRefreshRateHz} Hz Lock")
                                            if (preferences.dataSaverEnabled) {
                                                add("Hemat Kuota · 64-80kbps")
                                                add("0 Prefetch · Buffer 22s")
                                            } else {
                                                add(if (isOverdriveOn && preferences.overdriveAudioPrefetch) "Cache 2 GB · 6× Stream" else "Cache 1.5 GB · 5× Stream")
                                            }
                                            add(if (isOverdriveOn && preferences.overdriveZeroCrossfade) "RAM 45% · 0ms Snap" else "RAM 38% · 60ms")
                                            add(
                                                if (hardwareProfile.dnsCacheHits > 0L) {
                                                    "DNS ${hardwareProfile.dnsCacheHits} hit"
                                                } else {
                                                    "DNS Cache 0ms"
                                                },
                                            )
                                            if (!preferences.dataSaverEnabled && hardwareProfile.audioHeadPrefetchHits > 0L) {
                                                add("Pre-Buffer ${hardwareProfile.audioHeadPrefetchHits}×")
                                            }
                                            if (hardwareProfile.lastWarmupMs > 0L) {
                                                add("Warmup ${hardwareProfile.lastWarmupMs}ms")
                                            }
                                            add(
                                                if (hardwareProfile.stallRescueCount > 0L) {
                                                    "Anti-Hang ${hardwareProfile.stallRescueCount}× Pulih"
                                                } else {
                                                    "Anti-Hang Watchdog"
                                                },
                                            )
                                            add("HTTP/2 Ping 15s")
                                        }
                                        chips.forEach { badge ->
                                            Text(
                                                text = badge,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                                ),
                                                color = themePrimary,
                                                modifier = Modifier
                                                    .clip(MupaRadii.Pill)
                                                    .background(themePrimaryTint)
                                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                            )
                                        }
                                    }

                                    // Info rekomendasi mode paling pas otomatis untuk HP ini
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                                            .padding(horizontal = 11.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = hardwareProfile.recommendedProfileTitle,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = hardwareProfile.recommendedProfileReason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    MupaSecondaryButton(
                                        text = "Optimalkan & Hangatkan Koneksi",
                                        icon = Icons.Rounded.Speed,
                                        onClick = onOptimizeHyperEngineNow,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                // Panel Pengaturan Flagship Tambahan (terbuka via kode FLAGSHIPMUPA, bisa ON/OFF atau Hapus)
                                if (preferences.secretFlagshipUnlocked) {
                                    HorizontalDivider(color = themePrimary.copy(alpha = 0.35f))

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                                            .border(1.dp, themePrimary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.LockOpen,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = "Flagship Overdrive · Ekstra",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                )
                                            }
                                            MupaTextButton(
                                                text = "Hapus",
                                                accent = true,
                                                onClick = onRemoveSecretFlagship,
                                            )
                                        }

                                        MupaSettingRow(
                                            title = "Aktifkan Mode Overdrive",
                                            subtitle = "Sakelar utama seluruh percepatan ekstrem FLAGSHIPMUPA",
                                            checked = preferences.secretFlagshipActive,
                                            onCheckedChange = onSecretFlagshipActiveChange,
                                            enabled = isEngineOn,
                                        )

                                        if (preferences.secretFlagshipActive && isEngineOn) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            MupaSettingRow(
                                                title = "Pre-Buffer 256 KB & 6× Stream",
                                                subtitle = "Start 180ms, buffer 180 dtk (64 MB), 2× pre-warm audio & Cache 2 GB",
                                                checked = preferences.overdriveAudioPrefetch,
                                                onCheckedChange = { checked ->
                                                    onOverdriveFlagsChange(
                                                        checked,
                                                        preferences.overdriveZeroCrossfade,
                                                        preferences.overdriveSearchBoost,
                                                        preferences.overdriveNetworkLock,
                                                    )
                                                },
                                            )
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            MupaSettingRow(
                                                title = "Zero-Crossfade 0ms & RAM 45%",
                                                subtitle = "Gambar langsung tajam 0ms, 512 MB disk art & 8× pra-dekode sampul HD",
                                                checked = preferences.overdriveZeroCrossfade,
                                                onCheckedChange = { checked ->
                                                    onOverdriveFlagsChange(
                                                        preferences.overdriveAudioPrefetch,
                                                        checked,
                                                        preferences.overdriveSearchBoost,
                                                        preferences.overdriveNetworkLock,
                                                    )
                                                },
                                            )
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            MupaSettingRow(
                                                title = "Ultra Search 20× & Hedge 450ms",
                                                subtitle = "200 koneksi OkHttp, 20 jalur pencarian paralel & failover super cepat",
                                                checked = preferences.overdriveSearchBoost,
                                                onCheckedChange = { checked ->
                                                    onOverdriveFlagsChange(
                                                        preferences.overdriveAudioPrefetch,
                                                        preferences.overdriveZeroCrossfade,
                                                        checked,
                                                        preferences.overdriveNetworkLock,
                                                    )
                                                },
                                            )
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            MupaSettingRow(
                                                title = "Kunci Wi-Fi/5G High-Performance",
                                                subtitle = "Network WakeLock agar kecepatan streaming tidak dicekik saat layar mati",
                                                checked = preferences.overdriveNetworkLock,
                                                onCheckedChange = { checked ->
                                                    onOverdriveFlagsChange(
                                                        preferences.overdriveAudioPrefetch,
                                                        preferences.overdriveZeroCrossfade,
                                                        preferences.overdriveSearchBoost,
                                                        checked,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }

                                // Panel Khusus Mode UNLI (terbuka via kode rahasia UNLI: Cache hingga 5 GB + Jaringan Ultra-Agresif)
                                val unliCtx = LocalContext.current
                                var dualNetEnabled by remember(hardwareProfile.dualNetworkBoostEnabled) {
                                    mutableStateOf(
                                        hardwareProfile.dualNetworkBoostEnabled ||
                                            com.xeno.mupa.core.model.MupaHyperEngineConfig.dualNetworkBoostEnabled,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MupaSettingRow(
                                    title = "Dual-Network Boost (Wi-Fi + 4G/5G)",
                                    subtitle = if (dualNetEnabled) {
                                        val warm = com.xeno.mupa.performance.MupaDualNetworkEngine.isCellularWarm
                                        val rescues = com.xeno.mupa.performance.MupaDualNetworkEngine.failoverCount
                                        val statusTxt = if (warm) "Wi-Fi + 4G/5G Siaga" else "Menyiapkan 4G/5G"
                                        "$statusTxt · Failover instan 0ms saat Wi-Fi kedip (tercatat ${rescues}× rescue)"
                                    } else {
                                        "Aktifkan jalur data seluler bersamaan dengan Wi-Fi agar lagu tidak putus saat Wi-Fi goyah (hemat baterai saat OFF)"
                                    },
                                    checked = dualNetEnabled,
                                    onCheckedChange = { checked ->
                                        com.xeno.mupa.performance.MupaDualNetworkEngine.setEnabled(unliCtx, checked)
                                        dualNetEnabled = checked
                                    },
                                )

                                var audioCacheUsedBytes by remember { mutableStateOf(0L) }
                                LaunchedEffect(currentCategory) {
                                    audioCacheUsedBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.xeno.mupa.playback.MupaAudioCache.computeDiskUsageBytes(unliCtx)
                                    }
                                }
                                val maxCacheBytes = com.xeno.mupa.core.model.MupaHyperEngineConfig.audioDiskCacheBytes.coerceAtLeast(1L)
                                val cacheRatio = (audioCacheUsedBytes.toFloat() / maxCacheBytes.toFloat()).coerceIn(0f, 1f)
                                val usedLabel = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(audioCacheUsedBytes)
                                val limitLabel = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(maxCacheBytes)

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Cache Audio Disk Terpakai",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "$usedLabel / $limitLabel",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = themePrimary,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(MupaRadii.Pill)
                                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(cacheRatio.coerceAtLeast(if (audioCacheUsedBytes > 0L) 0.02f else 0f))
                                                .height(5.dp)
                                                .clip(MupaRadii.Pill)
                                                .background(themePrimary),
                                        )
                                    }
                                }

                                var unliUnlocked by remember(hardwareProfile.unliModeUnlocked) {
                                    mutableStateOf(hardwareProfile.unliModeUnlocked || com.xeno.mupa.core.model.MupaHyperEngineConfig.unliModeUnlocked)
                                }
                                var unliActive by remember(hardwareProfile.unliModeActive) {
                                    mutableStateOf(hardwareProfile.unliModeActive || com.xeno.mupa.core.model.MupaHyperEngineConfig.unliModeActive)
                                }
                                var unliCacheGb by remember(hardwareProfile.unliAudioCacheGb) {
                                    mutableIntStateOf(com.xeno.mupa.core.model.MupaHyperEngineConfig.unliAudioCacheGb.coerceIn(1, 5))
                                }
                                if (unliUnlocked) {
                                    HorizontalDivider(color = Color(0xFF38BDF8).copy(alpha = 0.35f))

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color(0xFF0EA5E9).copy(alpha = 0.10f))
                                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Bolt,
                                                    contentDescription = null,
                                                    tint = Color(0xFF38BDF8),
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = "UNLI · Unlimited Engine",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = Color(0xFF38BDF8),
                                                )
                                            }
                                            MupaTextButton(
                                                text = "Hapus",
                                                accent = true,
                                                onClick = {
                                                    com.xeno.mupa.performance.FlagshipHyperEngine.removeUnliMode(unliCtx)
                                                    unliUnlocked = false
                                                    unliActive = false
                                                },
                                            )
                                        }

                                        MupaSettingRow(
                                            title = "Aktifkan Mode UNLI",
                                            subtitle = "Jaringan ultra-agresif: 5× prefetch, 512 KB×2 disk pre-warm, buffer 4 mnt (96 MB), start 250ms & hedge 850ms",
                                            checked = unliActive,
                                            onCheckedChange = { checked ->
                                                com.xeno.mupa.performance.FlagshipHyperEngine.setUnliModeActive(unliCtx, checked)
                                                unliActive = checked
                                            },
                                            enabled = isEngineOn,
                                        )

                                        if (unliActive && isEngineOn) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Kapasitas Cache Audio Disk: $unliCacheGb GB",
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = "Simpan ratusan lagu di cache disk super besar (+ 1 GB cache sampul). Berlaku penuh saat app dibuka ulang.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    listOf(1, 2, 3, 4, 5).forEach { gb ->
                                                        val selected = unliCacheGb == gb
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .background(
                                                                    if (selected) Color(0xFF38BDF8).copy(alpha = 0.24f)
                                                                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                                                                )
                                                                .border(
                                                                    1.dp,
                                                                    if (selected) Color(0xFF38BDF8)
                                                                    else MaterialTheme.colorScheme.outlineVariant,
                                                                    RoundedCornerShape(10.dp),
                                                                )
                                                                .clickable {
                                                                    com.xeno.mupa.performance.FlagshipHyperEngine.setUnliAudioCacheGb(unliCtx, gb)
                                                                    unliCacheGb = gb
                                                                }
                                                                .padding(vertical = 8.dp),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            Text(
                                                                text = "${gb}GB",
                                                                style = MaterialTheme.typography.labelMedium.copy(
                                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                                ),
                                                                color = if (selected) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sub-halaman: Tampilan & Tema (isi Themes + Bahasa + Tampilan tetap sama)
                if (currentCategory == SettingsCategory.APPEARANCE) {
                    item(key = "group_app_language") {
                        val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
                        SettingsGroupCard(title = mupaStrings.languageTitle) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = mupaStrings.languageSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    com.xeno.mupa.core.model.MupaAppLanguage.entries.forEach { lang ->
                                        val selected = preferences.appLanguage == lang
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(MupaRadii.Pill)
                                                .background(
                                                    if (selected) themePrimary.copy(alpha = 0.22f)
                                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (selected) themePrimary.copy(alpha = 0.60f)
                                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                                    shape = MupaRadii.Pill,
                                                )
                                                .clickable { onAppLanguageChange(lang) }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = lang.nativeLabel,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                ),
                                                color = if (selected) themePrimary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "group_themes") {
                        SettingsGroupCard(title = "Themes") {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Tema Warna",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Saat ini: ${preferences.themePreset.displayName} · ${preferences.themePreset.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                // 7 Whole-App Look Themes (Grid 2 kolom dengan pratinjau geometri & karakter nyata)
                                val themeRows = remember { MupaThemePreset.entries.chunked(2) }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    themeRows.forEach { rowPresets ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            rowPresets.forEach { preset ->
                                                val spec = preset.paletteSpec()
                                                val presetLook = preset.lookSpec()
                                                val isSelected = preferences.themePreset == preset
                                                val isLiquidPreset = preset == MupaThemePreset.LIQUID
                                                val isTerminal = preset == MupaThemePreset.TERMINAL_CRT
                                                val isManga = preset == MupaThemePreset.MANGA_INK
                                                val isWalkman = preset == MupaThemePreset.ANALOG_WALKMAN
                                                val isMiyu = preset == MupaThemePreset.MIYU_EDITION
                                                val cardShape = RoundedCornerShape(
                                                    when {
                                                        isTerminal -> 3.dp
                                                        isManga -> 5.dp
                                                        isWalkman -> 7.dp
                                                        else -> 14.dp
                                                    },
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(cardShape)
                                                        .background(
                                                            when {
                                                                isTerminal -> Brush.verticalGradient(listOf(spec.background, spec.surface1))
                                                                isManga -> Brush.verticalGradient(listOf(spec.surface1, spec.background))
                                                                isLiquidPreset && isSelected -> Brush.verticalGradient(
                                                                    listOf(
                                                                        Color.White.copy(alpha = 0.16f),
                                                                        Color(0xFF171B26).copy(alpha = 0.62f),
                                                                        Color.White.copy(alpha = 0.08f),
                                                                    ),
                                                                )
                                                                isSelected -> Brush.verticalGradient(listOf(spec.surface2, spec.surface1))
                                                                else -> Brush.verticalGradient(
                                                                    listOf(
                                                                        spec.surface1.copy(alpha = 0.70f),
                                                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                                                    ),
                                                                )
                                                            },
                                                        )
                                                        .border(
                                                            width = when {
                                                                isSelected -> 1.6.dp
                                                                isManga -> 1.3.dp
                                                                else -> 1.dp
                                                            },
                                                            brush = if (isLiquidPreset && isSelected) {
                                                                Brush.linearGradient(
                                                                    listOf(
                                                                        Color.White.copy(alpha = 0.80f),
                                                                        Color.White.copy(alpha = 0.18f),
                                                                        Color(0xFFDDF4FF).copy(alpha = 0.45f),
                                                                        Color.White.copy(alpha = 0.60f),
                                                                    ),
                                                                )
                                                            } else {
                                                                val borderColor = when {
                                                                    isSelected -> spec.primary
                                                                    isTerminal -> spec.primary.copy(alpha = 0.52f)
                                                                    isManga -> Color.White.copy(alpha = 0.58f)
                                                                    isWalkman -> spec.primary.copy(alpha = 0.36f)
                                                                    else -> MaterialTheme.colorScheme.outlineVariant
                                                                }
                                                                Brush.linearGradient(listOf(borderColor, borderColor))
                                                            },
                                                            shape = cardShape,
                                                        )
                                                        .clickable { onThemePresetChange(preset) }
                                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                                ) {
                                                    if (isMiyu) {
                                                        androidx.compose.foundation.Image(
                                                            painter = androidx.compose.ui.res.painterResource(id = com.xeno.mupa.R.drawable.miyu_chibi_smug),
                                                            contentDescription = "Miyu",
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(CircleShape)
                                                                .background(spec.surface2)
                                                                .border(1.dp, spec.primary.copy(alpha = 0.7f), CircleShape),
                                                        )
                                                    } else {
                                                        val swatchShape = if (presetLook.usesSharpGeometry) RoundedCornerShape(3.dp) else CircleShape
                                                        Box(
                                                            modifier = Modifier
                                                                .size(26.dp)
                                                                .clip(swatchShape)
                                                                .background(
                                                                    when {
                                                                        isTerminal -> Brush.verticalGradient(listOf(spec.background, spec.surface2))
                                                                        isManga -> Brush.linearGradient(listOf(Color.Black, Color(0xFF1A1A20)))
                                                                        isLiquidPreset -> Brush.linearGradient(
                                                                            listOf(
                                                                                Color.White.copy(alpha = 0.92f),
                                                                                Color(0xFFAADFFF).copy(alpha = 0.72f),
                                                                                Color(0xFF283244),
                                                                            ),
                                                                        )
                                                                        else -> Brush.linearGradient(listOf(spec.primary, spec.secondary))
                                                                    },
                                                                )
                                                                .border(
                                                                    width = if (isManga || isTerminal) 1.2.dp else 1.dp,
                                                                    color = if (isTerminal) spec.primary else spec.liquidRimAccent.copy(alpha = 0.75f),
                                                                    shape = swatchShape,
                                                                ),
                                                            contentAlignment = Alignment.Center,
                                                        ) {
                                                            when {
                                                                isSelected -> Icon(
                                                                    imageVector = Icons.Rounded.Check,
                                                                    contentDescription = null,
                                                                    tint = if (isTerminal || isManga) spec.primary else MupaPalette.LogoCharcoal,
                                                                    modifier = Modifier.size(14.dp),
                                                                )
                                                                isTerminal -> Text(
                                                                    text = ">_",
                                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                                        fontWeight = FontWeight.Bold,
                                                                    ),
                                                                    color = spec.primary,
                                                                )
                                                                isManga -> Box(
                                                                    modifier = Modifier
                                                                        .size(8.dp)
                                                                        .clip(CircleShape)
                                                                        .background(spec.secondary),
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = preset.displayName,
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                                fontFamily = if (isTerminal) androidx.compose.ui.text.font.FontFamily.Monospace else MaterialTheme.typography.labelLarge.fontFamily,
                                                            ),
                                                            color = if (isTerminal) spec.primary else MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        val tagLabel = when (preset) {
                                                            MupaThemePreset.TERMINAL_CRT -> "Mono · TTY0"
                                                            MupaThemePreset.MANGA_INK -> "Komik · 1.5dp"
                                                            MupaThemePreset.ANALOG_WALKMAN -> "Hi-Fi · Grain"
                                                            MupaThemePreset.MIYU_EDITION -> "Maskot :3"
                                                            MupaThemePreset.LIQUID -> "Glass iOS"
                                                            MupaThemePreset.FROSTED -> "Slate Sejuk"
                                                            MupaThemePreset.AMBER -> "Flagship"
                                                        }
                                                        Text(
                                                            text = tagLabel,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                        )
                                                    }
                                                }
                                            }
                                            if (rowPresets.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Maskot Anime Miyu & Pilihan Ikon Aplikasi
                                com.xeno.mupa.ui.components.MiyuShowcaseBanner(
                                    mascotEnabled = preferences.mascotEnabled,
                                    onToggleMascot = { onMascotEnabledChange(!preferences.mascotEnabled) },
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Ikon Aplikasi",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        com.xeno.mupa.core.model.MupaAppIconStyle.entries.forEach { iconStyle ->
                                            val isIconSelected = preferences.appIconStyle == iconStyle
                                            val tileShape = RoundedCornerShape(12.dp)
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(tileShape)
                                                    .background(
                                                        if (isIconSelected) {
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                                        },
                                                    )
                                                    .border(
                                                        width = if (isIconSelected) 1.5.dp else 1.dp,
                                                        color = if (isIconSelected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant
                                                        },
                                                        shape = tileShape,
                                                    )
                                                    .clickable { onAppIconStyleChange(iconStyle) }
                                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                val previewBg = when (iconStyle) {
                                                    com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_CORAL -> Color(0xFFFF5A3C)
                                                    else -> Color(0xFF16161A)
                                                }
                                                val previewDrawable = when (iconStyle) {
                                                    com.xeno.mupa.core.model.MupaAppIconStyle.CLASSIC -> com.xeno.mupa.R.drawable.ic_launcher_foreground
                                                    else -> com.xeno.mupa.R.drawable.ic_launcher_miyu_foreground
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(previewBg)
                                                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    androidx.compose.foundation.Image(
                                                        painter = androidx.compose.ui.res.painterResource(id = previewDrawable),
                                                        contentDescription = iconStyle.displayName,
                                                        modifier = Modifier.size(36.dp),
                                                    )
                                                }
                                                Text(
                                                    text = iconStyle.displayName,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (isIconSelected) FontWeight.Bold else FontWeight.Medium,
                                                    ),
                                                    color = if (isIconSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "group_appearance") {
                        SettingsGroupCard(title = "Tampilan") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Permukaan Melayang",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = when (preferences.glassStyle) {
                                            GlassStyle.SOLID -> "Mini Player & Bar Bawah: Solid — satin tenang mengikuti palet tema."
                                            GlassStyle.CRYSTAL -> "Mini Player & Bar Bawah: Frosted — kaca buram matte dengan blur lembut."
                                            GlassStyle.LIQUID_PLUS -> "Mini Player & Bar Bawah: Liquid — iOS Liquid Glass bening, kilau cembung & tepian spekular."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                SurfaceStylePreviewStrip(
                                    selectedStyle = preferences.glassStyle,
                                    selectedTheme = preferences.themePreset,
                                    isOled = preferences.isOledMode,
                                )

                                MupaSegmentedTabs(
                                    items = listOf("Solid", "Frosted", "Liquid"),
                                    selectedIndex = GlassStyle.entries.indexOf(preferences.glassStyle).coerceIn(0, 2),
                                    onSelect = { idx ->
                                        GlassStyle.entries.getOrNull(idx)?.let(onGlassStyleChange)
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Gaya Pemutar Penuh: Mupa Aura (gaya khas Mupa) vs Full Bleed (sampul penuh tepi-ke-tepi)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Mode Pemutar Penuh",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${preferences.fullPlayerStyle.displayName} · ${preferences.fullPlayerStyle.description}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                MupaSegmentedTabs(
                                    items = FullPlayerStyle.entries.map { it.displayName },
                                    selectedIndex = FullPlayerStyle.entries.indexOf(preferences.fullPlayerStyle)
                                        .coerceIn(0, FullPlayerStyle.entries.lastIndex),
                                    onSelect = { idx ->
                                        FullPlayerStyle.entries.getOrNull(idx)?.let(onFullPlayerStyleChange)
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Gaya Top Sheet / Bilah Status atas: Fade Hitam vs Blur
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Top Sheet",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = preferences.topSheetStyle.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                MupaSegmentedTabs(
                                    items = TopSheetStyle.entries.map { it.displayName },
                                    selectedIndex = TopSheetStyle.entries.indexOf(preferences.topSheetStyle)
                                        .coerceIn(0, TopSheetStyle.entries.lastIndex),
                                    onSelect = { idx ->
                                        TopSheetStyle.entries.getOrNull(idx)?.let(onTopSheetStyleChange)
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Ultra Dynamic",
                                subtitle = "Latar & kilau warna mengikuti palet sampul lagu secara halus",
                                checked = preferences.isAuroraEnabled,
                                onCheckedChange = onUltraDynamicChange,
                                enabled = true,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Mode OLED",
                                subtitle = "Latar dasar hitam pekat #000000 — Liquid Glass, blur & warna dinamis tetap aktif",
                                checked = preferences.isOledMode,
                                onCheckedChange = onOledModeChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Mode Performa",
                                subtitle = "Hemat baterai & GPU: latar statis tanpa blur atau drift",
                                checked = preferences.isPerformanceMode,
                                onCheckedChange = onPerformanceModeChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Splash Screen",
                                subtitle = "Tampilkan animasi pembuka saat masuk; jika mati langsung ke aplikasi",
                                checked = preferences.splashScreenEnabled,
                                onCheckedChange = onSplashScreenEnabledChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val widgetCtx = LocalContext.current
                            var widgetPinFeedback by remember { mutableStateOf<String?>(null) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Widget Layar Utama",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = widgetPinFeedback
                                        ?: "Pasang widget ambient Mupa yang ikut warna sampul album langsung ke beranda HP.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.entries.forEach { size ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(MupaRadii.Pill)
                                                .background(themePrimaryTint)
                                                .border(1.dp, themePrimary.copy(alpha = 0.30f), MupaRadii.Pill)
                                                .clickable {
                                                    val ok = com.xeno.mupa.widget.MupaWidgetUpdater.requestPinWidget(widgetCtx, size)
                                                    widgetPinFeedback = if (ok) {
                                                        "Konfirmasi pemasangan widget ${size.label} di launcher."
                                                    } else {
                                                        "Launcher belum mendukung pin otomatis — tambahkan lewat menu Widget HP."
                                                    }
                                                }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = size.label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = themePrimary,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // v5.1.0: Apple Music Animated Artwork toggle
                            run {
                                val animArtCtx = LocalContext.current
                                var animArtEnabled by remember {
                                    mutableStateOf(com.xeno.mupa.data.artwork.AnimatedArtworkConfig.isEnabled)
                                }
                                MupaSettingRow(
                                    title = "Animasi Sampul Apple Music",
                                    subtitle = "Putar sampul album bergerak (HLS tanpa login) di layar Now Playing Full Bleed & Aura. Otomatis jeda saat Hemat Data/Thermal.",
                                    checked = animArtEnabled,
                                    onCheckedChange = { enabled ->
                                        animArtEnabled = enabled
                                        com.xeno.mupa.data.artwork.AnimatedArtworkConfig.setEnabled(animArtCtx, enabled)
                                    },
                                )
                            }
                        }
                    }
                }

                // Sub-halaman: Transisi & Pemutaran (tergabung rapi di bawah Audio Lab)
                if (currentCategory == SettingsCategory.PLAYBACK_TRANSITION) {
                    item(key = "group_playback") {
                        val settingsHaptics = LocalMupaHaptics.current
                        SettingsGroupCard(title = "Pemutaran") {
                            // Crossfade Equal-Power ala Spotify (0 = Mati, 1..12 detik)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Crossfade",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (preferences.crossfadeSeconds <= 0) {
                                            "Mati"
                                        } else {
                                            "${preferences.crossfadeSeconds} detik"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (preferences.crossfadeSeconds > 0) {
                                            themePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Text(
                                    text = if (preferences.superCrossfadeEnabled) {
                                        "Super Crossfade aktif — durasi otomatis menyesuaikan BPM (5–12 dtk) dengan slider ini sebagai acuan dasar."
                                    } else {
                                        "Perpaduan halus equal-power antar lagu tanpa jeda (0–12 dtk)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (preferences.superCrossfadeEnabled) {
                                        themePrimary.copy(alpha = 0.88f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 2,
                                )
                                Slider(
                                    value = preferences.crossfadeSeconds.toFloat(),
                                    onValueChange = { raw ->
                                        val nextSec = raw.roundToInt().coerceIn(0, 12)
                                        if (nextSec != preferences.crossfadeSeconds) {
                                            settingsHaptics.tick()
                                            onCrossfadeSecondsChange(nextSec)
                                        }
                                    },
                                    valueRange = 0f..12f,
                                    steps = 11,
                                    colors = SliderDefaults.colors(
                                        thumbColor = themePrimary,
                                        activeTrackColor = themePrimary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        activeTickColor = MupaPalette.LogoCharcoal.copy(alpha = 0.45f),
                                        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Super Crossfade",
                                subtitle = "Transisi DJ otomatis: Bass-Swap 185 Hz, Soft Limiter, Auto-Trim Outro hening, & Tempo-Glide halus",
                                checked = preferences.superCrossfadeEnabled,
                                onCheckedChange = onSuperCrossfadeEnabledChange,
                            )
                            if (preferences.superCrossfadeEnabled) {
                                val audioCtx = LocalContext.current
                                val audioPrefs = remember(audioCtx) {
                                    audioCtx.getSharedPreferences("mupa_audio_prefs", android.content.Context.MODE_PRIVATE)
                                }
                                var clubDjMode by remember {
                                    mutableStateOf(
                                        audioPrefs.getBoolean("super_crossfade_club_dj", false).also {
                                            com.xeno.mupa.playback.MupaCrossfadeConfig.setClubDjMode(it)
                                        },
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Karakter Mix",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (clubDjMode) {
                                            "Club DJ: sapuan filter ekspresif (HPF 780 Hz / LPF 360 Hz) + bass-swap tegas."
                                        } else {
                                            "Smooth: vokal & mid tetap jernih + tukar bass halus, ideal untuk pop & akustik."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    MupaSegmentedTabs(
                                        items = listOf("Smooth", "Club DJ"),
                                        selectedIndex = if (clubDjMode) 1 else 0,
                                        onSelect = { idx ->
                                            val nextClub = idx == 1
                                            clubDjMode = nextClub
                                            audioPrefs.edit().putBoolean("super_crossfade_club_dj", nextClub).apply()
                                            com.xeno.mupa.playback.MupaCrossfadeConfig.setClubDjMode(nextClub)
                                        },
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Android 16 Live Update / HyperOS 3.0 Super Island Lyrics (v4.7.1)
                            run {
                                val islandCtx = LocalContext.current
                                val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                                var liveIslandEnabled by remember {
                                    mutableStateOf(
                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.isEnabled(islandCtx),
                                    )
                                }
                                var notifPermGranted by remember {
                                    mutableStateOf(
                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx),
                                    )
                                }
                                var canPromote by remember {
                                    mutableStateOf(
                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx),
                                    )
                                }
                                var islandTestFeedback by remember { mutableStateOf<String?>(null) }

                                val notifPermissionLauncher = rememberLauncherForActivityResult(
                                    contract = ActivityResultContracts.RequestPermission(),
                                ) { granted ->
                                    notifPermGranted = granted &&
                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx)
                                    canPromote = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx)
                                    if (!notifPermGranted) {
                                        islandTestFeedback = "Izin notifikasi ditolak — buka Pengaturan Notifikasi untuk mengaktifkan"
                                    } else {
                                        islandTestFeedback = null
                                    }
                                }

                                DisposableEffect(lifecycleOwner, islandCtx) {
                                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                            notifPermGranted = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.hasNotificationPermission(islandCtx)
                                            canPromote = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.canPostPromoted(islandCtx)
                                        }
                                    }
                                    lifecycleOwner.lifecycle.addObserver(observer)
                                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                                }

                                MupaSettingRow(
                                    title = "Lirik Live Island",
                                    subtitle = "Tampilkan baris lirik aktif di kapsul status bar Android 16 / HyperOS Super Island saat di latar belakang",
                                    checked = liveIslandEnabled,
                                    onCheckedChange = { enabled ->
                                        liveIslandEnabled = enabled
                                        com.xeno.mupa.performance.MupaLiveIslandLyricsManager.setEnabled(islandCtx, enabled)
                                        if (enabled && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU && !notifPermGranted) {
                                            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                )
                                if (liveIslandEnabled) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        val statusText = when {
                                            !notifPermGranted -> islandTestFeedback ?: "Izin notifikasi HP belum aktif (wajib untuk Live Island)"
                                            android.os.Build.VERSION.SDK_INT >= 36 && !canPromote ->
                                                "Izin Live Update sistem belum aktif"
                                            else -> islandTestFeedback ?: "Siap — tampil otomatis saat pindah aplikasi"
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (!notifPermGranted || (android.os.Build.VERSION.SDK_INT >= 36 && !canPromote)) {
                                                themePrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 2,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        )
                                        when {
                                            !notifPermGranted -> MupaTextButton(
                                                text = "Izinkan",
                                                accent = true,
                                                onClick = {
                                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                                        val act = islandCtx as? android.app.Activity
                                                        val permanentlyDenied = act != null &&
                                                            !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                                                                act,
                                                                android.Manifest.permission.POST_NOTIFICATIONS,
                                                            ) && islandTestFeedback != null
                                                        if (permanentlyDenied) {
                                                            runCatching {
                                                                islandCtx.startActivity(
                                                                    com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildNotificationSettingsIntent(islandCtx),
                                                                )
                                                            }
                                                        } else {
                                                            notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                        }
                                                    } else {
                                                        runCatching {
                                                            islandCtx.startActivity(
                                                                com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildNotificationSettingsIntent(islandCtx),
                                                            )
                                                        }
                                                    }
                                                },
                                            )
                                            android.os.Build.VERSION.SDK_INT >= 36 && !canPromote -> MupaTextButton(
                                                text = "Izinkan",
                                                accent = true,
                                                onClick = {
                                                    runCatching {
                                                        islandCtx.startActivity(
                                                            com.xeno.mupa.performance.MupaLiveIslandLyricsManager.buildPromotionSettingsIntent(islandCtx),
                                                        )
                                                    }
                                                },
                                            )
                                            else -> MupaTextButton(
                                                text = "Tes",
                                                accent = true,
                                                onClick = {
                                                    islandTestFeedback = com.xeno.mupa.performance.MupaLiveIslandLyricsManager.postTestPreview(islandCtx)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // v5.1.0: SponsorBlock auto-skip non-musik MV YouTube
                            run {
                                val sbCtx = LocalContext.current
                                var sbEnabled by remember {
                                    mutableStateOf(com.xeno.mupa.data.playback.SponsorBlockConfig.isEnabled)
                                }
                                MupaSettingRow(
                                    title = "SponsorBlock (Lewati Non-Musik MV)",
                                    subtitle = "Opsional: lewati segmen sponsor/non-musik di video musik YouTube (lagu mulai dari 0:00 secara default)",
                                    checked = sbEnabled,
                                    onCheckedChange = { enabled ->
                                        sbEnabled = enabled
                                        com.xeno.mupa.data.playback.SponsorBlockConfig.setEnabled(sbCtx, enabled)
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Audio Lossless FLAC Opt-In (v4.7.0 — default OFF, fallback instan ke standar)
                            run {
                                val losslessCtx = LocalContext.current
                                val losslessScope = rememberCoroutineScope()
                                val audioPrefs = remember(losslessCtx) {
                                    losslessCtx.getSharedPreferences("mupa_audio_prefs", android.content.Context.MODE_PRIVATE)
                                }
                                var losslessEnabled by remember {
                                    mutableStateOf(
                                        audioPrefs.getBoolean("lossless_flac_enabled", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessFlacEnabled),
                                    )
                                }
                                var wifiOnly by remember {
                                    mutableStateOf(
                                        audioPrefs.getBoolean("lossless_wifi_only", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessWifiOnly),
                                    )
                                }
                                var serverUrl by remember {
                                    mutableStateOf(
                                        audioPrefs.getString("lossless_server_url", com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessServerUrl).orEmpty(),
                                    )
                                }
                                var probeStatus by remember { mutableStateOf<String?>(null) }
                                var isProbing by remember { mutableStateOf(false) }

                                MupaSettingRow(
                                    title = "Audio Lossless FLAC (Opt-In)",
                                    subtitle = "Prioritaskan stream FLAC lewat relay HiFi/Monochrome + output 24-bit Float untuk LDAC/DAC USB. Otomatis fallback ke standar bila server sibuk.",
                                    checked = losslessEnabled,
                                    onCheckedChange = { enabled ->
                                        losslessEnabled = enabled
                                        com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessFlacEnabled = enabled
                                        audioPrefs.edit().putBoolean("lossless_flac_enabled", enabled).apply()
                                    },
                                )
                                if (losslessEnabled) {
                                    Column(
                                        modifier = Modifier.padding(top = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        MupaSettingRow(
                                            title = "Hanya di Wi-Fi",
                                            subtitle = "Matikan jalur FLAC saat di data seluler 4G/5G agar kuota tetap aman",
                                            checked = wifiOnly,
                                            onCheckedChange = { onlyWifi ->
                                                wifiOnly = onlyWifi
                                                com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessWifiOnly = onlyWifi
                                                audioPrefs.edit().putBoolean("lossless_wifi_only", onlyWifi).apply()
                                            },
                                        )
                                        OutlinedTextField(
                                            value = serverUrl,
                                            onValueChange = { next ->
                                                serverUrl = next
                                                com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessServerUrl = next.trim()
                                                audioPrefs.edit().putString("lossless_server_url", next.trim()).apply()
                                            },
                                            singleLine = true,
                                            label = { Text("URL Server HiFi / Monochrome (Opsional)") },
                                            placeholder = { Text("https://tracks.monochrome.st") },
                                            textStyle = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(
                                                text = probeStatus ?: "Kosongkan untuk server bawaan; fallback otomatis aktif.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            )
                                            MupaTextButton(
                                                text = if (isProbing) "Menguji…" else "Tes Server",
                                                accent = true,
                                                onClick = {
                                                    if (isProbing) return@MupaTextButton
                                                    val provider = com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider.activeInstance
                                                    if (provider == null) {
                                                        probeStatus = "Provider belum siap"
                                                        return@MupaTextButton
                                                    }
                                                    isProbing = true
                                                    probeStatus = "Menghubungi server…"
                                                    losslessScope.launch {
                                                        val (_, msg) = provider.probeServer(
                                                            serverUrl,
                                                            com.xeno.mupa.core.model.MupaHyperEngineConfig.losslessBearerToken,
                                                        )
                                                        probeStatus = msg
                                                        isProbing = false
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Sensitivitas seret turun pemutar penuh ke Mini Player (0 = Rendah/Aman, 1 = Sedang, 2 = Cepat)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Sensitivitas Geser ke Mini",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = when (preferences.playerSwipeSensitivity) {
                                        0 -> "Rendah (Aman): butuh tarikan turun mantap agar tidak sengaja tertutup."
                                        2 -> "Cepat: responsif dengan sapuan ringan ke bawah."
                                        else -> "Sedang: seimbang antara nyaman dan tetap aman."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                                MupaSegmentedTabs(
                                    items = listOf("Rendah", "Sedang", "Cepat"),
                                    selectedIndex = preferences.playerSwipeSensitivity.coerceIn(0, 2),
                                    onSelect = onPlayerSwipeSensitivityChange,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Equalizer,
                                title = "Equalizer",
                                subtitle = "Atur 5-band equalizer dan preset suara",
                                onClick = onOpenEqualizer,
                                trailing = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            run {
                                val diagScope = rememberCoroutineScope()
                                var diagResult by remember { mutableStateOf<String?>(null) }
                                var isDiagRunning by remember { mutableStateOf(false) }
                                SettingsActionRow(
                                    icon = Icons.Rounded.Speed,
                                    title = "Uji & Segarkan Jaringan",
                                    subtitle = diagResult ?: "Bersihkan soket macet/DNS & ukur kecepatan stream CDN nyata",
                                    onClick = {
                                        if (isDiagRunning) return@SettingsActionRow
                                        isDiagRunning = true
                                        diagResult = "Menyegarkan soket & menguji CDN…"
                                        diagScope.launch {
                                            diagResult = com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                                            isDiagRunning = false
                                        }
                                    },
                                    trailing = {
                                        MupaTextButton(
                                            text = if (isDiagRunning) "Uji…" else "Uji",
                                            accent = true,
                                            onClick = {
                                                if (isDiagRunning) return@MupaTextButton
                                                isDiagRunning = true
                                                diagResult = "Menyegarkan soket & menguji CDN…"
                                                diagScope.launch {
                                                    diagResult = com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                                                    isDiagRunning = false
                                                }
                                            },
                                        )
                                    },
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.DeleteSweep,
                                title = "Cache audio",
                                subtitle = audioCacheMbText,
                                onClick = onClearAudioCache,
                                trailing = {
                                    MupaTextButton(
                                        text = "Hapus",
                                        accent = true,
                                        onClick = onClearAudioCache,
                                    )
                                },
                            )
                        }
                    }
                }

                // Sub-halaman: Getaran & Haptik (terpisah seperti dulu)
                if (currentCategory == SettingsCategory.HAPTIC) {
                    item(key = "group_haptic") {
                        val settingsHaptics = LocalMupaHaptics.current
                        SettingsGroupCard(title = "Getaran & Haptik") {
                            MupaSettingRow(
                                title = "Umpan Balik Haptik",
                                subtitle = "Getaran halus presisi pada lensa navigasi, slider Crossfade/EQ, kontrol pemutar, lirik, dan tombol aksi",
                                checked = preferences.hapticEnabled,
                                onCheckedChange = { enabled ->
                                    onHapticEnabledChange(enabled)
                                    if (enabled) {
                                        settingsHaptics.preview(preferences.hapticIntensity)
                                    }
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(
                                modifier = Modifier.padding(vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Kekuatan Haptik",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (preferences.hapticEnabled) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                    Text(
                                        text = if (preferences.hapticEnabled) {
                                            preferences.hapticIntensity.label
                                        } else {
                                            "Nonaktif"
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (preferences.hapticEnabled) {
                                            themePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                Text(
                                    text = when (preferences.hapticIntensity) {
                                        HapticIntensity.LOW -> "Low: getaran tipis dan lembut untuk sentuhan ringan."
                                        HapticIntensity.MID -> "Mid: seimbang dan tajam untuk pemakaian harian."
                                        HapticIntensity.HIGH -> "High: aksen getaran tegas dan penuh di tiap kontrol."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                                Slider(
                                    value = preferences.hapticIntensity.levelIndex.toFloat(),
                                    onValueChange = { raw ->
                                        val nextIntensity = HapticIntensity.fromIndex(raw.roundToInt())
                                        if (nextIntensity != preferences.hapticIntensity) {
                                            settingsHaptics.preview(nextIntensity)
                                            onHapticIntensityChange(nextIntensity)
                                        }
                                    },
                                    enabled = preferences.hapticEnabled,
                                    valueRange = 0f..2f,
                                    steps = 1,
                                    colors = SliderDefaults.colors(
                                        thumbColor = themePrimary,
                                        activeTrackColor = themePrimary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        activeTickColor = MupaPalette.LogoCharcoal.copy(alpha = 0.55f),
                                        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    HapticIntensity.entries.forEach { level ->
                                        val isCurrent = preferences.hapticEnabled && preferences.hapticIntensity == level
                                        Text(
                                            text = level.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (isCurrent) {
                                                themePrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier
                                                .clip(MupaRadii.Pill)
                                                .clickable(enabled = preferences.hapticEnabled) {
                                                    settingsHaptics.preview(level)
                                                    onHapticIntensityChange(level)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }

                            if (preferences.hapticEnabled) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Uji Rasa Getaran",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            "Detak" to { settingsHaptics.tick() },
                                            "Klik" to { settingsHaptics.click() },
                                            "Tegas" to { settingsHaptics.confirm() },
                                        ).forEach { (label, trigger) ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(MupaRadii.Pill)
                                                    .background(themePrimaryTint)
                                                    .border(1.dp, themePrimary.copy(alpha = 0.30f), MupaRadii.Pill)
                                                    .clickable { trigger() }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = themePrimary,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sub-halaman: Pustaka & Lokal (isi lengkap tetap sama + Hubungkan Spotify + Wilayah Pencarian)
                if (currentCategory == SettingsCategory.LIBRARY) {
                    item(key = "group_library") {
                        SettingsGroupCard(title = "Pustaka & Pencarian") {
                            // v5.1.0: Login YouTube Music (Premium 256 kbps itag 141/774) + Anti-AutoDub xtags
                            run {
                                val ytCtx = LocalContext.current
                                val ytScope = rememberCoroutineScope()
                                val ytState by com.xeno.mupa.data.auth.MupaYouTubeAuthStore.state.collectAsStateWithLifecycle()
                                var showYtLogin by remember { mutableStateOf(false) }
                                var isSyncingYtm by remember { mutableStateOf(false) }
                                var ytmSyncNote by remember { mutableStateOf<String?>(null) }

                                if (showYtLogin) {
                                    MupaYouTubeLoginDialog(
                                        onDismiss = { showYtLogin = false },
                                        onSignedIn = { showYtLogin = false },
                                    )
                                }

                                SettingsActionRow(
                                    icon = Icons.Rounded.CloudSync,
                                    title = "Akun YouTube Music (Premium 256k)",
                                    subtitle = if (ytState.isSignedIn) {
                                        "${ytState.accountLabel} · Enkripsi Keystore AES-GCM aktif"
                                    } else {
                                        "Masuk untuk membuka audio 256 kbps (itag 141/774) bagi akun YouTube Premium"
                                    },
                                    onClick = {
                                        if (ytState.isSignedIn) {
                                            com.xeno.mupa.data.auth.MupaYouTubeAuthStore.signOut(ytCtx)
                                        } else {
                                            showYtLogin = true
                                        }
                                    },
                                    trailing = {
                                        MupaTextButton(
                                            text = if (ytState.isSignedIn) "Keluar" else "Masuk",
                                            accent = !ytState.isSignedIn,
                                            onClick = {
                                                if (ytState.isSignedIn) {
                                                    com.xeno.mupa.data.auth.MupaYouTubeAuthStore.signOut(ytCtx)
                                                } else {
                                                    showYtLogin = true
                                                }
                                            },
                                        )
                                    },
                                )
                                MupaSettingRow(
                                    title = "Anti-AutoDub Audio Asli (xtags)",
                                    subtitle = "Paksa memilih trek audio asli (acont=original) & blokir dubbing AI otomatis YouTube",
                                    checked = ytState.antiAutoDubEnabled,
                                    onCheckedChange = { enabled ->
                                        com.xeno.mupa.data.auth.MupaYouTubeAuthStore.setAntiAutoDubEnabled(ytCtx, enabled)
                                    },
                                )
                                if (ytState.isSignedIn) {
                                    SettingsActionRow(
                                        icon = Icons.Rounded.CloudSync,
                                        title = "Sinkronkan Playlist & Favorit YTM",
                                        subtitle = ytmSyncNote ?: "Gabungkan Lagu Disukai & Playlist YouTube Music ke Pustaka Mupa",
                                        onClick = {
                                            if (isSyncingYtm) return@SettingsActionRow
                                            val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@SettingsActionRow
                                            isSyncingYtm = true
                                            ytmSyncNote = "Menyinkronkan dari YouTube Music…"
                                            ytScope.launch {
                                                val res = repo.syncLibraryFromYouTubeMusic()
                                                ytmSyncNote = res.fold(
                                                    onSuccess = { "Selesai · ${it.formatLabel()}" },
                                                    onFailure = { "Gagal: ${it.message ?: "Cek koneksi"}" },
                                                )
                                                isSyncingYtm = false
                                            }
                                        },
                                        trailing = {
                                            MupaTextButton(
                                                text = if (isSyncingYtm) "Sync…" else "Sync",
                                                accent = true,
                                                onClick = {
                                                    if (isSyncingYtm) return@MupaTextButton
                                                    val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@MupaTextButton
                                                    isSyncingYtm = true
                                                    ytmSyncNote = "Menyinkronkan dari YouTube Music…"
                                                    ytScope.launch {
                                                        val res = repo.syncLibraryFromYouTubeMusic()
                                                        ytmSyncNote = res.fold(
                                                            onSuccess = { "Selesai · ${it.formatLabel()}" },
                                                            onFailure = { "Gagal: ${it.message ?: "Cek koneksi"}" },
                                                        )
                                                        isSyncingYtm = false
                                                    }
                                                },
                                            )
                                        },
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            SettingsActionRow(
                                icon = Icons.Rounded.CloudSync,
                                title = "Hubungkan Spotify",
                                subtitle = "Impor playlist publik/privat, Lagu Disukai, atau lewat tautan publik",
                                onClick = { showSpotifyConnect = true },
                                trailing = {
                                    Text(
                                        text = "Impor",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF34D399),
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(Color(0xFF1DB954).copy(alpha = 0.14f))
                                            .border(1.dp, Color(0xFF34D399).copy(alpha = 0.38f), MupaRadii.Pill)
                                            .padding(horizontal = 11.dp, vertical = 5.dp),
                                    )
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val isLbConnected = preferences.listenBrainzToken.isNotBlank() && preferences.listenBrainzUsername.isNotBlank()
                            SettingsActionRow(
                                icon = Icons.Rounded.GraphicEq,
                                title = "ListenBrainz (Scrobble & Beranda)",
                                subtitle = if (isLbConnected) {
                                    "Terhubung sebagai @${preferences.listenBrainzUsername} · Weekly Exploration & Scrobble aktif"
                                } else {
                                    "Mode Publik aktif · Opsional: tempel User Token untuk scrobble & Weekly Exploration"
                                },
                                onClick = {
                                    listenBrainzTokenInput = preferences.listenBrainzToken
                                    showListenBrainzDialog = true
                                },
                                trailing = {
                                    Text(
                                        text = if (isLbConnected) "Aktif" else "Token",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (isLbConnected) Color(0xFF34D399) else themePrimary,
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(if (isLbConnected) Color(0xFF34D399).copy(alpha = 0.14f) else themePrimaryTint)
                                            .padding(horizontal = 11.dp, vertical = 5.dp),
                                    )
                                },
                            )
                            if (isLbConnected) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                MupaSettingRow(
                                    title = "Scrobble Otomatis ke ListenBrainz",
                                    subtitle = "Kirim lagu yang diputar (>= 50% durasi) ke riwayat ListenBrainz kamu",
                                    checked = preferences.listenBrainzScrobbleEnabled,
                                    onCheckedChange = onListenBrainzScrobbleChange,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val spCtx = LocalContext.current
                            androidx.compose.runtime.LaunchedEffect(spCtx) {
                                com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.ensureLoaded(spCtx)
                            }
                            val showSpotifyHeaderBtn by com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.showHeaderButton.collectAsStateWithLifecycle()
                            MupaSettingRow(
                                title = "Tombol Spotify di Header Pustaka",
                                subtitle = "Matikan untuk menyembunyikan pintasan Spotify di atas Pustaka (tetap bisa diakses di sini)",
                                checked = showSpotifyHeaderBtn,
                                onCheckedChange = { visible ->
                                    com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.setShowHeaderButton(spCtx, visible)
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Public,
                                title = "Wilayah Pencarian",
                                subtitle = "Saat ini: ${preferences.searchRegion.displayName} · Menyesuaikan hasil, saran ketik & chart negara",
                                onClick = { showSearchRegionSheet = true },
                                trailing = {
                                    Text(
                                        text = preferences.searchRegion.shortBadge,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = themePrimary,
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(themePrimaryTint)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Hapus Nama Artis dari Judul",
                                subtitle = "Rapikan format \"Artis - Judul\" tanpa menghilangkan nama artis",
                                checked = preferences.stripArtistName,
                                onCheckedChange = onStripArtistNameChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Folder,
                                title = "Folder musik lokal",
                                subtitle = if (connectedFoldersCount > 0) {
                                    "$connectedFoldersCount folder tersambung · Ketuk untuk tambah folder"
                                } else {
                                    "Belum ada folder SAF · Ketuk untuk memilih folder musik"
                                },
                                onClick = onImportLocalFolder,
                                trailing = {
                                    if (connectedFoldersCount > 0) {
                                        MupaTextButton(
                                            text = "Pindai",
                                            accent = true,
                                            onClick = onRescanLocalFolders,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                // Sub-halaman: Data & Cadangan (terpisah seperti dulu)
                if (currentCategory == SettingsCategory.DATA) {
                    item(key = "group_data_usage_chart") {
                        MupaDataUsageChartCard(themePrimary = themePrimary)
                    }

                    item(key = "group_data") {
                        val dsCtx = LocalContext.current
                        var autoCellularSaver by remember(hardwareProfile.autoDataSaverOnCellular) {
                            mutableStateOf(
                                hardwareProfile.autoDataSaverOnCellular ||
                                    com.xeno.mupa.core.model.MupaHyperEngineConfig.autoDataSaverOnCellular,
                            )
                        }
                        val isSaverEffective = preferences.dataSaverEnabled ||
                            (autoCellularSaver && com.xeno.mupa.core.model.MupaHyperEngineConfig.isCurrentlyOnMeteredCellular)
                        val saverBlue = Color(0xFF38BDF8)
                        SettingsGroupCard(title = "Data & Cadangan") {
                            // Kartu Ringkasan Data Saver v2.8 (lebih informatif, minimalis & transparan)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (isSaverEffective) saverBlue.copy(alpha = 0.12f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f),
                                    )
                                    .border(
                                        1.dp,
                                        if (isSaverEffective) saverBlue.copy(alpha = 0.42f)
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (isSaverEffective) "Hemat Kuota · AKTIF (~65% hemat)" else "Hemat Kuota · Siaga",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (isSaverEffective) "~0.37 MB/mnt" else "Kualitas Penuh",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "AAC ~50kbps",
                                        "Cover 256px",
                                        "Buffer 18dtk",
                                        "Prefetch Off",
                                    ).forEach { badge ->
                                        Box(
                                            modifier = Modifier
                                                .clip(MupaRadii.Pill)
                                                .background(
                                                    if (isSaverEffective) saverBlue.copy(alpha = 0.16f)
                                                    else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                                                )
                                                .padding(horizontal = 7.dp, vertical = 3.dp),
                                        ) {
                                            Text(
                                                text = badge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }

                            MupaSettingRow(
                                title = "Mode Hemat Kuota (Data Saver)",
                                subtitle = "Kunci audio AAC hemat (~50 kbps / 0.37 MB/mnt), hentikan prefetch latar, buffer ketat 18 dtk (3 MB) & sampul 256px (120 Hz tetap mulus)",
                                checked = preferences.dataSaverEnabled,
                                onCheckedChange = onDataSaverEnabledChange,
                            )

                            MupaSettingRow(
                                title = "Otomatis di Data Seluler (4G/5G)",
                                subtitle = "Aktif otomatis saat pakai paket data seluler, dan kembali kualitas penuh otomatis saat tersambung Wi-Fi",
                                checked = autoCellularSaver,
                                onCheckedChange = { enabled ->
                                    com.xeno.mupa.performance.FlagshipHyperEngine.setAutoDataSaverOnCellular(dsCtx, enabled)
                                    autoCellularSaver = enabled
                                },
                            )

                            var preferOfflineWhenStreaming by remember {
                                mutableStateOf(com.xeno.mupa.core.model.MupaHyperEngineConfig.preferOfflineWhenStreaming)
                            }
                            MupaSettingRow(
                                title = "Utamakan File Offline saat Streaming",
                                subtitle = "Bila lagu yang diputar atau di antrean sudah tersimpan di Unduhan / Folder Lokal, langsung putar versi offline (0 kuota & 0 ms)",
                                checked = preferOfflineWhenStreaming,
                                onCheckedChange = { enabled ->
                                    com.xeno.mupa.performance.FlagshipHyperEngine.setPreferOfflineWhenStreaming(dsCtx, enabled)
                                    preferOfflineWhenStreaming = enabled
                                },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Cadangkan & Pulihkan",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Ekspor atau pulihkan playlist, lagu favorit, artis disukai & diikuti, tema, audio, dan preset EQ dalam format JSON.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    MupaSecondaryButton(
                                        text = "Cadangkan",
                                        icon = Icons.Rounded.SaveAlt,
                                        onClick = onExportBackup,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MupaSecondaryButton(
                                        text = "Pulihkan",
                                        icon = Icons.Rounded.Restore,
                                        onClick = onImportBackup,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // v7.0.0 Self-Healing Artwork & Metadata Repair (1-tap)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Pemulihan Sampul & Metadata",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = artworkRepairProgress?.statusText
                                        ?: "Pindai & pulihkan otomatis sampul kosong pada playlist offline hasil cadangan, favorit, & riwayat lalu simpan ke cache disk offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (artworkRepairProgress?.isRunning == true) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val repairLabel = if (artworkRepairProgress?.isRunning == true) {
                                    "Memulihkan (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})..."
                                } else {
                                    "Perbaiki Sampul Hilang"
                                }
                                MupaSecondaryButton(
                                    text = repairLabel,
                                    icon = Icons.Rounded.AutoFixHigh,
                                    onClick = {
                                        if (artworkRepairProgress?.isRunning != true) {
                                            onRepairMissingArtworks()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // v2.9 Offline Cache Manager per Kategori (Audio vs Sampul & Lirik)
                            var dataAudioCacheBytes by remember { mutableStateOf(0L) }
                            var dataArtCacheBytes by remember { mutableStateOf(0L) }
                            var cacheRefreshNonce by remember { mutableIntStateOf(0) }
                            LaunchedEffect(currentCategory, cacheRefreshNonce) {
                                val (aBytes, imgBytes) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    com.xeno.mupa.playback.MupaAudioCache.computeDiskUsageBytes(dsCtx) to
                                        com.xeno.mupa.playback.MupaAudioCache.computeArtworkCacheBytes(dsCtx)
                                }
                                dataAudioCacheBytes = aBytes
                                dataArtCacheBytes = imgBytes
                            }
                            val maxAudioBytes = com.xeno.mupa.core.model.MupaHyperEngineConfig.audioDiskCacheBytes.coerceAtLeast(1L)
                            val audioUsedTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(dataAudioCacheBytes)
                            val audioLimitTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(maxAudioBytes)
                            val artUsedTxt = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(dataArtCacheBytes)

                            SettingsActionRow(
                                icon = Icons.Rounded.LibraryMusic,
                                title = "Cache audio disk ($audioUsedTxt / $audioLimitTxt)",
                                subtitle = "Lagu yang di-cache otomatis agar putar ulang instan & hemat kuota",
                                onClick = {
                                    onClearAudioCache()
                                    cacheRefreshNonce += 1
                                },
                                trailing = {
                                    MupaTextButton(
                                        text = "Bersihkan",
                                        accent = true,
                                        onClick = {
                                            onClearAudioCache()
                                            cacheRefreshNonce += 1
                                        },
                                    )
                                },
                            )

                            SettingsActionRow(
                                icon = Icons.Rounded.CleaningServices,
                                title = "Cache gambar & lirik ($artUsedTxt)",
                                subtitle = "Bersihkan thumbnail sampul, palet UD, dan cache lirik tersimpan",
                                onClick = {
                                    onClearImageAndLyricsCache()
                                    cacheRefreshNonce += 1
                                },
                                trailing = {
                                    MupaTextButton(
                                        text = "Bersihkan",
                                        accent = true,
                                        onClick = {
                                            onClearImageAndLyricsCache()
                                            cacheRefreshNonce += 1
                                        },
                                    )
                                },
                            )
                        }
                    }
                }

                // Sub-halaman: Tentang & Pembaruan (terpisah seperti dulu)
                if (currentCategory == SettingsCategory.ABOUT) {
                    item(key = "group_about") {
                        SettingsGroupCard(title = "Tentang") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Mupa by KOVA · v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Dikembangkan oleh KOVA · Lisensi GNU GPL-3.0 · 100% Pure Kotlin",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaGitHubUpdateBlock(
                                themePrimary = themePrimary,
                                themePrimaryTint = themePrimaryTint,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Gavel,
                                title = "Atribusi & Lisensi",
                                subtitle = "Lihat daftar pustaka sumber terbuka & teks NOTICE",
                                onClick = onOpenAttribution,
                                modifier = Modifier.testTag("settings_attribution_row"),
                                trailing = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                            )

                            if (preferences.mupaEngineHiddenInSettings) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                SettingsActionRow(
                                    icon = Icons.Rounded.Bolt,
                                    title = "Tampilkan MupaEngine",
                                    subtitle = if (preferences.flagshipHyperEngineEnabled) {
                                        "Aktif di latar belakang (${hardwareProfile.peakRefreshRateHz} Hz) · Ketuk untuk menampilkan kartu"
                                    } else {
                                        "Sedang disembunyikan · Ketuk untuk menampilkan kembali"
                                    },
                                    onClick = { onMupaEngineHiddenChange(false) },
                                    trailing = {
                                        Icon(
                                            imageVector = Icons.Rounded.Visibility,
                                            contentDescription = "Tampilkan MupaEngine",
                                            tint = themePrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

