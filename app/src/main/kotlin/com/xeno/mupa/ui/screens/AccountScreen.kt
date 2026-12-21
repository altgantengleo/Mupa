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
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaAppLanguage
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ProfileAccentPairs = listOf(
    MupaPalette.CoralPrimary to MupaPalette.WarmAmber,
    Color(0xFF7B5BF2) to Color(0xFFB478FF),
    Color(0xFF1F9D8E) to Color(0xFF5CD4B6),
    Color(0xFFD94C7A) to Color(0xFFFF8BA7),
    Color(0xFF3E7BFA) to Color(0xFF7AB8FF),
)

/**
 * Tab Akun (v1.5 — Profil Mupa Personal, 100% lokal / mode tamu):
 * - Kartu identitas monogram dengan nama & warna aksen yang dapat diedit.
 * - Grafik aktivitas 7 hari, streak, Top Artis, Top Lagu, dan kartu Mupa Recap Lokal.
 * - Strip Artis Favorit berfoto bulat + pintasan cepat (Equalizer, Pengaturan, Atribusi).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountScreen(
    preferences: UserPreferences,
    favoriteArtists: List<Artist>,
    totalTracksCount: Int,
    favoriteTracksCount: Int,
    contentPadding: PaddingValues,
    onEditFavoriteArtists: () -> Unit,
    followedArtists: List<Artist> = emptyList(),
    onOpenSettings: () -> Unit = {},
    listeningStats: ListeningStatsSnapshot = ListeningStatsSnapshot(),
    onUpdateProfileIdentity: (String, Int) -> Unit = { _, _ -> },
    onPickProfileAvatarUri: (Uri) -> Unit = {},
    onClearProfileAvatar: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onOpenAttribution: () -> Unit = {},
    onPlayTrack: (List<Track>, Int) -> Unit = { _, _ -> },
    onOpenArtist: (Artist) -> Unit = {},
    onGlassStyleChange: (GlassStyle) -> Unit = {},
    onOledModeChange: (Boolean) -> Unit = {},
    onAuroraEnabledChange: (Boolean) -> Unit = {},
    onPerformanceModeChange: (Boolean) -> Unit = {},
    onStripArtistNameChange: (Boolean) -> Unit = {},
    scrollToTopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    @Suppress("UNUSED_EXPRESSION")
    listOf(onGlassStyleChange, onOledModeChange, onAuroraEnabledChange, onPerformanceModeChange, onStripArtistNameChange)

    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.mupaSmoothScrollToTop()
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showAdminShortcut by remember { mutableStateOf(MupaAdminBridge.getCachedAdminShortcutEnabled(context)) }
    var adminRefreshTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(context, adminRefreshTick) {
        showAdminShortcut = MupaAdminBridge.isAdminShortcutEnabledAsync(context)
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                adminRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showMupaWrappedStory by remember { mutableStateOf(false) }
    var draftName by remember(preferences.profileDisplayName) { mutableStateOf(preferences.profileDisplayName) }
    var draftAccent by remember(preferences.profileAccentIndex) { mutableIntStateOf(preferences.profileAccentIndex) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onPickProfileAvatarUri(uri)
    }

    val avatarFile = remember(preferences.profileAvatarPath) {
        preferences.profileAvatarPath?.let { File(it) }?.takeIf { it.exists() }
    }

    val accentPair = ProfileAccentPairs[preferences.profileAccentIndex.coerceIn(0, ProfileAccentPairs.lastIndex)]
    val initials = remember(preferences.profileDisplayName) {
        val parts = preferences.profileDisplayName.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "MP"
        }
    }
    val currentLang = LocalMupaLanguage.current
    val firstEventDateText = remember(listeningStats.firstEventEpochMs, currentLang) {
        if (listeningStats.firstEventEpochMs > 0L) {
            val dateLocale = when (currentLang) {
                MupaAppLanguage.ID -> Locale.forLanguageTag("id-ID")
                MupaAppLanguage.EN -> Locale.ENGLISH
                MupaAppLanguage.ZH_CN -> Locale.SIMPLIFIED_CHINESE
            }
            SimpleDateFormat("MMM yyyy", dateLocale).format(Date(listeningStats.firstEventEpochMs))
        } else {
            null
        }
    }
    val sinceLabel = if (firstEventDateText != null) {
        mupaTr(
            id = "Mupa by KOVA · Sejak $firstEventDateText",
            en = "Mupa by KOVA · Since $firstEventDateText",
            zh = "Mupa by KOVA · 始于 $firstEventDateText",
        )
    } else {
        mupaTr(
            id = "Mupa by KOVA · Lokal di perangkat",
            en = "Mupa by KOVA · Local on device",
            zh = "Mupa by KOVA · 仅存本机",
        )
    }
    val sourceTracksLabel = if (preferences.activeSource == AudioSourceType.LOCAL) {
        mupaTr(id = "Lagu Lokal", en = "Local Songs", zh = "本地歌曲")
    } else {
        mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
    }

    if (showMupaWrappedStory) {
        com.xeno.mupa.ui.wrapped.MupaWrappedStoryDialog(
            stats = listeningStats,
            displayName = preferences.profileDisplayName,
            avatarFile = avatarFile,
            initials = initials,
            onPlayTrack = { track ->
                val queue = listeningStats.topTracks.map { it.track }.ifEmpty { listOf(track) }
                val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                onPlayTrack(queue, idx)
            },
            onDismiss = { showMupaWrappedStory = false },
        )
    }

    if (showEditProfileDialog) {
        val draftPair = ProfileAccentPairs[draftAccent.coerceIn(0, ProfileAccentPairs.lastIndex)]
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text(mupaTr(id = "Ubah Profil Lokal", en = "Edit Local Profile", zh = "编辑本地资料"), color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Pratinjau Avatar + tombol Pilih Foto / Hapus Foto
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(draftPair.first, draftPair.second)))
                                .clickable { avatarPickerLauncher.launch(arrayOf("image/*")) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (avatarFile != null) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(avatarFile)
                                        .size(256)
                                        .crossfade(160)
                                        .build(),
                                    contentDescription = mupaTr(id = "Foto profil", en = "Profile photo", zh = "头像"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MupaPalette.LogoCharcoal,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MupaSecondaryButton(
                                text = if (avatarFile != null) {
                                    mupaTr(id = "Ganti Foto", en = "Change Photo", zh = "更换照片")
                                } else {
                                    mupaTr(id = "Pilih Foto", en = "Choose Photo", zh = "选择照片")
                                },
                                icon = Icons.Rounded.AddAPhoto,
                                onClick = { avatarPickerLauncher.launch(arrayOf("image/*")) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (avatarFile != null) {
                                MupaTextButton(
                                    text = mupaTr(id = "Hapus Foto (Pakai Monogram)", en = "Remove Photo (Use Monogram)", zh = "移除照片（使用字母头像）"),
                                    onClick = onClearProfileAvatar,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { if (it.length <= 28) draftName = it },
                        label = { Text(mupaTr(id = "Nama tampilan", en = "Display name", zh = "显示名称")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = mupaTr(id = "Warna aksen profil", en = "Profile accent color", zh = "资料强调色"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ProfileAccentPairs.forEachIndexed { idx, pair ->
                                val selected = draftAccent == idx
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) MupaPalette.LogoCream else Color.White.copy(alpha = 0.2f),
                                            shape = CircleShape,
                                        )
                                        .clickable { draftAccent = idx },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                MupaPrimaryButton(
                    text = mupaTr(id = "Simpan", en = "Save", zh = "保存"),
                    onClick = {
                        onUpdateProfileIdentity(draftName, draftAccent)
                        showEditProfileDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"), onClick = { showEditProfileDialog = false })
            },
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("account_lazy_list"),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // 1. Header Akun + Tombol Pengaturan
        item(key = "acc_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.accountTitle,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("account_settings_gear"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = mupaTr(id = "Buka Pengaturan", en = "Open Settings", zh = "打开设置"),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // 2. Kartu Identitas Profil Mupa Personal (Editorial Matte/Glass bersih, tanpa gradien mencolok)
        item(key = "acc_profile_card") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .mupaThemeCardSurface(shape = MupaRadii.ArtworkLarge)
                    .clickable {
                        draftName = preferences.profileDisplayName
                        draftAccent = preferences.profileAccentIndex
                        showEditProfileDialog = true
                    }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(accentPair.first, accentPair.second)))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarFile != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(avatarFile)
                                .size(256)
                                .crossfade(160)
                                .build(),
                            contentDescription = mupaTr(
                                id = "Foto profil ${preferences.profileDisplayName}",
                                en = "Profile photo of ${preferences.profileDisplayName}",
                                zh = "${preferences.profileDisplayName}的头像",
                            ),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MupaPalette.LogoCharcoal,
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = preferences.profileDisplayName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val storageChip = if (preferences.activeSource == AudioSourceType.LOCAL) {
                        mupaTr(id = "Ponsel", en = "Device", zh = "本机")
                    } else {
                        mupaTr(id = "Awan", en = "Cloud", zh = "云端")
                    }
                    Text(
                        text = "$sinceLabel · $storageChip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (listeningStats.totalPlays > 0) {
                        val personaKind = remember(listeningStats.peakHour, listeningStats.longestStreakDays, listeningStats.totalPlays, listeningStats.topArtists) {
                            val topArtistPlays = listeningStats.topArtists.firstOrNull()?.playCount ?: 0
                            val loyalty = topArtistPlays.toFloat() / listeningStats.totalPlays.coerceAtLeast(1).toFloat()
                            when {
                                listeningStats.peakHour >= 22 || listeningStats.peakHour <= 3 -> 0
                                listeningStats.peakHour in 5..10 -> 1
                                loyalty >= 0.35f -> 2
                                listeningStats.longestStreakDays >= 7 -> 3
                                else -> 4
                            }
                        }
                        val personaLabel = when (personaKind) {
                            0 -> mupaTr(id = "Burung Hantu Malam", en = "Night Owl", zh = "夜猫子")
                            1 -> mupaTr(id = "Pencinta Melodi Pagi", en = "Morning Listener", zh = "晨间听众")
                            2 -> mupaTr(id = "Loyalis Artis", en = "Artist Loyalist", zh = "忠实乐迷")
                            3 -> mupaTr(id = "Penjaga Ritme", en = "Rhythm Keeper", zh = "节奏守护者")
                            else -> mupaTr(id = "Kurator Bebas", en = "Free Curator", zh = "自由策展人")
                        }
                        val peakTime = remember(listeningStats.peakHour) {
                            String.format(Locale.US, "%02d:00", listeningStats.peakHour)
                        }
                        Text(
                            text = mupaTr(
                                id = "$personaLabel · Puncak $peakTime",
                                en = "$personaLabel · Peak $peakTime",
                                zh = "$personaLabel · 高峰 $peakTime",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = accentPair.first.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = mupaTr(id = "Ubah profil", en = "Edit profile", zh = "编辑资料"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // 2.5. Mupa Wrapped 3.3 Holographic Banner Card + v3.8 3D Spatial Press Tilt
        item(key = "acc_mupa_wrapped_banner") {
            Box(modifier = Modifier.fillMaxWidth().mupaPress3D(maxTiltDeg = 4.5f)) {
                com.xeno.mupa.ui.wrapped.MupaWrappedBannerCard(
                    stats = listeningStats,
                    onOpenWrapped = { showMupaWrappedStory = true },
                )
            }
        }

        if (showAdminShortcut) {
            item(key = "acc_mupa_admin_shortcut") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Card)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, Color(0xFF34D399).copy(alpha = 0.35f), MupaRadii.Card)
                        .clickable { MupaAdminBridge.openPonAdmin(context) }
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34D399).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "PonAdmin",
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PonAdmin",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mupaTr(
                                id = "Lihat online, profil & kirim notifikasi",
                                en = "View online status, profiles & send notifications",
                                zh = "查看在线状态、资料并发送通知",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            MupaAdminBridge.hideShortcutInMupa(context)
                            showAdminShortcut = false
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = mupaTr(id = "Sembunyikan pintasan", en = "Hide shortcut", zh = "隐藏快捷入口"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }

        // 3. 3 StatTile konsisten dengan sumber aktif
        item(key = "acc_stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MupaStatTile(
                    label = sourceTracksLabel,
                    value = "$totalTracksCount",
                    modifier = Modifier.weight(1f),
                )
                MupaStatTile(
                    label = mupaTr(id = "Favorit", en = "Favorites", zh = "收藏"),
                    value = "$favoriteTracksCount",
                    modifier = Modifier.weight(1f),
                )
                MupaStatTile(
                    label = mupaTr(id = "Artis Diikuti", en = "Following", zh = "已关注"),
                    value = "${followedArtists.size}",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 4. Kartu Aktivitas Minggu Ini (Grafik Batang 7 Hari + Streak)
        item(key = "acc_weekly_chart") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mupaTr(id = "Minggu Ini", en = "This Week", zh = "本周"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (listeningStats.weeklyMinutes > 0) {
                                mupaTr(
                                    id = "${listeningStats.weeklyMinutes} menit mendengarkan · ${listeningStats.totalPlays} putar",
                                    en = "${listeningStats.weeklyMinutes} min listened · ${listeningStats.totalPlays} plays",
                                    zh = "收听 ${listeningStats.weeklyMinutes} 分钟 · ${listeningStats.totalPlays} 次播放",
                                )
                            } else {
                                mupaTr(
                                    id = "Mulai putar lagu untuk melihat grafik mendengarkanmu",
                                    en = "Play songs to see your listening chart",
                                    zh = "开始播放歌曲即可查看收听曲线",
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (listeningStats.streakDays > 0) {
                        Row(
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = mupaTr(
                                    id = "${listeningStats.streakDays} hr",
                                    en = "${listeningStats.streakDays}d",
                                    zh = "${listeningStats.streakDays}天",
                                ),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (listeningStats.dailyMinutesLast7Days.isNotEmpty()) {
                    val todayIdx = listeningStats.dailyMinutesLast7Days.indexOfFirst { it.isToday }
                        .takeIf { it >= 0 } ?: (listeningStats.dailyMinutesLast7Days.lastIndex)
                    MupaWeeklyBarChart(
                        dayLabels = listeningStats.dailyMinutesLast7Days.map { it.dayLabel },
                        dayMinutes = listeningStats.dailyMinutesLast7Days.map { it.minutes },
                        todayIndex = todayIdx,
                    )
                }
            }
        }

        // 5. Top Lagu yang Paling Sering Diputar (maks 3 baris)
        if (listeningStats.topTracks.isNotEmpty()) {
            item(key = "acc_top_tracks") {
                val topList = listeningStats.topTracks.take(3)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MupaSectionHeader(
                        title = mupaTr(id = "Sering Kamu Putar", en = "Most Played", zh = "最常播放"),
                        subtitle = mupaTr(id = "Berdasarkan riwayat di perangkat ini", en = "Based on history on this device", zh = "基于本机播放记录"),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.Card)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        val tracksOnly = topList.map { it.track }
                        topList.forEachIndexed { idx, stat ->
                            MupaRankedTrackRow(
                                rank = idx + 1,
                                title = stat.track.title,
                                subtitle = stat.track.artistName,
                                artworkUrl = stat.track.artworkUrl,
                                trailingMeta = "${stat.playCount}×",
                                onClick = { onPlayTrack(tracksOnly, idx) },
                            )
                        }
                    }
                }
            }
        }

        // 7. Artis Favorit (Avatar Bulat Horizontal + tombol "Atur")
        item(key = "acc_artists") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MupaSectionHeader(
                    title = mupaTr(id = "Artis Disukai", en = "Favorite Artists", zh = "喜爱的歌手"),
                    subtitle = mupaTr(
                        id = "Pilihan utama (maks. 8) · Memengaruhi racikan Beranda & radio",
                        en = "Top picks (max 8) · Shapes Home mix & radio",
                        zh = "精选最多 8 位 · 影响首页推荐与电台",
                    ),
                    actionText = mupaTr(id = "Atur", en = "Edit", zh = "管理"),
                    onActionClick = onEditFavoriteArtists,
                )
                if (favoriteArtists.isEmpty()) {
                    Text(
                        text = mupaTr(
                            id = "Belum ada artis disukai terpilih.",
                            en = "No favorite artists selected yet.",
                            zh = "尚未选择喜爱的歌手。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = favoriteArtists,
                            key = { "acc_fav_art_${it.id}" },
                        ) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(78.dp)
                                    .clip(MupaRadii.ArtworkSmall)
                                    .clickable { onOpenArtist(artist) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 68.dp,
                                    shape = CircleShape,
                                    iconSize = 24.dp,
                                )
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7B. Artis Diikuti (terpisah dari Artis Disukai — TANPA BATAS!)
        item(key = "acc_followed_artists") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MupaSectionHeader(
                    title = mupaTr(id = "Artis Diikuti", en = "Followed Artists", zh = "关注的歌手"),
                    subtitle = if (followedArtists.isEmpty()) {
                        mupaTr(
                            id = "Ketuk Ikuti di halaman Artis · Tanpa batas jumlah",
                            en = "Tap Follow on any artist page · Unlimited",
                            zh = "在歌手页点击关注 · 无数量限制",
                        )
                    } else {
                        mupaTr(
                            id = "${followedArtists.size} artis diikuti · Tanpa batas jumlah",
                            en = "${followedArtists.size} artists followed · Unlimited",
                            zh = "已关注 ${followedArtists.size} 位歌手 · 无数量限制",
                        )
                    },
                )
                if (followedArtists.isEmpty()) {
                    Text(
                        text = mupaTr(
                            id = "Belum ada artis yang kamu ikuti. Buka halaman artis di Pencarian lalu ketuk Ikuti.",
                            en = "You're not following any artists yet. Open an artist in Search and tap Follow.",
                            zh = "尚未关注任何歌手。在搜索中打开歌手页并点击关注。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(
                            items = followedArtists,
                            key = { "acc_fol_art_${it.id}" },
                        ) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(78.dp)
                                    .clip(MupaRadii.ArtworkSmall)
                                    .clickable { onOpenArtist(artist) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 68.dp,
                                    shape = CircleShape,
                                    iconSize = 24.dp,
                                )
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        // 8. Pintasan Cepat (Equalizer, Pengaturan, Atribusi) + Footer Versi
        item(key = "acc_quick_shortcuts") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MupaFilterChip(
                        label = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
                        selected = false,
                        leadingIcon = Icons.Rounded.Equalizer,
                        onClick = onOpenEqualizer,
                    )
                    MupaFilterChip(
                        label = mupaTr(id = "Atribusi & Lisensi", en = "Attribution & Licenses", zh = "致谢与许可"),
                        selected = false,
                        leadingIcon = Icons.Rounded.Gavel,
                        onClick = onOpenAttribution,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_settings_row")
                        .clip(MupaRadii.Card)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                        .clickable(onClick = onOpenSettings)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = mupaTr(id = "Pengaturan Lengkap", en = "All Settings", zh = "全部设置"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = mupaTr(
                                id = "Tampilan, Splash Screen, crossfade, pustaka & cadangan",
                                en = "Appearance, Splash Screen, crossfade, library & backup",
                                zh = "外观、启动页、淡入淡出、音乐库与备份",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    MupaBrandMark(glyphSize = 16.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
