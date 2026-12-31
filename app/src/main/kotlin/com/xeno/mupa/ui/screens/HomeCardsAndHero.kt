package com.xeno.mupa.ui.screens

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.SizeTransform
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import com.xeno.mupa.core.designsystem.component.MupaPlayPauseIcon
import com.xeno.mupa.core.designsystem.component.rememberPlayPauseSwap
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.flow.flowOn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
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
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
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
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaAppleCleanTokens
import com.xeno.mupa.core.designsystem.component.MupaAppleGlassPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaRealGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaRealGlassPill
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaBackdropSource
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        rows.forEachIndexed { rowIdx, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                pair.forEachIndexed { colIdx, track ->
                    val globalIdx = rowIdx * 2 + colIdx
                    val disp = TrackDisplayRules.formatTrack(track, stripArtistName)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(tileShape)
                            .combinedClickable(
                                onClick = { onPlay(globalIdx, track) },
                                onLongClick = { onLongClick(track) },
                            )
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = disp.title,
                            size = 56.dp,
                            shape = tileShape,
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
    page: HomeHeroPage,
    greeting: String,
    activeSource: AudioSourceType,
    heroHeight: Dp,
    topInset: Dp,
    scrollOffsetProvider: () -> Float,
    pagePalettes: Map<String, UltraDynamicPalette>,
    queueIndex: Int = 0,
    pageAtQueueIndex: (Int) -> HomeHeroPage? = { null },
    canSwipeTracks: Boolean = false,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSwitchSource: ((AudioSourceType) -> Unit)?,
    onPlayPage: (HomeHeroPage) -> Unit,
    onReshuffleMix: () -> Unit,
    isPlayingNow: Boolean = false,
    isLoadingNow: Boolean = false,
    onPause: () -> Unit = {},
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
    val extractedPalettes = remember { mutableStateMapOf<String, UltraDynamicPalette>() }
    val heroScope = rememberCoroutineScope()
    val heroHeightPx = with(density) { heroHeight.toPx() }.coerceAtLeast(1f)
    val heroControlsCollapseStartPx = (heroHeightPx * 0.22f).coerceAtLeast(1f)
    val heroControlsCollapseSpanPx = (heroHeightPx * 0.38f).coerceAtLeast(1f)
    val heroTopBarCollapseSpanPx = (heroHeightPx * 0.24f).coerceAtLeast(1f)

    val latestSkipNext by rememberUpdatedState(onSkipNext)
    val latestSkipPrev by rememberUpdatedState(onSkipPrevious)
    val latestPage by rememberUpdatedState(page)
    val latestQueueIndex by rememberUpdatedState(queueIndex)
    val latestPageAt by rememberUpdatedState(pageAtQueueIndex)
    val swipe = remember { HeroSwipeState(page, queueIndex) }
    LaunchedEffect(page, queueIndex, pageAtQueueIndex) {
        if (swipe.show(page, queueIndex, pageAtQueueIndex) && !swipe.isDragging) swipe.settle(heroScope, waitForArt = true)
    }
    // Bila pemutar ternyata tidak jadi berpindah, hero kembali ke lagu yang benar-benar diputar.
    LaunchedEffect(swipe.current) {
        delay(1_200)
        if (swipe.show(latestPage, latestQueueIndex, latestPageAt) && !swipe.isDragging) swipe.settle(heroScope)
    }

    // Ekstraksi palet Ultra Dynamic asinkron per halaman Hero di background thread (memakai SingletonImageLoader!)
    val shownPages = swipe.slots.mapNotNull(swipe::page)
    LaunchedEffect(shownPages) {
        val loader = SingletonImageLoader.get(context)
        shownPages.forEach { page ->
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
                    val result = runSuspendCatching { loader.execute(req) }.getOrNull()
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

    fun paletteOf(page: HomeHeroPage): UltraDynamicPalette = page.palette
        ?: pagePalettes[page.id]
        ?: extractedPalettes[page.id]
        ?: appearance.effectiveUltraDynamicPalette

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clipToBounds()
            .testTag("mupa_home_hero"),
    ) {
        // Lapisan latar belakang Hero (foto sampul + glow + scrim) yang direkam oleh heroBackdrop lokal.
        // Tombol overlay kaca diletakkan sebagai SIBLING di luar Box ini agar 0 siklus self-capture.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .mupaBackdropSource(state = heroBackdrop, active = heroBackdropActive),
        ) {
            val heroBottomBg = if (appearance.isOledMode) Color.Black else bgColor
            HeroCovers(
                state = swipe,
                background = heroBottomBg,
                scrollOffset = scrollOffsetProvider,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (canSwipeTracks) {
                            Modifier.heroSwipe(swipe, heroScope) { direction ->
                                haptics.tick()
                                if (direction > 0) latestSkipNext() else latestSkipPrev()
                            }
                        } else {
                            Modifier
                        },
                    ),
            )

            // Glow Ultra Dynamic halus (statis di luar layer cover)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (appearance.isOledMode) 0.22f else 0.28f },
            ) {
                UltraDynamicBackground(
                    palette = paletteOf(swipe.nearest),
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
                )
                HeroTitles(swipe, kickerColor = { paletteOf(it).onAccent })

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
                            onClick = { if (isPlayingNow) onPause() else onPlayPage(page) },
                        ) {
                            MupaPlayPauseIcon(
                                swap = rememberPlayPauseSwap(isPlayingNow),
                                tint = Color.White,
                                contentDescription = null,
                                modifier = Modifier.size(21.dp),
                                isWaiting = isLoadingNow,
                            )
                            // "Putar" dan "Jeda" beda panjang: lebar tombol ikut bergerak, tidak melompat.
                            AnimatedContent(
                                targetState = isPlayingNow,
                                transitionSpec = {
                                    fadeIn(MupaMotion.effectsDefaultSpring()) togetherWith
                                        fadeOut(MupaMotion.effectsFastSpring()) using
                                        SizeTransform(clip = false) { _, _ -> MupaMotion.criticallyDampedSpring(520f) }
                                },
                                label = "heroPlayPauseLabel",
                            ) { showsPause ->
                                Text(
                                    text = if (showsPause) {
                                        mupaTr(id = "Jeda", en = "Pause", zh = "暂停")
                                    } else {
                                        mupaTr(id = "Putar", en = "Play", zh = "播放")
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (page.canReshuffle) {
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
    }
}
