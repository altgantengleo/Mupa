@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.xeno.mupa.ui.screens
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackContextSheet
import com.xeno.mupa.core.designsystem.component.MupaTrackRowSkeleton
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.streaming.aggregator.CatalogRelease
import com.xeno.mupa.streaming.aggregator.SearchSmartFilter
import com.xeno.mupa.ui.components.MupaAddToPlaylistSheet
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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
        searchHeader(
            uiState = uiState,
            onQueryChange = onQueryChange,
            onSelectScope = onSelectScope,
            onSelectSmartFilter = onSelectSmartFilter,
            onOpenRegionPicker = onOpenRegionPicker,
            onOpenSongRecognition = onOpenSongRecognition,
            onToggleSource = onToggleSource,
            onSubmitQuery = onSubmitQuery,
            onSwitchSource = onSwitchSource,
            rawUiState = rawUiState,
            liveSuggestions = liveSuggestions,
            showLiveSuggestions = showLiveSuggestions,
            onDismissSuggestions = { suggestionsDismissedForQuery = rawUiState.query.trim() },
        )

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
                    searchDiscovery(
                        uiState = uiState,
                        stripArtistName = stripArtistName,
                        currentPlayingTrackId = currentPlayingTrackId,
                        onSubmitQuery = onSubmitQuery,
                        onRemoveRecent = onRemoveRecent,
                        onRemoveRecentTrack = onRemoveRecentTrack,
                        onClearAllRecent = onClearAllRecent,
                        onPlayTrack = onPlayTrack,
                        onPlayFromSearch = onPlayFromSearch,
                        onOpenArtist = onOpenArtist,
                        onTrackMore = onTrackMore,
                        onPlayNext = onPlayNext,
                        onAddToQueue = onAddToQueue,
                        favoriteArtists = favoriteArtists,
                    )
                }

                uiState.results.isEmpty() && uiState.artists.isEmpty() && uiState.releases.isEmpty() -> {
                    searchEmptyResult(
                        uiState = uiState,
                        onTriggerMaxSearch = onTriggerMaxSearch,
                        onImportLocalFiles = onImportLocalFiles,
                    )
                }

                else -> {
                    searchCorrections(
                        uiState = uiState,
                        onSubmitQuery = onSubmitQuery,
                        liveSuggestions = liveSuggestions,
                        showLiveSuggestions = showLiveSuggestions,
                    )

                    when (uiState.activeScope) {
                        SearchScope.ALL -> {
                            searchAllResults(
                                uiState = uiState,
                                stripArtistName = stripArtistName,
                                currentPlayingTrackId = currentPlayingTrackId,
                                onSelectScope = onSelectScope,
                                onTriggerMaxSearch = onTriggerMaxSearch,
                                onPlayTrack = onPlayTrack,
                                onPlayFromSearch = onPlayFromSearch,
                                onOpenArtist = onOpenArtist,
                                onOpenRelease = onOpenRelease,
                                onTrackMore = onTrackMore,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                                favoriteArtists = favoriteArtists,
                                followedArtistIds = followedArtistIds,
                                onToggleFollowArtist = onToggleFollowArtist,
                            )
                        }

                        SearchScope.SONGS -> {
                            searchSongResults(
                                uiState = uiState,
                                stripArtistName = stripArtistName,
                                currentPlayingTrackId = currentPlayingTrackId,
                                onTriggerMaxSearch = onTriggerMaxSearch,
                                onPlayTrack = onPlayTrack,
                                onPlayFromSearch = onPlayFromSearch,
                                onTrackMore = onTrackMore,
                                onPlayNext = onPlayNext,
                                onAddToQueue = onAddToQueue,
                            )
                        }

                        SearchScope.ARTISTS -> {
                            searchArtistResults(
                                uiState = uiState,
                                onOpenArtist = onOpenArtist,
                            )
                        }

                        SearchScope.ALBUMS -> {
                            searchAlbumResults(
                                uiState = uiState,
                                onOpenRelease = onOpenRelease,
                            )
                        }

                        SearchScope.PLAYLISTS -> {
                            searchPlaylistResults(
                                uiState = uiState,
                                onOpenRelease = onOpenRelease,
                            )
                        }
                    }
                }
            }
        }
}

