package com.xeno.mupa.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.haptic.rememberMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaHapticEnabled
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.HapticIntensity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

private val STYLE_CARD_GAP_DP = 18.dp
private val STYLE_CARD_CORNER_DP = 34.dp
private val STAGE_OBSIDIAN_COLOR = Color(0xFF07070B)
private val CHARCOAL_INK_COLOR = Color(0xFF0E1116)

private enum class SelectorGestureMode {
    UNDECIDED,
    HORIZONTAL,
    VERTICAL_PULL,
}

/**
 * Pure layout math helper for the live zoom-out Full Player style selector.
 *
 * Maps a continuous expansion `progress` (`0f` = full screen, `1f` = zoomed-out carousel)
 * into identical card transforms shared by the live Full Player layer, non-live preview cards,
 * border overlay, and gesture hit-testing.
 */
internal data class MupaStyleCardGeometry(
    val progress: Float,
    val widthPx: Float,
    val heightPx: Float,
    val gapPx: Float,
) {
    val isLandscape: Boolean = widthPx > heightPx
    val restingScale: Float = if (isLandscape) 0.56f else 0.68f
    val restingCenterYFrac: Float = if (isLandscape) 0.485f else 0.495f
    val scale: Float = 1f + (restingScale - 1f) * progress
    val cardW: Float = widthPx * scale
    val cardH: Float = heightPx * scale
    val stride: Float = cardW + gapPx
    val centerY: Float = heightPx / 2f + (restingCenterYFrac * heightPx - heightPx / 2f) * progress

    val restingCardH: Float = heightPx * restingScale
    val restingCenterY: Float = restingCenterYFrac * heightPx
    val restingBottomPx: Float = restingCenterY + restingCardH / 2f

    fun centerX(page: Int, position: Float): Float =
        widthPx / 2f + (page - position) * stride

    fun isVisible(page: Int, position: Float): Boolean =
        abs(centerX(page, position) - widthPx / 2f) < widthPx / 2f + cardW / 2f
}

/**
 * State controller for Mupa's live zoom-out Full Player style selector.
 *
 * Drives both `selectorProgress` (zoom-out depth) and `pagePosition` (continuous horizontal
 * carousel scroll) through Compose `Animatable` instances so every frame updates strictly
 * inside `graphicsLayer` at 120 Hz without recomposing the live Full Player.
 */
@Stable
class MupaStyleSelectorState(
    private val scope: CoroutineScope,
) {
    var isOpen by mutableStateOf(false)
    var liveStyleIndex by mutableIntStateOf(0)
    var pendingCommittedStyle by mutableStateOf<FullPlayerStyle?>(null)

    val selectorProgress = Animatable(0f)
    val pagePosition = Animatable(0f)

    val isVisible: Boolean
        get() = isOpen || selectorProgress.value > 0.0005f

    private var transitionJob: Job? = null

    fun open(currentStyle: FullPlayerStyle) {
        transitionJob?.cancel()
        pendingCommittedStyle = null
        liveStyleIndex = currentStyle.ordinal
        isOpen = true
        transitionJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            pagePosition.snapTo(currentStyle.ordinal.toFloat())
            // Warm up non-live preview composition for 1 frame while e == 0f so zoom-out starts at 120 Hz without frame drops
            withFrameNanos { }
            selectorProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.96f, stiffness = 250f),
            )
        }
    }

    fun dismiss() {
        if (!isOpen && selectorProgress.value <= 0.001f) return
        transitionJob?.cancel()
        val targetPage = liveStyleIndex.toFloat()
        transitionJob = scope.launch {
            coroutineScope {
                if (abs(pagePosition.value - targetPage) > 0.001f) {
                    launch {
                        pagePosition.animateTo(
                            targetValue = targetPage,
                            animationSpec = spring(dampingRatio = 0.94f, stiffness = 320f),
                        )
                    }
                }
                launch {
                    selectorProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.96f, stiffness = 310f),
                    )
                }
            }
            isOpen = false
        }
    }

    fun commit(
        style: FullPlayerStyle,
        onApply: (FullPlayerStyle) -> Unit,
    ) {
        transitionJob?.cancel()
        pendingCommittedStyle = style
        liveStyleIndex = style.ordinal
        onApply(style)
        transitionJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            pagePosition.snapTo(style.ordinal.toFloat())
            selectorProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.96f, stiffness = 320f),
            )
            isOpen = false
        }
    }

    fun snapReset() {
        transitionJob?.cancel()
        pendingCommittedStyle = null
        isOpen = false
        transitionJob = scope.launch {
            selectorProgress.snapTo(0f)
        }
    }

    internal fun cancelActiveTransition() {
        transitionJob?.cancel()
        transitionJob = null
    }

    internal fun animateToPage(
        page: Int,
        initialVelocity: Float = 0f,
    ) {
        transitionJob?.cancel()
        transitionJob = scope.launch {
            pagePosition.animateTo(
                targetValue = page.toFloat(),
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                initialVelocity = initialVelocity,
            )
        }
    }

    internal fun springBackToOpen() {
        transitionJob?.cancel()
        transitionJob = scope.launch {
            selectorProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.96f, stiffness = 260f),
            )
        }
    }
}

@Composable
fun rememberMupaStyleSelectorState(): MupaStyleSelectorState {
    val scope = rememberCoroutineScope()
    return remember(scope) { MupaStyleSelectorState(scope) }
}

/**
 * Applies the 120 Hz zoom-out transform directly to the live Full Player surface.
 *
 * Performs zero allocations and applies no clip or transform while `selectorProgress <= 0.0005f`,
 * ensuring zero overhead during normal playback.
 */
fun Modifier.mupaStyleSelectorLivePlayerLayer(
    selectorState: MupaStyleSelectorState,
): Modifier = this.graphicsLayer {
    val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
    if (e <= 0.0005f) return@graphicsLayer

    val g = MupaStyleCardGeometry(
        progress = e,
        widthPx = size.width,
        heightPx = size.height,
        gapPx = STYLE_CARD_GAP_DP.toPx(),
    )
    scaleX = g.scale
    scaleY = g.scale
    translationX = g.centerX(selectorState.liveStyleIndex, selectorState.pagePosition.value) - size.width / 2f
    translationY = g.centerY - size.height / 2f
    val cornerPx = (STYLE_CARD_CORNER_DP.toPx() * e) / g.scale.coerceAtLeast(0.01f)
    shape = RoundedCornerShape(cornerPx)
    clip = true
}

/**
 * Solid pure-black stage backdrop rendered behind the zoomed-out live Full Player layer (Mochy pattern):
 * Langsung menghitam pekat penuh (alpha = 1f) sejak frame pertama begitu Style Selector terbuka,
 * sehingga halaman Beranda/Pustaka di belakang 100% tertutup rapi tanpa pernah bocor di celah tepi kartu.
 */
@Composable
fun MupaStyleSelectorBackdrop(
    selectorState: MupaStyleSelectorState,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (!selectorState.isVisible) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    )
}

/**
 * Live Full-Screen Zoom-Out Style Selector overlay.
 *
 * The active Full Player sits live in `selectorState.liveStyleIndex`; every other style renders
 * its genuine full-screen UI via `previewContent` transformed with identical `MupaStyleCardGeometry`
 * inside `graphicsLayer`.
 */
@Composable
fun MupaFullPlayerStylePickerOverlay(
    selectorState: MupaStyleSelectorState,
    currentStyle: FullPlayerStyle,
    accentColor: Color,
    onSelectStyle: (FullPlayerStyle) -> Unit,
    previewContent: @Composable (FullPlayerStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!selectorState.isVisible) return

    val styles = remember { FullPlayerStyle.entries }
    if (styles.isEmpty()) return

    BackHandler(enabled = selectorState.isOpen) {
        selectorState.dismiss()
    }

    LaunchedEffect(currentStyle, selectorState.isOpen) {
        if (selectorState.isOpen) {
            selectorState.liveStyleIndex = currentStyle.ordinal
        }
    }

    val haptics = rememberMupaHaptics(
        enabled = LocalMupaHapticEnabled.current,
        intensity = HapticIntensity.MID,
    )
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val latestOnSelectStyle by rememberUpdatedState(onSelectStyle)
    val latestHaptics by rememberUpdatedState(haptics)

    val focusedIndex by remember(styles) {
        derivedStateOf {
            selectorState.pagePosition.value.roundToInt().coerceIn(0, styles.lastIndex)
        }
    }
    val focusedStyle = styles[focusedIndex]

    var lastTickedIndex by remember(selectorState.isOpen) {
        mutableIntStateOf(selectorState.liveStyleIndex.coerceIn(0, styles.lastIndex))
    }
    var programmaticTargetIndex by remember(selectorState.isOpen) {
        mutableIntStateOf(-1)
    }

    LaunchedEffect(focusedIndex, selectorState.isOpen) {
        if (!selectorState.isOpen || selectorState.selectorProgress.value <= 0.05f) return@LaunchedEffect
        if (programmaticTargetIndex >= 0) {
            if (focusedIndex == programmaticTargetIndex) {
                programmaticTargetIndex = -1
                lastTickedIndex = focusedIndex
            }
            return@LaunchedEffect
        }
        if (focusedIndex != lastTickedIndex) {
            lastTickedIndex = focusedIndex
            latestHaptics.tick()
        }
    }

    val pillContentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.55f) CHARCOAL_INK_COLOR else Color.White
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val gapPx = with(density) { STYLE_CARD_GAP_DP.toPx() }
        val cornerDpPx = with(density) { STYLE_CARD_CORNER_DP.toPx() }
        val commitPullThresholdPx = with(density) { 100.dp.toPx() }
        val pullRangePx = (heightPx * 0.36f).coerceAtLeast(with(density) { 220.dp.toPx() })
        val restingGeometry = remember(widthPx, heightPx, gapPx) {
            MupaStyleCardGeometry(
                progress = 1f,
                widthPx = widthPx,
                heightPx = heightPx,
                gapPx = gapPx,
            )
        }

        // 1. Live-proportioned full-screen preview cards for non-live styles (guarded against duplicate active style).
        styles.forEachIndexed { index, style ->
            if (index != selectorState.liveStyleIndex && style != currentStyle) {
                key(style) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
                                val pos = selectorState.pagePosition.value
                                val g = MupaStyleCardGeometry(
                                    progress = e,
                                    widthPx = size.width,
                                    heightPx = size.height,
                                    gapPx = gapPx,
                                )
                                if (e <= 0.0005f || !g.isVisible(index, pos)) {
                                    alpha = 0f
                                    return@graphicsLayer
                                }
                                val focus = (1f - abs(index - pos)).coerceIn(0f, 1f)
                                val cardScale = g.scale * (0.965f + 0.035f * focus)
                                scaleX = cardScale
                                scaleY = cardScale
                                translationX = g.centerX(index, pos) - size.width / 2f
                                translationY = g.centerY - size.height / 2f
                                val cornerPx = (cornerDpPx * e) / cardScale.coerceAtLeast(0.01f)
                                shape = RoundedCornerShape(cornerPx)
                                clip = true
                                val t = ((e - 0.08f) / 0.52f).coerceIn(0f, 1f)
                                alpha = t * t * (3f - 2f * t)
                            },
                    ) {
                        previewContent(style)
                    }
                }
            }
        }

        // 2. Crisp rounded borders around all visible cards (including the live Full Player slot).
        Canvas(modifier = Modifier.fillMaxSize()) {
            val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
            if (e <= 0.005f) return@Canvas
            val pos = selectorState.pagePosition.value
            val g = MupaStyleCardGeometry(
                progress = e,
                widthPx = size.width,
                heightPx = size.height,
                gapPx = gapPx,
            )
            val strokePx = 1.2.dp.toPx()
            val radiusPx = STYLE_CARD_CORNER_DP.toPx() * e
            val corner = CornerRadius(radiusPx, radiusPx)
            val focusedTint = lerp(Color.White, accentColor, 0.24f)

            for (index in styles.indices) {
                if (!g.isVisible(index, pos)) continue
                val cx = g.centerX(index, pos)
                val left = cx - g.cardW / 2f
                val top = g.centerY - g.cardH / 2f
                val focus = 1f - abs(index - pos).coerceIn(0f, 1f)
                val borderColor = lerp(
                    Color.White.copy(alpha = 0.14f * e),
                    focusedTint.copy(alpha = 0.30f * e),
                    focus,
                )
                drawRoundRect(
                    color = borderColor,
                    topLeft = Offset(left, top),
                    size = Size(g.cardW, g.cardH),
                    cornerRadius = corner,
                    style = Stroke(width = strokePx),
                )
            }
        }

        // 3. Full-screen 120 Hz gesture capture layer (horizontal swipe, pull-down commit, card tap).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx, gapPx, styles.size) {
                    val lastIndex = styles.lastIndex

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!selectorState.isOpen || selectorState.selectorProgress.value <= 0.08f) {
                            return@awaitEachGesture
                        }

                        val downPos = down.position
                        val velocityTracker = VelocityTracker().apply {
                            addPosition(down.uptimeMillis, downPos)
                        }
                        var mode = SelectorGestureMode.UNDECIDED
                        var totalDx = 0f
                        var totalDy = 0f
                        var dragStartProgress = selectorState.selectorProgress.value
                        val touchSlop = viewConfiguration.touchSlop
                        var lastPos = downPos
                        var cancelled = false

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                cancelled = true
                                break
                            }

                            if (!change.pressed) {
                                lastPos = change.position
                                change.consume()
                                break
                            }

                            val delta = change.position - change.previousPosition
                            lastPos = change.position
                            totalDx += delta.x
                            totalDy += delta.y
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            if (mode == SelectorGestureMode.UNDECIDED && hypot(totalDx, totalDy) > touchSlop) {
                                if (abs(totalDx) >= abs(totalDy)) {
                                    mode = SelectorGestureMode.HORIZONTAL
                                    programmaticTargetIndex = -1
                                    selectorState.cancelActiveTransition()
                                } else {
                                    mode = SelectorGestureMode.VERTICAL_PULL
                                    dragStartProgress = selectorState.selectorProgress.value
                                    selectorState.cancelActiveTransition()
                                }
                            }

                            when (mode) {
                                SelectorGestureMode.HORIZONTAL -> {
                                    change.consume()
                                    val g = MupaStyleCardGeometry(
                                        progress = selectorState.selectorProgress.value.coerceIn(0f, 1f),
                                        widthPx = widthPx,
                                        heightPx = heightPx,
                                        gapPx = gapPx,
                                    )
                                    val currentPage = selectorState.pagePosition.value
                                    val rawStep = -delta.x / g.stride.coerceAtLeast(1f)
                                    val overscrolling = (currentPage < 0f && rawStep < 0f) ||
                                        (currentPage > lastIndex.toFloat() && rawStep > 0f)
                                    val nextPage = (currentPage + if (overscrolling) rawStep * 0.3f else rawStep)
                                        .coerceIn(-0.45f, lastIndex + 0.45f)
                                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        selectorState.pagePosition.snapTo(nextPage)
                                    }
                                }

                                SelectorGestureMode.VERTICAL_PULL -> {
                                    change.consume()
                                    val pullDownPx = (change.position.y - downPos.y).coerceAtLeast(0f)
                                    val nextProgress = (dragStartProgress - pullDownPx / pullRangePx)
                                        .coerceIn(0.08f, 1f)
                                    coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        selectorState.selectorProgress.snapTo(nextProgress)
                                    }
                                }

                                SelectorGestureMode.UNDECIDED -> Unit
                            }
                        }

                        if (cancelled) {
                            when (mode) {
                                SelectorGestureMode.HORIZONTAL -> {
                                    val snapPage = selectorState.pagePosition.value
                                        .roundToInt()
                                        .coerceIn(0, lastIndex)
                                    selectorState.animateToPage(snapPage)
                                }

                                SelectorGestureMode.VERTICAL_PULL -> selectorState.springBackToOpen()
                                SelectorGestureMode.UNDECIDED -> Unit
                            }
                            return@awaitEachGesture
                        }

                        when (mode) {
                            SelectorGestureMode.HORIZONTAL -> {
                                val vx = velocityTracker.calculateVelocity().x
                                val g = MupaStyleCardGeometry(
                                    progress = selectorState.selectorProgress.value.coerceIn(0f, 1f),
                                    widthPx = widthPx,
                                    heightPx = heightPx,
                                    gapPx = gapPx,
                                )
                                val current = selectorState.pagePosition.value
                                val pageVelocity = (-vx / g.stride.coerceAtLeast(1f)).coerceIn(-6f, 6f)
                                val targetPage = when {
                                    vx < -380f -> ceil(current + 0.01f).toInt()
                                    vx > 380f -> floor(current - 0.01f).toInt()
                                    else -> current.roundToInt()
                                }.coerceIn(0, lastIndex)

                                if (targetPage != lastTickedIndex) {
                                    lastTickedIndex = targetPage
                                    programmaticTargetIndex = targetPage
                                    latestHaptics.tick()
                                }
                                selectorState.animateToPage(
                                    page = targetPage,
                                    initialVelocity = pageVelocity,
                                )
                            }

                            SelectorGestureMode.VERTICAL_PULL -> {
                                val vy = velocityTracker.calculateVelocity().y
                                val pullDownPx = lastPos.y - downPos.y
                                if (pullDownPx > commitPullThresholdPx || vy > 1200f) {
                                    val targetIdx = selectorState.pagePosition.value
                                        .roundToInt()
                                        .coerceIn(0, lastIndex)
                                    latestHaptics.confirm()
                                    selectorState.commit(styles[targetIdx], latestOnSelectStyle)
                                } else {
                                    selectorState.springBackToOpen()
                                }
                            }

                            SelectorGestureMode.UNDECIDED -> {
                                val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
                                val pos = selectorState.pagePosition.value
                                val g = MupaStyleCardGeometry(e, widthPx, heightPx, gapPx)
                                val cardTop = g.centerY - g.cardH / 2f
                                val cardBottom = g.centerY + g.cardH / 2f

                                if (lastPos.y in cardTop..cardBottom) {
                                    val hitIndex = styles.indices.firstOrNull { idx ->
                                        val cx = g.centerX(idx, pos)
                                        lastPos.x in (cx - g.cardW / 2f)..(cx + g.cardW / 2f)
                                    }
                                    if (hitIndex != null) {
                                        val centeredIndex = pos.roundToInt().coerceIn(0, lastIndex)
                                        if (hitIndex == centeredIndex) {
                                            latestHaptics.confirm()
                                            selectorState.commit(styles[hitIndex], latestOnSelectStyle)
                                        } else {
                                            lastTickedIndex = hitIndex
                                            programmaticTargetIndex = hitIndex
                                            latestHaptics.tick()
                                            selectorState.animateToPage(hitIndex)
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        )

        // 4. Top header (slides down from top with selectorProgress).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(
                    horizontal = 16.dp,
                    vertical = if (restingGeometry.isLandscape) 6.dp else 10.dp,
                )
                .graphicsLayer {
                    val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
                    alpha = ((e - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    translationY = (1f - e) * (-26.dp.toPx())
                },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptics.click()
                        selectorState.dismiss()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = mupaTr(id = "Kembali", en = "Back", zh = "返回"),
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 52.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = mupaTr(id = "Gaya Pemutar", en = "Player Style", zh = "播放器样式"),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedContent(
                    targetState = focusedStyle,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enterOffset = { fullHeight: Int -> if (forward) fullHeight / 2 else -fullHeight / 2 }
                        val exitOffset = { fullHeight: Int -> if (forward) -fullHeight / 2 else fullHeight / 2 }
                        (slideInVertically(tween(220), enterOffset) + fadeIn(tween(200)))
                            .togetherWith(slideOutVertically(tween(180), exitOffset) + fadeOut(tween(140)))
                    },
                    label = "styleHeaderSubtitle",
                ) { style ->
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = lerp(Color.White, accentColor, 0.30f).copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 5. Bottom dock (slides up below restingBottomPx + 18.dp with selectorProgress).
        val remainingBelowCardDp = with(density) { (heightPx - restingGeometry.restingBottomPx).toDp() }
        val dockTopDp = with(density) {
            restingGeometry.restingBottomPx.toDp() + if (restingGeometry.isLandscape) 10.dp else 18.dp
        }
        val anchorToBottom = remainingBelowCardDp < 108.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (anchorToBottom) {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 10.dp)
                    } else {
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = dockTopDp)
                            .navigationBarsPadding()
                    },
                )
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    val e = selectorState.selectorProgress.value.coerceIn(0f, 1f)
                    alpha = ((e - 0.12f) / 0.88f).coerceIn(0f, 1f)
                    translationY = (1f - e) * 32.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (restingGeometry.isLandscape) 6.dp else 10.dp),
        ) {
            // Page indicator dots (22.dp active pill vs 7.dp inactive dot).
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                styles.forEachIndexed { index, _ ->
                    val isSelected = focusedIndex == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 7.dp,
                        animationSpec = tween(durationMillis = 200),
                        label = "styleDotWidth",
                    )
                    val dotColor by animateColorAsState(
                        targetValue = if (isSelected) accentColor else Color.White.copy(alpha = 0.34f),
                        animationSpec = tween(durationMillis = 200),
                        label = "styleDotColor",
                    )
                    Box(
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (index != focusedIndex) {
                                    lastTickedIndex = index
                                    programmaticTargetIndex = index
                                    haptics.tick()
                                    selectorState.animateToPage(index)
                                }
                            }
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .height(7.dp)
                                .width(dotWidth)
                                .clip(CircleShape)
                                .background(dotColor),
                        )
                    }
                }
            }

            // 1-line description of the focused style.
            AnimatedContent(
                targetState = focusedStyle,
                transitionSpec = {
                    fadeIn(tween(180)).togetherWith(fadeOut(tween(120)))
                },
                label = "styleDockDescription",
            ) { style ->
                Text(
                    text = localizedStyleDescription(style),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }

            // Primary pill button.
            val isCurrentlyActive = focusedStyle == currentStyle
            Button(
                onClick = {
                    haptics.confirm()
                    selectorState.commit(focusedStyle, onSelectStyle)
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = pillContentColor,
                ),
                contentPadding = PaddingValues(
                    horizontal = 24.dp,
                    vertical = if (restingGeometry.isLandscape) 8.dp else 11.dp,
                ),
                modifier = Modifier.widthIn(min = 192.dp),
            ) {
                if (isCurrentlyActive) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (isCurrentlyActive) {
                        mupaTr(id = "Selesai", en = "Done", zh = "完成")
                    } else {
                        mupaTr(
                            id = "Pakai ${focusedStyle.displayName}",
                            en = "Use ${focusedStyle.displayName}",
                            zh = "应用 ${focusedStyle.displayName}",
                        )
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun localizedStyleDescription(style: FullPlayerStyle): String = when (style) {
    FullPlayerStyle.MUPA_AURA -> mupaTr(
        id = style.description,
        en = "Mupa signature — framed cover with Ultra Dynamic aura",
        zh = "Mupa 经典 — 精致边框封面配超动态光晕",
    )
    FullPlayerStyle.FULL_BLEED -> mupaTr(
        id = style.description,
        en = "Edge-to-edge cover blending smoothly into controls",
        zh = "沉浸全幅 — 封面无边延伸并柔和融入控制区",
    )
    FullPlayerStyle.VINYL_TURNTABLE -> mupaTr(
        id = style.description,
        en = "Large vinyl disc on left with 120 Hz sheen & tonearm",
        zh = "黑胶唱盘 — 左侧大唱盘配 120 Hz 光泽与唱臂",
    )
}
