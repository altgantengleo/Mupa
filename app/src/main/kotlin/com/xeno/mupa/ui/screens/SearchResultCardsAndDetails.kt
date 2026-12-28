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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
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
internal fun SearchTrackItemRow(
    track: Track,
    index: Int,
    allTracks: List<Track>,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayFromSearch: ((Track) -> Unit)?,
    onMoreClick: (() -> Unit)? = null,
    onSwipePlayNext: (() -> Unit)? = null,
    onSwipeAddToQueue: (() -> Unit)? = null,
    showHairlineDivider: Boolean = true,
) {
    val display = TrackDisplayRules.formatTrack(track, stripArtistName)
    MupaTrackRow(
        title = display.title,
        subtitle = display.subtitle,
        durationText = display.durationText,
        artworkUrl = track.artworkUrl,
        isPlaying = track.id == currentPlayingTrackId,
        onClick = {
            if (track.sourceType == AudioSourceType.STREAMING) {
                if (onPlayFromSearch != null) {
                    onPlayFromSearch(track)
                } else {
                    onPlayTrack(listOf(track), 0)
                }
            } else {
                onPlayTrack(allTracks, index)
            }
        },
        onMoreClick = onMoreClick,
        onSwipePlayNext = onSwipePlayNext,
        onSwipeAddToQueue = onSwipeAddToQueue,
        showHairlineDivider = showHairlineDivider,
    )
}

@Composable
internal fun TopArtistSpotlightCard(
    artist: Artist,
    releasesCount: Int,
    isFollowed: Boolean = false,
    onToggleFollow: () -> Unit = {},
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(mupaAppleTonalFill())
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = artist.artworkUrl,
                contentDescription = artist.name,
                size = 76.dp,
                shape = CircleShape,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = mupaTr(id = "HASIL TERBAIK · ARTIS", en = "TOP RESULT · ARTIST", zh = "最佳结果 · 艺人"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (releasesCount > 0) {
                        mupaTr(
                            id = "Artis · $releasesCount rilisan · Ketuk untuk profil",
                            en = "Artist · $releasesCount releases · Tap for profile",
                            zh = "艺人 · $releasesCount 张发行 · 点击查看主页",
                        )
                    } else {
                        mupaTr(
                            id = "Artis · Ketuk untuk lagu & rilisan",
                            en = "Artist · Tap for songs & releases",
                            zh = "艺人 · 点击查看歌曲与发行",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MupaGlassIconButton(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = mupaTr(
                    id = "Putar ${artist.name}",
                    en = "Play ${artist.name}",
                    zh = "播放 ${artist.name}",
                ),
                onClick = onPlay,
                size = 46.dp,
                iconSize = 24.dp,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MupaAppleTonalPill(
                label = if (isFollowed) {
                    mupaTr(id = "Diikuti", en = "Following", zh = "已关注")
                } else {
                    mupaTr(id = "Ikuti", en = "Follow", zh = "关注")
                },
                selected = isFollowed,
                leadingIcon = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.FavoriteBorder,
                onClick = onToggleFollow,
            )
        }
    }
}

@Composable
internal fun TopTrackSpotlightCard(
    track: Track,
    stripArtistName: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(mupaAppleTonalFill())
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                ),
            )
            .clickable(onClick = onPlay)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = track.artworkUrl,
            contentDescription = disp.title,
            size = 76.dp,
            shape = RoundedCornerShape(12.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = if (isPlaying) {
                    mupaTr(id = "SEDANG DIPUTAR · HASIL TERBAIK", en = "NOW PLAYING · TOP RESULT", zh = "正在播放 · 最佳结果")
                } else {
                    mupaTr(id = "HASIL TERBAIK · LAGU", en = "TOP RESULT · SONG", zh = "最佳结果 · 歌曲")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = disp.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(disp.subtitle)
                if (!disp.durationText.isNullOrBlank()) {
                    append(" · ")
                    append(disp.durationText)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = mupaTr(
                    id = "Opsi ${disp.title}",
                    en = "Options for ${disp.title}",
                    zh = "${disp.title} 的选项",
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MupaGlassIconButton(
            icon = Icons.Rounded.PlayArrow,
            contentDescription = mupaTr(
                id = "Putar ${disp.title}",
                en = "Play ${disp.title}",
                zh = "播放 ${disp.title}",
            ),
            onClick = onPlay,
            size = 46.dp,
            iconSize = 24.dp,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun ModeMaxSearchFooterCard(
    resultCount: Int,
    isMaxModeActive: Boolean,
    isLoadingMax: Boolean,
    onTriggerMaxSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(
                if (isMaxModeActive) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)
                } else {
                    mupaAppleTonalFill()
                },
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.TravelExplore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMaxModeActive) {
                        mupaTr(id = "Mode Max Search Aktif", en = "Max Search Mode Active", zh = "最大搜索模式已开启")
                    } else {
                        mupaTr(id = "Belum menemukan lagumu?", en = "Can't find your song?", zh = "没找到想听的歌？")
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = when {
                        isLoadingMax -> mupaTr(
                            id = "Menyisir hingga 120 hasil lintas Deezer, iTunes, YouTube Music & Audius...",
                            en = "Scanning up to 120 results across Deezer, iTunes, YouTube Music & Audius...",
                            zh = "正在 Deezer、iTunes、YouTube Music 和 Audius 中扫描最多 120 条结果...",
                        )
                        isMaxModeActive -> mupaTr(
                            id = "Menampilkan $resultCount hasil terdalam (maks. 120 lagu lintas semua katalog).",
                            en = "Showing $resultCount deep results (up to 120 songs across all catalogs).",
                            zh = "已显示 $resultCount 条深度结果（跨曲库最多 120 首）。",
                        )
                        else -> mupaTr(
                            id = "Aktifkan Mode Max Search untuk menggali hingga 120 lagu lintas semua katalog.",
                            en = "Enable Max Search Mode to explore up to 120 songs across all catalogs.",
                            zh = "开启最大搜索模式，跨曲库挖掘最多 120 首歌曲。",
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!isMaxModeActive || isLoadingMax) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Pill)
                    .background(
                        if (isLoadingMax) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                    )
                    .clickable(enabled = !isLoadingMax, onClick = onTriggerMaxSearch)
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (isLoadingMax) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = mupaTr(
                            id = "Menyisir hingga 120 hasil...",
                            en = "Scanning up to 120 results...",
                            zh = "正在扫描最多 120 条结果...",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = mupaTr(
                            id = "Mode Max Search (Hingga 120)",
                            en = "Max Search Mode (Up to 120)",
                            zh = "最大搜索模式（最多 120 首）",
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ReleaseCardCompact(
    release: CatalogRelease,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = release.artworkUrl,
            contentDescription = release.title,
            size = 152.dp,
            shape = MupaAppleCleanTokens.ShelfArtworkShape,
        )
        Column(
            modifier = Modifier.padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = release.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(release.releaseType)
                if (!release.releaseYear.isNullOrBlank()) {
                    append(" · ")
                    append(release.releaseYear)
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun ArtistAvatarTile(
    artist: Artist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(90.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = artist.artworkUrl,
            contentDescription = artist.name,
            size = 76.dp,
            shape = CircleShape,
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun ArtistListRow(
    artist: Artist,
    onClick: () -> Unit,
    showHairlineDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 9.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = artist.artworkUrl,
                contentDescription = artist.name,
                size = 54.dp,
                shape = CircleShape,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist.genre?.takeIf { it.isNotBlank() }?.let {
                        mupaTr(id = "Artis · $it", en = "Artist · $it", zh = "艺人 · $it")
                    } ?: mupaTr(id = "Artis", en = "Artist", zh = "艺人"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        if (showHairlineDivider) {
            MupaHairlineDivider(startIndent = 70.dp)
        }
    }
}

@Composable
internal fun ReleaseListRow(
    release: CatalogRelease,
    onClick: () -> Unit,
    showHairlineDivider: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 9.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MupaArtworkBox(
                artworkUrl = release.artworkUrl,
                contentDescription = release.title,
                size = 56.dp,
                shape = RoundedCornerShape(12.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    append(release.artistName)
                    append(" · ")
                    append(release.releaseType)
                    if (!release.releaseYear.isNullOrBlank()) {
                        append(" · ")
                        append(release.releaseYear)
                    }
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
        if (showHairlineDivider) {
            MupaHairlineDivider(startIndent = 72.dp)
        }
    }
}

@Composable
internal fun SearchArtistDetailView(
    artist: Artist,
    topTracks: List<Track>,
    releases: List<CatalogRelease>,
    relatedArtists: List<Artist>,
    isLoading: Boolean,
    isFollowed: Boolean,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenRelease: (CatalogRelease) -> Unit,
    onOpenRelatedArtist: (Artist) -> Unit,
    onDownloadAll: () -> Unit = {},
    onPlayTrack: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
) {
    val context = LocalContext.current
    val bgColor = MaterialTheme.colorScheme.background
    var showAllTracks by remember(artist.id) { mutableStateOf(false) }
    var releaseFilter by remember(artist.id) { mutableStateOf(0) } // 0=Semua, 1=Album, 2=Single/EP

    val filteredReleases = remember(releases, releaseFilter) {
        when (releaseFilter) {
            1 -> releases.filter { it.releaseType.contains("album", ignoreCase = true) }
            2 -> releases.filterNot { it.releaseType.contains("album", ignoreCase = true) }
            else -> releases
        }
    }
    val visibleTracks = if (showAllTracks) topTracks else topTracks.take(5)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 0.dp,
            end = 0.dp,
            top = 0.dp,
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Full-Bleed Editorial Artist Hero Banner
        item(key = "artist_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp + contentPadding.calculateTopPadding()),
            ) {
                if (!artist.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(artist.artworkUrl)
                            .size(640)
                            .crossfade(220)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), bgColor),
                                ),
                            ),
                    )
                }

                // Scrim gradasi Editorial menuju latar gelap
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Black.copy(alpha = 0.52f),
                                0.38f to bgColor.copy(alpha = 0.45f),
                                0.78f to bgColor.copy(alpha = 0.92f),
                                1.0f to bgColor,
                            ),
                        ),
                )

                // Tombol kembali kaca mengambang di kiri atas
                MupaGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali ke pencarian", en = "Back to search", zh = "返回搜索"),
                    onClick = onBack,
                    size = 42.dp,
                    iconSize = 20.dp,
                    onDarkOverlay = true,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 14.dp, top = contentPadding.calculateTopPadding() + 6.dp),
                )

                // Identitas Artis & Tombol Aksi di bawah banner
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = artist.artworkUrl,
                            contentDescription = artist.name,
                            size = 76.dp,
                            shape = CircleShape,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = mupaTr(id = "KATALOG RESMI", en = "OFFICIAL CATALOG", zh = "官方曲库"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MupaPalette.LogoCream,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (isLoading) {
                                    mupaTr(
                                        id = "Memuat diskografi resmi...",
                                        en = "Loading official discography...",
                                        zh = "正在加载官方作品集...",
                                    )
                                } else {
                                    mupaTr(
                                        id = "${topTracks.size} lagu populer · ${releases.size} rilisan",
                                        en = "${topTracks.size} popular songs · ${releases.size} releases",
                                        zh = "${topTracks.size} 首热门歌曲 · ${releases.size} 张发行",
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MupaPalette.LogoCream.copy(alpha = 0.75f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (topTracks.isNotEmpty()) {
                            MupaPrimaryButton(
                                text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                                icon = Icons.Rounded.PlayArrow,
                                onClick = { onPlayTrack(topTracks, 0) },
                                modifier = Modifier.weight(1f),
                            )
                            MupaSecondaryButton(
                                text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                                icon = Icons.Rounded.Shuffle,
                                onClick = { onPlayShuffled(topTracks) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        MupaAppleTonalPill(
                            label = if (isFollowed) {
                                mupaTr(id = "Diikuti", en = "Following", zh = "已关注")
                            } else {
                                mupaTr(id = "Ikuti", en = "Follow", zh = "关注")
                            },
                            selected = isFollowed,
                            leadingIcon = if (isFollowed) Icons.Rounded.Check else Icons.Rounded.FavoriteBorder,
                            onClick = onToggleFollow,
                        )
                        if (topTracks.isNotEmpty()) {
                            MupaGlassIconButton(
                                icon = Icons.Rounded.DownloadForOffline,
                                contentDescription = mupaTr(
                                    id = "Unduh semua lagu ${artist.name}",
                                    en = "Download all ${artist.name} songs",
                                    zh = "下载 ${artist.name} 的全部歌曲",
                                ),
                                onClick = onDownloadAll,
                                size = 40.dp,
                                iconSize = 20.dp,
                                onDarkOverlay = true,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // Lagu Populer (5 teratas + tombol Lihat Semua)
        item(key = "artist_songs_header") {
            MupaSectionHeader(
                title = mupaTr(id = "Lagu Populer", en = "Popular Songs", zh = "热门歌曲"),
                subtitle = if (isLoading && topTracks.isEmpty()) {
                    mupaTr(id = "Memuat lagu...", en = "Loading songs...", zh = "正在加载歌曲...")
                } else {
                    mupaTr(
                        id = "${topTracks.size} lagu resmi",
                        en = "${topTracks.size} official songs",
                        zh = "${topTracks.size} 首官方歌曲",
                    )
                },
                actionText = if (topTracks.size > 5) {
                    if (showAllTracks) {
                        mupaTr(id = "Ringkas", en = "Show less", zh = "收起")
                    } else {
                        mupaTr(id = "Lihat semua", en = "See all", zh = "查看全部")
                    }
                } else {
                    null
                },
                onActionClick = if (topTracks.size > 5) {
                    { showAllTracks = !showAllTracks }
                } else {
                    null
                },
                modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal),
            )
        }

        if (isLoading && topTracks.isEmpty()) {
            items(5) {
                Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    MupaTrackRowSkeleton()
                }
            }
        } else if (topTracks.isEmpty()) {
            item(key = "artist_songs_empty") {
                Box(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    MupaEmptyState(
                        icon = Icons.Rounded.Search,
                        title = mupaTr(id = "Belum ada lagu dimuat", en = "No songs loaded yet", zh = "暂无已加载歌曲"),
                        subtitle = mupaTr(
                            id = "Coba kembali dan ketuk ulang artis ini.",
                            en = "Go back and tap this artist again.",
                            zh = "请返回并重新点击该艺人。",
                        ),
                    )
                }
            }
        } else {
            itemsIndexed(
                items = visibleTracks,
                key = { _, track -> "art_trk_${track.id}" },
            ) { idx, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                Column(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    MupaRankedTrackRow(
                        rank = idx + 1,
                        title = display.title,
                        subtitle = display.subtitle,
                        artworkUrl = track.artworkUrl,
                        trailingMeta = display.durationText,
                        isPlaying = track.id == currentPlayingTrackId,
                        onClick = { onPlayTrack(topTracks, idx) },
                        onMoreClick = { onTrackMore(track) },
                    )
                    if (idx < visibleTracks.lastIndex) {
                        MupaHairlineDivider(startIndent = 86.dp)
                    }
                }
            }
        }

        // Diskografi dengan filter Semua · Album · Single & EP
        if (releases.isNotEmpty()) {
            item(key = "artist_releases_header") {
                Column(
                    modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaSectionHeader(
                        title = mupaTr(id = "Diskografi", en = "Discography", zh = "音乐作品"),
                        subtitle = mupaTr(
                            id = "${releases.size} album, EP & single resmi",
                            en = "${releases.size} official albums, EPs & singles",
                            zh = "${releases.size} 张官方专辑、EP 与单曲",
                        ),
                        showChevron = true,
                    )
                    MupaChipRow {
                        listOf(
                            mupaTr(id = "Semua", en = "All", zh = "全部"),
                            mupaTr(id = "Album", en = "Albums", zh = "专辑"),
                            mupaTr(id = "Single & EP", en = "Singles & EPs", zh = "单曲与 EP"),
                        ).forEachIndexed { idx, label ->
                            MupaAppleTonalPill(
                                label = label,
                                selected = releaseFilter == idx,
                                onClick = { releaseFilter = idx },
                            )
                        }
                    }
                }
            }
            item(key = "artist_releases_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = filteredReleases.ifEmpty { releases },
                        key = { "art_rel_${it.id}" },
                    ) { rel ->
                        ReleaseCardCompact(
                            release = rel,
                            onClick = { onOpenRelease(rel) },
                        )
                    }
                }
            }
        }

        if (relatedArtists.isNotEmpty()) {
            item(key = "artist_related_header") {
                MupaSectionHeader(
                    title = mupaTr(id = "Artis Serupa", en = "Similar Artists", zh = "相似艺人"),
                    subtitle = mupaTr(
                        id = "Penggemar ${artist.name} juga mendengarkan",
                        en = "Fans of ${artist.name} also listen to",
                        zh = "${artist.name} 的听众也在听",
                    ),
                    showChevron = true,
                    modifier = Modifier
                        .padding(horizontal = MupaSpacing.ScreenHorizontal)
                        .padding(top = 8.dp),
                )
            }
            item(key = "artist_related_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = relatedArtists,
                        key = { "rel_art_${it.id}" },
                    ) { relArtist ->
                        ArtistAvatarTile(
                            artist = relArtist,
                            onClick = { onOpenRelatedArtist(relArtist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchReleaseDetailView(
    release: CatalogRelease,
    tracks: List<Track>,
    isLoading: Boolean,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {},
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onDownloadAll: () -> Unit = {},
    onPlayAll: (List<Track>, Int) -> Unit,
    onPlayShuffled: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit = {},
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "rel_detail_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MupaGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali", en = "Back", zh = "返回"),
                    onClick = onBack,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Text(
                    text = release.releaseType,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MupaKineticSavePillButton(
                    isSaved = isSaved,
                    onToggle = onToggleSave,
                    savedLabel = mupaTr(id = "Tersimpan", en = "Saved", zh = "已保存"),
                    unsavedLabel = mupaTr(id = "Simpan", en = "Save", zh = "保存"),
                )
            }
        }

        item(key = "rel_detail_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaAppleCleanTokens.TonalCardShape)
                    .background(mupaAppleTonalFill())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = release.artworkUrl,
                        contentDescription = release.title,
                        size = 96.dp,
                        shape = MupaAppleCleanTokens.ShelfArtworkShape,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = release.artistName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val count = tracks.size.takeIf { it > 0 } ?: release.trackCount
                        val countLabel = if (count > 0) {
                            mupaTr(id = "$count lagu", en = "$count songs", zh = "$count 首歌曲")
                        } else {
                            null
                        }
                        val meta = buildString {
                            append(release.releaseType)
                            if (!release.releaseYear.isNullOrBlank()) {
                                append(" · ")
                                append(release.releaseYear)
                            }
                            if (countLabel != null) {
                                append(" · ")
                                append(countLabel)
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (tracks.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaPrimaryButton(
                            text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                            icon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayAll(tracks, 0) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaSecondaryButton(
                            text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                            icon = Icons.Rounded.Shuffle,
                            onClick = { onPlayShuffled(tracks) },
                            modifier = Modifier.weight(1f),
                        )
                        MupaGlassIconButton(
                            icon = Icons.Rounded.DownloadForOffline,
                            contentDescription = mupaTr(
                                id = "Unduh semua lagu album",
                                en = "Download all album songs",
                                zh = "下载专辑全部歌曲",
                            ),
                            onClick = onDownloadAll,
                            size = 44.dp,
                            iconSize = 22.dp,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (isLoading && tracks.isEmpty()) {
            items(5) { MupaTrackRowSkeleton() }
        } else if (tracks.isEmpty()) {
            item(key = "rel_tracks_empty") {
                MupaEmptyState(
                    icon = Icons.Rounded.Album,
                    title = mupaTr(id = "Daftar lagu belum tersedia", en = "Tracklist unavailable", zh = "曲目列表暂不可用"),
                    subtitle = mupaTr(
                        id = "Rilisan ini belum mengembalikan daftar lagu.",
                        en = "This release didn't return a tracklist.",
                        zh = "该发行暂未返回曲目列表。",
                    ),
                )
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { idx, track -> "rel_trk_${idx}_${track.id}" },
            ) { idx, track ->
                val display = TrackDisplayRules.formatTrack(track, stripArtistName)
                MupaTrackRow(
                    title = "${idx + 1}. ${display.title}",
                    subtitle = display.subtitle,
                    durationText = display.durationText,
                    artworkUrl = track.artworkUrl ?: release.artworkUrl,
                    isPlaying = track.id == currentPlayingTrackId,
                    onClick = { onPlayAll(tracks, idx) },
                    onMoreClick = { onTrackMore(track) },
                    showHairlineDivider = idx < tracks.lastIndex,
                )
            }
        }
    }
}

