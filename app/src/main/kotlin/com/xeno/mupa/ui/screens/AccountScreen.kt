package com.xeno.mupa.ui.screens
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaVerticalHairline
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaAppLanguage
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.pulse.MupaAdminBridge
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.forYear
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tab Akun (v1.5 — Profil Mupa Personal, 100% lokal / mode tamu):
 * - Kartu identitas monogram dengan nama & warna aksen yang dapat diedit.
 * - Grafik aktivitas 7 hari, streak, Top Artis, Top Lagu, dan kartu Mupa Recap Lokal.
 * - Strip Artis Favorit berfoto bulat + pintasan cepat (Equalizer, Pengaturan, Atribusi).
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    preferences: UserPreferences,
    favoriteArtists: List<Artist>,
    totalTracksCount: Int,
    favoriteTracksCount: Int,
    contentPadding: PaddingValues,
    onEditFavoriteArtists: () -> Unit,
    followedArtists: List<Artist> = emptyList(),
    activeSourceTracks: List<Track> = emptyList(),
    favoriteTracks: List<Track> = emptyList(),
    onToggleFollowArtist: (Artist) -> Unit = {},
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
    var showConfirmRemoveAvatar by remember { mutableStateOf(false) }
    // Tahun yang diminta, lalu isinya setelah selesai dihitung.
    var requestedReplayYear by remember { mutableStateOf<Int?>(null) }
    var openReplay by remember { mutableStateOf<Pair<Int, ListeningStatsSnapshot>?>(null) }
    var showMusicJournal by remember { mutableStateOf(false) }
    var activeStatSheet by remember { mutableStateOf<AccountStatSheetType?>(null) }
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
    val playedStatLabel = mupaTr(id = "Diputar", en = "Played", zh = "已播放")
    val recentPlayedTracks = remember(listeningStats.recentlyPlayed, listeningStats.topTracks) {
        listeningStats.recentlyPlayed.ifEmpty { listeningStats.topTracks.map { it.track } }
    }

    if (showMusicJournal) {
        com.xeno.mupa.ui.wrapped.MusicJournalDialog(
            stats = listeningStats,
            onPlay = { queue -> onPlayTrack(queue, 0) },
            onDismiss = { showMusicJournal = false },
        )
    }

    LaunchedEffect(requestedReplayYear) {
        val year = requestedReplayYear ?: return@LaunchedEffect
        openReplay = year to withContext(Dispatchers.Default) { listeningStats.forYear(year) }
        requestedReplayYear = null
    }
    openReplay?.let { (year, replay) ->
        com.xeno.mupa.ui.wrapped.MupaWrappedStoryDialog(
            stats = replay,
            year = year,
            displayName = preferences.profileDisplayName,
            avatarFile = avatarFile,
            initials = initials,
            onPlayTrack = { track ->
                val queue = replay.topTracks.map { it.track }.ifEmpty { listOf(track) }
                val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                onPlayTrack(queue, idx)
            },
            onDismiss = { openReplay = null },
        )
    }

    if (showEditProfileDialog) {
        EditProfileDialog(
            onUpdateProfileIdentity = onUpdateProfileIdentity,
            avatarFile = avatarFile,
            initials = initials,
            context = context,
            draftName = draftName,
            draftAccent = draftAccent,
            onDismiss = { showEditProfileDialog = false },
            onPickAvatar = { avatarPickerLauncher.launch(arrayOf("image/*")) },
            onRemoveAvatar = { showConfirmRemoveAvatar = true },
            onNameChange = { draftName = it },
            onAccentChange = { draftAccent = it },
        )
    }

    if (showConfirmRemoveAvatar) {
        RemoveAvatarDialog(
            onClearProfileAvatar = onClearProfileAvatar,
            onDismiss = { showConfirmRemoveAvatar = false },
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
        // 1. Header Akun — iOS 26 Large Title + tombol kaca bulat Edit & Pengaturan
        accountHeader(
            onOpenSettings = onOpenSettings,
            onEditProfile = {
                draftName = preferences.profileDisplayName
                draftAccent = preferences.profileAccentIndex
                showEditProfileDialog = true
            },
        )

        // 2. Identitas Profil Editorial — Borderless, avatar besar ber-halo aksen tipis, nama & bio lega
        accountProfileCard(
            preferences = preferences,
            listeningStats = listeningStats,
            accentPair = accentPair,
            avatarFile = avatarFile,
            initials = initials,
            sinceLabel = sinceLabel,
            context = context,
            onEditProfile = {
                draftName = preferences.profileDisplayName
                draftAccent = preferences.profileAccentIndex
                showEditProfileDialog = true
            },
        )

        // 2.2. Statistik 1-Baris Editorial (100% borderless, tabular-nums 24sp Bold + MupaVerticalHairline 0.5dp, semua bisa diketuk!)
        accountStats(
            favoriteTracksCount = favoriteTracksCount,
            followedArtists = followedArtists,
            listeningStats = listeningStats,
            playedStatLabel = playedStatLabel,
            onOpenStat = { activeStatSheet = it },
        )

        item(key = "acc_music_journal") {
            com.xeno.mupa.ui.wrapped.MusicJournalCard(stats = listeningStats, onOpen = { showMusicJournal = true })
        }

        // 2.5. Kilas Balik (Mupa Wrapped) — Kartu Editorial Gradien/Kaca Halus Tanpa Border Kasar
        accountReplayBanner(
            listeningStats = listeningStats,
            onOpenReplay = { requestedReplayYear = it },
        )

        if (showAdminShortcut) {
            accountAdminShortcut(
                context = context,
                onHidden = { showAdminShortcut = false },
            )
        }

        // 4. Grafik Minggu Ini — Apple Editorial Header + permukaan tonal lembut borderless
        accountWeeklyChart(
            listeningStats = listeningStats,
        )

        // 5. Top Lagu yang Paling Sering Diputar — Borderless + MupaHairlineDivider(startIndent = 64.dp)
        if (listeningStats.topTracks.isNotEmpty()) {
            accountTopTracks(
                listeningStats = listeningStats,
                onPlayTrack = onPlayTrack,
            )
        }

        // 7. Artis Favorit (Avatar Bulat Horizontal + tombol "Atur")
        accountFavoriteArtists(
            favoriteArtists = favoriteArtists,
            onEditFavoriteArtists = onEditFavoriteArtists,
            onOpenArtist = onOpenArtist,
        )

        // 7B. Artis Diikuti (terpisah dari Artis Disukai — TANPA BATAS!)
        accountFollowedArtists(
            followedArtists = followedArtists,
            onOpenArtist = onOpenArtist,
            onOpenAll = { activeStatSheet = AccountStatSheetType.FOLLOWED_ARTISTS },
        )

        // 8. Pintasan Cepat (Equalizer, Pengaturan, Atribusi) + Footer Versi
        accountShortcuts(
            onOpenSettings = onOpenSettings,
            onOpenEqualizer = onOpenEqualizer,
            onOpenAttribution = onOpenAttribution,
        )
    }

    // Soft Glass Bottom Sheet saat angka Lagu / Favorit / Artis Diikuti diketuk
    activeStatSheet?.let { sheetType ->
        AccountStatDetailSheet(
            type = sheetType,
            tracks = recentPlayedTracks,
            favorites = favoriteTracks,
            followedArtists = followedArtists,
            stripArtistName = preferences.stripArtistName,
            onPlayTracks = { list, idx ->
                activeStatSheet = null
                onPlayTrack(list, idx)
            },
            onOpenArtist = { artist ->
                activeStatSheet = null
                onOpenArtist(artist)
            },
            onToggleFollowArtist = onToggleFollowArtist,
            onDismiss = { activeStatSheet = null },
        )
    }
}

