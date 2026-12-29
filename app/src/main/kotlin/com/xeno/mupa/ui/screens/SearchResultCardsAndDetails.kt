package com.xeno.mupa.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.Download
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
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaRealGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaRealGlassPill
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaBackdropSource
import com.xeno.mupa.core.designsystem.component.mupaInteractiveLiquidTouch
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.component.rememberMupaBackdropState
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
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaAppLanguage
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
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToLong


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
    cardWidth: Dp = 152.dp,
) {
    Column(
        modifier = Modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(14.dp))
            .mupaInteractiveLiquidTouch()
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaArtworkBox(
            artworkUrl = release.artworkUrl,
            contentDescription = release.title,
            size = cardWidth,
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
            .mupaInteractiveLiquidTouch()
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

private fun formatCompactDecimal(value: Double, useComma: Boolean): String {
    val rounded = (value * 10.0).toInt() / 10.0
    val isWhole = rounded == rounded.toInt().toDouble()
    val raw = if (isWhole) {
        rounded.toInt().toString()
    } else {
        String.format(java.util.Locale.US, "%.1f", rounded)
    }
    return if (useComma) raw.replace('.', ',') else raw
}

@Composable
private fun formatCompactAudience(fanCount: Int): String = when {
    fanCount >= 1_000_000 -> {
        val m = fanCount / 1_000_000.0
        val wan = fanCount / 10_000.0
        mupaTr(
            id = "${formatCompactDecimal(m, useComma = true)} jt penggemar",
            en = "${formatCompactDecimal(m, useComma = false)}M fans",
            zh = "${formatCompactDecimal(wan, useComma = false)}万 粉丝",
        )
    }
    fanCount >= 10_000 -> {
        val k = fanCount / 1_000.0
        val wan = fanCount / 10_000.0
        mupaTr(
            id = "${formatCompactDecimal(k, useComma = true)} rb penggemar",
            en = "${formatCompactDecimal(k, useComma = false)}K fans",
            zh = "${formatCompactDecimal(wan, useComma = false)}万 粉丝",
        )
    }
    fanCount >= 1_000 -> {
        val k = fanCount / 1_000.0
        mupaTr(
            id = "${formatCompactDecimal(k, useComma = true)} rb penggemar",
            en = "${formatCompactDecimal(k, useComma = false)}K fans",
            zh = "$fanCount 粉丝",
        )
    }
    else -> mupaTr(
        id = "$fanCount penggemar",
        en = "$fanCount fans",
        zh = "$fanCount 粉丝",
    )
}

private enum class ArtistMetricKind {
    MONTHLY_LISTENERS,
    SUBSCRIBERS,
    FANS,
}

private val ARTIST_METRIC_NUMBER_REGEX = Regex(
    """(\d{1,3}(?:,\d{3})+|\d+(?:[.,]\d+)?)\s*(miliar|jt|rb|B|M|K|亿|万)?(?=\s|$|[^\p{L}])""",
    RegexOption.IGNORE_CASE,
)

private fun formatTrimmedMetricDecimal(value: Double, maxDecimals: Int, useComma: Boolean): String {
    val factor = 10.0.pow(maxDecimals)
    val rounded = round(value * factor) / factor
    val raw = if (rounded == rounded.toLong().toDouble()) {
        rounded.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.${maxDecimals}f", rounded)
            .trimEnd('0')
            .trimEnd('.')
    }
    return if (useComma) raw.replace('.', ',') else raw
}

private fun parseArtistMetricNumber(raw: String): Double? {
    val match = ARTIST_METRIC_NUMBER_REGEX.find(raw) ?: return null
    val numToken = match.groupValues[1]
    val suffix = match.groupValues[2].trim()
    val base = if (suffix.isEmpty() && Regex("""^\d{1,3}(?:,\d{3})+$""").matches(numToken)) {
        numToken.replace(",", "").toDoubleOrNull()
    } else {
        numToken.replace(',', '.').toDoubleOrNull()
    } ?: return null
    val multiplier = when (suffix.lowercase(java.util.Locale.US)) {
        "b", "miliar" -> 1_000_000_000.0
        "m", "jt" -> 1_000_000.0
        "k", "rb" -> 1_000.0
        "亿" -> 100_000_000.0
        "万" -> 10_000.0
        else -> 1.0
    }
    return base * multiplier
}

internal fun localizeArtistMetricText(raw: String, lang: MupaAppLanguage): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val lower = trimmed.lowercase(java.util.Locale.US)
    val kind = when {
        lower.contains("monthly") ||
            lower.contains("listener") ||
            lower.contains("pendengar") ||
            trimmed.contains("听众") -> ArtistMetricKind.MONTHLY_LISTENERS
        lower.contains("subscriber") ||
            lower.contains("pelanggan") ||
            trimmed.contains("订阅") -> ArtistMetricKind.SUBSCRIBERS
        lower.contains("fan") ||
            lower.contains("penggemar") ||
            trimmed.contains("粉丝") -> ArtistMetricKind.FANS
        else -> return trimmed
    }
    val numeric = parseArtistMetricNumber(trimmed) ?: return trimmed
    val formattedCount = when (lang) {
        MupaAppLanguage.ID -> when {
            numeric >= 1_000_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000_000.0, 1, useComma = true)} miliar"
            numeric >= 1_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000.0, 1, useComma = true)} jt"
            numeric >= 1_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000.0, 1, useComma = true)} rb"
            else -> numeric.roundToLong().toString()
        }
        MupaAppLanguage.EN -> when {
            numeric >= 1_000_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000_000.0, 1, useComma = false)}B"
            numeric >= 1_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000_000.0, 1, useComma = false)}M"
            numeric >= 1_000.0 -> "${formatTrimmedMetricDecimal(numeric / 1_000.0, 1, useComma = false)}K"
            else -> numeric.roundToLong().toString()
        }
        MupaAppLanguage.ZH_CN -> when {
            numeric >= 100_000_000.0 -> "${formatTrimmedMetricDecimal(numeric / 100_000_000.0, 2, useComma = false)}亿"
            numeric >= 10_000.0 -> "${formatTrimmedMetricDecimal(numeric / 10_000.0, 2, useComma = false)}万"
            else -> numeric.roundToLong().toString()
        }
    }
    val unitLabel = when (kind) {
        ArtistMetricKind.MONTHLY_LISTENERS -> when (lang) {
            MupaAppLanguage.ID -> "pendengar bulanan"
            MupaAppLanguage.EN -> "monthly listeners"
            MupaAppLanguage.ZH_CN -> "月听众"
        }
        ArtistMetricKind.SUBSCRIBERS -> when (lang) {
            MupaAppLanguage.ID -> "subscriber"
            MupaAppLanguage.EN -> "subscribers"
            MupaAppLanguage.ZH_CN -> "订阅者"
        }
        ArtistMetricKind.FANS -> when (lang) {
            MupaAppLanguage.ID -> "penggemar"
            MupaAppLanguage.EN -> "fans"
            MupaAppLanguage.ZH_CN -> "粉丝"
        }
    }
    return "$formattedCount $unitLabel"
}

@Composable
private fun buildArtistAudienceSummary(
    monthlyListeners: String?,
    subscribers: String?,
    deezerFanCount: Int,
): String? {
    val lang = LocalMupaLanguage.current
    val localizedMonthly = monthlyListeners?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedSubscribers = subscribers?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedFans = if (deezerFanCount > 0) formatCompactAudience(deezerFanCount) else null
    val parts = buildList {
        if (localizedMonthly != null) add(localizedMonthly)
        if (localizedSubscribers != null) add(localizedSubscribers)
        if (size < 2 && localizedFans != null) add(localizedFans)
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun ArtistStickySoftGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOled = LocalMupaAppearance.current.isOledMode
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val baseFill = if (isOled) {
        Color(0xFF0C0E14).copy(alpha = if (pressed) 0.90f else 0.78f)
    } else {
        Color(0xFF141824).copy(alpha = if (pressed) 0.84f else 0.68f)
    }
    val highlightAlpha = if (isOled) 0.12f else 0.16f
    Box(
        modifier = modifier
            .size(44.dp)
            .mupaTactilePress(interaction, pressedScale = 0.92f)
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.32f),
                spotColor = Color.Black.copy(alpha = 0.44f),
            )
            .clip(CircleShape)
            .background(baseFill)
            .drawWithContent {
                drawContent()
                val strokePx = 0.5.dp.toPx()
                drawCircle(
                    brush = Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = highlightAlpha),
                        0.45f to Color.Transparent,
                        1.0f to Color.Transparent,
                    ),
                    radius = (size.minDimension / 2f) - (strokePx / 2f),
                    style = Stroke(width = strokePx),
                )
            }
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp),
        )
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
    monthlyListeners: String? = null,
    subscribers: String? = null,
    deezerFanCount: Int = 0,
    biography: String? = null,
    bannerUrl: String? = null,
) {
    val context = LocalContext.current
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isHardwareAccel = LocalView.current.isHardwareAccelerated
    val bgColor = MaterialTheme.colorScheme.background
    val topPadding = contentPadding.calculateTopPadding()
    val artistHeroBackdrop = rememberMupaBackdropState()
    val artistBackdropActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        isHardwareAccel &&
        appearance.shouldUseBlurEffect &&
        appearance.glassStyle != GlassStyle.SOLID &&
        !isThermalSaver

    var showAllTracks by remember(artist.id) { mutableStateOf(false) }
    var releaseFilter by remember(artist.id) { mutableStateOf(0) } // 0=Semua, 1=Album, 2=Single/EP
    var bioExpanded by remember(artist.id) { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val artistScope = rememberCoroutineScope()
    val followBounceScale = remember { Animatable(1f) }

    val filteredReleases = remember(releases, releaseFilter) {
        when (releaseFilter) {
            1 -> releases.filter { it.releaseType.contains("album", ignoreCase = true) }
            2 -> releases.filterNot { it.releaseType.contains("album", ignoreCase = true) }
            else -> releases
        }
    }
    val lang = LocalMupaLanguage.current
    val localizedMonthly = monthlyListeners?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedSubscribers = subscribers?.trim()?.takeIf { it.isNotEmpty() }?.let {
        localizeArtistMetricText(it, lang)
    }
    val localizedDeezerFans = if (deezerFanCount > 0) formatCompactAudience(deezerFanCount) else null
    val visibleTracks = if (showAllTracks) topTracks else topTracks.take(5)
    val audienceSummary = buildArtistAudienceSummary(
        monthlyListeners = monthlyListeners,
        subscribers = subscribers,
        deezerFanCount = deezerFanCount,
    )
    val cleanBiography = biography?.trim()?.takeIf { it.isNotEmpty() }
    val showAboutSection = cleanBiography != null || audienceSummary != null
    val heroArtworkUrl = bannerUrl?.trim()?.takeIf { it.isNotEmpty() } ?: artist.artworkUrl

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 0.dp,
                end = 0.dp,
                top = 0.dp,
                bottom = contentPadding.calculateBottomPadding(),
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        // 1. Flagship Full-Bleed Immersive Artist Hero Banner (365dp + topPadding) dengan Real Backdrop Glass lokal
        item(key = "artist_detail_hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(365.dp + topPadding)
                    .clipToBounds(),
            ) {
                // Background capture layer — HANYA foto banner + scrim sinematik (0 siklus self-capture!)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .mupaBackdropSource(state = artistHeroBackdrop, active = artistBackdropActive),
                ) {
                    val bannerParallaxMod = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val scrollPx = if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat()
                            } else {
                                size.height
                            }
                            val h = size.height.coerceAtLeast(1f)
                            val scrollProgress = (scrollPx / h).coerceIn(0f, 1.2f)
                            val overscroll = (-scrollPx / h).coerceIn(0f, 0.25f)
                            translationY = scrollPx * 0.42f
                            val zoom = 1f + scrollProgress * 0.09f + overscroll * 0.18f
                            scaleX = zoom
                            scaleY = zoom
                        }
                    if (!heroArtworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(heroArtworkUrl)
                                .size(1080)
                                .crossfade(240)
                                .build(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = bannerParallaxMod,
                        )
                    } else {
                        Box(
                            modifier = bannerParallaxMod
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                                            MaterialTheme.colorScheme.surfaceContainerHigh,
                                            bgColor,
                                        ),
                                    ),
                                ),
                        )
                    }

                    // Scrim editorial sinematik: biarkan atas & tengah foto tetap cerah bernapas, gelap halus di bawah
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Black.copy(alpha = 0.42f),
                                    0.18f to Color.Black.copy(alpha = 0.08f),
                                    0.46f to Color.Black.copy(alpha = 0.16f),
                                    0.72f to bgColor.copy(alpha = 0.72f),
                                    0.90f to bgColor.copy(alpha = 0.94f),
                                    1.00f to bgColor,
                                ),
                            ),
                    )
                }

                // Overlay layer SIBLING di luar mupaBackdropSource -> AGSL Liquid / Crystal / Solid nyata!
                CompositionLocalProvider(LocalMupaBackdropState provides artistHeroBackdrop) {
                    // Identitas Flagship + Live Audience Stats + Baris Aksi Kaca Nyata di bawah banner
                    // Meluruh halus (fade-lift) saat digulir SEBELUM menyentuh status bar & sticky top bar
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .graphicsLayer {
                                val scrollPx = if (listState.firstVisibleItemIndex == 0) {
                                    listState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
                                } else {
                                    1000f
                                }
                                val fadeRange = (size.height * 0.68f).coerceAtLeast(120f)
                                val progress = (scrollPx / fadeRange).coerceIn(0f, 1f)
                                alpha = (1f - progress * 1.25f).coerceIn(0f, 1f)
                                val scale = 1f - progress * 0.055f
                                scaleX = scale
                                scaleY = scale
                                translationY = -scrollPx * 0.16f
                            }
                            .padding(horizontal = MupaSpacing.ScreenHorizontal, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier.shadow(
                                    elevation = 10.dp,
                                    shape = CircleShape,
                                    clip = false,
                                ),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 64.dp,
                                    shape = CircleShape,
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = mupaTr(id = "KATALOG RESMI", en = "OFFICIAL CATALOG", zh = "官方曲库"),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.0.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontSize = 34.sp,
                                        lineHeight = 38.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.8).sp,
                                    ),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val statsText = when {
                                    audienceSummary != null -> audienceSummary
                                    isLoading -> mupaTr(
                                        id = "Memuat profil & statistik...",
                                        en = "Loading profile & stats...",
                                        zh = "正在加载艺人资料与数据...",
                                    )
                                    else -> mupaTr(
                                        id = "${topTracks.size} lagu populer · ${releases.size} rilisan",
                                        en = "${topTracks.size} popular songs · ${releases.size} releases",
                                        zh = "${topTracks.size} 首热门歌曲 · ${releases.size} 张发行",
                                    )
                                }
                                Text(
                                    text = statsText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                    ),
                                    color = Color.White.copy(alpha = 0.86f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Baris Aksi Smoked Liquid Glass ultra-rapi & jewel-like ala Apple Music / Mochy
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (topTracks.isNotEmpty()) {
                                MupaRealGlassPill(
                                    minHeight = 46.dp,
                                    horizontalPadding = 22.dp,
                                    smokedTintAlpha = 0.52f,
                                    accentGlowColor = MaterialTheme.colorScheme.primary,
                                    onClick = { onPlayTrack(topTracks, 0) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp),
                                    )
                                    Text(
                                        text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                        ),
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                }
                                MupaRealGlassIconButton(
                                    icon = Icons.Rounded.Shuffle,
                                    contentDescription = mupaTr(
                                        id = "Acak lagu artis",
                                        en = "Shuffle artist songs",
                                        zh = "随机播放艺人歌曲",
                                    ),
                                    onClick = { onPlayShuffled(topTracks) },
                                    size = 46.dp,
                                    iconSize = 20.dp,
                                    smokedTintAlpha = 0.46f,
                                    tint = Color.White,
                                )
                            }
                            MupaRealGlassIconButton(
                                icon = if (isFollowed) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (isFollowed) {
                                    mupaTr(
                                        id = "Mengikuti ${artist.name}",
                                        en = "Following ${artist.name}",
                                        zh = "已关注 ${artist.name}",
                                    )
                                } else {
                                    mupaTr(
                                        id = "Ikuti ${artist.name}",
                                        en = "Follow ${artist.name}",
                                        zh = "关注 ${artist.name}",
                                    )
                                },
                                onClick = {
                                    onToggleFollow()
                                    artistScope.launch {
                                        followBounceScale.snapTo(1.18f)
                                        followBounceScale.animateTo(
                                            targetValue = 1f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                },
                                size = 46.dp,
                                iconSize = 20.dp,
                                smokedTintAlpha = 0.46f,
                                accentGlowColor = if (isFollowed) MaterialTheme.colorScheme.primary else null,
                                tint = if (isFollowed) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = followBounceScale.value
                                    scaleY = followBounceScale.value
                                },
                            )
                        }
                    }
                }
            }
        }

        // 2. Seksi Lagu Populer (Top Songs) dengan peringkat editorial tabular-nums & hairline 0.5dp
        item(key = "artist_songs_header") {
            MupaAppleSectionHeader(
                title = mupaTr(id = "Lagu Populer", en = "Top Songs", zh = "热门歌曲"),
                subtitle = if (isLoading && topTracks.isEmpty()) {
                    mupaTr(id = "Memuat lagu...", en = "Loading songs...", zh = "正在加载歌曲...")
                } else {
                    mupaTr(
                        id = "${topTracks.size} lagu resmi",
                        en = "${topTracks.size} official songs",
                        zh = "${topTracks.size} 首官方歌曲",
                    )
                },
                showChevron = topTracks.size > 5,
                actionText = if (topTracks.size > 5) {
                    if (showAllTracks) {
                        mupaTr(id = "Tampilkan lebih sedikit", en = "Show less", zh = "收起")
                    } else {
                        mupaTr(id = "Lihat semua", en = "See all", zh = "查看全部")
                    }
                } else {
                    null
                },
                onClick = if (topTracks.size > 5) {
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
                val rank = idx + 1
                Column(modifier = Modifier.padding(horizontal = MupaSpacing.ScreenHorizontal)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPlayTrack(topTracks, idx) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "$rank",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                fontSize = if (rank <= 3) 15.sp else 14.sp,
                            ),
                            color = if (rank <= 3) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(22.dp),
                        )
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = display.title,
                            size = 46.dp,
                            shape = MupaAppleCleanTokens.RowArtworkShape,
                            iconSize = 18.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = display.title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (track.id == currentPlayingTrackId) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = display.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val durText = display.durationText
                        if (!durText.isNullOrBlank()) {
                            Text(
                                text = durText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                                maxLines = 1,
                            )
                        }
                        IconButton(
                            onClick = { onTrackMore(track) },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = mupaTr(
                                    id = "Opsi ${display.title}",
                                    en = "Options for ${display.title}",
                                    zh = "${display.title} 的选项",
                                ),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (idx < visibleTracks.lastIndex) {
                        MupaHairlineDivider(startIndent = 88.dp)
                    }
                }
            }
        }

        // 3. Seksi Diskografi (Album, EP & Single) dengan kartu besar 160dp borderless
        if (releases.isNotEmpty()) {
            item(key = "artist_releases_header") {
                Column(
                    modifier = Modifier
                        .padding(horizontal = MupaSpacing.ScreenHorizontal)
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaAppleSectionHeader(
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
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        items = filteredReleases.ifEmpty { releases },
                        key = { "art_rel_${it.id}" },
                    ) { rel ->
                        ReleaseCardCompact(
                            release = rel,
                            cardWidth = 160.dp,
                            onClick = { onOpenRelease(rel) },
                        )
                    }
                }
            }
        }

        // 4. Seksi "Tentang Artis" (Biografi Resmi & Statistik Spotlight)
        if (showAboutSection) {
            item(key = "artist_about_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = MupaSpacing.ScreenHorizontal)
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MupaAppleSectionHeader(
                        title = mupaTr(id = "Tentang Artis", en = "About Artist", zh = "关于艺人"),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .mupaInteractiveLiquidTouch()
                            .background(mupaAppleTonalFill())
                            .animateContentSize(animationSpec = MupaMotion.emphasizedTween(240))
                            .clickable(enabled = cleanBiography != null) { bioExpanded = !bioExpanded },
                    ) {
                        // Latar foto artis lembut di belakang kartu Tentang Artis
                        if (!artist.artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(artist.artworkUrl)
                                    .size(512)
                                    .crossfade(200)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alpha = 0.16f,
                                modifier = Modifier.matchParentSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                bgColor.copy(alpha = 0.58f),
                                                bgColor.copy(alpha = 0.84f),
                                            ),
                                        ),
                                    ),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                MupaArtworkBox(
                                    artworkUrl = artist.artworkUrl,
                                    contentDescription = artist.name,
                                    size = 52.dp,
                                    shape = CircleShape,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    val statMetrics = buildList {
                                        if (localizedMonthly != null) add(localizedMonthly)
                                        if (localizedSubscribers != null) add(localizedSubscribers)
                                        if (size < 2 && localizedDeezerFans != null) add(localizedDeezerFans)
                                    }
                                    val primaryStat = statMetrics.getOrNull(0)
                                    val secondaryStat = statMetrics.getOrNull(1)
                                    if (primaryStat != null) {
                                        Text(
                                            text = primaryStat,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    } else {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (secondaryStat != null) {
                                        Text(
                                            text = secondaryStat,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontWeight = FontWeight.Medium,
                                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            if (cleanBiography != null) {
                                Text(
                                    text = cleanBiography,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        lineHeight = 21.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                                    maxLines = if (bioExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (bioExpanded) {
                                        mupaTr(id = "Lebih sedikit", en = "Less", zh = "收起")
                                    } else {
                                        mupaTr(id = "Selengkapnya", en = "More", zh = "展开")
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Seksi Artis Serupa ("Penggemar Juga Mendengarkan") dengan avatar lingkaran besar 106dp borderless
        if (relatedArtists.isNotEmpty()) {
            item(key = "artist_related_header") {
                MupaAppleSectionHeader(
                    title = mupaTr(
                        id = "Penggemar Juga Mendengarkan",
                        en = "Fans Also Like",
                        zh = "听众也在听",
                    ),
                    subtitle = mupaTr(
                        id = "Artis serupa dengan ${artist.name}",
                        en = "Similar to ${artist.name}",
                        zh = "与 ${artist.name} 相似的艺人",
                    ),
                    showChevron = true,
                    modifier = Modifier
                        .padding(horizontal = MupaSpacing.ScreenHorizontal)
                        .padding(top = 6.dp),
                )
            }
            item(key = "artist_related_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = MupaSpacing.ScreenHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        items = relatedArtists,
                        key = { "rel_art_${it.id}" },
                    ) { relArtist ->
                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .mupaInteractiveLiquidTouch()
                                .clickable { onOpenRelatedArtist(relArtist) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MupaArtworkBox(
                                artworkUrl = relArtist.artworkUrl,
                                contentDescription = relArtist.name,
                                size = 106.dp,
                                shape = CircleShape,
                            )
                            Text(
                                text = relArtist.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        }

        // Sticky Soft Glass Top Bar (← Back & ↓ Download) selalu terakses & melindungi status bar saat scroll
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val scrollPx = if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
                        } else {
                            1000f
                        }
                        alpha = ((scrollPx - 90f) / 180f).coerceIn(0f, 1f)
                    }
                    .background(
                        Brush.verticalGradient(
                            0.0f to bgColor.copy(alpha = 0.94f),
                            0.72f to bgColor.copy(alpha = 0.72f),
                            1.0f to Color.Transparent,
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = topPadding + 8.dp,
                        bottom = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ArtistStickySoftGlassIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali ke pencarian", en = "Back to search", zh = "返回搜索"),
                    onClick = onBack,
                )
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            val scrollPx = if (listState.firstVisibleItemIndex == 0) {
                                listState.firstVisibleItemScrollOffset.toFloat().coerceAtLeast(0f)
                            } else {
                                1000f
                            }
                            val p = ((scrollPx - 210f) / 140f).coerceIn(0f, 1f)
                            alpha = p
                            translationY = (1f - p) * 10f
                        },
                )
                if (topTracks.isNotEmpty()) {
                    ArtistStickySoftGlassIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = mupaTr(
                            id = "Unduh semua lagu ${artist.name}",
                            en = "Download all ${artist.name} songs",
                            zh = "下载 ${artist.name} 的全部歌曲",
                        ),
                        onClick = onDownloadAll,
                    )
                } else {
                    Spacer(modifier = Modifier.size(44.dp))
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

