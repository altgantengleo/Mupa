package com.xeno.mupa.ui.screens

import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.coroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleGlassPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaRealGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaRealGlassPill
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaBackdropSource
import com.xeno.mupa.core.designsystem.component.mupaInteractiveLiquidTouch
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.rememberMupaBackdropState
import com.xeno.mupa.core.designsystem.component.MupaChipRow
import com.xeno.mupa.core.designsystem.component.MupaCoverCard
import com.xeno.mupa.core.designsystem.component.MupaCoverCardSkeleton
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaLogoGlyph
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.UltraDynamicBackground
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaBackdropState
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPalette
import com.xeno.mupa.core.designsystem.theme.UltraDynamicPaletteCache
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.domain.ArtistRepository
import com.xeno.mupa.core.domain.MusicSource
import com.xeno.mupa.core.domain.PreferencesRepository
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.local.LocalLibraryRepository
import com.xeno.mupa.data.offline.OfflineDownloadRepository
import com.xeno.mupa.data.stats.ListeningStatsRepository
import com.xeno.mupa.data.streaming.StreamingMusicSource
import com.xeno.mupa.performance.NetworkConnectivityMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import javax.inject.Inject


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeQuickAccessGrid(
    tracks: List<Track>,
    stripArtistName: Boolean,
    onPlay: (Int, Track) -> Unit,
    onLongClick: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rows = remember(tracks) { tracks.chunked(2) }
    val tileShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val artShape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStart = 12.dp,
        bottomStart = 12.dp,
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        rows.forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEachIndexed { colIdx, track ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(tileShape)
                            .mupaInteractiveLiquidTouch()
                            .background(mupaAppleTonalFill())
                            .combinedClickable(
                                onClick = { onPlay(globalIdx, track) },
                                onLongClick = { onLongClick(track) },
                            )
                            .padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = disp.title,
                            size = 58.dp,
                            shape = artShape,
                            iconSize = 20.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = disp.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (disp.subtitle.isNotBlank()) {
                                Text(
                                    text = disp.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun HomeDailyMixMosaicCard(
    index: Int,
    mix: com.xeno.mupa.data.brain.MupaDailyMixCluster,
    onClick: () -> Unit,
) {
    val accentPalette = remember(index) {
        when (index % 4) {
            0 -> Color(0xFF1DB954) to Color(0xFF0A2E1A) // Emerald
            1 -> Color(0xFF3B82F6) to Color(0xFF0D2042) // Sapphire
            2 -> Color(0xFFA855F7) to Color(0xFF281040) // Violet
            else -> Color(0xFFF59E0B) to Color(0xFF3A2306) // Amber
        }
    }
    val (accent, deepTint) = accentPalette
    val arts = mix.coverArtworkUrls
    val cardShape = MupaAppleCleanTokens.ShelfArtworkShape

    Box(
        modifier = Modifier
            .width(168.dp)
            .height(206.dp)
            .clip(cardShape)
            .mupaInteractiveLiquidTouch()
            .background(deepTint)
            .clickable(onClick = onClick),
    ) {
        // 2x2 Mosaic Cover Collage (atau 2-split / 1-cover fallback)
        when {
            arts.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        HomeMosaicTile(arts[0], Modifier.weight(1f).fillMaxSize())
                        HomeMosaicTile(arts[1], Modifier.weight(1f).fillMaxSize())
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        HomeMosaicTile(arts[2], Modifier.weight(1f).fillMaxSize())
                        HomeMosaicTile(arts[3], Modifier.weight(1f).fillMaxSize())
                    }
                }
            }
            arts.size >= 2 -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    HomeMosaicTile(arts[0], Modifier.weight(1f).fillMaxSize())
                    HomeMosaicTile(arts[1], Modifier.weight(1f).fillMaxSize())
                }
            }
            else -> {
                HomeMosaicTile(arts.firstOrNull(), Modifier.fillMaxSize())
            }
        }

        // Gradient editorial scrim dengan sentuhan warna jewel-tone
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = 0.28f),
                            0.42f to deepTint.copy(alpha = 0.25f),
                            0.74f to deepTint.copy(alpha = 0.84f),
                            1.0f to Color(0xFF0A0C10).copy(alpha = 0.96f),
                        ),
                    ),
                ),
        )

        // Badge nomor mix kaca gelap halus (smoked glass, tidak terlalu bening) di kiri atas
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .height(24.dp)
                .clip(CircleShape)
                .mupaInteractiveLiquidTouch()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF0C1018).copy(alpha = 0.72f),
                            Color(0xFF06080E).copy(alpha = 0.80f),
                        ),
                    ),
                )
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.06f),
                        ),
                    ),
                    shape = CircleShape,
                )
                .padding(horizontal = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "MIX 0${index + 1}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }

        // Judul + jajaran artis + tombol Play smoked liquid glass di bawah
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mix.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MupaGlassIconButton(
                icon = Icons.Rounded.PlayArrow,
                contentDescription = mupaTr(id = "Putar ${mix.title}", en = "Play ${mix.title}", zh = "播放 ${mix.title}"),
                onClick = onClick,
                size = 36.dp,
                iconSize = 20.dp,
                onDarkOverlay = true,
                tint = Color.White,
                modifier = Modifier.mupaInteractiveLiquidTouch(),
            )
        }
    }
}

@Composable
internal fun HomeMosaicTile(
    url: String?,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    if (!url.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(ctx)
                .data(url)
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
internal fun HomeNoInternetNotice(
    onSwitchToLocal: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(MupaAppleCleanTokens.TonalCardShape)
            .background(mupaAppleTonalFill())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (com.xeno.mupa.core.designsystem.theme.LocalMupaMascotEnabled.current) {
                com.xeno.mupa.ui.components.MupaPoppingMascot(
                    pose = com.xeno.mupa.ui.components.MiyuPose.CHIBI_BOX,
                    size = 74.dp,
                    quips = listOf(
                        mupaTr(id = "Offline aman! :3", en = "Offline ready! :3", zh = "离线安心听！:3"),
                        mupaTr(id = "Putar unduhanmu~", en = "Play your downloads~", zh = "播放你的下载吧~"),
                        mupaTr(id = "Sinyal lagi istirahat", en = "Signal's taking a nap", zh = "信号正在休息"),
                    ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WifiOff,
                        contentDescription = mupaTr(id = "Tidak ada internet", en = "No internet", zh = "无网络连接"),
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = mupaTr(id = "Kamu sedang offline", en = "You're offline", zh = "当前处于离线状态"),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = mupaTr(
                        id = "Mode Awan butuh internet. Beralih ke Ponsel untuk putar lagu lokal & unduhan offline.",
                        en = "Cloud mode needs internet. Switch to Device for local songs & offline downloads.",
                        zh = "云端模式需要联网，切换至本地模式可播放本地与已下载歌曲。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onSwitchToLocal)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mupaTr(id = "Pindah ke Ponsel", en = "Switch to Device", zh = "切换至本地"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MupaAppleGlassPill(
                minHeight = 40.dp,
                horizontalPadding = 16.dp,
                onClick = onRetry,
            ) {
                Text(
                    text = mupaTr(id = "Coba Lagi", en = "Try Again", zh = "重试"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
internal fun HomeFallbackTopBar(
    greeting: String,
    activeSource: AudioSourceType,
    topInset: Dp,
    onSwitchSource: ((AudioSourceType) -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = MupaSpacing.ScreenHorizontal,
                end = MupaSpacing.ScreenHorizontal,
                top = topInset + 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            MupaLogoGlyph(size = 26.dp)
            Text(
                text = greeting,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        MupaSourceSwitch(
            activeSource = activeSource,
            onSwitch = { onSwitchSource?.invoke(it) },
        )
    }
}

@Composable
internal fun HomeEdgeToEdgeHeroCarousel(
    pages: List<HomeHeroPage>,
    greeting: String,
    activeSource: AudioSourceType,
    heroHeight: Dp,
    topInset: Dp,
    scrollOffsetProvider: () -> Float,
    pagePalettes: Map<String, UltraDynamicPalette>,
    continueQueue: List<Track> = emptyList(),
    continueIndex: Int = 0,
    canSwipeTracks: Boolean = false,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    onPlayPage: (HomeHeroPage) -> Unit,
    onReshuffleMix: () -> Unit,
) {
    val context = LocalContext.current
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isHardwareAccel = LocalView.current.isHardwareAccelerated
    val density = LocalDensity.current
    val haptics = LocalMupaHaptics.current
    val bgColor = MaterialTheme.colorScheme.background
    val heroBackdrop = rememberMupaBackdropState()
    val heroBackdropActive = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        isHardwareAccel &&
        appearance.shouldUseBlurEffect &&
        appearance.glassStyle != GlassStyle.SOLID &&
        !isThermalSaver
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val extractedPalettes = remember { mutableStateMapOf<String, UltraDynamicPalette>() }
    val heroScope = rememberCoroutineScope()
    val heroWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val heroHeightPx = with(density) { heroHeight.toPx() }.coerceAtLeast(1f)
    val heroControlsCollapseStartPx = (heroHeightPx * 0.22f).coerceAtLeast(1f)
    val heroControlsCollapseSpanPx = (heroHeightPx * 0.38f).coerceAtLeast(1f)
    val heroTopBarCollapseSpanPx = (heroHeightPx * 0.24f).coerceAtLeast(1f)

    // Tetangga antrean untuk live preview sampul saat Hero digeser kiri (Next) / kanan (Prev)
    val nextHeroTrack = remember(continueQueue, continueIndex) {
        continueQueue.getOrNull(continueIndex + 1)
    }
    val prevHeroTrack = remember(continueQueue, continueIndex) {
        continueQueue.getOrNull(continueIndex - 1)
    }

    // Lacak arah perpindahan lagu Hero (+1 = berikutnya, -1 = sebelumnya) untuk animasi geser editorial
    val firstPageId = pages.firstOrNull()?.id.orEmpty()
    var heroTransitionDir by remember { mutableIntStateOf(1) }
    var lastHeroPageId by remember { mutableStateOf(firstPageId) }
    var lastHeroIndex by remember { mutableIntStateOf(continueIndex) }
    if (firstPageId != lastHeroPageId) {
        if (continueIndex != lastHeroIndex) {
            heroTransitionDir = if (continueIndex > lastHeroIndex) 1 else -1
        }
        lastHeroPageId = firstPageId
        lastHeroIndex = continueIndex
    }

    // State drag & handoff 0ms sinkron (dibaca HANYA di fase graphicsLayer -> 0ms lag & 0 recomposition!)
    val heroDragAnim = remember { Animatable(0f) }
    val heroDragLivePx = remember { mutableFloatStateOf(0f) }
    val isHeroPointerActive = remember { mutableStateOf(false) }
    var heroSwipeStartProgress by remember { mutableFloatStateOf(0f) }
    val heroDeadZonePx = with(density) { 8.dp.toPx() }
    val heroSkipThresholdPx = with(density) { 56.dp.toPx() }
    val heroMaxDragPx = (heroWidthPx * 0.92f).coerceAtLeast(with(density) { 260.dp.toPx() })
    val latestSkipNext by rememberUpdatedState(onSkipNext)
    val latestSkipPrev by rememberUpdatedState(onSkipPrevious)
    val latestNextHeroTrack by rememberUpdatedState(nextHeroTrack)
    val latestPrevHeroTrack by rememberUpdatedState(prevHeroTrack)
    var settledHeroPageState by remember { mutableStateOf(pages.first()) }
    var incomingHeroPageState by remember { mutableStateOf<HomeHeroPage?>(null) }
    var incomingHeroReadyState by remember { mutableStateOf(false) }
    val heroCoverAnim = remember { Animatable(1f) }

    // Ekstraksi palet Ultra Dynamic asinkron per halaman Hero di background thread (memakai SingletonImageLoader!)
    LaunchedEffect(pages) {
        val loader = SingletonImageLoader.get(context)
        pages.forEach { page ->
            if (page.palette != null || pagePalettes.containsKey(page.id) || extractedPalettes.containsKey(page.id)) {
                return@forEach
            }
            val art = page.artworkUrl
            if (art.isNullOrBlank()) {
                extractedPalettes[page.id] = UltraDynamicPalette.BrandNoCover
            } else {
                val palette = withContext(Dispatchers.IO) {
                    val dataModel: Any = if (art.startsWith("/")) File(art) else art
                    val req = ImageRequest.Builder(context)
                        .data(dataModel)
                        .size(128)
                        .allowHardware(false)
                        .build()
                    val result = runCatching { loader.execute(req) }.getOrNull()
                    val bmp: Bitmap? = (result as? SuccessResult)?.image?.toBitmap()
                    UltraDynamicPaletteCache.extractOrGet(
                        key = "hero_${page.id}_$art",
                        bitmap = bmp,
                    )
                }
                extractedPalettes[page.id] = palette
            }
        }
    }

    val currentPageIndex = pagerState.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val activePage = pages[currentPageIndex]
    val activeHeroPalette = activePage.palette
        ?: pagePalettes[activePage.id]
        ?: extractedPalettes[activePage.id]
        ?: appearance.effectiveUltraDynamicPalette

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .testTag("mupa_home_hero"),
    ) {
        // HorizontalPager manual (bila 1 halaman & antrean > 1 lagu, geser kiri/kanan 1:1 sinkron + handoff 0ms!)
        val heroSwipeModifier = if (pages.size == 1 && canSwipeTracks) {
            Modifier.pointerInput(canSwipeTracks, heroWidthPx) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    val startY = down.position.y
                    var lockedHorizontal = false
                    var lockedVertical = false
                    var currentDragDx = 0f
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (lockedHorizontal) {
                                    val finalDx = currentDragDx
                                    val releaseP = (abs(finalDx) / heroWidthPx).coerceIn(0.05f, 0.92f)
                                    isHeroPointerActive.value = false
                                    if (finalDx <= -heroSkipThresholdPx) {
                                        heroTransitionDir = 1
                                        heroSwipeStartProgress = releaseP
                                        val nextT = latestNextHeroTrack
                                        if (nextT != null) {
                                            incomingHeroPageState = settledHeroPageState.copy(
                                                id = "hero_last_played_${nextT.id}",
                                                trackId = nextT.id,
                                                artworkUrl = nextT.artworkUrl,
                                                title = nextT.title,
                                            )
                                            incomingHeroReadyState = true
                                        }
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch { heroDragAnim.snapTo(0f) }
                                        haptics.tick()
                                        latestSkipNext()
                                    } else if (finalDx >= heroSkipThresholdPx) {
                                        heroTransitionDir = -1
                                        heroSwipeStartProgress = releaseP
                                        val prevT = latestPrevHeroTrack
                                        if (prevT != null) {
                                            incomingHeroPageState = settledHeroPageState.copy(
                                                id = "hero_last_played_${prevT.id}",
                                                trackId = prevT.id,
                                                artworkUrl = prevT.artworkUrl,
                                                title = prevT.title,
                                            )
                                            incomingHeroReadyState = true
                                        }
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch { heroDragAnim.snapTo(0f) }
                                        haptics.tick()
                                        latestSkipPrev()
                                    } else {
                                        heroDragLivePx.floatValue = 0f
                                        heroScope.launch {
                                            heroDragAnim.snapTo(finalDx)
                                            heroDragAnim.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                                    stiffness = Spring.StiffnessMediumLow,
                                                ),
                                            )
                                        }
                                    }
                                }
                                break
                            }
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!lockedHorizontal && !lockedVertical) {
                                if (abs(dx) >= heroDeadZonePx && abs(dx) > abs(dy) * 1.35f) {
                                    lockedHorizontal = true
                                    isHeroPointerActive.value = true
                                } else if (abs(dy) >= heroDeadZonePx && abs(dy) > abs(dx) * 1.25f) {
                                    lockedVertical = true
                                }
                            }
                            if (lockedHorizontal) {
                                change.consume()
                                currentDragDx = dx.coerceIn(-heroMaxDragPx, heroMaxDragPx)
                                // Tulis langsung sinkron tanpa coroutine dispatch agar 0ms tertinggal dari jari!
                                heroDragLivePx.floatValue = currentDragDx
                            } else if (lockedVertical) {
                                break
                            }
                        }
                    } finally {
                        if (isHeroPointerActive.value) {
                            isHeroPointerActive.value = false
                            val leftDx = currentDragDx
                            heroDragLivePx.floatValue = 0f
                            if (leftDx != 0f && incomingHeroPageState == null) {
                                heroScope.launch {
                                    heroDragAnim.snapTo(leftDx)
                                    heroDragAnim.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Modifier
        }

        // Lapisan latar belakang Hero (foto sampul + glow + scrim) yang direkam oleh heroBackdrop lokal.
        // Tombol overlay kaca diletakkan sebagai SIBLING di luar Box ini agar 0 siklus self-capture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .mupaBackdropSource(state = heroBackdrop, active = heroBackdropActive),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = pages.size > 1,
                modifier = Modifier
                    .fillMaxSize()
                    .then(heroSwipeModifier)
                    .testTag("mupa_home_hero_pager"),
            ) { pageIdx ->
                val page = pages[pageIdx]
                val heroBottomBg = if (appearance.isOledMode) Color.Black else bgColor
                val pagerParallaxPx = with(density) { 38.dp.toPx() }
                val morphCornerMaxPx = with(density) { 26.dp.toPx() }

                // Deck 2-lapis Wait-for-Ready + Handoff 0ms dari geseran jari:
                LaunchedEffect(page.id, page.artworkUrl) {
                    val activeIncoming = incomingHeroPageState
                    if (activeIncoming != null && activeIncoming.id == page.id) {
                        // Handoff dari jari sedang berjalan menuju halaman ini — jangan reset animasi!
                        incomingHeroPageState = page
                    } else if (page.id == settledHeroPageState.id && page.artworkUrl == settledHeroPageState.artworkUrl) {
                        settledHeroPageState = page
                        incomingHeroPageState = null
                    } else {
                        val startP = heroSwipeStartProgress
                        heroSwipeStartProgress = 0f
                        incomingHeroPageState = page
                        incomingHeroReadyState = page.artworkUrl.isNullOrBlank() || page.artworkUrl == settledHeroPageState.artworkUrl
                        heroCoverAnim.snapTo(startP)
                    }
                }

                LaunchedEffect(incomingHeroPageState?.id, incomingHeroReadyState) {
                    val target = incomingHeroPageState
                    if (target != null && incomingHeroReadyState) {
                        val startP = heroSwipeStartProgress.coerceIn(0f, 0.92f)
                        heroSwipeStartProgress = 0f
                        if (startP > 0f) heroCoverAnim.snapTo(startP)
                        heroCoverAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                        settledHeroPageState = target
                        incomingHeroPageState = null
                        heroCoverAnim.snapTo(1f)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                                .coerceIn(-1.5f, 1.5f)
                            val liquidDragFrac = if (pages.size == 1 && canSwipeTracks) {
                                val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                                (abs(d) / heroWidthPx).coerceIn(0f, 1f)
                            } else {
                                abs(pageOffset).coerceIn(0f, 1f)
                            }
                            val depthScale = 1f - liquidDragFrac * 0.055f
                            scaleX = depthScale
                            scaleY = depthScale
                            val morphRadiusPx = morphCornerMaxPx * liquidDragFrac
                            if (morphRadiusPx > 0.5f) {
                                shape = RoundedCornerShape(morphRadiusPx)
                                clip = true
                            } else {
                                shape = RectangleShape
                                clip = false
                            }
                        }
                        .background(heroBottomBg),
                ) {
                    val incoming = incomingHeroPageState
                    val rightHeroArtUrl = if (incoming != null && heroTransitionDir > 0) incoming.artworkUrl else nextHeroTrack?.artworkUrl
                    val rightHeroTrackId = if (incoming != null && heroTransitionDir > 0) incoming.trackId else nextHeroTrack?.id
                    val leftHeroArtUrl = if (incoming != null && heroTransitionDir < 0) incoming.artworkUrl else prevHeroTrack?.artworkUrl
                    val leftHeroTrackId = if (incoming != null && heroTransitionDir < 0) incoming.trackId else prevHeroTrack?.id

                    // Lapis 1 (Dasar): Sampul aktif — membaca drag sinkron, pager parallax & spring HANYA di graphicsLayer (0ms lag, 120fps)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationY = scrollOffsetProvider() * 0.5f
                                val pageOffset = ((pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction)
                                    .coerceIn(-1.5f, 1.5f)
                                val slideActive = incomingHeroPageState != null && incomingHeroReadyState
                                val baseOffset = if (pages.size > 1) {
                                    pageOffset * pagerParallaxPx
                                } else if (slideActive) {
                                    -heroCoverAnim.value * heroWidthPx * heroTransitionDir.toFloat()
                                } else {
                                    val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                                    val hasNeighbor = (d < 0f && !rightHeroArtUrl.isNullOrBlank()) || (d > 0f && !leftHeroArtUrl.isNullOrBlank())
                                    if (hasNeighbor) d else d * 0.25f
                                }
                                translationX = baseOffset
                            },
                    ) {
                        val displayPage = if (pages.size == 1) settledHeroPageState else page
                        val baseArt = displayPage.artworkUrl
                        if (!baseArt.isNullOrBlank()) {
                            val dataModel: Any = if (baseArt.startsWith("/")) File(baseArt) else baseArt
                            val cacheKey = displayPage.trackId?.let { "mupa_cover_$it" }
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(dataModel)
                                    .size(768)
                                    .apply {
                                        if (cacheKey != null) {
                                            memoryCacheKey(cacheKey)
                                            placeholderMemoryCacheKey(cacheKey)
                                        }
                                    }
                                    .crossfade(false)
                                    .build(),
                                contentDescription = displayPage.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = MupaPalette.TextPrimary.copy(alpha = 0.14f),
                                    modifier = Modifier.size(96.dp),
                                )
                            }
                        }
                    }

                    // Lapis 2 (Preview Kanan / Next): langsung muncul mengikuti jari 1:1 tanpa jeda saat Hero digeser ke kiri!
                    if (!rightHeroArtUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationY = scrollOffsetProvider() * 0.5f
                                    val slideActive = incomingHeroPageState != null && incomingHeroReadyState && heroTransitionDir > 0
                                    val baseOffset = if (slideActive) {
                                        -heroCoverAnim.value * heroWidthPx
                                    } else {
                                        (if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value).coerceAtMost(0f)
                                    }
                                    alpha = if (baseOffset < -0.5f || slideActive) 1f else 0f
                                    translationX = baseOffset + heroWidthPx
                                },
                        ) {
                            val dataModel: Any = if (rightHeroArtUrl.startsWith("/")) File(rightHeroArtUrl) else rightHeroArtUrl
                            val cacheKey = rightHeroTrackId?.let { "mupa_cover_$it" }
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(dataModel)
                                    .size(768)
                                    .apply {
                                        if (cacheKey != null) {
                                            memoryCacheKey(cacheKey)
                                            placeholderMemoryCacheKey(cacheKey)
                                        }
                                    }
                                    .crossfade(false)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onSuccess = {
                                    if (incoming != null && incoming.trackId == rightHeroTrackId) {
                                        incomingHeroReadyState = true
                                    }
                                },
                                onError = {
                                    if (incoming != null && incoming.trackId == rightHeroTrackId) {
                                        incomingHeroReadyState = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Lapis 3 (Preview Kiri / Prev): langsung muncul mengikuti jari 1:1 tanpa jeda saat Hero digeser ke kanan!
                    if (!leftHeroArtUrl.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    translationY = scrollOffsetProvider() * 0.5f
                                    val slideActive = incomingHeroPageState != null && incomingHeroReadyState && heroTransitionDir < 0
                                    val baseOffset = if (slideActive) {
                                        heroCoverAnim.value * heroWidthPx
                                    } else {
                                        (if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value).coerceAtLeast(0f)
                                    }
                                    alpha = if (baseOffset > 0.5f || slideActive) 1f else 0f
                                    translationX = baseOffset - heroWidthPx
                                },
                        ) {
                            val dataModel: Any = if (leftHeroArtUrl.startsWith("/")) File(leftHeroArtUrl) else leftHeroArtUrl
                            val cacheKey = leftHeroTrackId?.let { "mupa_cover_$it" }
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(dataModel)
                                    .size(768)
                                    .apply {
                                        if (cacheKey != null) {
                                            memoryCacheKey(cacheKey)
                                            placeholderMemoryCacheKey(cacheKey)
                                        }
                                    }
                                    .crossfade(false)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onSuccess = {
                                    if (incoming != null && incoming.trackId == leftHeroTrackId) {
                                        incomingHeroReadyState = true
                                    }
                                },
                                onError = {
                                    if (incoming != null && incoming.trackId == leftHeroTrackId) {
                                        incomingHeroReadyState = true
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Glow Ultra Dynamic halus (statis di luar layer cover)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (appearance.isOledMode) 0.22f else 0.28f },
                    ) {
                        UltraDynamicBackground(
                            palette = activeHeroPalette,
                            headerOnly = true,
                        )
                    }

                    // Scrim status bar di atas + gradasi berlapis mulus diperkuat ke heroBottomBg di bawah
                    // agar teks & tombol smoked glass selalu berwibawa dan terbaca jernih di atas sampul cerah sekalipun
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.64f),
                                    0.18f to Color.Black.copy(alpha = 0.14f),
                                    0.44f to heroBottomBg.copy(alpha = 0.58f),
                                    0.68f to heroBottomBg.copy(alpha = 0.90f),
                                    0.86f to heroBottomBg.copy(alpha = 0.98f),
                                    1.0f to heroBottomBg,
                                ),
                            ),
                    )
                }
            }
        }

        // Transisi teks 1-lapis sekuensial di luar backdrop capture agar tombol kaca membiaskan foto Hero secara NYATA
        val silkyEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
        var displayedTextPage by remember { mutableStateOf(activePage) }
        val heroTextAlpha = remember { Animatable(1f) }
        val heroTextSlidePx = remember { Animatable(0f) }
        val textOutPx = with(density) { 14.dp.toPx() }
        val textInPx = with(density) { 20.dp.toPx() }

        LaunchedEffect(activePage.id, activePage.title, activePage.subtitle) {
            if (activePage.id == displayedTextPage.id) {
                displayedTextPage = activePage
            } else {
                val dir = heroTransitionDir.toFloat()
                coroutineScope {
                    launch {
                        heroTextAlpha.animateTo(0f, tween(durationMillis = 85))
                    }
                    launch {
                        heroTextSlidePx.animateTo(-textOutPx * dir, tween(durationMillis = 85))
                    }
                }
                displayedTextPage = activePage
                heroTextSlidePx.snapTo(textInPx * dir)
                coroutineScope {
                    launch {
                        heroTextAlpha.animateTo(1f, tween(durationMillis = 220, easing = silkyEase))
                    }
                    launch {
                        heroTextSlidePx.animateTo(0f, tween(durationMillis = 240, easing = silkyEase))
                    }
                }
            }
        }

        // Lapisan kontrol overlay Hero dengan LocalMupaBackdropState -> heroBackdrop (AGSL Liquid / Crystal / Solid nyata!)
        CompositionLocalProvider(LocalMupaBackdropState provides heroBackdrop) {
            // Konten kiri-bawah Hero: sapaan, kicker berjarak, judul 32/36 Bold, subjudul 14, Putar + Racik ulang kaca nyata
            // v8.3 Smart Scroll-Collapse: meluruh halus (fade + micro-scale + lift) sebelum menyentuh status bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val scrollPx = scrollOffsetProvider().coerceAtLeast(0f)
                        val p = ((scrollPx - heroControlsCollapseStartPx) / heroControlsCollapseSpanPx).coerceIn(0f, 1f)
                        val eased = p * p * (3f - 2f * p)
                        alpha = 1f - eased
                        val s = 1f - eased * 0.055f
                        scaleX = s
                        scaleY = s
                        translationY = -eased * 18f
                    }
                    .padding(
                        start = MupaSpacing.ScreenHorizontal,
                        end = MupaSpacing.ScreenHorizontal,
                        bottom = 20.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.labelLarge,
                    color = MupaPalette.TextPrimary.copy(alpha = 0.78f),
                    maxLines = 1,
                    modifier = Modifier.graphicsLayer {
                        val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                        val dragFrac = (abs(d) / heroWidthPx).coerceIn(0f, 1f)
                        alpha = (1f - 0.55f * dragFrac).coerceIn(0.25f, 1f)
                        translationX = d * 0.65f + heroTextSlidePx.value * 0.65f
                    },
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val d = if (isHeroPointerActive.value) heroDragLivePx.floatValue else heroDragAnim.value
                            val dragFrac = (abs(d) / heroWidthPx).coerceIn(0f, 1f)
                            alpha = heroTextAlpha.value * (1f - 0.55f * dragFrac).coerceIn(0.25f, 1f)
                            translationX = heroTextSlidePx.value + d * 0.65f
                        },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = displayedTextPage.kicker,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = activeHeroPalette.onAccent,
                        maxLines = 1,
                    )
                    Text(
                        text = displayedTextPage.title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontSize = 32.sp,
                            lineHeight = 36.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MupaPalette.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = displayedTextPage.subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        color = MupaPalette.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaRealGlassPill(
                            minHeight = 46.dp,
                            horizontalPadding = 22.dp,
                            smokedTintAlpha = 0.54f,
                            accentGlowColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            onClick = { onPlayPage(activePage) },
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
                        if (activePage.canReshuffle) {
                            MupaRealGlassIconButton(
                                icon = Icons.Rounded.Refresh,
                                contentDescription = mupaTr(
                                    id = "Racik ulang Mix Mupa",
                                    en = "Remix Mupa Mix",
                                    zh = "重新生成 Mupa 混音",
                                ),
                                onClick = onReshuffleMix,
                                size = 46.dp,
                                iconSize = 21.dp,
                                smokedTintAlpha = 0.48f,
                                tint = Color.White,
                            )
                        }
                    }

                    // Spacer kanan untuk titik paginasi yang melayang di sudut kanan-bawah
                    Spacer(modifier = Modifier.width(56.dp))
                }
            }

            // Bar atas tetap di dalam Hero: logo glyph kiri-atas + MupaSourceSwitch kanan-atas (Real Backdrop Glass!)
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val scrollPx = scrollOffsetProvider().coerceAtLeast(0f)
                        val p = (scrollPx / heroTopBarCollapseSpanPx).coerceIn(0f, 1f)
                        val eased = p * p * (3f - 2f * p)
                        alpha = 1f - eased
                        translationY = -eased * 12f
                    }
                    .padding(
                        start = MupaSpacing.ScreenHorizontal,
                        end = MupaSpacing.ScreenHorizontal,
                        top = topInset + 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MupaLogoGlyph(size = 28.dp)
                MupaSourceSwitch(
                    activeSource = activeSource,
                    onSwitch = { onSwitchSource?.invoke(it) },
                    onDarkOverlay = true,
                    useBackdropGlass = true,
                )
            }
        }

        // Titik paginasi kanan-bawah (hanya saat > 1 halaman)
        if (pages.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .graphicsLayer {
                        val scrollPx = scrollOffsetProvider().coerceAtLeast(0f)
                        val p = ((scrollPx - heroControlsCollapseStartPx) / heroControlsCollapseSpanPx).coerceIn(0f, 1f)
                        alpha = 1f - p * p * (3f - 2f * p)
                    }
                    .padding(end = MupaSpacing.ScreenHorizontal, bottom = 32.dp)
                    .testTag("mupa_hero_dots"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pages.forEachIndexed { idx, _ ->
                    val active = idx == currentPageIndex
                    val dotWidth by animateDpAsState(
                        targetValue = if (active) 20.dp else 6.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "heroDotWidth",
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary else MupaPalette.TextPrimary.copy(alpha = 0.35f),
                            ),
                    )
                }
            }
        }
    }
}
