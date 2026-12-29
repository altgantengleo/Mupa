@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.xeno.mupa.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import com.xeno.mupa.data.recognition.MupaSongRecognizer
import com.xeno.mupa.data.recognition.SongRecognitionPhase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleGlassPill
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaGenreCard
import com.xeno.mupa.core.designsystem.component.MupaKineticSavePillButton
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaSearchRegionConfig
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.favorites.FavoritesRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.UserPlaylistStore
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.streaming.aggregator.CatalogRelease
import com.xeno.mupa.streaming.aggregator.MultiProviderCatalogAggregator
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter
import com.xeno.mupa.streaming.api.RemotePublicPlaylistItem
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Composable
private fun SearchRegion.localizedDisplayName(): String = when (this) {
    SearchRegion.INDONESIA -> mupaTr(id = "Indonesia", en = "Indonesia", zh = "印度尼西亚")
    SearchRegion.GLOBAL -> mupaTr(id = "Global", en = "Global", zh = "全球")
    SearchRegion.CHINA -> mupaTr(id = "China", en = "China", zh = "中国")
    SearchRegion.JAPAN -> mupaTr(id = "Jepang", en = "Japan", zh = "日本")
    SearchRegion.KOREA -> mupaTr(id = "Korea", en = "Korea", zh = "韩国")
    SearchRegion.UNITED_STATES -> mupaTr(id = "Amerika Serikat", en = "United States", zh = "美国")
    SearchRegion.UNITED_KINGDOM -> mupaTr(id = "Inggris", en = "United Kingdom", zh = "英国")
    SearchRegion.MALAYSIA -> mupaTr(id = "Malaysia", en = "Malaysia", zh = "马来西亚")
    SearchRegion.INDIA -> mupaTr(id = "India", en = "India", zh = "印度")
}

@Composable
private fun SearchScope.localizedLabel(): String = when (this) {
    SearchScope.ALL -> mupaTr(id = "Semua", en = "All", zh = "全部")
    SearchScope.SONGS -> mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
    SearchScope.ALBUMS -> mupaTr(id = "Album", en = "Albums", zh = "专辑")
    SearchScope.PLAYLISTS -> mupaTr(id = "Playlist", en = "Playlists", zh = "歌单")
    SearchScope.ARTISTS -> mupaTr(id = "Artis", en = "Artists", zh = "艺人")
}

@Composable
private fun SearchSmartFilter.localizedLabel(): String = when (this) {
    SearchSmartFilter.OFFICIAL_CLEAN -> mupaTr(id = "Cerdas · Resmi", en = "Smart · Official", zh = "智能 · 官方")
    SearchSmartFilter.ALL_VERSIONS -> mupaTr(id = "Semua Versi", en = "All Versions", zh = "全部版本")
    SearchSmartFilter.REMIX_LIVE -> mupaTr(id = "Remix & Live", en = "Remix & Live", zh = "Remix 与现场")
}

@Composable
private fun SearchSmartFilter.compactLabel(): String = when (this) {
    SearchSmartFilter.OFFICIAL_CLEAN -> mupaTr(id = "Resmi", en = "Official", zh = "官方")
    SearchSmartFilter.ALL_VERSIONS -> mupaTr(id = "Semua Versi", en = "All Versions", zh = "全部版本")
    SearchSmartFilter.REMIX_LIVE -> mupaTr(id = "Remix & Live", en = "Remix & Live", zh = "Remix/现场")
}

private enum class SearchViewLayer {
    RESULTS,
    ARTIST_DETAIL,
    RELEASE_DETAIL,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectScope: (SearchScope) -> Unit,
    onSelectSmartFilter: (SearchSmartFilter) -> Unit = {},
    onToggleSpotifyOnlyFilter: () -> Unit = {},
    onSelectSearchRegion: (SearchRegion) -> Unit = {},
    onToggleSource: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onTriggerMaxSearch: () -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveRecentTrack: (String) -> Unit = {},
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onClearAllRecent: () -> Unit = {},
    onImportLocalFiles: () -> Unit = {},
    onSwitchSource: ((AudioSourceType) -> Unit)? = null,
    onPlayFromSearch: ((Track) -> Unit)? = null,
    onPlayShuffled: ((List<Track>, QueueSource) -> Unit)? = null,
    onOpenArtist: (Artist) -> Unit = {},
    onOpenRelease: (CatalogRelease) -> Unit = {},
    onToggleSaveRelease: (CatalogRelease, List<Track>) -> Unit = { _, _ -> },
    onCloseDetail: () -> Unit = {},
    favoriteArtists: List<Artist> = emptyList(),
    followedArtistIds: Set<String> = emptySet(),
    onToggleFollowArtist: (Artist) -> Unit = {},
    onToggleFavoriteTrack: (Track) -> Unit = {},
    onAddTrackToPlaylist: (String, Track) -> Unit = { _, _ -> },
    onCreatePlaylistWithTrack: (String, Track) -> Unit = { _, _ -> },
    onToggleDownloadTrack: (Track) -> Unit = {},
    onDownloadTracks: (List<Track>) -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    scrollToTopSignal: Int = 0,
    modifier: Modifier = Modifier,
) {
    var contextTrack by remember { mutableStateOf<Track?>(null) }
    var trackForPlaylistSheet by remember { mutableStateOf<Track?>(null) }
    var showRegionSheet by remember { mutableStateOf(false) }
    var showSongRecognitionSheet by remember { mutableStateOf(false) }
    val searchCtx = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showSongRecognitionSheet = true
        }
    }

    if (showSongRecognitionSheet) {
        MupaSongRecognitionSheet(
            onDismiss = { showSongRecognitionSheet = false },
            onUseMatchedQuery = { matchedQuery ->
                showSongRecognitionSheet = false
                if (uiState.source != AudioSourceType.STREAMING) {
                    if (onSwitchSource != null) onSwitchSource(AudioSourceType.STREAMING) else onToggleSource()
                }
                onQueryChange(matchedQuery)
                onSubmitQuery(matchedQuery)
            },
        )
    }

    MupaFilterSheet(
        visible = showRegionSheet,
        title = mupaTr(id = "Wilayah Pencarian", en = "Search Region", zh = "搜索地区"),
        options = SearchRegion.entries.map { "${it.localizedDisplayName()} (${it.shortBadge})" },
        selectedIndex = SearchRegion.entries.indexOf(uiState.searchRegion).coerceAtLeast(0),
        onSelect = { idx ->
            SearchRegion.entries.getOrNull(idx)?.let(onSelectSearchRegion)
        },
        onDismiss = { showRegionSheet = false },
    )

    MupaAddToPlaylistSheet(
        track = trackForPlaylistSheet,
        playlists = uiState.userPlaylists.filter {
            val targetSrc = trackForPlaylistSheet?.sourceType ?: uiState.source
            it.sourceType == targetSrc
        },
        onDismiss = { trackForPlaylistSheet = null },
        onSelectPlaylist = onAddTrackToPlaylist,
        onCreatePlaylistWithTrack = onCreatePlaylistWithTrack,
    )

    contextTrack?.let { tr ->
        val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
        val isFav = tr.isFavorite ||
            tr.id in uiState.favoriteTrackIds ||
            com.xeno.mupa.data.offline.OfflineDownloadRepository.buildDuplicateKeys(tr).any { it in uiState.favoriteMatchKeys }
        MupaTrackContextSheet(
            visible = true,
            title = disp.title,
            subtitle = disp.subtitle,
            artworkUrl = tr.artworkUrl,
            isFavorite = isFav,
            onDismiss = { contextTrack = null },
            onToggleFavorite = { onToggleFavoriteTrack(tr) },
            onAddToPlaylist = { trackForPlaylistSheet = tr },
            isDownloaded = tr.id in uiState.offlineTrackIds,
            isAlreadyInLocal = tr.sourceType == AudioSourceType.STREAMING && uiState.isTrackInLocalImports(tr),
            downloadProgress = uiState.downloadProgress[tr.id],
            onToggleDownload = if (tr.sourceType == AudioSourceType.STREAMING) {
                { onToggleDownloadTrack(tr) }
            } else {
                null
            },
            onPlayNext = { onPlayNext(tr) },
            onAddToQueue = { onAddToQueue(tr) },
            onOpenArtist = {
                onOpenArtist(
                    Artist(
                        id = "search_art_${tr.artistName.lowercase().hashCode()}",
                        name = tr.artistName,
                        artworkUrl = tr.artworkUrl,
                        sourceType = tr.sourceType,
                    ),
                )
            },
        )
    }
    val activeLayer = when {
        uiState.openRelease != null -> SearchViewLayer.RELEASE_DETAIL
        uiState.openArtist != null -> SearchViewLayer.ARTIST_DETAIL
        else -> SearchViewLayer.RESULTS
    }

    BackHandler(enabled = activeLayer != SearchViewLayer.RESULTS) {
        onCloseDetail()
    }

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && activeLayer != SearchViewLayer.RESULTS) {
            onCloseDetail()
        }
    }

    AnimatedContent(
        targetState = activeLayer,
        transitionSpec = {
            val goingDeeper = targetState.ordinal > initialState.ordinal
            MupaMotion.hierarchicalContentTransform(forward = goingDeeper)
        },
        label = "search_detail_transition",
        modifier = modifier.fillMaxSize(),
    ) { layer ->
        when (layer) {
            SearchViewLayer.RELEASE_DETAIL -> {
                val release = uiState.openRelease
                if (release != null) {
                    SearchReleaseDetailView(
                        release = release,
                        tracks = uiState.releaseTracks,
                        isLoading = uiState.isReleaseLoading,
                        isSaved = release.id in uiState.savedCollectionIds,
                        onToggleSave = { onToggleSaveRelease(release, uiState.releaseTracks) },
                        stripArtistName = stripArtistName,
                        currentPlayingTrackId = currentPlayingTrackId,
                        contentPadding = contentPadding,
                        onBack = onCloseDetail,
                        onDownloadAll = { onDownloadTracks(uiState.releaseTracks) },
                        onPlayAll = { list, idx -> onPlayTrack(list, idx) },
                        onPlayShuffled = { list ->
                            if (onPlayShuffled != null) {
                                onPlayShuffled(
                                    list,
                                    QueueSource.PlaylistOrAlbum(
                                        collectionId = release.id,
                                        title = release.title,
                                        isAlbum = true,
                                    ),
                                )
                            } else {
                                onPlayTrack(list.shuffled(), 0)
                            }
                        },
                        onTrackMore = { contextTrack = it },
                    )
                }
            }

            SearchViewLayer.ARTIST_DETAIL -> {
                val artist = uiState.openArtist
                if (artist != null) {
                    val isArtistFollowed = artist.id in followedArtistIds ||
                        favoriteArtists.any { it.name.trim().equals(artist.name.trim(), ignoreCase = true) }
                    SearchArtistDetailView(
                        artist = artist,
                        topTracks = uiState.artistTopTracks,
                        releases = uiState.artistReleases,
                        relatedArtists = uiState.artistRelated,
                        monthlyListeners = uiState.openArtistMonthlyListeners,
                        subscribers = uiState.openArtistSubscribers,
                        deezerFanCount = uiState.openArtistFanCount,
                        biography = uiState.openArtistBiography,
                        bannerUrl = uiState.openArtistBannerUrl,
                        isLoading = uiState.isArtistLoading,
                        isFollowed = isArtistFollowed,
                        stripArtistName = stripArtistName,
                        currentPlayingTrackId = currentPlayingTrackId,
                        contentPadding = contentPadding,
                        onBack = onCloseDetail,
                        onToggleFollow = { onToggleFollowArtist(artist) },
                        onOpenRelease = onOpenRelease,
                        onOpenRelatedArtist = onOpenArtist,
                        onDownloadAll = { onDownloadTracks(uiState.artistTopTracks) },
                        onPlayTrack = { list, idx -> onPlayTrack(list, idx) },
                        onPlayShuffled = { list ->
                            if (onPlayShuffled != null) {
                                onPlayShuffled(
                                    list,
                                    QueueSource.Artist(
                                        artistId = artist.id,
                                        artistName = artist.name,
                                    ),
                                )
                            } else {
                                onPlayTrack(list.shuffled(), 0)
                            }
                        },
                        onTrackMore = { contextTrack = it },
                    )
                }
            }

            SearchViewLayer.RESULTS -> {
                SearchMainResultsView(
                    uiState = uiState,
                    stripArtistName = stripArtistName,
                    currentPlayingTrackId = currentPlayingTrackId,
                    contentPadding = contentPadding,
                    onQueryChange = onQueryChange,
                    onSelectScope = onSelectScope,
                    onSelectSmartFilter = onSelectSmartFilter,
                    onToggleSpotifyOnlyFilter = onToggleSpotifyOnlyFilter,
                    onOpenRegionPicker = { showRegionSheet = true },
                    onOpenSongRecognition = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            searchCtx,
                            Manifest.permission.RECORD_AUDIO,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            showSongRecognitionSheet = true
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onToggleSource = onToggleSource,
                    onSubmitQuery = onSubmitQuery,
                    onTriggerMaxSearch = onTriggerMaxSearch,
                    onRemoveRecent = onRemoveRecent,
                    onRemoveRecentTrack = onRemoveRecentTrack,
                    onClearAllRecent = onClearAllRecent,
                    onPlayTrack = onPlayTrack,
                    onRetry = onRetry,
                    onImportLocalFiles = onImportLocalFiles,
                    onSwitchSource = onSwitchSource,
                    onPlayFromSearch = onPlayFromSearch,
                    onOpenArtist = onOpenArtist,
                    onOpenRelease = onOpenRelease,
                    onTrackMore = { contextTrack = it },
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    favoriteArtists = favoriteArtists,
                    followedArtistIds = followedArtistIds,
                    onToggleFollowArtist = onToggleFollowArtist,
                    scrollToTopSignal = scrollToTopSignal,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchMainResultsView(
    uiState: SearchUiState,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSelectScope: (SearchScope) -> Unit,
    onSelectSmartFilter: (SearchSmartFilter) -> Unit = {},
    onToggleSpotifyOnlyFilter: () -> Unit = {},
    onOpenRegionPicker: () -> Unit = {},
    onOpenSongRecognition: () -> Unit = {},
    onToggleSource: () -> Unit,
    onSubmitQuery: (String) -> Unit,
    onTriggerMaxSearch: () -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveRecentTrack: (String) -> Unit = {},
    onClearAllRecent: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onRetry: () -> Unit,
    onImportLocalFiles: () -> Unit,
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    onPlayFromSearch: ((Track) -> Unit)?,
    onOpenArtist: (Artist) -> Unit,
    onOpenRelease: (CatalogRelease) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit = {},
    onAddToQueue: (Track) -> Unit = {},
    favoriteArtists: List<Artist>,
    followedArtistIds: Set<String> = emptySet(),
    onToggleFollowArtist: (Artist) -> Unit = {},
    scrollToTopSignal: Int = 0,
) {
    val listState = rememberLazyListState()
    val rawUiState = uiState
    val uiState = remember(rawUiState) { rawUiState.filteredForDisplay() }
    var suggestionsDismissedForQuery by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(rawUiState.query) {
        if (rawUiState.query.isBlank()) {
            suggestionsDismissedForQuery = null
        }
    }
    val liveSuggestions = remember(rawUiState.suggestions, rawUiState.query) {
        val trimmed = rawUiState.query.trim()
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            rawUiState.suggestions
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(trimmed, ignoreCase = true) }
                .distinctBy { it.lowercase() }
        }
    }
    val showLiveSuggestions = rawUiState.query.isNotBlank() &&
        liveSuggestions.isNotEmpty() &&
        suggestionsDismissedForQuery != rawUiState.query.trim()
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0 && (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0)) {
            listState.mupaSmoothScrollToTop()
        }
    }
    // v5.3.0 Fix: selalu kembalikan scroll ke puncak saat query dihapus / ganti sumber / lagu baru masuk puncak riwayat
    // agar bagian "Pencarian terakhir" (riwayat lagu) tidak pernah tertinggal di bawah layar akibat jangkar key LazyColumn!
    val isIdleHistoryView = uiState.query.isBlank()
    val topRecentTrackId = uiState.recentTracks.firstOrNull()?.id
    LaunchedEffect(isIdleHistoryView, uiState.source) {
        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(topRecentTrackId, isIdleHistoryView) {
        if (isIdleHistoryView && topRecentTrackId != null) {
            listState.scrollToItem(0)
        }
    }
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    // Daftar hasil terstruktur (seluruh header, search bar, saran live & tab filter ikut scroll alami seperti Pustaka)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding(),
            bottom = maxOf(contentPadding.calculateBottomPadding(), imeBottom + 16.dp),
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "search_header", contentType = "search_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MupaAppleLargeTitle(
                    text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchTitle,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.source == AudioSourceType.STREAMING) {
                        MupaAppleGlassPill(
                            minHeight = 36.dp,
                            horizontalPadding = 11.dp,
                            onClick = onOpenRegionPicker,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = mupaTr(id = "Wilayah pencarian", en = "Search region", zh = "搜索地区"),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = uiState.searchRegion.shortBadge,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                    MupaSourceSwitch(
                        activeSource = uiState.source,
                        onSwitch = { target ->
                            if (onSwitchSource != null) {
                                onSwitchSource(target)
                            } else if (target != uiState.source) {
                                onToggleSource()
                            }
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SearchInputPill(
                    value = uiState.query,
                    placeholder = if (uiState.source == AudioSourceType.LOCAL) {
                        com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchPlaceholderLocal
                    } else {
                        com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.searchPlaceholderStreaming
                    },
                    onValueChange = onQueryChange,
                    onSubmit = { onSubmitQuery(uiState.query) },
                    modifier = Modifier.weight(1f),
                )
                MupaGlassIconButton(
                    icon = Icons.Rounded.GraphicEq,
                    contentDescription = mupaTr(id = "Kenali lagu di sekitar", en = "Identify nearby song", zh = "听歌识曲"),
                    onClick = onOpenSongRecognition,
                    size = 48.dp,
                    iconSize = 22.dp,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            // Strip saran kata kunci live (autocomplete instan, borderless tonal)
            AnimatedVisibility(
                visible = showLiveSuggestions,
                enter = expandVertically(
                    animationSpec = MupaMotion.emphasizedTween(220),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
                exit = shrinkVertically(
                    animationSpec = MupaMotion.emphasizedTween(180),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = MupaMotion.standardTween(120)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(
                            items = liveSuggestions,
                            key = { "live_sug_$it" },
                        ) { suggestion ->
                            val isRecent = rawUiState.recentQueries.any { it.equals(suggestion, ignoreCase = true) }
                            Row(
                                modifier = Modifier
                                    .clip(MupaRadii.Pill)
                                    .background(mupaAppleTonalFill())
                                    .clickable { onSubmitQuery(suggestion) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (isRecent) Icons.Rounded.History else Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = if (isRecent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { suggestionsDismissedForQuery = rawUiState.query.trim() },
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = mupaTr(id = "Tutup saran pencarian", en = "Dismiss search suggestions", zh = "关闭搜索建议"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // 1 baris filter kompak: sembunyikan saat idle (query kosong), muncul halus saat mengetik/mencari
            AnimatedVisibility(
                visible = rawUiState.query.isNotBlank(),
                enter = expandVertically(
                    animationSpec = MupaMotion.emphasizedTween(220),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
                exit = shrinkVertically(
                    animationSpec = MupaMotion.emphasizedTween(180),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = MupaMotion.standardTween(120)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MupaChipRow(modifier = Modifier.weight(1f)) {
                        SearchScope.entries.forEach { scope ->
                            MupaAppleTonalPill(
                                label = scope.localizedLabel(),
                                selected = uiState.activeScope == scope,
                                onClick = { onSelectScope(scope) },
                            )
                        }
                    }
                    AnimatedVisibility(
                        visible = rawUiState.source == AudioSourceType.STREAMING,
                        enter = fadeIn(animationSpec = MupaMotion.standardTween(160)),
                        exit = fadeOut(animationSpec = MupaMotion.standardTween(120)),
                    ) {
                        val nextFilter = when (rawUiState.smartFilter) {
                            SearchSmartFilter.OFFICIAL_CLEAN -> SearchSmartFilter.ALL_VERSIONS
                            SearchSmartFilter.ALL_VERSIONS -> SearchSmartFilter.REMIX_LIVE
                            SearchSmartFilter.REMIX_LIVE -> SearchSmartFilter.OFFICIAL_CLEAN
                        }
                        val isNonDefaultFilter = rawUiState.smartFilter != SearchSmartFilter.OFFICIAL_CLEAN
                        MupaAppleGlassPill(
                            minHeight = 36.dp,
                            horizontalPadding = 11.dp,
                            accentFill = if (isNonDefaultFilter) MaterialTheme.colorScheme.primary else null,
                            onClick = { onSelectSmartFilter(nextFilter) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = mupaTr(
                                    id = "Ganti mode saringan pencarian",
                                    en = "Cycle search filter mode",
                                    zh = "切换搜索筛选模式",
                                ),
                                tint = if (isNonDefaultFilter) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = rawUiState.smartFilter.compactLabel(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isNonDefaultFilter) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            }
        }

        when {
                uiState.isLoading -> {
                    items(count = 6, key = { "search_skel_$it" }, contentType = { "skeleton" }) { MupaTrackRowSkeleton() }
                }

                uiState.errorMessage != null -> {
                    item(key = "search_error") {
                        MupaErrorState(
                            message = uiState.errorMessage,
                            onRetry = onRetry,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }

                uiState.query.isBlank() && uiState.source == AudioSourceType.STREAMING -> {
                    // 1. Riwayat Pencarian ala Spotify: Lagu yang baru dicari & diputar + chip kata kunci
                    if (uiState.recentTracks.isNotEmpty() || uiState.recentQueries.isNotEmpty()) {
                        item(key = "recent_header") {
                            MupaSectionHeader(
                                title = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.recentSearches,
                                actionText = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.clearAction,
                                onActionClick = onClearAllRecent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                    }
                    if (uiState.recentTracks.isNotEmpty()) {
                        val recentTracksToShow = uiState.recentTracks.take(6)
                        itemsIndexed(
                            items = recentTracksToShow,
                            key = { _, track -> "recent_track_${track.id}" },
                            contentType = { _, _ -> "recent_track" },
                        ) { idx, recentTrack ->
                            val disp = TrackDisplayRules.formatTrack(recentTrack, stripArtistName)
                            val rowHaptics = com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics.current
                            com.xeno.mupa.core.designsystem.component.MupaSwipeToQueueRow(
                                onSwipePlayNext = { onPlayNext(recentTrack) },
                                onSwipeAddToQueue = { onAddToQueue(recentTrack) },
                            ) { swipeMod ->
                            Column(modifier = swipeMod.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .combinedClickable(
                                            onClick = {
                                                if (onPlayFromSearch != null) {
                                                    onPlayFromSearch(recentTrack)
                                                } else {
                                                    onPlayTrack(listOf(recentTrack), 0)
                                                }
                                            },
                                            onLongClick = {
                                                rowHaptics.tick()
                                                onTrackMore(recentTrack)
                                            },
                                        )
                                        .padding(vertical = 8.dp, horizontal = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    MupaArtworkBox(
                                        artworkUrl = recentTrack.artworkUrl,
                                        contentDescription = disp.title,
                                        size = 46.dp,
                                        shape = MupaAppleCleanTokens.RowArtworkShape,
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = disp.title,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (recentTrack.id == currentPlayingTrackId) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = mupaTr(
                                                id = "Lagu · ${disp.subtitle}",
                                                en = "Song · ${disp.subtitle}",
                                                zh = "歌曲 · ${disp.subtitle}",
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        IconButton(
                                            onClick = { onTrackMore(recentTrack) },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.MoreVert,
                                                contentDescription = mupaTr(
                                                    id = "Opsi ${disp.title}",
                                                    en = "Options for ${disp.title}",
                                                    zh = "${disp.title} 的选项",
                                                ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveRecentTrack(recentTrack.id) },
                                            modifier = Modifier.size(34.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = mupaTr(
                                                    id = "Hapus ${disp.title}",
                                                    en = "Remove ${disp.title}",
                                                    zh = "移除 ${disp.title}",
                                                ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                if (idx < recentTracksToShow.lastIndex) {
                                    MupaHairlineDivider(startIndent = 60.dp)
                                }
                            }
                            }
                        }
                    }
                    if (uiState.recentQueries.isNotEmpty()) {
                        item(key = "recent_chips_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(top = 6.dp, bottom = 2.dp),
                            ) {
                                items(
                                    items = uiState.recentQueries,
                                    key = { "recent_chip_$it" },
                                ) { recent ->
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(mupaAppleTonalFill())
                                            .clickable { onSubmitQuery(recent) }
                                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = recent,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .clickable { onRemoveRecent(recent) },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = mupaTr(
                                                    id = "Hapus $recent",
                                                    en = "Remove $recent",
                                                    zh = "移除 $recent",
                                                ),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2. Pintasan Artis Favorit (avatar bulat langsung ke profil diskografi resmi)
                    if (favoriteArtists.isNotEmpty()) {
                        item(key = "search_fav_artists_header") {
                            MupaSectionHeader(
                                title = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.favoriteArtistsTitle,
                                subtitle = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.favoriteArtistsSubtitle,
                                showChevron = true,
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                            )
                        }
                        item(key = "search_fav_artists_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = favoriteArtists,
                                    key = { "fav_shortcut_${it.id}" },
                                ) { artist ->
                                    ArtistAvatarTile(
                                        artist = artist,
                                        onClick = { onOpenArtist(artist) },
                                    )
                                }
                            }
                        }
                    }

                    // 2.5. Tagar Scene Personal (berbasis Taste Profile on-device, seperti #phonk #montagem #anime)
                    if (uiState.personalSceneTags.isNotEmpty()) {
                        item(key = "personal_scene_tags") {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Scene Untukmu", en = "Scenes for You", zh = "为你推荐场景"),
                                    subtitle = mupaTr(
                                        id = "Dibentuk otomatis dari seleramu di perangkat",
                                        en = "Built on-device from your listening taste",
                                        zh = "根据你的本地听歌偏好自动生成",
                                    ),
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = uiState.personalSceneTags,
                                        key = { "scene_tag_$it" },
                                    ) { tag ->
                                        MupaAppleTonalPill(
                                            label = tag,
                                            selected = false,
                                            onClick = { onSubmitQuery(tag.removePrefix("#")) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Top 10 Artis Terkenal (tangga artis global live -> buka profil diskografi resmi!)
                    if (uiState.trendingArtists.isNotEmpty()) {
                        item(key = "top10_famous_artists_header") {
                            MupaSectionHeader(
                                title = mupaTr(id = "Top 10 Artis Terkenal", en = "Top 10 Popular Artists", zh = "热门艺人 Top 10"),
                                subtitle = mupaTr(
                                    id = "Artis paling populer sekarang · ketuk untuk diskografi resmi",
                                    en = "Trending artists now · tap for official discography",
                                    zh = "当前热门艺人 · 点击查看官方作品",
                                ),
                                showChevron = true,
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        item(key = "top10_famous_artists_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                itemsIndexed(
                                    items = uiState.trendingArtists.take(10),
                                    key = { _, artist -> "top10_art_${artist.id}" },
                                ) { idx, artist ->
                                    Column(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenArtist(artist) }
                                            .padding(horizontal = 2.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.BottomEnd) {
                                            MupaArtworkBox(
                                                artworkUrl = artist.artworkUrl,
                                                contentDescription = artist.name,
                                                size = 74.dp,
                                                shape = CircleShape,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (idx < 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = "#${idx + 1}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = if (idx < 3) MupaPalette.LogoCharcoal else MaterialTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Top 10 Lagu Teratas (Tangga Lagu Terkenal)
                    if (uiState.trendingTracks.isNotEmpty()) {
                        item(key = "trending_header") {
                            MupaSectionHeader(
                                title = mupaTr(id = "Top 10 Lagu Teratas", en = "Top 10 Songs", zh = "热门歌曲 Top 10"),
                                subtitle = mupaTr(
                                    id = "Hits terkenal global saat ini · ketuk untuk putar",
                                    en = "Top global hits right now · tap to play",
                                    zh = "当前全球热门金曲 · 点击播放",
                                ),
                                actionText = mupaTr(id = "Putar semua", en = "Play all", zh = "播放全部"),
                                onActionClick = { onPlayTrack(uiState.trendingTracks, 0) },
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        val topTrending = uiState.trendingTracks.take(10)
                        itemsIndexed(
                            items = topTrending,
                            key = { _, track -> "trend_${track.id}" },
                            contentType = { _, _ -> "ranked_track" },
                        ) { idx, track ->
                            val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                MupaRankedTrackRow(
                                    rank = idx + 1,
                                    title = disp.title,
                                    subtitle = disp.subtitle,
                                    artworkUrl = track.artworkUrl,
                                    trailingMeta = disp.durationText,
                                    isPlaying = track.id == currentPlayingTrackId,
                                    onClick = { onPlayTrack(uiState.trendingTracks, idx) },
                                    onMoreClick = { onTrackMore(track) },
                                )
                                if (idx < topTrending.lastIndex) {
                                    MupaHairlineDivider(startIndent = 86.dp)
                                }
                            }
                        }
                    }
                }

                uiState.results.isEmpty() && uiState.artists.isEmpty() && uiState.releases.isEmpty() -> {
                    item(key = "search_empty") {
                        if (uiState.source == AudioSourceType.LOCAL) {
                            MupaEmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = if (uiState.query.isBlank()) {
                                    mupaTr(id = "Pustaka lokal kosong", en = "Local library is empty", zh = "本地曲库为空")
                                } else {
                                    mupaTr(id = "Tidak ditemukan di Lokal", en = "Not found in Local", zh = "本地未找到")
                                },
                                subtitle = if (uiState.query.isBlank()) {
                                    mupaTr(
                                        id = "Belum ada lagu lokal yang di-import ke Mupa.",
                                        en = "No local songs imported into Mupa yet.",
                                        zh = "尚未向 Mupa 导入本地歌曲。",
                                    )
                                } else {
                                    mupaTr(
                                        id = "Tidak ada lagu lokal yang cocok dengan \"${uiState.query}\".",
                                        en = "No local songs match \"${uiState.query}\".",
                                        zh = "没有匹配 \"${uiState.query}\" 的本地歌曲。",
                                    )
                                },
                                actionLabel = if (uiState.query.isBlank()) {
                                    mupaTr(id = "Import Lagu", en = "Import Songs", zh = "导入歌曲")
                                } else null,
                                onAction = if (uiState.query.isBlank()) onImportLocalFiles else null,
                                modifier = Modifier.padding(top = 16.dp),
                            )
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 16.dp),
                            ) {
                                com.xeno.mupa.ui.components.MupaPoppingMascot(
                                    pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
                                    size = 92.dp,
                                    quips = listOf(
                                        mupaTr(id = "Gak ketemu nih~", en = "Not found~", zh = "没找到呢~"),
                                        mupaTr(id = "Coba Mode Max Search!", en = "Try Max Search!", zh = "试试最大搜索！"),
                                        ":3",
                                    ),
                                )
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = mupaTr(id = "Tidak ada hasil standar", en = "No standard results", zh = "无标准搜索结果"),
                                    subtitle = mupaTr(
                                        id = "Coba kata kunci lain atau aktifkan Mode Max Search untuk menyisir hingga 120 hasil lintas semua katalog.",
                                        en = "Try another keyword or enable Max Search Mode to scan up to 120 results across all catalogs.",
                                        zh = "换个关键词，或开启最大搜索模式跨曲库扫描最多 120 条结果。",
                                    ),
                                )
                                if (uiState.query.isNotBlank()) {
                                    ModeMaxSearchFooterCard(
                                        resultCount = 0,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Banner Koreksi Cerdas ala Spotify (mis. "justin biber" -> "Justin Bieber")
                    val corrected = uiState.correctedQuery
                    if (!corrected.isNullOrBlank() && uiState.source == AudioSourceType.STREAMING) {
                        item(key = "smart_autocorrect_banner") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .clickable { onSubmitQuery(corrected) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = mupaTr(
                                        id = "Menampilkan hasil untuk \"$corrected\"",
                                        en = "Showing results for \"$corrected\"",
                                        zh = "显示 \"$corrected\" 的结果",
                                    ),
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Saran pintar ala Spotify (hindari duplikasi dengan strip autocomplete live di atas)
                    val shownLiveLower = if (showLiveSuggestions) {
                        liveSuggestions.mapTo(HashSet()) { it.lowercase() }
                    } else {
                        emptySet()
                    }
                    val extraSmartSuggestions = uiState.smartSuggestions.filterNot {
                        it.trim().lowercase() in shownLiveLower
                    }
                    if (extraSmartSuggestions.isNotEmpty() && uiState.query.isNotBlank() && uiState.source == AudioSourceType.STREAMING) {
                        item(key = "smart_suggestions_strip") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = extraSmartSuggestions,
                                    key = { "smart_sug_$it" },
                                ) { sug ->
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(mupaAppleTonalFill())
                                            .clickable { onSubmitQuery(sug) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = sug,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    when (uiState.activeScope) {
                        SearchScope.ALL -> {
                            // 1. Kartu Hasil Terbaik ala Spotify (Artis Teratas ATAU Lagu Teratas!)
                            val topArtist = uiState.topArtist
                            val topTrack = uiState.topTrack
                            if (topArtist != null) {
                                item(key = "top_artist_${topArtist.id}") {
                                    val artistTracks = uiState.results.filter {
                                        it.artistName.contains(topArtist.name, ignoreCase = true)
                                    }.ifEmpty { uiState.results }
                                    val isTopArtistFollowed = topArtist.id in followedArtistIds ||
                                        favoriteArtists.any { it.name.trim().equals(topArtist.name.trim(), ignoreCase = true) }
                                    TopArtistSpotlightCard(
                                        artist = topArtist,
                                        releasesCount = uiState.releases.count {
                                            it.artistName.contains(topArtist.name, ignoreCase = true)
                                        },
                                        isFollowed = isTopArtistFollowed,
                                        onToggleFollow = { onToggleFollowArtist(topArtist) },
                                        onClick = { onOpenArtist(topArtist) },
                                        onPlay = {
                                            if (artistTracks.isNotEmpty()) {
                                                onPlayTrack(artistTracks, 0)
                                            }
                                        },
                                    )
                                }
                            } else if (topTrack != null) {
                                item(key = "top_track_${topTrack.id}") {
                                    TopTrackSpotlightCard(
                                        track = topTrack,
                                        stripArtistName = stripArtistName,
                                        isPlaying = topTrack.id == currentPlayingTrackId,
                                        onPlay = {
                                            if (topTrack.sourceType == AudioSourceType.STREAMING && onPlayFromSearch != null) {
                                                onPlayFromSearch(topTrack)
                                            } else {
                                                onPlayTrack(uiState.results, 0)
                                            }
                                        },
                                        onMoreClick = { onTrackMore(topTrack) },
                                    )
                                }
                            }

                            // 2. Lagu Teratas (4 pilihan paling relevan tepat di bawah Hasil Terbaik, ala Spotify!)
                            val quickTopTracks = uiState.results
                                .filterNot { topTrack != null && it.id == topTrack.id }
                                .take(4)
                            if (quickTopTracks.isNotEmpty()) {
                                item(key = "quick_top_tracks_header") {
                                    MupaSectionHeader(
                                        title = if (topArtist != null) {
                                            mupaTr(
                                                id = "Lagu Populer ${topArtist.name}",
                                                en = "Popular by ${topArtist.name}",
                                                zh = "${topArtist.name} 的热门歌曲",
                                            )
                                        } else {
                                            mupaTr(id = "Lagu Teratas", en = "Top Songs", zh = "热门歌曲")
                                        },
                                        subtitle = if (uiState.smartFilter == SearchSmartFilter.OFFICIAL_CLEAN) {
                                            mupaTr(
                                                id = "Disaring resmi · bebas karaoke & re-upload",
                                                en = "Official filter · no karaoke or re-uploads",
                                                zh = "已过滤非官方版本 · 去除伴奏与搬运",
                                            )
                                        } else {
                                            uiState.smartFilter.localizedLabel()
                                        },
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = quickTopTracks,
                                    key = { _, track -> "sr_top4_${track.id}" },
                                ) { rowIdx, track ->
                                    val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    SearchTrackItemRow(
                                        track = track,
                                        index = origIdx,
                                        allTracks = uiState.results,
                                        stripArtistName = stripArtistName,
                                        currentPlayingTrackId = currentPlayingTrackId,
                                        onPlayTrack = onPlayTrack,
                                        onPlayFromSearch = onPlayFromSearch,
                                        onMoreClick = { onTrackMore(track) },
                                        onSwipePlayNext = { onPlayNext(track) },
                                        onSwipeAddToQueue = { onAddToQueue(track) },
                                        showHairlineDivider = rowIdx < quickTopTracks.lastIndex,
                                    )
                                }
                            }

                            // 3. Segmen Artis (selalu tampil bila ada artis lain yang relevan, seperti Spotify!)
                            val otherArtists = uiState.artists.filter { it.id != topArtist?.id }.take(10)
                            if (otherArtists.isNotEmpty()) {
                                item(key = "artists_strip_header") {
                                    MupaSectionHeader(
                                        title = if (topArtist != null) {
                                            mupaTr(id = "Artis Terkait", en = "Related Artists", zh = "相关艺人")
                                        } else {
                                            mupaTr(id = "Artis", en = "Artists", zh = "艺人")
                                        },
                                        showChevron = true,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "artists_strip") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = otherArtists,
                                            key = { "art_chip_${it.id}" },
                                        ) { artist ->
                                            ArtistAvatarTile(
                                                artist = artist,
                                                onClick = { onOpenArtist(artist) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 4. Segmen Rilisan & Album (karusel horizontal)
                            if (uiState.releases.isNotEmpty()) {
                                item(key = "releases_header") {
                                    MupaSectionHeader(
                                        title = mupaTr(
                                            id = "Album & EP (${uiState.releases.size})",
                                            en = "Albums & EPs (${uiState.releases.size})",
                                            zh = "专辑与 EP (${uiState.releases.size})",
                                        ),
                                        subtitle = if (topArtist != null) {
                                            mupaTr(
                                                id = "Album, EP & single terkait ${topArtist.name}",
                                                en = "Albums, EPs & singles by ${topArtist.name}",
                                                zh = "${topArtist.name} 的相关专辑、EP 与单曲",
                                            )
                                        } else {
                                            "Deezer · iTunes · YouTube Music · Audius"
                                        },
                                        actionText = if (uiState.releases.size > 6) {
                                            mupaTr(id = "Semua", en = "All", zh = "全部")
                                        } else null,
                                        onActionClick = if (uiState.releases.size > 6) ({ onSelectScope(SearchScope.ALBUMS) }) else null,
                                        showChevron = true,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "releases_carousel") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = uiState.releases.take(20),
                                            key = { "rel_${it.id}" },
                                        ) { release ->
                                            ReleaseCardCompact(
                                                release = release,
                                                onClick = { onOpenRelease(release) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 4.5. Segmen Playlist Publik Komunitas (Deezer + YouTube Music + Audius) ala Spotify!
                            if (uiState.publicPlaylists.isNotEmpty()) {
                                item(key = "public_playlists_header") {
                                    MupaSectionHeader(
                                        title = mupaTr(
                                            id = "Playlist Publik (${uiState.publicPlaylists.size})",
                                            en = "Public Playlists (${uiState.publicPlaylists.size})",
                                            zh = "公开歌单 (${uiState.publicPlaylists.size})",
                                        ),
                                        subtitle = mupaTr(
                                            id = "Kurasi komunitas siap putar penuh",
                                            en = "Community playlists ready to play",
                                            zh = "社区精选，立即可播",
                                        ),
                                        actionText = if (uiState.publicPlaylists.size > 4) {
                                            mupaTr(id = "Semua", en = "All", zh = "全部")
                                        } else null,
                                        onActionClick = if (uiState.publicPlaylists.size > 4) ({ onSelectScope(SearchScope.PLAYLISTS) }) else null,
                                        showChevron = true,
                                        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
                                    )
                                }
                                item(key = "public_playlists_carousel") {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(vertical = 2.dp),
                                    ) {
                                        items(
                                            items = uiState.publicPlaylists.take(12),
                                            key = { "pl_${it.id}" },
                                        ) { pl ->
                                            val asRelease = CatalogRelease(
                                                id = pl.id,
                                                title = pl.title,
                                                artistName = pl.creatorName,
                                                artworkUrl = pl.artworkUrl,
                                                releaseType = mupaTr(id = "Playlist", en = "Playlist", zh = "歌单"),
                                                trackCount = pl.trackCount,
                                            )
                                            ReleaseCardCompact(
                                                release = asRelease,
                                                onClick = { onOpenRelease(asRelease) },
                                            )
                                        }
                                    }
                                }
                            }

                            // 5. Segmen Lagu Lainnya (hingga 60 standar / hingga 120 Mode Max!)
                            val shownTopIds = buildSet {
                                topTrack?.id?.let { add(it) }
                                quickTopTracks.forEach { add(it.id) }
                            }
                            val remainingTracks = uiState.results.filterNot { it.id in shownTopIds }
                            if (remainingTracks.isNotEmpty()) {
                                item(key = "tracks_header") {
                                    MupaSectionHeader(
                                        title = mupaTr(id = "Lagu Lainnya", en = "More Songs", zh = "更多歌曲"),
                                        subtitle = if (uiState.isMaxSearchMode) {
                                            mupaTr(
                                                id = "${uiState.results.size} total lagu · Mode Max Search",
                                                en = "${uiState.results.size} total songs · Max Search Mode",
                                                zh = "共 ${uiState.results.size} 首歌曲 · 最大搜索模式",
                                            )
                                        } else {
                                            mupaTr(
                                                id = "${uiState.results.size} lagu tersaring cerdas",
                                                en = "${uiState.results.size} smart-filtered songs",
                                                zh = "${uiState.results.size} 首智能筛选歌曲",
                                            )
                                        },
                                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = remainingTracks,
                                    key = { _, track -> "sr_all_${track.id}" },
                                    contentType = { _, _ -> "search_track" },
                                ) { rowIdx, track ->
                                    val origIdx = uiState.results.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    SearchTrackItemRow(
                                        track = track,
                                        index = origIdx,
                                        allTracks = uiState.results,
                                        stripArtistName = stripArtistName,
                                        currentPlayingTrackId = currentPlayingTrackId,
                                        onPlayTrack = onPlayTrack,
                                        onPlayFromSearch = onPlayFromSearch,
                                        onMoreClick = { onTrackMore(track) },
                                        onSwipePlayNext = { onPlayNext(track) },
                                        onSwipeAddToQueue = { onAddToQueue(track) },
                                        showHairlineDivider = rowIdx < remainingTracks.lastIndex,
                                    )
                                }
                            }

                            // 5. Kartu Mode Max Search (Up to 120) di PALING BAWAH halaman hasil cari!
                            if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
                                item(key = "max_search_footer_all") {
                                    ModeMaxSearchFooterCard(
                                        resultCount = uiState.results.size,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                                    )
                                }
                            }
                        }

                        SearchScope.SONGS -> {
                            item(key = "songs_only_header") {
                                MupaSectionHeader(
                                    title = mupaTr(id = "Lagu", en = "Songs", zh = "歌曲"),
                                    subtitle = if (uiState.isMaxSearchMode) {
                                        mupaTr(
                                            id = "${uiState.results.size} hasil · Mode Max Search",
                                            en = "${uiState.results.size} results · Max Search Mode",
                                            zh = "${uiState.results.size} 条结果 · 最大搜索模式",
                                        )
                                    } else {
                                        mupaTr(
                                            id = "${uiState.results.size} hasil",
                                            en = "${uiState.results.size} results",
                                            zh = "${uiState.results.size} 条结果",
                                        )
                                    },
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                )
                            }
                            itemsIndexed(
                                items = uiState.results,
                                key = { _, track -> "sr_song_${track.id}" },
                                contentType = { _, _ -> "search_track" },
                            ) { index, track ->
                                SearchTrackItemRow(
                                    track = track,
                                    index = index,
                                    allTracks = uiState.results,
                                    stripArtistName = stripArtistName,
                                    currentPlayingTrackId = currentPlayingTrackId,
                                    onPlayTrack = onPlayTrack,
                                    onPlayFromSearch = onPlayFromSearch,
                                    onMoreClick = { onTrackMore(track) },
                                    onSwipePlayNext = { onPlayNext(track) },
                                    onSwipeAddToQueue = { onAddToQueue(track) },
                                    showHairlineDivider = index < uiState.results.lastIndex,
                                )
                            }
                            if (uiState.source == AudioSourceType.STREAMING && uiState.query.isNotBlank()) {
                                item(key = "max_search_footer_songs") {
                                    ModeMaxSearchFooterCard(
                                        resultCount = uiState.results.size,
                                        isMaxModeActive = uiState.isMaxSearchMode,
                                        isLoadingMax = uiState.isLoadingMaxSearch,
                                        onTriggerMaxSearch = onTriggerMaxSearch,
                                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                                    )
                                }
                            }
                        }

                        SearchScope.ARTISTS -> {
                            if (uiState.artists.isEmpty()) {
                                item(key = "artists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Person,
                                        title = mupaTr(id = "Artis tidak ditemukan", en = "Artist not found", zh = "未找到艺人"),
                                        subtitle = mupaTr(
                                            id = "Coba ketik nama artis lengkap untuk \"${uiState.query}\".",
                                            en = "Try typing the full artist name for \"${uiState.query}\".",
                                            zh = "请尝试输入 \"${uiState.query}\" 的完整艺人名称。",
                                        ),
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                itemsIndexed(
                                    items = uiState.artists,
                                    key = { _, artist -> "sr_art_${artist.id}" },
                                ) { idx, artist ->
                                    ArtistListRow(
                                        artist = artist,
                                        onClick = { onOpenArtist(artist) },
                                        showHairlineDivider = idx < uiState.artists.lastIndex,
                                    )
                                }
                            }
                        }

                        SearchScope.ALBUMS -> {
                            if (uiState.releases.isEmpty()) {
                                item(key = "albums_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Album,
                                        title = mupaTr(id = "Rilisan / album tidak ditemukan", en = "No releases or albums found", zh = "未找到发行 / 专辑"),
                                        subtitle = mupaTr(
                                            id = "Belum ada album atau EP yang cocok untuk \"${uiState.query}\".",
                                            en = "No albums or EPs match \"${uiState.query}\".",
                                            zh = "没有匹配 \"${uiState.query}\" 的专辑或 EP。",
                                        ),
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "albums_count_header") {
                                    MupaSectionHeader(
                                        title = mupaTr(id = "Album & EP", en = "Albums & EPs", zh = "专辑与 EP"),
                                        subtitle = mupaTr(
                                            id = "${uiState.releases.size} rilisan dari 4 sumber katalog",
                                            en = "${uiState.releases.size} releases from 4 catalog sources",
                                            zh = "来自 4 个曲库的 ${uiState.releases.size} 张发行",
                                        ),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = uiState.releases,
                                    key = { _, release -> "sr_rel_${release.id}" },
                                ) { idx, release ->
                                    ReleaseListRow(
                                        release = release,
                                        onClick = { onOpenRelease(release) },
                                        showHairlineDivider = idx < uiState.releases.lastIndex,
                                    )
                                }
                            }
                        }

                        SearchScope.PLAYLISTS -> {
                            if (uiState.publicPlaylists.isEmpty()) {
                                item(key = "playlists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.LibraryMusic,
                                        title = mupaTr(id = "Playlist publik tidak ditemukan", en = "No public playlists found", zh = "未找到公开歌单"),
                                        subtitle = mupaTr(
                                            id = "Coba cari genre seperti phonk, montagem, anime, atau galau.",
                                            en = "Try genres like phonk, montagem, anime, or chill.",
                                            zh = "试试搜索 phonk、montagem、动漫或抒情等曲风。",
                                        ),
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "playlists_count_header") {
                                    MupaSectionHeader(
                                        title = mupaTr(id = "Playlist Publik", en = "Public Playlists", zh = "公开歌单"),
                                        subtitle = mupaTr(
                                            id = "${uiState.publicPlaylists.size} playlist komunitas siap dibuka",
                                            en = "${uiState.publicPlaylists.size} community playlists ready to open",
                                            zh = "${uiState.publicPlaylists.size} 个社区歌单可打开",
                                        ),
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = uiState.publicPlaylists,
                                    key = { _, pl -> "sr_pl_${pl.id}" },
                                ) { idx, pl ->
                                    val asRelease = CatalogRelease(
                                        id = pl.id,
                                        title = pl.title,
                                        artistName = pl.creatorName,
                                        artworkUrl = pl.artworkUrl,
                                        releaseType = mupaTr(id = "Playlist", en = "Playlist", zh = "歌单"),
                                        trackCount = pl.trackCount,
                                    )
                                    ReleaseListRow(
                                        release = asRelease,
                                        onClick = { onOpenRelease(asRelease) },
                                        showHairlineDivider = idx < uiState.publicPlaylists.lastIndex,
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
private fun SearchInputPill(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        modifier = modifier,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        decorationBox = { inner ->
            val pillFill = mupaAppleTonalFill(strong = true)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = pillFill,
                            cornerRadius = CornerRadius(r, r),
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.16f),
                                    Color.White.copy(alpha = 0.03f),
                                ),
                            ),
                            cornerRadius = CornerRadius(r, r),
                            style = Stroke(width = 0.6.dp.toPx()),
                        )
                    }
                    .padding(start = 16.dp, end = if (value.isNotEmpty()) 4.dp else 16.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange("") },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = mupaTr(id = "Hapus kata kunci", en = "Clear query", zh = "清除关键词"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

