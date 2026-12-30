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
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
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
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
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
internal enum class SettingsCategory(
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
    onCrystalGlassTuningChange: (Float, Float, Float, Boolean) -> Unit = { _, _, _, _ -> },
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
    eqSubBassDb: Float = 0f,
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
                    text = mupaTr("Integrasi ListenBrainz", "ListenBrainz Integration", "ListenBrainz 集成"),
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
                    text = mupaTr("Verifikasi & Simpan", "Verify & Save", "验证并保存"),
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
                            text = mupaTr("Putuskan", "Disconnect", "断开连接"),
                            onClick = {
                                onDisconnectListenBrainz()
                                listenBrainzTokenInput = ""
                                showListenBrainzDialog = false
                            },
                        )
                    }
                    MupaTextButton(
                        text = mupaTr("Batal", "Cancel", "取消"),
                        onClick = { showListenBrainzDialog = false },
                    )
                }
            },
        )
    }

    MupaFilterSheet(
        visible = showSearchRegionSheet,
        title = mupaTr("Wilayah Pencarian", "Search Region", "搜索地区"),
        options = SearchRegion.entries.map { "${localizedRegionLabel(it)} (${it.shortBadge})" },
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
                    text = mupaTr("Kode Akses MupaEngine", "MupaEngine Access Code", "MupaEngine 访问码"),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = mupaTr(
                            "Masukkan kode rahasia (FLAGSHIPMUPA atau UNLI) untuk membuka pengaturan MupaEngine ekstra.",
                            "Enter the secret code (FLAGSHIPMUPA or UNLI) to unlock extra MupaEngine settings.",
                            "输入秘钥（FLAGSHIPMUPA 或 UNLI）以解锁额外的 MupaEngine 设置。",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = secretCodeInput,
                        onValueChange = {
                            secretCodeInput = it.uppercase().take(24)
                            secretCodeError = null
                        },
                        label = { Text(mupaTr("Kode akses", "Access code", "访问码")) },
                        placeholder = { Text(mupaTr("Contoh: ...", "Example: ...", "示例：...")) },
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
                    text = mupaTr("Buka", "Unlock", "解锁"),
                    onClick = {
                        if (onUnlockSecretFlagship(secretCodeInput)) {
                            showSecretCodeDialog = false
                            onMupaEngineHiddenChange(false)
                        } else {
                            secretCodeError = mupaText(
                                "Kode salah. Periksa kembali kode aksesmu.",
                                "Invalid code. Please check your access code.",
                                "访问码无效，请核对后重试。",
                            )
                        }
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = mupaTr("Batal", "Cancel", "取消"), onClick = { showSecretCodeDialog = false })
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
        // Topbar adaptif iOS 26: tombol kaca bulat kembali + Large Title seragam
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaGlassIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = if (activeCategory != null) {
                    mupaTr("Kembali ke Pengaturan", "Back to Settings", "返回设置")
                } else {
                    mupaTr("Kembali ke Akun", "Back to Account", "返回我的")
                },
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
                size = 40.dp,
                iconSize = 20.dp,
                modifier = Modifier.testTag("settings_back_button"),
            )
            val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
            MupaAppleLargeTitle(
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
                modifier = Modifier.weight(1f),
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
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_lazy_list"),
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
                    // Hub Pengaturan Soft Glass Apple-Clean: daftar baris terkelompok rapi tanpa kotak/border kaku
                    fun summaryFor(cat: SettingsCategory): String = when (cat) {
                        SettingsCategory.APPEARANCE -> "${preferences.themePreset.displayName} · $glassLabel"
                        SettingsCategory.AUDIO_LAB -> if (audioFxConfig.hasAnyEffectEnabled) {
                            "EQ · ${audioFxConfig.activeEffectCount} FX · Crossfade $crossfadeLabel"
                        } else {
                            "EQ · Reverb · Crossfade $crossfadeLabel"
                        }
                        SettingsCategory.HAPTIC -> if (preferences.hapticEnabled) {
                            "${mupaText("Aktif", "On", "开启")} · ${preferences.hapticIntensity.label}"
                        } else {
                            mupaText("Nonaktif", "Off", "关闭")
                        }
                        SettingsCategory.LIBRARY -> if (preferences.listenBrainzUsername.isNotBlank()) {
                            "Spotify · @${preferences.listenBrainzUsername} · ${preferences.searchRegion.displayName}"
                        } else {
                            "Spotify · ListenBrainz · ${preferences.searchRegion.displayName}"
                        }
                        SettingsCategory.DATA -> if (preferences.dataSaverEnabled) {
                            mupaText("Hemat Kuota · Backup", "Data Saver · Backup", "省流模式 · 备份")
                        } else {
                            mupaText("Kuota, backup & cache", "Data, backup & cache", "流量、备份与缓存")
                        }
                        SettingsCategory.ENGINE -> if (preferences.flagshipHyperEngineEnabled) {
                            "${hardwareProfile.peakRefreshRateHz} Hz · ${mupaText("Aktif", "On", "开启")}"
                        } else {
                            mupaText("Performa perangkat", "Device performance", "设备性能")
                        }
                        SettingsCategory.ABOUT -> mupaText(
                            "Mupa by KOVA · v${BuildConfig.VERSION_NAME} & Pembaruan",
                            "Mupa by KOVA · v${BuildConfig.VERSION_NAME} & Updates",
                            "Mupa by KOVA · v${BuildConfig.VERSION_NAME} 与更新",
                        )
                        SettingsCategory.AUDIO_FX -> "Reverb · Spatial · 8D · Limiter"
                        SettingsCategory.PLAYBACK_TRANSITION -> "Crossfade $crossfadeLabel"
                    }
                    fun tintFor(cat: SettingsCategory): Color = when (cat) {
                        SettingsCategory.APPEARANCE -> themePrimary
                        SettingsCategory.AUDIO_LAB -> Color(0xFF60A5FA)
                        SettingsCategory.HAPTIC -> Color(0xFFA78BFA)
                        SettingsCategory.LIBRARY -> Color(0xFF34D399)
                        SettingsCategory.DATA -> Color(0xFF38BDF8)
                        SettingsCategory.ENGINE -> Color(0xFFFBBF24)
                        SettingsCategory.ABOUT -> Color(0xFFF472B6)
                        else -> themePrimary
                    }

                    val categoryGroups = listOf(
                        mupaText(id = "Tampilan & Suara", en = "Appearance & Audio", zh = "外观与音效") to
                            visibleCategories.filter { it in setOf(SettingsCategory.APPEARANCE, SettingsCategory.AUDIO_LAB, SettingsCategory.HAPTIC) },
                        mupaText(id = "Pustaka & Performa", en = "Library & Performance", zh = "音乐库与性能") to
                            visibleCategories.filter { it in setOf(SettingsCategory.LIBRARY, SettingsCategory.DATA, SettingsCategory.ENGINE) },
                        mupaText(id = "Informasi", en = "About", zh = "关于") to
                            visibleCategories.filter { it == SettingsCategory.ABOUT },
                    ).filter { it.second.isNotEmpty() }

                    itemsIndexed(
                        items = categoryGroups,
                        key = { idx, _ -> "settings_hub_group_$idx" },
                    ) { _, (groupTitle, cats) ->
                        val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = groupTitle,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                            com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface(
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    cats.forEachIndexed { idx, cat ->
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
                                        SettingsCategoryRow(
                                            title = catTitle,
                                            subtitle = summaryFor(cat),
                                            icon = cat.icon,
                                            iconTint = tintFor(cat),
                                            showDivider = idx < cats.lastIndex,
                                            onClick = { activeCategory = cat },
                                        )
                                    }
                                }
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
                            eqSubBassDb = eqSubBassDb,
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
                            onUpdateConfig = onUpdateAudioFxConfig,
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
                    settingsEngineItems(
                        preferences = preferences,
                        hardwareProfile = hardwareProfile,
                        themePrimary = themePrimary,
                        themePrimaryTint = themePrimaryTint,
                        onBoltLogoTapped = ::onBoltLogoTapped,
                        onNavigateToHub = { activeCategory = null },
                        onFlagshipHyperEngineChange = onFlagshipHyperEngineChange,
                        onMupaEngineHiddenChange = onMupaEngineHiddenChange,
                        onSecretFlagshipActiveChange = onSecretFlagshipActiveChange,
                        onRemoveSecretFlagship = onRemoveSecretFlagship,
                        onOverdriveFlagsChange = onOverdriveFlagsChange,
                        onOptimizeHyperEngineNow = onOptimizeHyperEngineNow,
                    )
                }

                if (currentCategory == SettingsCategory.APPEARANCE) {
                    settingsAppearanceItems(
                        preferences = preferences,
                        themePrimary = themePrimary,
                        themePrimaryTint = themePrimaryTint,
                        onGlassStyleChange = onGlassStyleChange,
                        onCrystalGlassTuningChange = onCrystalGlassTuningChange,
                        onThemePresetChange = onThemePresetChange,
                        onMascotEnabledChange = onMascotEnabledChange,
                        onAppIconStyleChange = onAppIconStyleChange,
                        onFullPlayerStyleChange = onFullPlayerStyleChange,
                        onTopSheetStyleChange = onTopSheetStyleChange,
                        onAppLanguageChange = onAppLanguageChange,
                        onOledModeChange = onOledModeChange,
                        onUltraDynamicChange = onUltraDynamicChange,
                        onPerformanceModeChange = onPerformanceModeChange,
                        onSplashScreenEnabledChange = onSplashScreenEnabledChange,
                    )
                }

                settingsPlaybackAndHapticItems(
                    currentCategory = currentCategory,
                    preferences = preferences,
                    audioCacheMbText = audioCacheMbText,
                    themePrimary = themePrimary,
                    themePrimaryTint = themePrimaryTint,
                    onOpenEqualizer = onOpenEqualizer,
                    onCrossfadeSecondsChange = onCrossfadeSecondsChange,
                    onSuperCrossfadeEnabledChange = onSuperCrossfadeEnabledChange,
                    onHapticEnabledChange = onHapticEnabledChange,
                    onHapticIntensityChange = onHapticIntensityChange,
                    onPlayerSwipeSensitivityChange = onPlayerSwipeSensitivityChange,
                    onClearAudioCache = onClearAudioCache,
                )

                settingsLibraryDataAboutItems(
                    currentCategory = currentCategory,
                    preferences = preferences,
                    hardwareProfile = hardwareProfile,
                    connectedFoldersCount = connectedFoldersCount,
                    themePrimary = themePrimary,
                    themePrimaryTint = themePrimaryTint,
                    onOpenSearchRegionSheet = { showSearchRegionSheet = true },
                    onOpenSpotifyConnect = { showSpotifyConnect = true },
                    onOpenListenBrainzDialog = {
                        listenBrainzTokenInput = preferences.listenBrainzToken
                        showListenBrainzDialog = true
                    },
                    onStripArtistNameChange = onStripArtistNameChange,
                    onListenBrainzScrobbleChange = onListenBrainzScrobbleChange,
                    onDataSaverEnabledChange = onDataSaverEnabledChange,
                    onMupaEngineHiddenChange = onMupaEngineHiddenChange,
                    onClearAudioCache = onClearAudioCache,
                    onImportLocalFolder = onImportLocalFolder,
                    onRescanLocalFolders = onRescanLocalFolders,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onClearImageAndLyricsCache = onClearImageAndLyricsCache,
                    artworkRepairProgress = artworkRepairProgress,
                    onRepairMissingArtworks = onRepairMissingArtworks,
                    onOpenAttribution = onOpenAttribution,
                )
            }
        }
    }
}

@Composable
internal fun localizedRegionLabel(region: SearchRegion): String = when (region) {
    SearchRegion.INDONESIA -> mupaTr("Indonesia", "Indonesia", "印度尼西亚")
    SearchRegion.GLOBAL -> mupaTr("Global", "Global", "全球")
    SearchRegion.CHINA -> mupaTr("China", "China", "中国")
    SearchRegion.JAPAN -> mupaTr("Jepang", "Japan", "日本")
    SearchRegion.KOREA -> mupaTr("Korea", "Korea", "韩国")
    SearchRegion.UNITED_STATES -> mupaTr("Amerika Serikat", "United States", "美国")
    SearchRegion.UNITED_KINGDOM -> mupaTr("Inggris", "United Kingdom", "英国")
    SearchRegion.MALAYSIA -> mupaTr("Malaysia", "Malaysia", "马来西亚")
    SearchRegion.INDIA -> mupaTr("India", "India", "印度")
}

