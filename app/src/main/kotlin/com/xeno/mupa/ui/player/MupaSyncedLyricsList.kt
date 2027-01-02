package com.xeno.mupa.ui.player

import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.data.lyrics.MupaLyricsRomanizer
import com.xeno.mupa.data.lyrics.MupaLyricsTranslator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos

/**
 * Daftar lirik tersinkron bergaya Apple Music / Spotify:
 * - Ticker 33ms (~30fps) memberi sorotan kata-per-kata nyata (`wordTimings`) maupun estimasi kata halus.
 * - Hierarki kedalaman: baris aktif terang + glow lembut (scale 1.03f), baris berikutnya 0.62f,
 *   baris jauh 0.36f, baris lampau 0.25f.
 * - Masking gradasi tepi atas/bawah + indikator titik instrumental saat jeda panjang.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MupaSyncedLyricsList(
    lines: List<LyricsLine>,
    isPlain: Boolean,
    positionProvider: () -> Long,
    offsetMs: Long,
    isCinemaScale: Boolean,
    onSeekTo: (Long) -> Unit,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1.0f,
    showTranslation: Boolean = false,
    showRomaji: Boolean = false,
    isLandscapeMode: Boolean = false,
    onLongPressLine: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lyricHaptics = LocalMupaHaptics.current
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var lastUserScrollMs by remember { mutableLongStateOf(0L) }
    var userScrolledAway by remember { mutableStateOf(false) }

    var activeIndex by remember(lines) { mutableIntStateOf(-1) }
    var activeLineProgress by remember(lines) { mutableFloatStateOf(0f) }
    var liveEffectivePosMs by remember(lines) { mutableLongStateOf(0L) }

    val isAppForeground by com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collectAsStateWithLifecycle()
    val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
    LaunchedEffect(lines, offsetMs, isPlain, isAppForeground, isPlaying, isThermalSaver) {
        if (isPlain || lines.isEmpty()) {
            activeIndex = -1
            activeLineProgress = 0f
            return@LaunchedEffect
        }
        // Evaluasi 1x instan agar saat jeda / seek baris aktif tetap sinkron, lalu hentikan loop (0% CPU saat jeda!)
        val initialPos = positionProvider()
        val initialEff = (initialPos + offsetMs).coerceAtLeast(0L)
        liveEffectivePosMs = initialEff
        val initialComputed = LyricsSyncCalculator.compute(lines, initialPos, offsetMs)
        activeIndex = initialComputed.index
        activeLineProgress = initialComputed.lineProgress

        if (!isAppForeground || !isPlaying) return@LaunchedEffect

        while (true) {
            val pos = positionProvider()
            val eff = (pos + offsetMs).coerceAtLeast(0L)
            val computed = LyricsSyncCalculator.compute(lines, pos, offsetMs)
            val idxChanged = computed.index != activeIndex
            if (idxChanged) {
                activeIndex = computed.index
            }
            val activeLine = lines.getOrNull(computed.index)
            val hasWordSync = activeLine?.wordTimings?.isNotEmpty() == true
            val isIntroWait = computed.index < 0 && (lines.firstOrNull()?.timestampMs ?: 0L) >= 6_000L
            val nextTsForInterlude = lines.getOrNull(computed.index + 1)?.timestampMs
            val maybeInterlude = activeLine != null && nextTsForInterlude != null &&
                (nextTsForInterlude - activeLine.timestampMs) >= 4_000L
            // v5.0.1: MupaKaraokeSweepText menjalankan frame-clock PLL sendiri (0 rekomposisi parent).
            // Parent hanya memperbarui state saat baris aktif berubah atau jeda intro/interlude aktif.
            if (idxChanged || isIntroWait || maybeInterlude) {
                liveEffectivePosMs = eff
                activeLineProgress = computed.lineProgress
            }
            if (userScrolledAway && isPlaying && android.os.SystemClock.elapsedRealtime() - lastUserScrollMs >= 3_500L) {
                userScrolledAway = false
            }
            val tickMs = when {
                isThermalSaver -> 140L
                hasWordSync -> 60L
                isIntroWait || maybeInterlude -> 90L
                else -> 110L
            }
            delay(tickMs)
        }
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            lastUserScrollMs = android.os.SystemClock.elapsedRealtime()
            userScrolledAway = true
        }
    }
    // Saat jeda -> putar ulang, reset timer scroll agar tidak langsung melompat di tick pertama
    LaunchedEffect(isPlaying) {
        if (isPlaying && userScrolledAway) {
            lastUserScrollMs = android.os.SystemClock.elapsedRealtime()
        }
    }

    val appearance = LocalMupaAppearance.current
    val udPalette = appearance.effectiveUltraDynamicPalette
    val activeAccentColor = if (!appearance.shouldRenderUltraDynamic) {
        Color.White
    } else {
        LyricsSyncCalculator.ensureReadableWipeColor(udPalette.onAccent)
    }
    val textSize = when {
        isCinemaScale -> 28.sp
        isLandscapeMode -> 24.sp
        else -> 23.sp
    }
    val lineHeight = when {
        isCinemaScale -> 40.sp
        isLandscapeMode -> 35.sp
        else -> 34.sp
    }
    val lookSpec = com.xeno.mupa.core.designsystem.theme.LocalMupaLookSpec.current
    val isTerminalLyrics = lookSpec.terminalLyrics
    val textAlign = if (isCinemaScale && !isTerminalLyrics) TextAlign.Center else TextAlign.Start
    // v6.2.0: Elastic Spring Cascade (100% draw-phase graphicsLayer, 0 Animatable per baris!)
    val lyricsStagger = remember { MupaLyricsStagger() }
    val staggerFrameNanos = remember { mutableLongStateOf(0L) }
    val allowStagger = !isPlain && !userScrolledAway && !appearance.isPerformanceMode && !isThermalSaver
    LaunchedEffect(activeIndex, allowStagger) {
        if (!allowStagger || activeIndex < 0) return@LaunchedEffect
        val startNs = androidx.compose.runtime.withFrameNanos { it }
        lyricsStagger.onActiveIndexChanged(activeIndex, startNs)
        staggerFrameNanos.longValue = startNs
        while (!lyricsStagger.isSettled(staggerFrameNanos.longValue)) {
            androidx.compose.runtime.withFrameNanos { frameNs ->
                staggerFrameNanos.longValue = frameNs
            }
        }
    }
    // Satu TextStyle seragam (FontWeight.Bold) untuk SEMUA status (upcoming/active/past/plain)
    // agar TextLayoutResult & pemenggalan kata 100% identik tanpa reflow di semua lebar & fontScale.
    val baseTitleLarge = MaterialTheme.typography.titleLarge
    val uniformLineHeightStyle = remember {
        androidx.compose.ui.text.style.LineHeightStyle(
            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        )
    }
    val mainTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize, lineHeight = lineHeight, fontWeight = FontWeight.Bold, lineHeightStyle = uniformLineHeightStyle)
    }
    val longTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.89f, lineHeight = lineHeight * 0.90f, fontWeight = FontWeight.Bold, lineHeightStyle = uniformLineHeightStyle)
    }
    val extraLongTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.81f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.Bold, lineHeightStyle = uniformLineHeightStyle)
    }
    val bgTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.80f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.Bold, lineHeightStyle = uniformLineHeightStyle)
    }
    val activeGlowShadow = remember(activeAccentColor, isLandscapeMode, isCinemaScale) {
        Shadow(
            color = activeAccentColor.copy(alpha = if (isLandscapeMode && !isCinemaScale) 0.48f else 0.42f),
            offset = Offset(0f, 2f),
            blurRadius = if (isLandscapeMode && !isCinemaScale) 22f else 18f,
        )
    }

    // Deteksi jeda instrumental intro yang benar-benar panjang (>= 6 detik sebelum vokal pertama)
    val firstLineTs = lines.firstOrNull()?.timestampMs ?: 0L
    val isIntroInstrumental = !isPlain && activeIndex < 0 && firstLineTs >= 6_000L && liveEffectivePosMs < (firstLineTs - 500L)

    val lyricsLiftEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val openedAt = remember { android.os.SystemClock.uptimeMillis() }
    LaunchedEffect(activeIndex, viewportHeightPx, userScrolledAway, isLandscapeMode, isIntroInstrumental, isTerminalLyrics) {
        if (isPlain || activeIndex < 0 || viewportHeightPx <= 0 || userScrolledAway) return@LaunchedEffect
        val targetOffset = if (isLandscapeMode && !isCinemaScale) {
            (viewportHeightPx * 0.06f).toInt()
        } else {
            (viewportHeightPx * 0.32f).toInt()
        }
        val extraHeaderItems = (if (isIntroInstrumental) 1 else 0) + (if (isTerminalLyrics) 1 else 0)
        val lazyItemIndex = activeIndex + extraHeaderItems
        // Lirik yang baru dibuka atau baru berganti sumber langsung berada di baris yang dinyanyikan.
        if (android.os.SystemClock.uptimeMillis() - openedAt < 400L) {
            listState.scrollToItem(index = lazyItemIndex, scrollOffset = -targetOffset)
            return@LaunchedEffect
        }
        val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == lazyItemIndex }
        if (visibleItem != null) {
            val deltaPx = (visibleItem.offset - targetOffset).toFloat()
            if (kotlin.math.abs(deltaPx) > 1.5f) {
                listState.animateScrollBy(
                    value = deltaPx,
                    animationSpec = tween(durationMillis = 480, easing = lyricsLiftEasing),
                )
            }
        } else {
            listState.animateScrollToItem(index = lazyItemIndex, scrollOffset = -targetOffset)
        }
    }

    // Mupa v3.9.0: Romaji akurat (instan offline -> upgrade otomatis online dt=rm penuh Kanji/Hangul/Pinyin)
    val hasCjkOrKorean = remember(lines) { MupaLyricsRomanizer.hasRomanizableScript(lines) }
    var romanizedLines by remember(lines, showRomaji, hasCjkOrKorean) {
        mutableStateOf<List<String?>>(
            if (!showRomaji || !hasCjkOrKorean) emptyList() else lines.map { MupaLyricsRomanizer.romanize(it.text) },
        )
    }
    LaunchedEffect(lines, showRomaji, hasCjkOrKorean) {
        if (!showRomaji || !hasCjkOrKorean || lines.isEmpty()) return@LaunchedEffect
        val res = MupaLyricsRomanizer.romanizeLinesOnline(lines)
        res.onSuccess { upgraded ->
            if (upgraded.size == lines.size) {
                romanizedLines = upgraded
            }
        }
    }

    val translationLang = LocalMupaLanguage.current.bcp47Tag
    var translatedLines by remember(lines, translationLang) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(lines, showTranslation, translationLang) {
        if (!showTranslation || lines.isEmpty()) return@LaunchedEffect
        if (translatedLines.size == lines.size) return@LaunchedEffect
        val res = MupaLyricsTranslator.translateLines(lines, targetLang = translationLang)
        res.onSuccess { translatedLines = it }
    }

    Box(modifier = modifier) {
        // Sapuan kata hanya menggambar ulang tanpa bergeser, jadi layar harus diminta tetap di laju puncaknya.
        val isSweeping = !isPlain && isAppForeground && isPlaying && !isThermalSaver && activeIndex >= 0
        val viewportHeightDp = with(LocalDensity.current) { viewportHeightPx.toDp() }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height }
                .then(if (isSweeping) Modifier.preferredFrameRate(FrameRateCategory.High) else Modifier)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val topFade = if (isLandscapeMode && !isCinemaScale) {
                        (size.height * 0.04f).coerceIn(8f, 20f)
                    } else {
                        (size.height * 0.11f).coerceIn(24f, 88f)
                    }
                    val bottomFade = if (isLandscapeMode && !isCinemaScale) {
                        (size.height * 0.15f).coerceIn(32f, 84f)
                    } else {
                        (size.height * 0.11f).coerceIn(24f, 88f)
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startY = 0f,
                            endY = topFade,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - bottomFade,
                            endY = size.height,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentPadding = if (isLandscapeMode && !isCinemaScale) {
                PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 140.dp)
            } else {
                val horizontalPad = if (isCinemaScale) 24.dp else 6.dp
                PaddingValues(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = if (isCinemaScale) 80.dp else 44.dp,
                    bottom = if (viewportHeightPx > 0) (viewportHeightDp * 0.42f).coerceIn(140.dp, 260.dp) else 160.dp,
                )
            },
            verticalArrangement = Arrangement.spacedBy(
                when {
                    isCinemaScale -> 28.dp
                    isLandscapeMode -> 20.dp
                    else -> 24.dp
                },
            ),
        ) {
            if (isIntroInstrumental) {
                item(key = "lyrics_intro_dots", contentType = "lyrics_intro") {
                    val introProg = if (firstLineTs > 0L) {
                        (liveEffectivePosMs.toFloat() / firstLineTs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    InstrumentalPulseDots(
                        tint = activeAccentColor,
                        centered = isCinemaScale,
                        progress = introProg,
                        isPlaying = isPlaying && isAppForeground && !isThermalSaver,
                    )
                }
            }

            if (isTerminalLyrics) {
                item(key = "tty_lyrics_header") {
                    Text(
                        text = "LYRICS://TTY0 · SYNC=${if (isPlain) "PLAIN" else "LIVE"}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            itemsIndexed(
                items = lines,
                key = { idx, line -> "${idx}_${line.timestampMs}" },
                contentType = { _, _ -> "lyric_line" },
            ) { index, line ->
                val canonicalText = remember(line) { line.canonicalDisplayText() }
                val isActive = !isPlain && index == activeIndex
                val isNext = !isPlain && activeIndex >= 0 && index == activeIndex + 1
                val isPast = !isPlain && activeIndex >= 0 && index < activeIndex
                val lineDistance = if (!isPlain && activeIndex >= 0) kotlin.math.abs(index - activeIndex) else 0

                val targetAlpha = resolveLyricLineBaseAlpha(
                    isPlain = isPlain,
                    isActive = isActive,
                    isNext = isNext,
                    isPast = isPast,
                    lineDistance = lineDistance,
                    userScrolledAway = userScrolledAway,
                    isLandscapeMode = isLandscapeMode,
                    isCinemaScale = isCinemaScale,
                    isBackgroundVocal = line.isBackgroundVocal,
                )
                val targetScale = when {
                    isPlain -> 1.0f
                    isActive -> 1.0f
                    isNext -> 0.985f
                    else -> 0.965f
                }
                // Lyrics Stage 3.0 (v3.1): depth-of-field blur halus pada baris non-aktif (Android 12+),
                // otomatis hilang jadi 0dp saat user scroll manual agar tetap tajam saat mencari baris.
                val canDepthBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !appearance.isPerformanceMode &&
                    !isThermalSaver &&
                    !isPlain &&
                    activeIndex >= 0 &&
                    !userScrolledAway
                val targetBlurDp = when {
                    !canDepthBlur || lineDistance == 0 -> 0.dp
                    isLandscapeMode && !isCinemaScale && isNext -> 0.dp
                    isLandscapeMode && !isCinemaScale && !isPast && lineDistance == 2 -> 0.6.dp
                    isLandscapeMode && !isCinemaScale -> 1.4.dp
                    lineDistance == 1 -> 1.1.dp
                    lineDistance == 2 -> 2.1.dp
                    else -> 3.0.dp
                }

                val animAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = MupaMotion.standardTween(240),
                    label = "lyrAlpha_$index",
                )
                val animScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = MupaMotion.emphasizedTween(280),
                    label = "lyrScale_$index",
                )
                val animBlurDp by animateDpAsState(
                    targetValue = targetBlurDp,
                    animationSpec = MupaMotion.standardTween(260),
                    label = "lyrBlur_$index",
                )
                val baseInactiveColor = Color.White.copy(alpha = animAlpha)

                // v3.8.0 Fix: Titik 3 interlude HANYA muncul saat jeda instrumental BENAR-BENAR nyata (tidak pernah saat vokal masih menyanyi!)
                val nextLineTs = lines.getOrNull(index + 1)?.timestampMs
                val trimmedLine = line.text.trim()
                val isExplicitInstrumentalMarker = trimmedLine.isEmpty() || trimmedLine in setOf("♪", "♫", "...", "…", "•", "🎵")
                val (hasLongInterludeAfter, interludeProgress) = if (!isActive || nextLineTs == null) {
                    false to 0f
                } else if (isExplicitInstrumentalMarker) {
                    val gapDur = nextLineTs - line.timestampMs
                    val gapStart = line.timestampMs + 250L
                    val gapEnd = nextLineTs - 450L
                    val active = gapDur >= 4_000L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                } else if (line.wordTimings.isNotEmpty()) {
                    // Word-synced: kita tahu waktu berakhir kata terakhir secara eksak
                    val exactEndMs = line.wordTimings.maxOf { it.endMs }
                    val trueSilenceMs = nextLineTs - exactEndMs
                    val gapStart = exactEndMs + 700L
                    val gapEnd = nextLineTs - 600L
                    val active = trueSilenceMs >= 5_500L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                } else {
                    // Line-synced tanpa word-timing: hanya tampil pada jeda solo/bridge besar (>= 13 detik) setelah vokal pasti selesai
                    val lineToNextMs = nextLineTs - line.timestampMs
                    val safeVocalFinishMs = line.timestampMs + (trimmedLine.length * 145L).coerceIn(6_500L, 9_000L)
                    val gapStart = safeVocalFinishMs
                    val gapEnd = nextLineTs - 650L
                    val active = lineToNextMs >= 13_000L && (gapEnd - gapStart) >= 4_500L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val effectiveLineAlign = when {
                        isCinemaScale -> TextAlign.Center
                        line.isSecondaryVoice -> TextAlign.End
                        else -> textAlign
                    }
                    val rowTextStyle = when {
                        line.isBackgroundVocal -> bgTextStyle
                        canonicalText.length > 110 -> extraLongTextStyle
                        canonicalText.length >= 68 -> longTextStyle
                        else -> mainTextStyle
                    }
                    val hasSubLines = !romanizedLines.getOrNull(index).isNullOrBlank() ||
                        (showTranslation && !translatedLines.getOrNull(index).isNullOrBlank())
                    val adaptiveBottomPad = when {
                        line.isBackgroundVocal -> 4.dp
                        canonicalText.length > 110 -> if (hasSubLines) 18.dp else 14.dp
                        canonicalText.length >= 68 -> if (hasSubLines) 14.dp else 10.dp
                        hasSubLines -> 8.dp
                        else -> 4.dp
                    }

                    // Mupa v3.7.0 + v5.5.0 + v6.3.0: Duet right-align (`v2`) + vokal latar (`x-bg`) + Adaptive Long-Line Spacing!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isActive) Modifier.testTag("mupa_lyrics_active_line") else Modifier)
                            .combinedClickable(
                                enabled = !isPlain || onLongPressLine != null,
                                onClick = {
                                    if (!isPlain) {
                                        userScrolledAway = false
                                        lyricHaptics.tick()
                                        onSeekTo(line.timestampMs)
                                    }
                                },
                                onLongClick = onLongPressLine?.let { cb ->
                                    {
                                        lyricHaptics.confirm()
                                        cb(index)
                                    }
                                },
                            )
                            .padding(
                                start = when {
                                    isCinemaScale -> 16.dp
                                    line.isSecondaryVoice -> 30.dp
                                    else -> 4.dp
                                },
                                end = when {
                                    isCinemaScale -> 16.dp
                                    line.isSecondaryVoice -> 4.dp
                                    else -> 30.dp
                                },
                                top = if (line.isBackgroundVocal) 2.dp else 4.dp,
                                bottom = adaptiveBottomPad,
                            )
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                if (allowStagger) {
                                    translationY = lyricsStagger.computeOffsetPx(
                                        lineIndex = index,
                                        nowNanos = staggerFrameNanos.longValue,
                                        density = density,
                                    )
                                }
                                clip = false
                                transformOrigin = when {
                                    isCinemaScale -> TransformOrigin(0.5f, 0f)
                                    line.isSecondaryVoice -> TransformOrigin(1f, 0f)
                                    else -> TransformOrigin(0f, 0f)
                                }
                            }
                            .then(
                                if (animBlurDp > 0.1.dp) {
                                    Modifier.blur(radius = animBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                } else {
                                    Modifier
                                },
                            ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isTerminalLyrics) {
                            val totalSec = (line.timestampMs / 1000L).coerceAtLeast(0L)
                            val mm = (totalSec / 60L).toString().padStart(2, '0')
                            val ss = (totalSec % 60L).toString().padStart(2, '0')
                            val ttyLine = if (isActive) {
                                "> [$mm:$ss] ${line.text} █"
                            } else {
                                "  [$mm:$ss] ${line.text}"
                            }
                            Text(
                                text = ttyLine,
                                style = rowTextStyle.copy(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = (textSize * 0.78f),
                                    lineHeight = (lineHeight * 0.84f),
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = animAlpha * 0.62f)
                                },
                                textAlign = TextAlign.Start,
                            )
                        } else {
                            // Satu jalur composable & satu layout teks untuk semua status (upcoming/active/past/plain).
                            // Highlight karaoke & glow hanya berjalan di tahap draw dengan fade-out halus.
                            MupaKaraokeSweepText(
                                line = line,
                                isActive = isActive,
                                isPast = isPast,
                                nextLineTimestampMs = nextLineTs,
                                positionProvider = positionProvider,
                                offsetMs = offsetMs,
                                playbackSpeed = playbackSpeed,
                                isPlaying = isPlaying,
                                isAppForeground = isAppForeground,
                                isThermalSaver = isThermalSaver,
                                litColor = if (line.isBackgroundVocal) activeAccentColor.copy(alpha = 0.82f) else activeAccentColor,
                                baseColor = baseInactiveColor,
                                textStyle = rowTextStyle,
                                glowShadow = activeGlowShadow,
                                textAlign = effectiveLineAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val romajiText = romanizedLines.getOrNull(index)
                        LyricSubLine(romajiText) { shownText ->
                            Text(
                                text = shownText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (isCinemaScale) 15.sp else 13.sp,
                                    lineHeight = if (isCinemaScale) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (isActive) {
                                    activeAccentColor.copy(alpha = 0.86f)
                                } else {
                                    baseInactiveColor.copy(alpha = (animAlpha * 0.72f).coerceIn(0.18f, 0.65f))
                                },
                                textAlign = effectiveLineAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val translatedText = if (showTranslation) translatedLines.getOrNull(index) else null
                        LyricSubLine(translatedText) { shownText ->
                            Text(
                                text = shownText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (isCinemaScale) 14.5.sp else 13.sp,
                                    lineHeight = if (isCinemaScale) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = if (isActive) {
                                    Color.White.copy(alpha = 0.58f)
                                } else {
                                    baseInactiveColor.copy(alpha = (animAlpha * 0.48f).coerceIn(0.12f, 0.34f))
                                },
                                textAlign = effectiveLineAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (hasLongInterludeAfter) {
                        InstrumentalPulseDots(
                            tint = activeAccentColor.copy(alpha = 0.90f),
                            centered = isCinemaScale,
                            progress = interludeProgress,
                            isPlaying = isPlaying && isAppForeground && !isThermalSaver,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = userScrolledAway && !isPlain && activeIndex >= 0,
            enter = fadeIn(MupaMotion.standardTween(180)),
            exit = fadeOut(MupaMotion.standardTween(160)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MupaPalette.Surface2.copy(alpha = 0.90f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable {
                        userScrolledAway = false
                        val targetOffset = if (isLandscapeMode && !isCinemaScale) {
                            (viewportHeightPx * 0.06f).toInt()
                        } else {
                            (viewportHeightPx * 0.32f).toInt()
                        }
                        val extraHeaderItems = (if (isIntroInstrumental) 1 else 0) + (if (isTerminalLyrics) 1 else 0)
                        val lazyItemIndex = activeIndex.coerceAtLeast(0) + extraHeaderItems
                        scope.launch {
                            listState.animateScrollToItem(index = lazyItemIndex, scrollOffset = -targetOffset)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = mupaTr(
                        id = "Kembali ke baris aktif",
                        en = "Back to active line",
                        zh = "回到当前行",
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = mupaTr(id = "Ikuti", en = "Sync", zh = "跟随"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}

/** Romaji dan terjemahan membuka dan menutup halus saat tombolnya diketuk. */
@Composable
private fun LyricSubLine(text: String?, content: @Composable (String) -> Unit) {
    var last by remember { mutableStateOf(text.orEmpty()) }
    if (!text.isNullOrBlank()) last = text
    AnimatedVisibility(
        visible = !text.isNullOrBlank(),
        enter = expandVertically(MupaMotion.emphasizedTween(260)) + fadeIn(MupaMotion.standardTween(260)),
        exit = shrinkVertically(MupaMotion.emphasizedTween(220)) + fadeOut(MupaMotion.standardTween(140)),
    ) { content(last) }
}
