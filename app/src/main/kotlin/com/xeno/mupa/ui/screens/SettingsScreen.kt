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
                    contentDescription = if (activeCategory != null) {
                        mupaTr("Kembali ke Pengaturan", "Back to Settings", "返回设置")
                    } else {
                        mupaTr("Kembali ke Akun", "Back to Account", "返回我的")
                    },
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
                                        "${mupaTr("Aktif", "On", "开启")} · ${preferences.hapticIntensity.label}"
                                    } else {
                                        mupaTr("Nonaktif", "Off", "关闭")
                                    }
                                    SettingsCategory.LIBRARY -> if (preferences.listenBrainzUsername.isNotBlank()) {
                                        "Spotify · @${preferences.listenBrainzUsername} · ${preferences.searchRegion.displayName}"
                                    } else {
                                        "Spotify · ListenBrainz · ${preferences.searchRegion.displayName}"
                                    }
                                    SettingsCategory.DATA -> if (preferences.dataSaverEnabled) {
                                        mupaTr("Hemat Kuota · Backup", "Data Saver · Backup", "省流模式 · 备份")
                                    } else {
                                        mupaTr("Kuota, backup & cache", "Data, backup & cache", "流量、备份与缓存")
                                    }
                                    SettingsCategory.ENGINE -> if (preferences.flagshipHyperEngineEnabled) {
                                        "${hardwareProfile.peakRefreshRateHz} Hz · ${mupaTr("Aktif", "On", "开启")}"
                                    } else {
                                        mupaTr("Performa perangkat", "Device performance", "设备性能")
                                    }
                                    SettingsCategory.ABOUT -> mupaTr(
                                        "Mupa by KOVA · v${BuildConfig.VERSION_NAME} & Pembaruan",
                                        "Mupa by KOVA · v${BuildConfig.VERSION_NAME} & Updates",
                                        "Mupa by KOVA · v${BuildConfig.VERSION_NAME} 与更新",
                                    )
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
                                        contentDescription = mupaTr("Sembunyikan MupaEngine", "Hide MupaEngine", "隐藏 MupaEngine"),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = mupaTr("Sembunyikan", "Hide", "隐藏"),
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
                                            contentDescription = mupaTr("Logo MupaEngine", "MupaEngine Logo", "MupaEngine 图标"),
                                            tint = MupaPalette.LogoCharcoal,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (hardwareProfile.isFlagshipDevice) {
                                                mupaTr("MupaEngine · Flagship Terdeteksi", "MupaEngine · Flagship Detected", "MupaEngine · 已识别旗舰设备")
                                            } else {
                                                mupaTr("MupaEngine · Perangkat Standar", "MupaEngine · Standard Device", "MupaEngine · 标准设备")
                                            },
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
                                    subtitle = mupaTr(
                                        "Kunci ${hardwareProfile.peakRefreshRateHz} Hz, DNS 0ms, RAM Art 38%, Cache Audio 1.5 GB, 5× Prefetch & 256 KB Pre-Buffer",
                                        "Lock ${hardwareProfile.peakRefreshRateHz} Hz, 0ms DNS, 38% Art RAM, 1.5 GB Audio Cache, 5× Prefetch & 256 KB Pre-Buffer",
                                        "锁定 ${hardwareProfile.peakRefreshRateHz} Hz、0ms DNS、38% 封面内存、1.5 GB 音频缓存、5× 预取与 256 KB 预缓冲",
                                    ),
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
                                                add(mupaText("Hemat Kuota · 64-80kbps", "Data Saver · 64-80kbps", "省流 · 64-80kbps"))
                                                add(mupaText("0 Prefetch · Buffer 22s", "0 Prefetch · 22s Buffer", "0 预取 · 22秒缓冲"))
                                            } else {
                                                add(
                                                    if (isOverdriveOn && preferences.overdriveAudioPrefetch) {
                                                        mupaText("Cache 2 GB · 6× Stream", "2 GB Cache · 6× Stream", "2 GB 缓存 · 6× 流")
                                                    } else {
                                                        mupaText("Cache 1.5 GB · 5× Stream", "1.5 GB Cache · 5× Stream", "1.5 GB 缓存 · 5× 流")
                                                    },
                                                )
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
                                                    mupaText("Anti-Hang ${hardwareProfile.stallRescueCount}× Pulih", "Anti-Hang ${hardwareProfile.stallRescueCount}× Rescued", "防卡顿已恢复 ${hardwareProfile.stallRescueCount}×")
                                                } else {
                                                    mupaText("Anti-Hang Watchdog", "Anti-Hang Watchdog", "防卡顿守护")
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
                                        text = mupaTr("Optimalkan & Hangatkan Koneksi", "Optimize & Warm Connection", "优化并预热连接"),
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
                                                    text = mupaTr("Flagship Overdrive · Ekstra", "Flagship Overdrive · Extra", "旗舰超频 · 增强"),
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.tertiary,
                                                )
                                            }
                                            MupaTextButton(
                                                text = mupaTr("Hapus", "Remove", "移除"),
                                                accent = true,
                                                onClick = onRemoveSecretFlagship,
                                            )
                                        }

                                        MupaSettingRow(
                                            title = mupaTr("Aktifkan Mode Overdrive", "Enable Overdrive Mode", "开启超频模式"),
                                            subtitle = mupaTr(
                                                "Sakelar utama seluruh percepatan ekstrem FLAGSHIPMUPA",
                                                "Master switch for all FLAGSHIPMUPA extreme boosts",
                                                "FLAGSHIPMUPA 极限加速总开关",
                                            ),
                                            checked = preferences.secretFlagshipActive,
                                            onCheckedChange = onSecretFlagshipActiveChange,
                                            enabled = isEngineOn,
                                        )

                                        if (preferences.secretFlagshipActive && isEngineOn) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            MupaSettingRow(
                                                title = mupaTr("Pre-Buffer 256 KB & 6× Stream", "256 KB Pre-Buffer & 6× Stream", "256 KB 预缓冲与 6× 并发流"),
                                                subtitle = mupaTr(
                                                    "Start 180ms, buffer 180 dtk (64 MB), 2× pre-warm audio & Cache 2 GB",
                                                    "180ms start, 180s buffer (64 MB), 2× audio pre-warm & 2 GB cache",
                                                    "180ms 起播、180秒缓冲（64 MB）、2× 音频预热与 2 GB 缓存",
                                                ),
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
                                                title = mupaTr("Zero-Crossfade 0ms & RAM 45%", "Zero-Crossfade 0ms & 45% RAM", "零淡入 0ms 与 45% 内存"),
                                                subtitle = mupaTr(
                                                    "Gambar langsung tajam 0ms, 512 MB disk art & 8× pra-dekode sampul HD",
                                                    "Instant 0ms crisp covers, 512 MB art disk cache & 8× HD pre-decode",
                                                    "0ms 瞬间清晰封面、512 MB 磁盘封面缓存与 8× 高清预解码",
                                                ),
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
                                                title = mupaTr("Ultra Search 20× & Hedge 450ms", "Ultra Search 20× & 450ms Hedge", "极速搜索 20× 与 450ms 竞速"),
                                                subtitle = mupaTr(
                                                    "200 koneksi OkHttp, 20 jalur pencarian paralel & failover super cepat",
                                                    "200 OkHttp connections, 20 parallel search lanes & ultra-fast failover",
                                                    "200 条 OkHttp 连接、20 路并行搜索与极速故障切换",
                                                ),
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
                                                title = mupaTr("Kunci Wi-Fi/5G High-Performance", "Lock Wi-Fi/5G High-Performance", "锁定 Wi-Fi/5G 高性能"),
                                                subtitle = mupaTr(
                                                    "Network WakeLock agar kecepatan streaming tidak dicekik saat layar mati",
                                                    "Network WakeLock prevents throttling while streaming with screen off",
                                                    "使用网络唤醒锁，防止息屏时限速断流",
                                                ),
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
                                    title = mupaTr("Dual-Network Boost (Wi-Fi + 4G/5G)", "Dual-Network Boost (Wi-Fi + 4G/5G)", "双网加速 (Wi-Fi + 4G/5G)"),
                                    subtitle = if (dualNetEnabled) {
                                        val warm = com.xeno.mupa.performance.MupaDualNetworkEngine.isCellularWarm
                                        val rescues = com.xeno.mupa.performance.MupaDualNetworkEngine.failoverCount
                                        val statusTxt = if (warm) {
                                            mupaTr("Wi-Fi + 4G/5G Siaga", "Wi-Fi + 4G/5G Standby", "Wi-Fi + 4G/5G 就绪")
                                        } else {
                                            mupaTr("Menyiapkan 4G/5G", "Preparing 4G/5G", "正在准备 4G/5G")
                                        }
                                        mupaTr(
                                            "$statusTxt · Failover instan 0ms saat Wi-Fi kedip (tercatat ${rescues}× rescue)",
                                            "$statusTxt · Instant 0ms failover on Wi-Fi drop (${rescues}× rescued)",
                                            "$statusTxt · Wi-Fi 波动时 0ms 无缝切换（已救援 ${rescues}×）",
                                        )
                                    } else {
                                        mupaTr(
                                            "Aktifkan jalur data seluler bersamaan dengan Wi-Fi agar lagu tidak putus saat Wi-Fi goyah (hemat baterai saat OFF)",
                                            "Keep mobile data warm alongside Wi-Fi to avoid drops on flaky Wi-Fi (saves battery when OFF)",
                                            "同时保持移动数据待命，Wi-Fi 不稳不断流（关闭更省电）",
                                        )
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
                                            text = mupaTr("Cache Audio Disk Terpakai", "Disk Audio Cache Used", "已用磁盘音频缓存"),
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
                                                text = mupaTr("Hapus", "Remove", "移除"),
                                                accent = true,
                                                onClick = {
                                                    com.xeno.mupa.performance.FlagshipHyperEngine.removeUnliMode(unliCtx)
                                                    unliUnlocked = false
                                                    unliActive = false
                                                },
                                            )
                                        }

                                        MupaSettingRow(
                                            title = mupaTr("Aktifkan Mode UNLI", "Enable UNLI Mode", "开启 UNLI 模式"),
                                            subtitle = mupaTr(
                                                "Jaringan ultra-agresif: 5× prefetch, 512 KB×2 disk pre-warm, buffer 4 mnt (96 MB), start 250ms & hedge 850ms",
                                                "Ultra-aggressive networking: 5× prefetch, 512 KB×2 disk pre-warm, 4m buffer (96 MB), 250ms start & 850ms hedge",
                                                "超激进网络策略：5× 预取、512 KB×2 磁盘预热、4分钟缓冲（96 MB）、250ms 起播与 850ms 竞速",
                                            ),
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
                                                    text = mupaTr(
                                                        "Kapasitas Cache Audio Disk: $unliCacheGb GB",
                                                        "Audio Disk Cache Capacity: $unliCacheGb GB",
                                                        "音频磁盘缓存上限：$unliCacheGb GB",
                                                    ),
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = mupaTr(
                                                        "Simpan ratusan lagu di cache disk super besar (+ 1 GB cache sampul). Berlaku penuh saat app dibuka ulang.",
                                                        "Store hundreds of songs in massive disk cache (+ 1 GB art cache). Takes full effect on next launch.",
                                                        "在超大容量磁盘缓存中保存数百首歌曲（+ 1 GB 封面缓存），重启应用后完全生效。",
                                                    ),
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
                        SettingsGroupCard(title = mupaTr("Themes", "Themes", "主题")) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = mupaTr("Tema Warna", "Color Theme", "色彩主题"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val presetDesc = when (preferences.themePreset) {
                                        MupaThemePreset.AMBER -> mupaTr("Warna utama Mupa — koral hangat & arang obsidian", "Mupa signature — warm coral & obsidian charcoal", "Mupa 经典配色 — 暖珊瑚与黑曜炭")
                                        MupaThemePreset.LIQUID -> mupaTr("Estetika iOS obsidian & kilau kristal jernih", "iOS obsidian aesthetic & crystal-clear sheen", "iOS 黑曜美学与清透晶亮光泽")
                                        MupaThemePreset.FROSTED -> mupaTr("Nuansa salju sejuk, slate & kaca buram", "Cool snow tones, slate & frosted glass", "冷调霜雪、石板灰与磨砂玻璃")
                                        MupaThemePreset.TERMINAL_CRT -> mupaTr("Terminal fosfor hijau, sudut tajam, font monospace & lirik TTY0", "Green phosphor terminal, sharp corners, monospace & TTY0 lyrics", "绿色荧光终端、直角边框、等宽字体与 TTY0 歌词")
                                        MupaThemePreset.MANGA_INK -> mupaTr("Panel komik hitam-putih tegas, border 1.5dp & halftone", "Bold B&W comic panels, 1.5dp border & halftone", "黑白漫画分镜、1.5dp 描边与网点纹理")
                                        MupaThemePreset.ANALOG_WALKMAN -> mupaTr("Titanium brushed, aksen LCD amber & film grain Hi-Fi", "Brushed titanium, amber LCD accents & Hi-Fi grain", "拉丝钛金属、琥珀 LCD 点缀与 Hi-Fi 胶片颗粒")
                                        MupaThemePreset.MIYU_EDITION -> mupaTr("Edisi resmi maskot Miyu — obsidian, silver & koral", "Official Miyu mascot edition — obsidian, silver & coral", "Miyu 吉祥物限定版 — 黑曜、银灰与珊瑚")
                                    }
                                    Text(
                                        text = mupaTr(
                                            "Saat ini: ${preferences.themePreset.displayName} · $presetDesc",
                                            "Current: ${preferences.themePreset.displayName} · $presetDesc",
                                            "当前：${preferences.themePreset.displayName} · $presetDesc",
                                        ),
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
                                                            MupaThemePreset.MANGA_INK -> mupaTr("Komik · 1.5dp", "Comic · 1.5dp", "漫画 · 1.5dp")
                                                            MupaThemePreset.ANALOG_WALKMAN -> "Hi-Fi · Grain"
                                                            MupaThemePreset.MIYU_EDITION -> mupaTr("Maskot :3", "Mascot :3", "吉祥物 :3")
                                                            MupaThemePreset.LIQUID -> "Glass iOS"
                                                            MupaThemePreset.FROSTED -> mupaTr("Slate Sejuk", "Cool Slate", "冷灰磨砂")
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
                                        text = mupaTr("Ikon Aplikasi", "App Icon", "应用图标"),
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
                                                val localizedIconName = when (iconStyle) {
                                                    com.xeno.mupa.core.model.MupaAppIconStyle.CLASSIC -> mupaTr("Mupa Klasik", "Mupa Classic", "Mupa 经典")
                                                    com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_DARK -> "Miyu Dark"
                                                    com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_CORAL -> "Miyu Coral"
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
                                                        contentDescription = localizedIconName,
                                                        modifier = Modifier.size(36.dp),
                                                    )
                                                }
                                                Text(
                                                    text = localizedIconName,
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
                        SettingsGroupCard(title = mupaTr("Tampilan", "Appearance", "外观")) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = mupaTr("Permukaan Melayang", "Floating Surfaces", "悬浮材质"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = when (preferences.glassStyle) {
                                            GlassStyle.SOLID -> mupaTr("Mini Player & Bar Bawah: Solid — satin tenang mengikuti palet tema.", "Mini Player & Nav Bar: Solid — calm satin matching your theme.", "迷你播放器与底栏：纯色缎面，随主题色调变化。")
                                            GlassStyle.CRYSTAL -> mupaTr("Mini Player & Bar Bawah: Frosted — kaca buram matte dengan blur lembut.", "Mini Player & Nav Bar: Frosted — matte glass with soft blur.", "迷你播放器与底栏：磨砂雾面玻璃，柔和模糊。")
                                            GlassStyle.LIQUID_PLUS -> mupaTr("Mini Player & Bar Bawah: Liquid — iOS Liquid Glass bening, kilau cembung & tepian spekular.", "Mini Player & Nav Bar: Liquid — clear iOS Liquid Glass with convex sheen & specular rim.", "迷你播放器与底栏：通透液态玻璃，凸面光泽与高光边缘。")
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
                                        text = mupaTr("Mode Pemutar Penuh", "Full Player Style", "全屏播放器样式"),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    val fullPlayerDesc = when (preferences.fullPlayerStyle) {
                                        FullPlayerStyle.MUPA_AURA -> mupaTr("Gaya khas Mupa — sampul berbingkai presisi dengan aura Ultra Dynamic", "Mupa signature — framed cover with Ultra Dynamic aura", "Mupa 标志样式 — 精致方框封面配动态光晕")
                                        FullPlayerStyle.FULL_BLEED -> mupaTr("Sampul penuh tepi-ke-tepi meleleh mulus ke panel kontrol", "Edge-to-edge artwork melting seamlessly into controls", "全屏铺满封面，柔和融入底部控制区")
                                        FullPlayerStyle.VINYL_TURNTABLE -> mupaTr("Piringan hitam raksasa di sisi kiri dengan kilau statis & tonearm progresif 120 Hz", "Oversized left-side vinyl disc with sheen & progressive 120 Hz tonearm", "左侧大黑胶唱片配光泽与 120 Hz 渐进唱臂")
                                    }
                                    Text(
                                        text = "${preferences.fullPlayerStyle.displayName} · $fullPlayerDesc",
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
                                    val topSheetDesc = when (preferences.topSheetStyle) {
                                        TopSheetStyle.FADE_BLACK -> mupaTr("Gradasi gelap ringkas di bilah status — super hemat baterai", "Compact dark gradient under status bar — ultra battery-friendly", "状态栏下方简约暗色渐变 — 极低功耗")
                                        TopSheetStyle.BLUR -> mupaTr("Efek blur progresif lembut di bilah status", "Soft progressive blur under status bar", "状态栏下方柔和渐进模糊")
                                    }
                                    Text(
                                        text = topSheetDesc,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }

                                MupaSegmentedTabs(
                                    items = TopSheetStyle.entries.map {
                                        when (it) {
                                            TopSheetStyle.FADE_BLACK -> mupaTr("Fade Hitam", "Black Fade", "纯黑渐变")
                                            TopSheetStyle.BLUR -> mupaTr("Blur", "Blur", "模糊")
                                        }
                                    },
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
                                subtitle = mupaTr(
                                    "Latar & kilau warna mengikuti palet sampul lagu secara halus",
                                    "Background & glow softly adapt to the album cover palette",
                                    "背景与光晕随专辑封面色彩柔和变化",
                                ),
                                checked = preferences.isAuroraEnabled,
                                onCheckedChange = onUltraDynamicChange,
                                enabled = true,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = mupaTr("Mode OLED", "OLED Mode", "OLED 纯黑模式"),
                                subtitle = mupaTr(
                                    "Latar dasar hitam pekat #000000 — Liquid Glass, blur & warna dinamis tetap aktif",
                                    "Pure #000000 black base — Liquid Glass, blur & dynamic colors stay active",
                                    "纯黑 #000000 底色 — 液态玻璃、模糊与动态色彩保持开启",
                                ),
                                checked = preferences.isOledMode,
                                onCheckedChange = onOledModeChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = mupaTr("Mode Performa", "Performance Mode", "性能模式"),
                                subtitle = mupaTr(
                                    "Hemat baterai & GPU: latar statis tanpa blur atau drift",
                                    "Save battery & GPU: static background without blur or drift",
                                    "省电与降载 GPU：静态背景，关闭模糊与光晕漂移",
                                ),
                                checked = preferences.isPerformanceMode,
                                onCheckedChange = onPerformanceModeChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            MupaSettingRow(
                                title = "Splash Screen",
                                subtitle = mupaTr(
                                    "Tampilkan animasi pembuka saat masuk; jika mati langsung ke aplikasi",
                                    "Show opening animation on launch; turn off to enter immediately",
                                    "启动时显示开屏动画；关闭后直接进入应用",
                                ),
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
                                    text = mupaTr("Widget Layar Utama", "Home Screen Widgets", "桌面小组件"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = widgetPinFeedback
                                        ?: mupaTr(
                                            "Pasang widget ambient Mupa yang ikut warna sampul album langsung ke beranda HP.",
                                            "Pin an ambient Mupa widget matching your album cover right to your home screen.",
                                            "将随专辑封面变色的 Mupa 氛围小组件添加到手机桌面。",
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.entries.forEach { size ->
                                        val sizeLabel = when (size) {
                                            com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.CARD_4X2 -> mupaTr("4×2 Kartu", "4×2 Card", "4×2 卡片")
                                            com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.BAR_4X1 -> mupaTr("4×1 Bar", "4×1 Bar", "4×1 长条")
                                            com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.COMPACT_2X2 -> mupaTr("2×2 Kompak", "2×2 Compact", "2×2 紧凑")
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(MupaRadii.Pill)
                                                .background(themePrimaryTint)
                                                .border(1.dp, themePrimary.copy(alpha = 0.30f), MupaRadii.Pill)
                                                .clickable {
                                                    val ok = com.xeno.mupa.widget.MupaWidgetUpdater.requestPinWidget(widgetCtx, size)
                                                    widgetPinFeedback = if (ok) {
                                                        mupaText(
                                                            "Konfirmasi pemasangan widget ${size.label} di launcher.",
                                                            "Confirm placing the $sizeLabel widget on your launcher.",
                                                            "请在桌面确认添加 $sizeLabel 小组件。",
                                                        )
                                                    } else {
                                                        mupaText(
                                                            "Launcher belum mendukung pin otomatis — tambahkan lewat menu Widget HP.",
                                                            "Auto-pin isn't supported by this launcher — add it from your phone's Widgets menu.",
                                                            "当前桌面不支持自动添加，请在系统小组件菜单中手动添加。",
                                                        )
                                                    }
                                                }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = sizeLabel,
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
                                    title = mupaTr("Animasi Sampul Apple Music", "Apple Music Animated Artwork", "Apple Music 动态封面"),
                                    subtitle = mupaTr(
                                        "Putar sampul album bergerak (HLS tanpa login) di layar Now Playing Full Bleed & Aura. Otomatis jeda saat Hemat Data/Thermal.",
                                        "Play looping album covers (HLS, no login) in Full Bleed & Aura Now Playing. Auto-pauses in Data Saver / Thermal mode.",
                                        "在沉浸与光晕播放页播放动态专辑封面（免登录 HLS），省流或发热时自动暂停。",
                                    ),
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
                        SettingsGroupCard(title = mupaTr("Pemutaran", "Playback", "播放")) {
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
                                            mupaTr("Mati", "Off", "关闭")
                                        } else {
                                            mupaTr("${preferences.crossfadeSeconds} detik", "${preferences.crossfadeSeconds} s", "${preferences.crossfadeSeconds} 秒")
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
                                        mupaTr(
                                            "Super Crossfade aktif — durasi otomatis menyesuaikan BPM (5–12 dtk) dengan slider ini sebagai acuan dasar.",
                                            "Super Crossfade active — duration auto-adapts to BPM (5–12s) using this slider as the base.",
                                            "超级淡入已开启 — 时长随 BPM 自动调整（5–12秒），以此滑块为基准。",
                                        )
                                    } else {
                                        mupaTr(
                                            "Perpaduan halus equal-power antar lagu tanpa jeda (0–12 dtk).",
                                            "Smooth equal-power blend between tracks without gaps (0–12s).",
                                            "歌曲间无缝等功率交叉淡入淡出（0–12秒）。",
                                        )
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
                                subtitle = mupaTr(
                                    "Transisi DJ otomatis: Bass-Swap 185 Hz, Soft Limiter, Auto-Trim Outro hening, & Tempo-Glide halus",
                                    "Auto DJ transition: 185 Hz Bass-Swap, Soft Limiter, Auto-Trim silent outro & smooth Tempo-Glide",
                                    "自动 DJ 过渡：185 Hz 低音切换、柔限幅器、自动裁剪尾音静音与平滑变速",
                                ),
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
                                        text = mupaTr("Karakter Mix", "Mix Character", "混音风格"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (clubDjMode) {
                                            mupaTr(
                                                "Club DJ: sapuan filter ekspresif (HPF 780 Hz / LPF 360 Hz) + bass-swap tegas.",
                                                "Club DJ: expressive filter sweep (HPF 780 Hz / LPF 360 Hz) + crisp bass-swap.",
                                                "夜店 DJ：张力滤波扫频（高通 780 Hz / 低通 360 Hz）与利落低音切换。",
                                            )
                                        } else {
                                            mupaTr(
                                                "Smooth: vokal & mid tetap jernih + tukar bass halus, ideal untuk pop & akustik.",
                                                "Smooth: clear vocals & mids + gentle bass swap, ideal for pop & acoustic.",
                                                "柔顺：保持人声与中频清晰，柔和切换低音，适合流行与原声。",
                                            )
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
                                        islandTestFeedback = mupaText(
                                            "Izin notifikasi ditolak — buka Pengaturan Notifikasi untuk mengaktifkan",
                                            "Notification permission denied — open Notification Settings to enable",
                                            "通知权限被拒绝，请在系统通知设置中开启",
                                        )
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
                                    title = mupaTr("Lirik Live Island", "Live Island Lyrics", "灵动岛歌词"),
                                    subtitle = mupaTr(
                                        "Tampilkan baris lirik aktif di kapsul status bar Android 16 / HyperOS Super Island saat di latar belakang",
                                        "Show active lyric line in Android 16 / HyperOS Super Island capsule while in background",
                                        "后台播放时在 Android 16 / 澎湃 OS 超级岛胶囊中显示当前歌词",
                                    ),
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
                                            !notifPermGranted -> islandTestFeedback ?: mupaTr(
                                                "Izin notifikasi HP belum aktif (wajib untuk Live Island)",
                                                "Phone notification permission is off (required for Live Island)",
                                                "系统通知权限未开启（灵动岛歌词必需）",
                                            )
                                            android.os.Build.VERSION.SDK_INT >= 36 && !canPromote ->
                                                mupaTr(
                                                    "Izin Live Update sistem belum aktif",
                                                    "System Live Update permission is off",
                                                    "系统实时更新权限未开启",
                                                )
                                            else -> islandTestFeedback ?: mupaTr(
                                                "Siap — tampil otomatis saat pindah aplikasi",
                                                "Ready — appears automatically when switching apps",
                                                "已就绪 — 切换应用时自动显示",
                                            )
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
                                                text = mupaTr("Izinkan", "Allow", "允许"),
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
                                                text = mupaTr("Izinkan", "Allow", "允许"),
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
                                                text = mupaTr("Tes", "Test", "测试"),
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
                                    title = mupaTr("SponsorBlock (Lewati Non-Musik MV)", "SponsorBlock (Skip Non-Music MV)", "SponsorBlock（跳过 MV 非音乐片段）"),
                                    subtitle = mupaTr(
                                        "Opsional: lewati segmen sponsor/non-musik di video musik YouTube (lagu mulai dari 0:00 secara default)",
                                        "Optional: skip sponsor/non-music segments in YouTube music videos (starts at 0:00 by default)",
                                        "可选：跳过 YouTube MV 中的赞助或非音乐片段（默认从 0:00 开始播放）",
                                    ),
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
                                    title = mupaTr("Audio Lossless FLAC (Opt-In)", "Lossless FLAC Audio (Opt-In)", "无损 FLAC 音频（可选）"),
                                    subtitle = mupaTr(
                                        "Prioritaskan stream FLAC lewat relay HiFi/Monochrome + output 24-bit Float untuk LDAC/DAC USB. Otomatis fallback ke standar bila server sibuk.",
                                        "Prioritize FLAC streams via HiFi/Monochrome relay + 24-bit Float output for LDAC/USB DAC. Auto-falls back when busy.",
                                        "优先通过 HiFi/Monochrome 线路获取 FLAC 及 24-bit Float 输出（LDAC/USB 解码器），繁忙时自动回退标准音质。",
                                    ),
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
                                            title = mupaTr("Hanya di Wi-Fi", "Wi-Fi Only", "仅限 Wi-Fi"),
                                            subtitle = mupaTr(
                                                "Matikan jalur FLAC saat di data seluler 4G/5G agar kuota tetap aman",
                                                "Disable FLAC over 4G/5G mobile data to save quota",
                                                "使用 4G/5G 移动数据时关闭 FLAC 以节省流量",
                                            ),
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
                                            label = { Text(mupaTr("URL Server HiFi / Monochrome (Opsional)", "HiFi / Monochrome Server URL (Optional)", "HiFi / Monochrome 服务器地址（可选）")) },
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
                                                text = probeStatus ?: mupaTr(
                                                    "Kosongkan untuk server bawaan; fallback otomatis aktif.",
                                                    "Leave blank for default server; auto-fallback stays active.",
                                                    "留空则使用默认服务器，自动回退保持开启。",
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            )
                                            MupaTextButton(
                                                text = if (isProbing) mupaTr("Menguji…", "Testing…", "测试中…") else mupaTr("Tes Server", "Test Server", "测试服务器"),
                                                accent = true,
                                                onClick = {
                                                    if (isProbing) return@MupaTextButton
                                                    val provider = com.xeno.mupa.streaming.aggregator.providers.MonochromeLosslessProvider.activeInstance
                                                    if (provider == null) {
                                                        probeStatus = mupaText("Provider belum siap", "Provider not ready", "服务尚未就绪")
                                                        return@MupaTextButton
                                                    }
                                                    isProbing = true
                                                    probeStatus = mupaText("Menghubungi server…", "Contacting server…", "正在连接服务器…")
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
                                    text = mupaTr("Sensitivitas Geser ke Mini", "Swipe-to-Mini Sensitivity", "下滑收起灵敏度"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = when (preferences.playerSwipeSensitivity) {
                                        0 -> mupaTr("Rendah (Aman): butuh tarikan turun mantap agar tidak sengaja tertutup.", "Low (Safe): requires a firm pull down to avoid accidental dismiss.", "低（防误触）：需较大幅度下滑才会收起。")
                                        2 -> mupaTr("Cepat: responsif dengan sapuan ringan ke bawah.", "Fast: responsive to a light flick downward.", "高：轻滑即可快速收起。")
                                        else -> mupaTr("Sedang: seimbang antara nyaman dan tetap aman.", "Medium: balanced between comfort and safety.", "中：手感与防误触均衡。")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                )
                                MupaSegmentedTabs(
                                    items = listOf(mupaTr("Rendah", "Low", "低"), mupaTr("Sedang", "Medium", "中"), mupaTr("Cepat", "Fast", "高")),
                                    selectedIndex = preferences.playerSwipeSensitivity.coerceIn(0, 2),
                                    onSelect = onPlayerSwipeSensitivityChange,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Equalizer,
                                title = mupaTr("Equalizer", "Equalizer", "均衡器"),
                                subtitle = mupaTr("Atur 5-band equalizer dan preset suara", "Tune 5-band equalizer and sound presets", "调整 5 段均衡器与音效预设"),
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
                                    title = mupaTr("Uji & Segarkan Jaringan", "Test & Refresh Network", "测试并刷新网络"),
                                    subtitle = diagResult ?: mupaTr(
                                        "Bersihkan soket macet/DNS & ukur kecepatan stream CDN nyata",
                                        "Flush stuck sockets/DNS & measure real CDN streaming speed",
                                        "清理异常连接/DNS 并测速真实 CDN 流媒体",
                                    ),
                                    onClick = {
                                        if (isDiagRunning) return@SettingsActionRow
                                        isDiagRunning = true
                                        diagResult = mupaText("Menyegarkan soket & menguji CDN…", "Refreshing sockets & testing CDN…", "正在刷新连接并测速 CDN…")
                                        diagScope.launch {
                                            diagResult = com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner.resetAndDiagnose()
                                            isDiagRunning = false
                                        }
                                    },
                                    trailing = {
                                        MupaTextButton(
                                            text = if (isDiagRunning) mupaTr("Uji…", "Test…", "测速…") else mupaTr("Uji", "Test", "测试"),
                                            accent = true,
                                            onClick = {
                                                if (isDiagRunning) return@MupaTextButton
                                                isDiagRunning = true
                                                diagResult = mupaText("Menyegarkan soket & menguji CDN…", "Refreshing sockets & testing CDN…", "正在刷新连接并测速 CDN…")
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
                                title = mupaTr("Cache audio", "Audio cache", "音频缓存"),
                                subtitle = audioCacheMbText,
                                onClick = onClearAudioCache,
                                trailing = {
                                    MupaTextButton(
                                        text = mupaTr("Hapus", "Clear", "清除"),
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
                        SettingsGroupCard(title = mupaTr("Getaran & Haptik", "Haptics", "触感反馈")) {
                            MupaSettingRow(
                                title = mupaTr("Umpan Balik Haptik", "Haptic Feedback", "触感反馈"),
                                subtitle = mupaTr(
                                    "Getaran halus presisi pada lensa navigasi, slider Crossfade/EQ, kontrol pemutar, lirik, dan tombol aksi",
                                    "Crisp micro-vibrations on nav lens, Crossfade/EQ sliders, player controls, lyrics & buttons",
                                    "在导航胶囊、交叉淡入/EQ 滑块、播放控制、歌词与按钮上提供细腻振感",
                                ),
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
                                        text = mupaTr("Kekuatan Haptik", "Haptic Strength", "振感强度"),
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
                                            mupaTr("Nonaktif", "Off", "关闭")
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
                                        HapticIntensity.LOW -> mupaTr("Low: getaran tipis dan lembut untuk sentuhan ringan.", "Low: subtle, gentle tick for light taps.", "低：轻柔细腻的触控微振。")
                                        HapticIntensity.MID -> mupaTr("Mid: seimbang dan tajam untuk pemakaian harian.", "Mid: balanced and crisp for daily use.", "中：均衡清脆，适合日常使用。")
                                        HapticIntensity.HIGH -> mupaTr("High: aksen getaran tegas dan penuh di tiap kontrol.", "High: strong, firm feedback on every control.", "高：每个控件均有清晰有力的振感。")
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
                                        text = mupaTr("Uji Rasa Getaran", "Test Haptics", "测试振感"),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            mupaTr("Detak", "Tick", "轻点") to { settingsHaptics.tick() },
                                            mupaTr("Klik", "Click", "点击") to { settingsHaptics.click() },
                                            mupaTr("Tegas", "Firm", "确认") to { settingsHaptics.confirm() },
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
                        SettingsGroupCard(title = mupaTr("Pustaka & Pencarian", "Library & Search", "音乐库与搜索")) {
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
                                    title = mupaTr("Akun YouTube Music (Premium 256k)", "YouTube Music Account (Premium 256k)", "YouTube Music 账户（Premium 256k）"),
                                    subtitle = if (ytState.isSignedIn) {
                                        mupaTr(
                                            "${ytState.accountLabel} · Enkripsi Keystore AES-GCM aktif",
                                            "${ytState.accountLabel} · Keystore AES-GCM encryption active",
                                            "${ytState.accountLabel} · Keystore AES-GCM 加密已启用",
                                        )
                                    } else {
                                        mupaTr(
                                            "Masuk untuk membuka audio 256 kbps (itag 141/774) bagi akun YouTube Premium",
                                            "Sign in to unlock 256 kbps audio (itag 141/774) for YouTube Premium accounts",
                                            "登录即可为 YouTube Premium 解锁 256 kbps 音质（itag 141/774）",
                                        )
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
                                            text = if (ytState.isSignedIn) mupaTr("Keluar", "Sign out", "退出") else mupaTr("Masuk", "Sign in", "登录"),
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
                                    title = mupaTr("Anti-AutoDub Audio Asli (xtags)", "Anti-AutoDub Original Audio (xtags)", "原声防自动配音（xtags）"),
                                    subtitle = mupaTr(
                                        "Paksa memilih trek audio asli (acont=original) & blokir dubbing AI otomatis YouTube",
                                        "Force original audio track (acont=original) & block YouTube AI auto-dubbing",
                                        "强制选择原声音轨（acont=original），屏蔽 YouTube AI 自动配音",
                                    ),
                                    checked = ytState.antiAutoDubEnabled,
                                    onCheckedChange = { enabled ->
                                        com.xeno.mupa.data.auth.MupaYouTubeAuthStore.setAntiAutoDubEnabled(ytCtx, enabled)
                                    },
                                )
                                if (ytState.isSignedIn) {
                                    SettingsActionRow(
                                        icon = Icons.Rounded.CloudSync,
                                        title = mupaTr("Sinkronkan Playlist & Favorit YTM", "Sync YTM Playlists & Favorites", "同步 YTM 歌单与收藏"),
                                        subtitle = ytmSyncNote ?: mupaTr(
                                            "Gabungkan Lagu Disukai & Playlist YouTube Music ke Pustaka Mupa",
                                            "Merge YouTube Music Liked Songs & Playlists into Mupa Library",
                                            "将 YouTube Music 喜欢与歌单合并到 Mupa 音乐库",
                                        ),
                                        onClick = {
                                            if (isSyncingYtm) return@SettingsActionRow
                                            val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@SettingsActionRow
                                            isSyncingYtm = true
                                            ytmSyncNote = mupaText("Menyinkronkan dari YouTube Music…", "Syncing from YouTube Music…", "正在从 YouTube Music 同步…")
                                            ytScope.launch {
                                                val res = repo.syncLibraryFromYouTubeMusic()
                                                ytmSyncNote = res.fold(
                                                    onSuccess = { mupaText("Selesai · ${it.formatLabel()}", "Done · ${it.formatLabel()}", "完成 · ${it.formatLabel()}") },
                                                    onFailure = { mupaText("Gagal: ${it.message ?: "Cek koneksi"}", "Failed: ${it.message ?: "Check connection"}", "失败：${it.message ?: "请检查网络"}") },
                                                )
                                                isSyncingYtm = false
                                            }
                                        },
                                        trailing = {
                                            MupaTextButton(
                                                text = if (isSyncingYtm) mupaTr("Sync…", "Sync…", "同步中…") else mupaTr("Sync", "Sync", "同步"),
                                                accent = true,
                                                onClick = {
                                                    if (isSyncingYtm) return@MupaTextButton
                                                    val repo = com.xeno.mupa.data.auth.MupaYouTubeSyncRepository.activeInstance ?: return@MupaTextButton
                                                    isSyncingYtm = true
                                                    ytmSyncNote = mupaText("Menyinkronkan dari YouTube Music…", "Syncing from YouTube Music…", "正在从 YouTube Music 同步…")
                                                    ytScope.launch {
                                                        val res = repo.syncLibraryFromYouTubeMusic()
                                                        ytmSyncNote = res.fold(
                                                            onSuccess = { mupaText("Selesai · ${it.formatLabel()}", "Done · ${it.formatLabel()}", "完成 · ${it.formatLabel()}") },
                                                            onFailure = { mupaText("Gagal: ${it.message ?: "Cek koneksi"}", "Failed: ${it.message ?: "Check connection"}", "失败：${it.message ?: "请检查网络"}") },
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
                                title = mupaTr("Hubungkan Spotify", "Connect Spotify", "连接 Spotify"),
                                subtitle = mupaTr(
                                    "Impor playlist publik/privat, Lagu Disukai, atau lewat tautan publik",
                                    "Import public/private playlists, Liked Songs, or paste a public link",
                                    "导入公开/私密歌单、已点赞歌曲或通过链接导入",
                                ),
                                onClick = { showSpotifyConnect = true },
                                trailing = {
                                    Text(
                                        text = mupaTr("Impor", "Import", "导入"),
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
                                title = mupaTr("ListenBrainz (Scrobble & Beranda)", "ListenBrainz (Scrobble & Home)", "ListenBrainz（听歌记录与推荐）"),
                                subtitle = if (isLbConnected) {
                                    mupaTr(
                                        "Terhubung sebagai @${preferences.listenBrainzUsername} · Weekly Exploration & Scrobble aktif",
                                        "Connected as @${preferences.listenBrainzUsername} · Weekly Exploration & Scrobble active",
                                        "已连接 @${preferences.listenBrainzUsername} · 每周探索与记录已开启",
                                    )
                                } else {
                                    mupaTr(
                                        "Mode Publik aktif · Opsional: tempel User Token untuk scrobble & Weekly Exploration",
                                        "Public mode active · Optional: paste User Token for scrobbling & Weekly Exploration",
                                        "公开模式已开启 · 可选：粘贴 User Token 以开启记录与每周探索",
                                    )
                                },
                                onClick = {
                                    listenBrainzTokenInput = preferences.listenBrainzToken
                                    showListenBrainzDialog = true
                                },
                                trailing = {
                                    Text(
                                        text = if (isLbConnected) mupaTr("Aktif", "Active", "已启用") else "Token",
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
                                    title = mupaTr("Scrobble Otomatis ke ListenBrainz", "Auto-Scrobble to ListenBrainz", "自动同步到 ListenBrainz"),
                                    subtitle = mupaTr(
                                        "Kirim lagu yang diputar (>= 50% durasi) ke riwayat ListenBrainz kamu",
                                        "Submit played tracks (>= 50% duration) to your ListenBrainz history",
                                        "播放达 50% 时自动记录到你的 ListenBrainz 历史",
                                    ),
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
                                title = mupaTr("Tombol Spotify di Header Pustaka", "Spotify Button in Library Header", "音乐库顶栏 Spotify 按钮"),
                                subtitle = mupaTr(
                                    "Matikan untuk menyembunyikan pintasan Spotify di atas Pustaka (tetap bisa diakses di sini)",
                                    "Turn off to hide the Spotify shortcut in Library header (still accessible here)",
                                    "关闭后隐藏音乐库顶栏的 Spotify 快捷入口（仍可在此访问）",
                                ),
                                checked = showSpotifyHeaderBtn,
                                onCheckedChange = { visible ->
                                    com.xeno.mupa.ui.spotify.MupaSpotifyUiPrefs.setShowHeaderButton(spCtx, visible)
                                },
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            val regionDisplayName = localizedRegionLabel(preferences.searchRegion)
                            SettingsActionRow(
                                icon = Icons.Rounded.Public,
                                title = mupaTr("Wilayah Pencarian", "Search Region", "搜索地区"),
                                subtitle = mupaTr(
                                    "Saat ini: ${preferences.searchRegion.displayName} · Menyesuaikan hasil, saran ketik & chart negara",
                                    "Current: $regionDisplayName · Adapts results, suggestions & country charts",
                                    "当前：$regionDisplayName · 影响搜索结果、联想词与地区榜单",
                                ),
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
                                title = mupaTr("Hapus Nama Artis dari Judul", "Strip Artist Name from Title", "从标题移除歌手名"),
                                subtitle = mupaTr(
                                    "Rapikan format \"Artis - Judul\" tanpa menghilangkan nama artis",
                                    "Clean up \"Artist - Title\" formatting without losing the artist field",
                                    "精简“歌手 - 歌名”格式，同时保留歌手信息",
                                ),
                                checked = preferences.stripArtistName,
                                onCheckedChange = onStripArtistNameChange,
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            SettingsActionRow(
                                icon = Icons.Rounded.Folder,
                                title = mupaTr("Folder musik lokal", "Local music folders", "本地音乐文件夹"),
                                subtitle = if (connectedFoldersCount > 0) {
                                    mupaTr(
                                        "$connectedFoldersCount folder tersambung · Ketuk untuk tambah folder",
                                        "$connectedFoldersCount folders linked · Tap to add more",
                                        "已关联 $connectedFoldersCount 个文件夹 · 点击添加",
                                    )
                                } else {
                                    mupaTr(
                                        "Belum ada folder SAF · Ketuk untuk memilih folder musik",
                                        "No SAF folders yet · Tap to select a music folder",
                                        "尚未关联 SAF 文件夹 · 点击选择音乐文件夹",
                                    )
                                },
                                onClick = onImportLocalFolder,
                                trailing = {
                                    if (connectedFoldersCount > 0) {
                                        MupaTextButton(
                                            text = mupaTr("Pindai", "Scan", "扫描"),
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
                        SettingsGroupCard(title = mupaTr("Data & Cadangan", "Data & Backup", "数据与备份")) {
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
                                        text = if (isSaverEffective) {
                                            mupaTr("Hemat Kuota · AKTIF (~65% hemat)", "Data Saver · ON (~65% saved)", "省流模式 · 已开启（约省 65%）")
                                        } else {
                                            mupaTr("Hemat Kuota · Siaga", "Data Saver · Standby", "省流模式 · 待机")
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (isSaverEffective) saverBlue else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (isSaverEffective) {
                                            mupaTr("~0.37 MB/mnt", "~0.37 MB/min", "~0.37 MB/分钟")
                                        } else {
                                            mupaTr("Kualitas Penuh", "Full Quality", "完整音质")
                                        },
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
                                        mupaTr("Cover 256px", "Cover 256px", "封面 256px"),
                                        mupaTr("Buffer 18dtk", "Buffer 18s", "缓冲 18秒"),
                                        mupaTr("Prefetch Off", "Prefetch Off", "关闭预取"),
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
                                title = mupaTr("Mode Hemat Kuota (Data Saver)", "Data Saver Mode", "省流模式"),
                                subtitle = mupaTr(
                                    "Kunci audio AAC hemat (~50 kbps / 0.37 MB/mnt), hentikan prefetch latar, buffer ketat 18 dtk (3 MB) & sampul 256px (120 Hz tetap mulus)",
                                    "Lock low-data AAC (~50 kbps / 0.37 MB/min), pause background prefetch, 18s buffer (3 MB) & 256px art (120 Hz stays smooth)",
                                    "锁定省流 AAC（~50 kbps / 0.37 MB/分钟）、停止后台预取、18秒缓冲（3 MB）与 256px 封面（保持 120 Hz 流畅）",
                                ),
                                checked = preferences.dataSaverEnabled,
                                onCheckedChange = onDataSaverEnabledChange,
                            )

                            MupaSettingRow(
                                title = mupaTr("Otomatis di Data Seluler (4G/5G)", "Auto on Mobile Data (4G/5G)", "移动数据（4G/5G）自动开启"),
                                subtitle = mupaTr(
                                    "Aktif otomatis saat pakai paket data seluler, dan kembali kualitas penuh otomatis saat tersambung Wi-Fi",
                                    "Turns on automatically on cellular data and restores full quality on Wi-Fi",
                                    "使用移动数据时自动开启，连接 Wi-Fi 后自动恢复完整音质",
                                ),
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
                                title = mupaTr("Utamakan File Offline saat Streaming", "Prefer Offline Files While Streaming", "在线时优先播放离线文件"),
                                subtitle = mupaTr(
                                    "Bila lagu yang diputar atau di antrean sudah tersimpan di Unduhan / Folder Lokal, langsung putar versi offline (0 kuota & 0 ms)",
                                    "When a queued or played track exists in Downloads / Local Folders, play it offline directly (0 data & 0 ms)",
                                    "若当前或队列歌曲已存在于下载/本地文件夹，直接播放离线版本（零流量零延迟）",
                                ),
                                checked = preferOfflineWhenStreaming,
                                onCheckedChange = { enabled ->
                                    com.xeno.mupa.performance.FlagshipHyperEngine.setPreferOfflineWhenStreaming(dsCtx, enabled)
                                    preferOfflineWhenStreaming = enabled
                                },
                            )

                            LaunchedEffect(dsCtx) {
                                com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.ensureLoaded(dsCtx)
                            }
                            val autoOfflinePlaylistsOn by com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
                            MupaSettingRow(
                                title = mupaTr("Playlist Otomatis Offline", "Auto Offline Playlists", "自动离线歌单"),
                                subtitle = mupaTr(
                                    "Otomatis buat playlist Favorit Offline & Unduhan Terbaru dari lagu unduhanmu (muncul di Playlist Offline & Beranda)",
                                    "Automatically show Offline Favorites & Recent Downloads from your downloaded songs in Offline Playlists & Home",
                                    "自动将已下载的收藏与最近下载生成歌单，显示在离线歌单和首页",
                                ),
                                checked = autoOfflinePlaylistsOn,
                                onCheckedChange = { enabled ->
                                    com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs.setEnabled(dsCtx, enabled)
                                },
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = mupaTr("Cadangkan & Pulihkan", "Backup & Restore", "备份与恢复"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = mupaTr(
                                        "Ekspor atau pulihkan playlist, lagu favorit, artis disukai & diikuti, tema, audio, dan preset EQ dalam format JSON.",
                                        "Export or restore playlists, favorites, liked & followed artists, theme, audio & EQ presets as JSON.",
                                        "以 JSON 格式导出或恢复歌单、收藏歌曲、关注歌手、主题、音效与 EQ 预设。",
                                    ),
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
                                        text = mupaTr("Cadangkan", "Backup", "备份"),
                                        icon = Icons.Rounded.SaveAlt,
                                        onClick = onExportBackup,
                                        modifier = Modifier.weight(1f),
                                    )
                                    MupaSecondaryButton(
                                        text = mupaTr("Pulihkan", "Restore", "恢复"),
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
                                    text = mupaTr("Pemulihan Sampul & Metadata", "Artwork & Metadata Repair", "封面与元数据修复"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = artworkRepairProgress?.statusText
                                        ?: mupaTr(
                                            "Pindai & pulihkan otomatis sampul kosong pada playlist offline hasil cadangan, favorit, & riwayat lalu simpan ke cache disk offline.",
                                            "Automatically scan & restore missing covers in restored offline playlists, favorites & history, saving them to offline cache.",
                                            "自动扫描并补全恢复歌单、收藏与历史中缺失的封面，并保存至离线缓存。",
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (artworkRepairProgress?.isRunning == true) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val repairLabel = if (artworkRepairProgress?.isRunning == true) {
                                    mupaTr(
                                        "Memulihkan (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                                        "Repairing (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                                        "正在修复 (${artworkRepairProgress.checkedCount}/${artworkRepairProgress.totalBrokenCount})...",
                                    )
                                } else {
                                    mupaTr("Perbaiki Sampul Hilang", "Repair Missing Covers", "修复缺失封面")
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

                            // v7.3.7 Sumber Lirik Tambahan (Resource) permanen -> muncul di Sumber Lirik pemutar
                            MupaLyricsResourcesSection(themePrimary = themePrimary)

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
                                title = mupaTr(
                                    "Cache audio disk ($audioUsedTxt / $audioLimitTxt)",
                                    "Audio disk cache ($audioUsedTxt / $audioLimitTxt)",
                                    "音频磁盘缓存 ($audioUsedTxt / $audioLimitTxt)",
                                ),
                                subtitle = mupaTr(
                                    "Lagu yang di-cache otomatis agar putar ulang instan & hemat kuota",
                                    "Automatically cached tracks for instant replay & lower data usage",
                                    "自动缓存已播歌曲，再次播放秒开且更省流量",
                                ),
                                onClick = {
                                    onClearAudioCache()
                                    cacheRefreshNonce += 1
                                },
                                trailing = {
                                    MupaTextButton(
                                        text = mupaTr("Bersihkan", "Clear", "清理"),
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
                                title = mupaTr(
                                    "Cache gambar & lirik ($artUsedTxt)",
                                    "Artwork & lyrics cache ($artUsedTxt)",
                                    "封面与歌词缓存 ($artUsedTxt)",
                                ),
                                subtitle = mupaTr(
                                    "Bersihkan thumbnail sampul, palet UD, dan cache lirik tersimpan",
                                    "Clear cover thumbnails, UD palettes & saved lyrics cache",
                                    "清理封面缩略图、动态调色板与已缓存歌词",
                                ),
                                onClick = {
                                    onClearImageAndLyricsCache()
                                    cacheRefreshNonce += 1
                                },
                                trailing = {
                                    MupaTextButton(
                                        text = mupaTr("Bersihkan", "Clear", "清理"),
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
                        SettingsGroupCard(title = mupaTr("Tentang", "About", "关于")) {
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
                                        text = mupaTr(
                                            "Dikembangkan oleh KOVA · Lisensi GNU GPL-3.0 · 100% Pure Kotlin",
                                            "Developed by KOVA · GNU GPL-3.0 License · 100% Pure Kotlin",
                                            "由 KOVA 开发 · GNU GPL-3.0 协议 · 100% 纯 Kotlin",
                                        ),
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
                                title = mupaTr("Atribusi & Lisensi", "Attribution & Licenses", "致谢与开源许可"),
                                subtitle = mupaTr(
                                    "Lihat daftar pustaka sumber terbuka & teks NOTICE",
                                    "View open-source libraries & NOTICE text",
                                    "查看开源组件列表与 NOTICE 声明",
                                ),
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
                                    title = mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
                                    subtitle = if (preferences.flagshipHyperEngineEnabled) {
                                        mupaTr(
                                            "Aktif di latar belakang (${hardwareProfile.peakRefreshRateHz} Hz) · Ketuk untuk menampilkan kartu",
                                            "Active in background (${hardwareProfile.peakRefreshRateHz} Hz) · Tap to show card",
                                            "后台运行中 (${hardwareProfile.peakRefreshRateHz} Hz) · 点击显示卡片",
                                        )
                                    } else {
                                        mupaTr(
                                            "Sedang disembunyikan · Ketuk untuk menampilkan kembali",
                                            "Currently hidden · Tap to show again",
                                            "当前已隐藏 · 点击重新显示",
                                        )
                                    },
                                    onClick = { onMupaEngineHiddenChange(false) },
                                    trailing = {
                                        Icon(
                                            imageVector = Icons.Rounded.Visibility,
                                            contentDescription = mupaTr("Tampilkan MupaEngine", "Show MupaEngine", "显示 MupaEngine"),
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

@Composable
private fun localizedRegionLabel(region: SearchRegion): String = when (region) {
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

