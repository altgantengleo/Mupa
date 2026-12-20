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
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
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

private enum class SearchViewLayer {
    RESULTS,
    ARTIST_DETAIL,
    RELEASE_DETAIL,
}

private data class ExploreGenreItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val query: String,
    val startColor: Color,
    val endColor: Color,
    val icon: ImageVector,
)

private data class QuickExploreItem(
    val id: String,
    val label: String,
    val query: String,
    val icon: ImageVector,
    val tint: Color,
)

private val QuickExploreItems = listOf(
    QuickExploreItem("chill", "Chill", "chill", Icons.Rounded.Headphones, Color(0xFF7FA6C9)),
    QuickExploreItem("fokus", "Fokus", "fokus instrumental", Icons.Rounded.AutoAwesome, Color(0xFF9E8FC7)),
    QuickExploreItem("jpop", "J-Pop", "j-pop", Icons.Rounded.Public, Color(0xFF7CB29E)),
    QuickExploreItem("slowed", "Slowed", "slowed reverb", Icons.Rounded.Nightlight, Color(0xFFC4929E)),
    QuickExploreItem("akustik", "Akustik", "akustik", Icons.Rounded.MusicNote, Color(0xFFC9A67A)),
    QuickExploreItem("viral", "Viral", "viral hits", Icons.Rounded.Whatshot, Color(0xFFC98A7A)),
)

private val ExploreGenres = listOf(
    ExploreGenreItem("phonk", "Phonk & Drift", "Bass, drift & slowed", "phonk drift", Color(0xFF2B201F), Color(0xFF171519), Icons.Rounded.Whatshot),
    ExploreGenreItem("montagem", "Funk & Montagem", "Brazilian phonk & EP", "montagem phonk funk", Color(0xFF281F26), Color(0xFF16151B), Icons.Rounded.Bolt),
    ExploreGenreItem("anime", "J-Pop & Anime", "OST, Yoasobi & Radwimps", "anime ost jpop", Color(0xFF1E242E), Color(0xFF15161C), Icons.Rounded.Public),
    ExploreGenreItem("galau", "Indo Galau", "Pop & balada Indonesia", "lagu pop galau indonesia", Color(0xFF272125), Color(0xFF16151B), Icons.Rounded.Nightlight),
    ExploreGenreItem("chill", "Santai & Lo-Fi", "Akustik & chill beats", "chill acoustic lofi", Color(0xFF1F2729), Color(0xFF15181C), Icons.Rounded.Headphones),
    ExploreGenreItem("indie", "Indie & K-Pop", "Alternatif & populer Asia", "indie kpop hits", Color(0xFF26231D), Color(0xFF16161B), Icons.Rounded.MusicNote),
)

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
        title = "Wilayah Pencarian",
        options = SearchRegion.entries.map { "${it.displayName} (${it.shortBadge})" },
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
    val isOled = LocalMupaAppearance.current.isOledMode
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
    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        // Sticky header: judul + MupaSourceSwitch kanan-atas + input pencarian + SegmentedTabs penuh
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = MupaSpacing.ScreenHorizontal,
                    end = MupaSpacing.ScreenHorizontal,
                    top = contentPadding.calculateTopPadding(),
                    bottom = 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Cari",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.source == AudioSourceType.STREAMING) {
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(MupaRadii.Pill)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                .clickable(onClick = onOpenRegionPicker)
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Wilayah pencarian",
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchInputPill(
                    value = uiState.query,
                    placeholder = if (uiState.source == AudioSourceType.LOCAL) {
                        "Cari di pustaka lokal..."
                    } else {
                        "Judul lagu, artis, album, atau lirik..."
                    },
                    onValueChange = onQueryChange,
                    onSubmit = { onSubmitQuery(uiState.query) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onOpenSongRecognition,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Kenali lagu di sekitar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            // Strip saran kata kunci live (autocomplete instan, dapat ditutup atau langsung diketuk)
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
                                    .background(
                                        if (isOled) Color(0xFF0E0E13) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    )
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                                        MupaRadii.Pill,
                                    )
                                    .clickable { onSubmitQuery(suggestion) }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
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
                            contentDescription = "Tutup saran pencarian",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            MupaChipRow {
                MupaSegmentedTabs(
                    items = SearchScope.entries.map { it.label },
                    selectedIndex = uiState.activeScope.ordinal,
                    onSelect = { idx -> onSelectScope(SearchScope.entries[idx]) },
                    minimal = true,
                )
            }

            // Filter Cerdas (Resmi & Asli / Semua Versi / Remix & Live) memakai animasi halus tanpa lonjakan layout
            AnimatedVisibility(
                visible = rawUiState.query.isNotBlank() && rawUiState.source == AudioSourceType.STREAMING,
                enter = expandVertically(
                    animationSpec = MupaMotion.emphasizedTween(260),
                    expandFrom = Alignment.Top,
                ) + fadeIn(animationSpec = MupaMotion.standardTween(180)),
                exit = shrinkVertically(
                    animationSpec = MupaMotion.emphasizedTween(220),
                    shrinkTowards = Alignment.Top,
                ) + fadeOut(animationSpec = MupaMotion.standardTween(140)),
            ) {
                MupaChipRow {
                    MupaSegmentedTabs(
                        items = SearchSmartFilter.entries.map { it.label },
                        selectedIndex = rawUiState.smartFilter.ordinal,
                        onSelect = { idx -> onSelectSmartFilter(SearchSmartFilter.entries[idx]) },
                        minimal = true,
                    )
                }
            }
        }

        // Daftar hasil terstruktur
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = MupaSpacing.ScreenHorizontal,
                end = MupaSpacing.ScreenHorizontal,
                top = 4.dp,
                bottom = maxOf(contentPadding.calculateBottomPadding(), imeBottom + 16.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
                                title = "Pencarian terakhir",
                                actionText = "Hapus",
                                onActionClick = onClearAllRecent,
                                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                            )
                        }
                    }
                    if (uiState.recentTracks.isNotEmpty()) {
                        items(
                            items = uiState.recentTracks.take(6),
                            key = { "recent_track_${it.id}" },
                            contentType = { "recent_track" },
                        ) { recentTrack ->
                            val disp = TrackDisplayRules.formatTrack(recentTrack, stripArtistName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkMedium)
                                    .clickable {
                                        if (onPlayFromSearch != null) {
                                            onPlayFromSearch(recentTrack)
                                        } else {
                                            onPlayTrack(listOf(recentTrack), 0)
                                        }
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = recentTrack.artworkUrl,
                                    contentDescription = disp.title,
                                    size = 46.dp,
                                    shape = MupaRadii.ArtworkSmall,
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
                                        text = "Lagu · ${disp.subtitle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (recentTrack.id == currentPlayingTrackId) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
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
                                            contentDescription = "Opsi ${disp.title}",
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
                                            contentDescription = "Hapus ${disp.title}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (uiState.recentQueries.isNotEmpty()) {
                        item(key = "recent_chips_row") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(vertical = 2.dp),
                            ) {
                                items(
                                    items = uiState.recentQueries,
                                    key = { "recent_chip_$it" },
                                ) { recent ->
                                    Row(
                                        modifier = Modifier
                                            .clip(MupaRadii.Pill)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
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
                                                contentDescription = "Hapus $recent",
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
                                title = "Artis Favoritmu",
                                subtitle = "Ketuk langsung untuk diskografi resmi",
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

                    // 2.2. Jelajahi Cepat (grid 2 kolom tenang & ramah OLED)
                    item(key = "quick_explore_header") {
                        MupaSectionHeader(
                            title = "Jelajahi Cepat",
                            subtitle = "Langsung mulai dari suasana pilihan",
                            modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                        )
                    }
                    item(key = "quick_explore_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickExploreItems.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { item ->
                                        val cardGradient = if (isOled) {
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    item.tint.copy(alpha = 0.12f),
                                                    Color(0xFF0A0A0E),
                                                ),
                                            )
                                        } else {
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    item.tint.copy(alpha = 0.16f),
                                                    MaterialTheme.colorScheme.surfaceContainer,
                                                ),
                                            )
                                        }
                                        val borderColor = if (isOled) {
                                            item.tint.copy(alpha = 0.20f)
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(54.dp)
                                                .clip(MupaRadii.ArtworkMedium)
                                                .background(cardGradient)
                                                .border(1.dp, borderColor, MupaRadii.ArtworkMedium)
                                                .clickable { onSubmitQuery(item.query) }
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(item.tint.copy(alpha = if (isOled) 0.16f else 0.18f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = item.icon,
                                                    contentDescription = null,
                                                    tint = item.tint,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Text(
                                                text = item.label,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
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
                                    title = "Scene Untukmu",
                                    subtitle = "Dibentuk otomatis dari seleramu di perangkat",
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(
                                        items = uiState.personalSceneTags,
                                        key = { "scene_tag_$it" },
                                    ) { tag ->
                                        MupaFilterChip(
                                            label = tag,
                                            selected = false,
                                            onClick = { onSubmitQuery(tag.removePrefix("#")) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Grid Jelajahi Mood & Genre (2 kolom bergaya Ember Editorial)
                    item(key = "explore_genres_header") {
                        MupaSectionHeader(
                            title = "Jelajahi Mood & Genre",
                            subtitle = "Temukan suasana baru dengan satu ketukan",
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                        )
                    }
                    item(key = "explore_genres_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            ExploreGenres.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pair.forEach { genre ->
                                        MupaGenreCard(
                                            title = genre.title,
                                            subtitle = genre.subtitle,
                                            gradientStart = genre.startColor,
                                            gradientEnd = genre.endColor,
                                            icon = genre.icon,
                                            onClick = { onSubmitQuery(genre.query) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 4. Top 10 Artis Terkenal (tangga artis global live -> buka profil diskografi resmi!)
                    if (uiState.trendingArtists.isNotEmpty()) {
                        item(key = "top10_famous_artists_header") {
                            MupaSectionHeader(
                                title = "Top 10 Artis Terkenal",
                                subtitle = "Artis paling populer sekarang · ketuk untuk diskografi resmi",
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
                                                    .border(1.dp, MaterialTheme.colorScheme.background, CircleShape)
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
                                title = "Top 10 Lagu Teratas",
                                subtitle = "Hits terkenal global saat ini · ketuk untuk putar",
                                actionText = "Putar semua",
                                onActionClick = { onPlayTrack(uiState.trendingTracks, 0) },
                                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        itemsIndexed(
                            items = uiState.trendingTracks.take(10),
                            key = { _, track -> "trend_${track.id}" },
                            contentType = { _, _ -> "ranked_track" },
                        ) { idx, track ->
                            val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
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
                        }
                    }
                }

                uiState.results.isEmpty() && uiState.artists.isEmpty() && uiState.releases.isEmpty() -> {
                    item(key = "search_empty") {
                        if (uiState.source == AudioSourceType.LOCAL) {
                            MupaEmptyState(
                                icon = Icons.Rounded.LibraryMusic,
                                title = if (uiState.query.isBlank()) "Pustaka lokal kosong" else "Tidak ditemukan di Lokal",
                                subtitle = if (uiState.query.isBlank()) {
                                    "Belum ada lagu lokal yang di-import ke Mupa."
                                } else {
                                    "Tidak ada lagu lokal yang cocok dengan \"${uiState.query}\"."
                                },
                                actionLabel = if (uiState.query.isBlank()) "Import Lagu" else null,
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
                                    quips = listOf("Gak ketemu nih~", "Coba Mode Max Search!", ":3"),
                                )
                                MupaEmptyState(
                                    icon = Icons.Rounded.Search,
                                    title = "Tidak ada hasil standar",
                                    subtitle = "Coba kata kunci lain atau aktifkan Mode Max Search untuk menyisir hingga 120 hasil lintas semua katalog.",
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
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), MupaRadii.ArtworkSmall)
                                    .clickable { onSubmitQuery(corrected) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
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
                                    text = "Menampilkan hasil untuk \"$corrected\"",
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
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                                            .clickable { onSubmitQuery(sug) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                                        title = if (topArtist != null) "Lagu Populer ${topArtist.name}" else "Lagu Teratas",
                                        subtitle = if (uiState.smartFilter == SearchSmartFilter.OFFICIAL_CLEAN) {
                                            "Disaring resmi · bebas karaoke & re-upload"
                                        } else {
                                            uiState.smartFilter.label
                                        },
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = quickTopTracks,
                                    key = { _, track -> "sr_top4_${track.id}" },
                                ) { _, track ->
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
                                    )
                                }
                            }

                            // 3. Segmen Artis (selalu tampil bila ada artis lain yang relevan, seperti Spotify!)
                            val otherArtists = uiState.artists.filter { it.id != topArtist?.id }.take(10)
                            if (otherArtists.isNotEmpty()) {
                                item(key = "artists_strip_header") {
                                    MupaSectionHeader(
                                        title = if (topArtist != null) "Artis Terkait" else "Artis",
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
                                        title = "Album & EP (${uiState.releases.size})",
                                        subtitle = if (topArtist != null) "Album, EP & single terkait ${topArtist.name}" else "Deezer · iTunes · YouTube Music · Audius",
                                        actionText = if (uiState.releases.size > 6) "Semua" else null,
                                        onActionClick = if (uiState.releases.size > 6) ({ onSelectScope(SearchScope.ALBUMS) }) else null,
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
                                        title = "Playlist Publik (${uiState.publicPlaylists.size})",
                                        subtitle = "Kurasi komunitas siap putar penuh",
                                        actionText = if (uiState.publicPlaylists.size > 4) "Semua" else null,
                                        onActionClick = if (uiState.publicPlaylists.size > 4) ({ onSelectScope(SearchScope.PLAYLISTS) }) else null,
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
                                                releaseType = "Playlist",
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
                                        title = "Lagu Lainnya",
                                        subtitle = if (uiState.isMaxSearchMode) {
                                            "${uiState.results.size} total lagu · Mode Max Search"
                                        } else {
                                            "${uiState.results.size} lagu tersaring cerdas"
                                        },
                                        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                    )
                                }
                                itemsIndexed(
                                    items = remainingTracks,
                                    key = { _, track -> "sr_all_${track.id}" },
                                    contentType = { _, _ -> "search_track" },
                                ) { _, track ->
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
                                    title = "Lagu",
                                    subtitle = if (uiState.isMaxSearchMode) {
                                        "${uiState.results.size} hasil · Mode Max Search"
                                    } else {
                                        "${uiState.results.size} hasil"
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
                                        title = "Artis tidak ditemukan",
                                        subtitle = "Coba ketik nama artis lengkap untuk \"${uiState.query}\".",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                items(
                                    items = uiState.artists,
                                    key = { "sr_art_${it.id}" },
                                ) { artist ->
                                    ArtistListRow(
                                        artist = artist,
                                        onClick = { onOpenArtist(artist) },
                                    )
                                }
                            }
                        }

                        SearchScope.ALBUMS -> {
                            if (uiState.releases.isEmpty()) {
                                item(key = "albums_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.Album,
                                        title = "Rilisan / album tidak ditemukan",
                                        subtitle = "Belum ada album atau EP yang cocok untuk \"${uiState.query}\".",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "albums_count_header") {
                                    MupaSectionHeader(
                                        title = "Album & EP",
                                        subtitle = "${uiState.releases.size} rilisan dari 4 sumber katalog",
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                items(
                                    items = uiState.releases,
                                    key = { "sr_rel_${it.id}" },
                                ) { release ->
                                    ReleaseListRow(
                                        release = release,
                                        onClick = { onOpenRelease(release) },
                                    )
                                }
                            }
                        }

                        SearchScope.PLAYLISTS -> {
                            if (uiState.publicPlaylists.isEmpty()) {
                                item(key = "playlists_empty") {
                                    MupaEmptyState(
                                        icon = Icons.Rounded.LibraryMusic,
                                        title = "Playlist publik tidak ditemukan",
                                        subtitle = "Coba cari genre seperti phonk, montagem, anime, atau galau.",
                                        modifier = Modifier.padding(top = 16.dp),
                                    )
                                }
                            } else {
                                item(key = "playlists_count_header") {
                                    MupaSectionHeader(
                                        title = "Playlist Publik",
                                        subtitle = "${uiState.publicPlaylists.size} playlist komunitas siap dibuka",
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                                    )
                                }
                                items(
                                    items = uiState.publicPlaylists,
                                    key = { "sr_pl_${it.id}" },
                                ) { pl ->
                                    val asRelease = CatalogRelease(
                                        id = pl.id,
                                        title = pl.title,
                                        artistName = pl.creatorName,
                                        artworkUrl = pl.artworkUrl,
                                        releaseType = "Playlist",
                                        trackCount = pl.trackCount,
                                    )
                                    ReleaseListRow(
                                        release = asRelease,
                                        onClick = { onOpenRelease(asRelease) },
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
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
                            contentDescription = "Hapus kata kunci",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

