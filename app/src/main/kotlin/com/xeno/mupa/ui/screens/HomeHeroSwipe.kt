package com.xeno.mupa.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hero Beranda sebagai deretan halaman bernomor. Sampul, judul, dan warna semuanya digambar dari [position], jadi tidak
 * ada serah terima antara jari dan animasi yang bisa meloncat. Nomor halaman tidak pernah diatur ulang selama hero tampil.
 *
 * Hanya dipakai dari main thread.
 */
@Stable
internal class HeroSwipeState(page: HomeHeroPage, private var queueIndex: Int) {
    /** Halaman yang berada di tengah layar; pecahan berarti sedang di antara dua halaman. */
    var position by mutableFloatStateOf(0f)
        private set

    /** Halaman tujuan, langsung berganti begitu lagunya diganti. */
    var current by mutableIntStateOf(0)
        private set

    var isDragging = false
        private set

    private val pages = mutableStateMapOf(0 to page)
    private val loadedArt = mutableStateMapOf<Int, String>()
    private var pageAtQueueIndex: (Int) -> HomeHeroPage? = { null }
    private var requestedDirection = 0
    private var dragOrigin = 0f
    private var motion: Job? = null

    /** Halaman yang perlu disusun: tujuan, kedua tetangganya, dan apa pun yang masih terlihat. */
    val slots: List<Int> by derivedStateOf {
        val left = floor(position).toInt()
        setOf(current - 1, current, current + 1, left, left + 1).filter { it in pages }.sorted()
    }

    /** Halaman yang paling banyak terlihat; dasar warna latar. */
    val nearest: HomeHeroPage by derivedStateOf { pages[position.roundToInt()] ?: pages.getValue(current) }

    fun page(slot: Int): HomeHeroPage? = pages[slot]

    fun onArtLoaded(slot: Int, url: String) {
        loadedArt[slot] = url
    }

    /** Menyamakan dengan lagu di pemutar. Mengembalikan true bila lagunya berganti dan hero perlu bergeser. */
    fun show(page: HomeHeroPage, index: Int, pageAt: (Int) -> HomeHeroPage?): Boolean {
        pageAtQueueIndex = pageAt
        val moves = pages[current]?.id != page.id
        if (moves) current += if (requestedDirection != 0) requestedDirection else if (index < queueIndex) -1 else 1
        requestedDirection = 0
        queueIndex = index
        pages[current] = page
        refreshNeighbours()
        return moves
    }

    /** Menjadikan tetangga sebagai tujuan. False bila belum diketahui, misalnya di ujung antrean. */
    fun moveTo(direction: Int): Boolean {
        if (current + direction !in pages) {
            requestedDirection = direction
            return false
        }
        current += direction
        queueIndex += direction
        refreshNeighbours()
        return true
    }

    fun grab() {
        motion?.cancel()
        isDragging = true
        dragOrigin = position
    }

    /** [distance] dalam lebar halaman, positif ke kanan. Tanpa tetangga di sisi itu, geserannya tertahan. */
    fun dragTo(distance: Float) {
        val low = min(dragOrigin, if (current - 1 in pages) current - 1f else current.toFloat())
        val high = max(dragOrigin, if (current + 1 in pages) current + 1f else current.toFloat())
        val wanted = dragOrigin - distance
        position = when {
            wanted < low -> low + (wanted - low) * 0.25f
            wanted > high -> high + (wanted - high) * 0.25f
            else -> wanted
        }
    }

    /** Meluncur ke tujuan dari posisi sekarang, meneruskan [velocity] (halaman per detik). */
    fun settle(scope: CoroutineScope, velocity: Float = 0f, waitForArt: Boolean = false) {
        isDragging = false
        motion?.cancel()
        motion = scope.launch {
            if (waitForArt) withTimeoutOrNull(ART_WAIT_MS) { snapshotFlow { isArtLoaded(current) }.first { it } }
            val target = current.toFloat()
            val from = position
            if (from != target) {
                animate(from, target, velocity.coerceIn(-MAX_SPEED, MAX_SPEED), SettleSpring) { value, _ ->
                    // Kecepatan tinggi boleh mempercepat, tetapi tidak boleh melewati tujuan.
                    position = if (target > from) min(value, target) else max(value, target)
                }
            }
            position = target
            refreshNeighbours()
            pages.keys.filter { abs(it - current) > 1 }.forEach {
                pages.remove(it)
                loadedArt.remove(it)
            }
        }
    }

    private fun isArtLoaded(slot: Int): Boolean {
        val url = pages[slot]?.artworkUrl
        return url.isNullOrBlank() || loadedArt[slot] == url
    }

    private fun refreshNeighbours() {
        for (side in intArrayOf(-1, 1)) {
            val slot = current + side
            // Yang masih terlihat tidak diganti di tengah gerakan.
            if (slot in pages && abs(slot - position) < 1f) continue
            val page = pageAtQueueIndex(queueIndex + side)
            if (page == null) pages.remove(slot) else pages[slot] = page
        }
    }

    private companion object {
        const val ART_WAIT_MS = 600L
        const val MAX_SPEED = 12f
        val SettleSpring = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, visibilityThreshold = 0.0005f)
    }
}

/** Geser untuk ganti lagu: cukup jauh, atau pendek tetapi cepat. Boleh menyela geseran yang belum selesai. */
internal fun Modifier.heroSwipe(
    state: HeroSwipeState,
    scope: CoroutineScope,
    onSkip: (direction: Int) -> Unit,
): Modifier = pointerInput(state) {
    val deadZone = 8.dp.toPx()
    val skipDistance = 56.dp.toPx()
    val flingSpeed = 400.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val width = size.width.toFloat().coerceAtLeast(1f)
        val tracker = VelocityTracker().apply { addPointerInputChange(down) }
        var lockedAt = 0f
        var dx = 0f
        try {
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                tracker.addPointerInputChange(change)
                if (!change.pressed) {
                    if (!state.isDragging) break
                    change.consume()
                    val speed = -tracker.calculateVelocity().x
                    val direction = when {
                        dx < 0f && speed >= flingSpeed || dx <= -skipDistance && speed > -flingSpeed -> 1
                        dx > 0f && speed <= -flingSpeed || dx >= skipDistance && speed < flingSpeed -> -1
                        else -> 0
                    }
                    if (direction != 0) state.moveTo(direction)
                    state.settle(scope, velocity = speed / width)
                    if (direction != 0) onSkip(direction)
                    break
                }
                dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                if (!state.isDragging) {
                    if (abs(dx) >= deadZone && abs(dx) > abs(dy) * 1.35f) {
                        // Titik kunci menjadi nol, supaya hero tidak melompat sejauh zona mati.
                        lockedAt = dx
                        state.grab()
                    } else if (abs(dy) >= deadZone && abs(dy) > abs(dx) * 1.25f) {
                        break
                    }
                }
                if (state.isDragging) {
                    change.consume()
                    state.dragTo((dx - lockedAt) / width)
                }
            }
        } finally {
            if (state.isDragging) state.settle(scope)
        }
    }
}

/** Halaman kiri bergerak sedikit lebih lambat, dan tepi halaman kanan memudar di atasnya. */
@Composable
internal fun HeroCovers(
    state: HeroSwipeState,
    background: Color,
    scrollOffset: () -> Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier) {
        state.slots.forEach { slot ->
            val page = state.page(slot) ?: return@forEach
            key(slot) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val offset = slot - state.position
                            translationX = offset * size.width * if (offset > 0f) 1f else LEFT_SPEED
                            translationY = scrollOffset() * 0.5f
                            alpha = if (abs(offset) < 1f) 1f else 0f
                            compositingStrategy = if (seamWidth(offset, size.width, MAX_SEAM.toPx()) > 0.5f) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        }
                        .testTag("mupa_hero_cover_${page.trackId}")
                        .drawWithContent {
                            drawContent()
                            val seam = seamWidth(slot - state.position, size.width, MAX_SEAM.toPx())
                            if (seam > 0.5f) {
                                drawRect(
                                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = seam),
                                    size = Size(seam, size.height),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                        }
                        .background(background),
                    contentAlignment = Alignment.Center,
                ) {
                    HeroCover(page, isCurrent = slot == state.current) { state.onArtLoaded(slot, it) }
                }
            }
        }
    }
}

/** Peralihan hanya selebar bagian yang benar-benar bertumpuk, dan hilang di kedua ujung geseran. */
private fun seamWidth(offset: Float, width: Float, widest: Float): Float =
    if (offset <= 0f || offset >= 1f) 0f else minOf(widest, offset * width, (1f - offset) * (1f - LEFT_SPEED) * width)

@Composable
private fun HeroCover(page: HomeHeroPage, isCurrent: Boolean, onLoaded: (String) -> Unit) {
    val art = page.artworkUrl
    if (art.isNullOrBlank()) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MupaPalette.TextPrimary.copy(alpha = 0.14f),
            modifier = Modifier.size(96.dp),
        )
        return
    }
    val cacheKey = page.trackId?.let { "mupa_cover_$it" }
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(if (art.startsWith("/")) File(art) else art)
            .size(768)
            .apply {
                if (cacheKey != null) {
                    memoryCacheKey(cacheKey)
                    placeholderMemoryCacheKey(cacheKey)
                }
            }
            .crossfade(false)
            .build(),
        contentDescription = if (isCurrent) page.title else null,
        contentScale = ContentScale.Crop,
        onSuccess = { onLoaded(art) },
        onError = { onLoaded(art) },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Judul lama memudar dan judul baru masuk mengikuti geseran. Tingginya ikut berpindah, tidak melompat. */
@Composable
internal fun HeroTitles(state: HeroSwipeState, kickerColor: (HomeHeroPage) -> Color, modifier: Modifier = Modifier) {
    val slots = state.slots.filter { state.page(it) != null }
    Layout(
        content = {
            slots.forEach { slot ->
                val page = state.page(slot) ?: return@forEach
                key(slot) {
                    HeroTitle(
                        page,
                        kickerColor(page),
                        Modifier
                            .graphicsLayer {
                                val offset = slot - state.position
                                alpha = (1f - 1.5f * abs(offset)).coerceIn(0f, 1f)
                                translationX = offset * size.width * 0.6f
                            }
                            .testTag("mupa_hero_title_${page.trackId}")
                            .then(if (slot == state.current) Modifier else Modifier.clearAndSetSemantics {}),
                    )
                }
            }
        },
        modifier = modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val placed = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val height = if (placed.all { it.height == placed.first().height }) {
            placed.firstOrNull()?.height ?: 0
        } else {
            val left = floor(state.position).toInt()
            fun heightOf(slot: Int) = (placed.getOrNull(slots.indexOf(slot)) ?: placed[slots.indexOf(state.current)]).height
            val from = heightOf(left)
            (from + (heightOf(left + 1) - from) * (state.position - left)).roundToInt()
        }
        layout(constraints.maxWidth, height) { placed.forEach { it.place(0, height - it.height) } }
    }
}

@Composable
private fun HeroTitle(page: HomeHeroPage, kickerColor: Color, modifier: Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = page.kicker,
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold),
            color = kickerColor,
            maxLines = 1,
        )
        Text(
            text = page.title,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold),
            color = MupaPalette.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = page.subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            color = MupaPalette.TextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val LEFT_SPEED = 0.8f
private val MAX_SEAM = 64.dp
