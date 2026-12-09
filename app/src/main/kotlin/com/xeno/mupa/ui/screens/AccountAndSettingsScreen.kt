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
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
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
    var showAdminShortcut by remember { mutableStateOf(MupaAdminBridge.isAdminShortcutEnabled(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showAdminShortcut = MupaAdminBridge.isAdminShortcutEnabled(context)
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
    val sinceLabel = remember(listeningStats.firstEventEpochMs) {
        if (listeningStats.firstEventEpochMs > 0L) {
            val fmt = SimpleDateFormat("MMM yyyy", Locale("id", "ID"))
            "Mupa by KOVA · Sejak ${fmt.format(Date(listeningStats.firstEventEpochMs))}"
        } else {
            "Mupa by KOVA · Lokal di perangkat"
        }
    }
    val sourceTracksLabel = if (preferences.activeSource == AudioSourceType.LOCAL) "Lagu Lokal" else "Lagu"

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
            title = { Text("Ubah Profil Lokal", color = MaterialTheme.colorScheme.onSurface) },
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
                                    contentDescription = "Foto profil",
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
                                text = if (avatarFile != null) "Ganti Foto" else "Pilih Foto",
                                icon = Icons.Rounded.AddAPhoto,
                                onClick = { avatarPickerLauncher.launch(arrayOf("image/*")) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (avatarFile != null) {
                                MupaTextButton(
                                    text = "Hapus Foto (Pakai Monogram)",
                                    onClick = onClearProfileAvatar,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { if (it.length <= 28) draftName = it },
                        label = { Text("Nama tampilan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Warna aksen profil",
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
                    text = "Simpan",
                    onClick = {
                        onUpdateProfileIdentity(draftName, draftAccent)
                        showEditProfileDialog = false
                    },
                )
            },
            dismissButton = {
                MupaTextButton(text = "Batal", onClick = { showEditProfileDialog = false })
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
                    text = "Akun",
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
                        contentDescription = "Buka Pengaturan",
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
                            contentDescription = "Foto profil ${preferences.profileDisplayName}",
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
                    Text(
                        text = "$sinceLabel · ${if (preferences.activeSource == AudioSourceType.LOCAL) "Ponsel" else "Awan"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (listeningStats.totalPlays > 0) {
                        val personaMicro = remember(listeningStats.peakHour, listeningStats.longestStreakDays, listeningStats.totalPlays) {
                            val topArtistPlays = listeningStats.topArtists.firstOrNull()?.playCount ?: 0
                            val loyalty = topArtistPlays.toFloat() / listeningStats.totalPlays.coerceAtLeast(1).toFloat()
                            val label = when {
                                listeningStats.peakHour >= 22 || listeningStats.peakHour <= 3 -> "Burung Hantu Malam"
                                listeningStats.peakHour in 5..10 -> "Pencinta Melodi Pagi"
                                loyalty >= 0.35f -> "Loyalis Artis"
                                listeningStats.longestStreakDays >= 7 -> "Penjaga Ritme"
                                else -> "Kurator Bebas"
                            }
                            "$label · Puncak ${String.format(Locale.US, "%02d:00", listeningStats.peakHour)}"
                        }
                        Text(
                            text = personaMicro,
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
                        contentDescription = "Ubah profil",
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
                            text = "Lihat online, profil & kirim notifikasi",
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
                            contentDescription = "Sembunyikan pintasan",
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
                    label = "Favorit",
                    value = "$favoriteTracksCount",
                    modifier = Modifier.weight(1f),
                )
                MupaStatTile(
                    label = "Artis Diikuti",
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
                            text = "Minggu Ini",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (listeningStats.weeklyMinutes > 0) {
                                "${listeningStats.weeklyMinutes} menit mendengarkan · ${listeningStats.totalPlays} putar"
                            } else {
                                "Mulai putar lagu untuk melihat grafik mendengarkanmu"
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
                                text = "${listeningStats.streakDays} hr",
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
                        title = "Sering Kamu Putar",
                        subtitle = "Berdasarkan riwayat di perangkat ini",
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
                    title = "Artis Disukai",
                    subtitle = "Pilihan utama (maks. 8) · Memengaruhi racikan Beranda & radio",
                    actionText = "Atur",
                    onActionClick = onEditFavoriteArtists,
                )
                if (favoriteArtists.isEmpty()) {
                    Text(
                        text = "Belum ada artis disukai terpilih.",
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
                    title = "Artis Diikuti",
                    subtitle = if (followedArtists.isEmpty()) {
                        "Ketuk Ikuti di halaman Artis · Tanpa batas jumlah"
                    } else {
                        "${followedArtists.size} artis diikuti · Tanpa batas jumlah"
                    },
                )
                if (followedArtists.isEmpty()) {
                    Text(
                        text = "Belum ada artis yang kamu ikuti. Buka halaman artis di Pencarian lalu ketuk Ikuti.",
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
                        label = "Equalizer",
                        selected = false,
                        leadingIcon = Icons.Rounded.Equalizer,
                        onClick = onOpenEqualizer,
                    )
                    MupaFilterChip(
                        label = "Atribusi & Lisensi",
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
                            text = "Pengaturan Lengkap",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Tampilan, Splash Screen, crossfade, pustaka & cadangan",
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
    AUDIO("Audio & Pemutaran", Icons.Rounded.GraphicEq),
    HAPTIC("Getaran & Haptik", Icons.Rounded.Vibration),
    LIBRARY("Pustaka & Lokal", Icons.Rounded.LibraryMusic),
    DATA("Data & Cadangan", Icons.Rounded.CloudSync),
    ENGINE("MupaEngine", Icons.Rounded.Bolt),
    ABOUT("Tentang & Lainnya", Icons.Rounded.Info),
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
    onFullPlayerStyleChange: (FullPlayerStyle) -> Unit = {},
    onSearchRegionChange: (SearchRegion) -> Unit = {},
    onOledModeChange: (Boolean) -> Unit,
    onUltraDynamicChange: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onStripArtistNameChange: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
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

    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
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
            add(SettingsCategory.AUDIO)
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
                        activeCategory = null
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
            Text(
                text = activeCategory?.title ?: "Pengaturan",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        AnimatedContent(
            targetState = activeCategory,
            transitionSpec = {
                fadeIn(animationSpec = MupaMotion.standardTween(170)) togetherWith
                    fadeOut(animationSpec = MupaMotion.standardTween(130))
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
                                    SettingsCategory.AUDIO -> "Crossfade $crossfadeLabel · EQ"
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
                                }
                                SettingsCategoryBox(
                                    title = cat.title,
                                    subtitle = summary,
                                    icon = cat.icon,
                                    onClick = { activeCategory = cat },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // Sub-halaman: MupaEngine (isi lengkap tetap sama)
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

                // Sub-halaman: Tampilan & Tema (isi Themes + Tampilan tetap sama)
                if (currentCategory == SettingsCategory.APPEARANCE) {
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

                                // 3 Tema v2.2: Frosted, Liquid, Amber
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MupaThemePreset.entries.forEach { preset ->
                                        val spec = preset.paletteSpec()
                                        val isSelected = preferences.themePreset == preset
                                        val isLiquidPreset = preset == MupaThemePreset.LIQUID
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    when {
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
                                                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
                                                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
                                                            ),
                                                        )
                                                    },
                                                )
                                                .border(
                                                    width = if (isSelected) 1.5.dp else 1.dp,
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
                                                        val borderColor = if (isSelected) spec.primary else MaterialTheme.colorScheme.outlineVariant
                                                        Brush.linearGradient(listOf(borderColor, borderColor))
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                )
                                                .clickable { onThemePresetChange(preset) }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isLiquidPreset) {
                                                            Brush.linearGradient(
                                                                listOf(
                                                                    Color.White.copy(alpha = 0.92f),
                                                                    Color(0xFFAADFFF).copy(alpha = 0.72f),
                                                                    Color(0xFF283244),
                                                                ),
                                                            )
                                                        } else {
                                                            Brush.linearGradient(listOf(spec.primary, spec.secondary))
                                                        },
                                                    )
                                                    .border(1.dp, spec.liquidRimAccent.copy(alpha = 0.70f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = MupaPalette.LogoCharcoal,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                }
                                            }
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = preset.displayName,
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    ),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = preset.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    selectedIndex = FullPlayerStyle.entries.indexOf(preferences.fullPlayerStyle).coerceIn(0, 1),
                                    onSelect = { idx ->
                                        FullPlayerStyle.entries.getOrNull(idx)?.let(onFullPlayerStyleChange)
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
                        }
                    }
                }

                // Sub-halaman: Audio & Pemutaran (isi lengkap tetap sama)
                if (currentCategory == SettingsCategory.AUDIO) {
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

                // Sub-halaman: Getaran & Haptik (terpisah — Toggle + Slider Low / Mid / High)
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

                // Sub-halaman: Data & Cadangan (Grafik Pemakaian Data minimalis + Hemat Kuota + Cadangkan & Pulihkan lengkap)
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

                // Sub-halaman: Tentang & Pembaruan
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

@Composable
private fun MupaGitHubUpdateBlock(
    themePrimary: Color,
    themePrimaryTint: Color,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedChannel by remember { mutableStateOf(com.xeno.mupa.data.update.MupaGitHubUpdater.getChannel(context)) }
    var isChecking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<com.xeno.mupa.data.update.MupaUpdateCheckResult?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadStatusText by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }

    fun triggerCheck(channelOverride: com.xeno.mupa.data.update.MupaUpdateChannel = selectedChannel) {
        if (isChecking || isDownloading) return
        isChecking = true
        downloadStatusText = null
        scope.launch {
            checkResult = com.xeno.mupa.data.update.MupaGitHubUpdater.checkLatestRelease(
                channel = channelOverride,
                forceNetwork = true,
            )
            isChecking = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(themePrimaryTint)
                        .border(1.dp, themePrimary.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isChecking) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = themePrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = "Pembaruan GitHub",
                            tint = themePrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Pembaruan GitHub",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = when (val res = checkResult) {
                        null -> "${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_OWNER}/${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_NAME} · Cek rilis APK langsung"
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpToDate -> {
                            val tagSuffix = res.latestTag?.let { " (GitHub: $it)" }.orEmpty()
                            "Mupa v${res.currentVersion} sudah paling baru$tagSuffix"
                        }
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable ->
                            "${res.release.tagName} tersedia · Siap diunduh"
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.Error ->
                            "Gagal memeriksa: ${res.message}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (checkResult is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable) {
                            themePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(themePrimaryTint)
                    .border(1.dp, themePrimary.copy(alpha = 0.34f), MupaRadii.Pill)
                    .clickable(enabled = !isChecking && !isDownloading) { triggerCheck() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isChecking) "Mengecek..." else "Cek",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = themePrimary,
                )
            }
        }

        // Pemilih kanal rilis: Stabil (update.json CDN) vs Beta (Prerelease GitHub)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.xeno.mupa.data.update.MupaUpdateChannel.entries.forEach { channel ->
                val isSelected = channel == selectedChannel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MupaRadii.Pill)
                        .background(
                            if (isSelected) themePrimaryTint
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        )
                        .border(
                            1.dp,
                            if (isSelected) themePrimary.copy(alpha = 0.42f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            MupaRadii.Pill,
                        )
                        .clickable(enabled = !isChecking && !isDownloading) {
                            selectedChannel = channel
                            com.xeno.mupa.data.update.MupaGitHubUpdater.setChannel(context, channel)
                            triggerCheck(channel)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = channel.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isSelected) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        val available = checkResult as? com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable
        if (available != null) {
            val rel = available.release
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Card)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.48f))
                    .border(1.dp, themePrimary.copy(alpha = 0.28f), MupaRadii.Card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = rel.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (rel.body.isNotBlank()) {
                    Text(
                        text = rel.body.lines().take(5).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isDownloading) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(MupaRadii.Pill),
                        color = themePrimary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    )
                }
                downloadStatusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (rel.apkDownloadUrl != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MupaRadii.Pill)
                                .background(themePrimary)
                                .clickable(enabled = !isDownloading) {
                                    val cached = downloadedApk
                                    if (cached != null && cached.exists()) {
                                        val started = com.xeno.mupa.data.update.MupaGitHubUpdater.launchApkInstaller(context, cached)
                                        if (!started) {
                                            downloadStatusText = "Aktifkan izin pasang aplikasi lalu ketuk Pasang lagi."
                                        }
                                        return@clickable
                                    }
                                    isDownloading = true
                                    downloadProgress = 0f
                                    downloadStatusText = "Mengunduh ${rel.apkFileName ?: "APK"}..."
                                    scope.launch {
                                        val dl = com.xeno.mupa.data.update.MupaGitHubUpdater.downloadReleaseApk(
                                            context = context,
                                            release = rel,
                                        ) { done, total ->
                                            if (total > 0L) {
                                                downloadProgress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                                val doneMb = done / (1024f * 1024f)
                                                val totalMb = total / (1024f * 1024f)
                                                downloadStatusText = String.format(
                                                    java.util.Locale.US,
                                                    "Mengunduh %.1f / %.1f MB",
                                                    doneMb,
                                                    totalMb,
                                                )
                                            }
                                        }
                                        isDownloading = false
                                        dl.onSuccess { apk ->
                                            downloadedApk = apk
                                            val conflict = com.xeno.mupa.data.update.MupaGitHubUpdater.hasSignatureConflict(context, apk)
                                            val started = com.xeno.mupa.data.update.MupaGitHubUpdater.launchApkInstaller(context, apk)
                                            downloadStatusText = when {
                                                conflict -> "Kunci tanda tangan diperbarui. Jika gagal pasang, copot Mupa lama dulu sekali — update berikutnya otomatis tanpa konflik."
                                                started -> "Installer dibuka · Ketuk Pasang untuk memperbarui."
                                                else -> "Izinkan sumber tidak dikenal, lalu ketuk Pasang APK."
                                            }
                                        }.onFailure { err ->
                                            downloadStatusText = err.message ?: "Gagal mengunduh APK."
                                        }
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    isDownloading -> "Mengunduh..."
                                    downloadedApk?.exists() == true -> "Pasang APK"
                                    else -> "Unduh & Pasang"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                            .clickable {
                                com.xeno.mupa.data.update.MupaGitHubUpdater.openReleasesPage(context, rel.htmlUrl)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "GitHub",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Layar Atribusi & Lisensi terpisah membaca teks penuh dari assets/NOTICE.txt (Fase 2S — D).
 */
@Composable
fun AttributionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val noticeText = remember(context) {
        runCatching {
            context.assets.open("NOTICE.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse {
            "Mupa — Open-Source Android Music Player (GNU GPL-3.0).\n" +
                "Pustaka: AndroidX/Media3 (Apache-2.0), Kotlin & Coroutines (Apache-2.0), " +
                "Hilt (Apache-2.0), OkHttp & Coil 3 (Apache-2.0), Haze (Apache-2.0), " +
                "Plus Jakarta Sans (OFL-1.1), NewPipeExtractor (GPL-3.0), Rust crates (MIT/Apache-2.0/MPL-2.0)."
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = 8.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "attr_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("attribution_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali ke Pengaturan",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = "Atribusi & Lisensi",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        item(key = "attr_body") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                    .padding(16.dp),
            ) {
                Text(
                    text = noticeText.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Kotak kategori Pengaturan ringkas (adaptif terhadap tema Amber / Frosted / Liquid). */
@Composable
private fun SettingsCategoryBox(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .heightIn(min = 122.dp)
            .mupaThemeCardSurface(shape = cardShape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(21.dp),
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .mupaThemeCardSurface(shape = MupaRadii.Card)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

/** Pratinjau visual Permukaan Melayang Mini Player & Bar Bawah (Solid / Frosted / iOS Liquid Glass). */
@Composable
private fun SurfaceStylePreviewStrip(
    selectedStyle: GlassStyle,
    selectedTheme: MupaThemePreset,
    isOled: Boolean,
) {
    val spec = selectedTheme.paletteSpec()
    val styleLabel = when (selectedStyle) {
        GlassStyle.SOLID -> "Solid"
        GlassStyle.CRYSTAL -> "Frosted"
        GlassStyle.LIQUID_PLUS -> "Liquid Glass"
    }

    val pillBrush = when {
        selectedStyle == GlassStyle.SOLID && isOled -> Brush.verticalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF0A0A0A)))
        selectedStyle == GlassStyle.SOLID -> Brush.verticalGradient(
            listOf(spec.solidGlassTop, spec.solidGlassBase),
        )
        selectedStyle == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            listOf(
                (if (isOled) Color(0xFF0E1118) else spec.crystalGlassTint).copy(alpha = 0.72f),
                (if (isOled) Color(0xFF080A0E) else spec.surface1).copy(alpha = 0.80f),
            ),
        )
        else -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.36f),
                0.14f to Color.White.copy(alpha = 0.14f),
                0.52f to Color(0xFF141822).copy(alpha = 0.14f),
                0.86f to Color(0xFF10141D).copy(alpha = 0.12f),
                1.0f to Color.White.copy(alpha = 0.18f),
            ),
        )
    }
    val pillBorderBrush = when {
        selectedStyle == GlassStyle.LIQUID_PLUS -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.82f),
                Color.White.copy(alpha = 0.18f),
                Color(0xFFDDF4FF).copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.58f),
            ),
        )
        selectedStyle == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.10f),
            ),
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.05f),
            ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isOled) {
                    Brush.horizontalGradient(listOf(Color.Black, Color(0xFF101010)))
                } else {
                    Brush.horizontalGradient(
                        listOf(
                            spec.previewBgStart,
                            spec.primary.copy(alpha = 0.55f),
                            spec.secondary.copy(alpha = 0.50f),
                            spec.previewBgEnd,
                        ),
                    )
                },
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .height(40.dp)
                .clip(MupaRadii.Pill)
                .background(pillBrush)
                .border(if (selectedStyle == GlassStyle.LIQUID_PLUS) 1.35.dp else 1.dp, pillBorderBrush, MupaRadii.Pill)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(spec.primary),
                )
                Text(
                    text = "Mini Player · $styleLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(spec.secondary.copy(alpha = 0.85f)),
            )
        }
    }
}

@Composable
private fun MupaDataUsageChartCard(
    themePrimary: Color,
) {
    val context = LocalContext.current
    val trackerVersion by com.xeno.mupa.data.stats.MupaDataUsageTracker.version.collectAsStateWithLifecycle()
    var selectedRangeIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedBarIndex by remember(selectedRangeIndex) { mutableStateOf<Int?>(null) }
    val ranges = com.xeno.mupa.data.stats.DataUsageRange.entries
    val selectedRange = ranges.getOrElse(selectedRangeIndex) { com.xeno.mupa.data.stats.DataUsageRange.TODAY }
    val dataSaverBlue = Color(0xFF38BDF8)

    // Auto-refresh akurat setiap 3 detik selama kartu Pemakaian Data tampil di layar (tanpa notifikasi)
    androidx.compose.runtime.LaunchedEffect(context) {
        while (true) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.xeno.mupa.data.stats.MupaDataUsageTracker.sampleNow(context)
            }
            kotlinx.coroutines.delay(3_000L)
        }
    }

    val snapshot = remember(trackerVersion, selectedRange) {
        com.xeno.mupa.data.stats.MupaDataUsageTracker.getSnapshot(context, selectedRange)
    }
    val inspectedBar = selectedBarIndex?.let { snapshot.bars.getOrNull(it) }

    SettingsGroupCard(title = "Pemakaian Data") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalBytes),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitleText = if (inspectedBar != null) {
                        buildString {
                            append(inspectedBar.detailLabel)
                            append(" · ")
                            append(com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(inspectedBar.totalBytes))
                            if (inspectedBar.saverBytes > 0L) {
                                append(" (hemat ~")
                                append(com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(inspectedBar.estimatedSavedBytes))
                                append(")")
                            }
                        }
                    } else {
                        "Auto-refresh 3 dtk · ${selectedRange.label}"
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inspectedBar != null) {
                            if (inspectedBar.saverBytes > inspectedBar.normalBytes) dataSaverBlue else themePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Pill estimasi kuota yang berhasil dihemat saat Data Saver aktif (warna biru minimalis)
                if (snapshot.estimatedSavedBytes > 0L) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "Hemat ~${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.estimatedSavedBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = dataSaverBlue,
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(dataSaverBlue.copy(alpha = 0.14f))
                                .border(1.dp, dataSaverBlue.copy(alpha = 0.34f), MupaRadii.Pill)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                } else if (snapshot.peakBytes > 0L) {
                    Text(
                        text = "Puncak ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.peakBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Pemilih rentang minimalis (Hari Ini · Kemarin · 1 Minggu · 1 Bulan maks)
            MupaSegmentedTabs(
                items = ranges.map { it.label },
                selectedIndex = selectedRangeIndex.coerceIn(0, ranges.lastIndex),
                onSelect = { selectedRangeIndex = it },
            )

            // Grafik batang bertumpuk (Stacked): Normal (warna tema) + Hemat Kuota (biru) bisa tercampur di jam/hari apa pun!
            val isMonth = selectedRange == com.xeno.mupa.data.stats.DataUsageRange.MONTH
            val maxBytes = snapshot.peakBytes.coerceAtLeast(1L)
            val barSpacing = if (isMonth) 2.5.dp else 8.dp
            val chartHeight = 96.dp

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    snapshot.bars.forEachIndexed { idx, bar ->
                        val rawFraction = if (snapshot.peakBytes > 0L) {
                            (bar.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val targetFraction = if (bar.totalBytes > 0L) rawFraction.coerceAtLeast(0.08f) else 0.04f
                        val animFraction by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = MupaMotion.emphasizedTween(280),
                            label = "dataUsageBar_$idx",
                        )
                        val isSelected = selectedBarIndex == idx
                        val isPeak = snapshot.peakBytes > 0L && bar.totalBytes == snapshot.peakBytes
                        val emphasize = isSelected || bar.isCurrent || isPeak
                        val normalColor = when {
                            bar.totalBytes <= 0L -> MaterialTheme.colorScheme.surfaceContainerHigh
                            emphasize -> themePrimary.copy(alpha = 0.90f)
                            else -> themePrimary.copy(alpha = 0.40f)
                        }
                        val saverColor = when {
                            emphasize -> dataSaverBlue
                            else -> dataSaverBlue.copy(alpha = 0.68f)
                        }
                        val barShape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    selectedBarIndex = if (selectedBarIndex == idx) null else idx
                                },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (bar.totalBytes <= 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animFraction)
                                        .clip(barShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                            } else {
                                val saverWeight = (bar.saverBytes.toFloat() / bar.totalBytes.toFloat()).coerceIn(0f, 1f)
                                val normalWeight = (1f - saverWeight).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animFraction)
                                        .clip(barShape),
                                ) {
                                    if (saverWeight > 0.001f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(saverWeight)
                                                .background(saverColor),
                                        )
                                    }
                                    if (normalWeight > 0.001f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(normalWeight)
                                                .background(normalColor),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Label sumbu X minimalis
                if (isMonth) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val firstLbl = snapshot.bars.firstOrNull()?.label.orEmpty()
                        val midLbl = snapshot.bars.getOrNull(snapshot.bars.size / 2)?.label.orEmpty()
                        val lastLbl = snapshot.bars.lastOrNull()?.label.orEmpty()
                        Text(
                            text = firstLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = midLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = lastLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = themePrimary,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    ) {
                        snapshot.bars.forEachIndexed { idx, bar ->
                            val highlight = selectedBarIndex == idx || (selectedBarIndex == null && bar.isCurrent)
                            Text(
                                text = bar.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (highlight) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Legenda ringkas Normal vs Hemat Kuota (biru)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(themePrimary),
                        )
                        Text(
                            text = "Normal · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalNormalBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dataSaverBlue),
                        )
                        Text(
                            text = "Hemat Kuota · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalSaverBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                            color = if (snapshot.totalSaverBytes > 0L) dataSaverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
