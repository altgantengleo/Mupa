package com.xeno.mupa.ui.collection

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Sampul sebuah koleksi di daftar Pustaka: dari sini sampul halamannya berangkat, dan ke sini pulangnya. */
internal class CoverSpot(val id: String, val radiusPx: Float) {
    var at: LayoutCoordinates? = null

    fun rectIn(root: LayoutCoordinates): Rect? = at?.takeIf { it.isAttached && root.isAttached }?.let { spot ->
        Rect(root.localPositionOf(spot, Offset.Zero), spot.size.toSize())
    }
}

/** Koleksi mana yang terbuka, dan gerakan sampul yang membuka atau menutupnya. */
@Stable
internal class CollectionPageState(private val scope: CoroutineScope, private val animate: Boolean, restoredId: String?) {
    /** Koleksi di layar, termasuk selama animasi menutup. */
    var shownId by mutableStateOf(restoredId)
        private set
    var isOpen by mutableStateOf(restoredId != null)
        private set
    var isMoving by mutableStateOf(false)
        private set

    /** Isi halaman disusun satu bagian per frame selama sampul terbang. 0 = belum ada, 1 = kepala, sisanya baris lagu. */
    var readyItems by mutableIntStateOf(if (restoredId == null) 0 else Int.MAX_VALUE)
        private set

    private val rest = if (restoredId == null) 0f else 1f
    private val cover = Animatable(rest)
    private val backdrop = Animatable(rest)
    private val content = Animatable(rest)
    private val spots = LinkedHashSet<CoverSpot>()
    private var origin by mutableStateOf<CoverSpot?>(null)
    private var flight: Job? = null

    var root: LayoutCoordinates? = null

    /** Sentuhan terakhir di Pustaka. Koleksi yang sama bisa tampil di dua tempat; yang disentuh yang terbang. */
    var lastTouch = Offset.Zero

    // Semua nilai di bawah hanya dibaca saat menggambar.
    val backdropAlpha: Float get() = backdrop.value
    val behindScale: Float get() = 1f - 0.035f * backdrop.value

    /** 0 = gambar utuh seperti di daftar, 1 = melebur ke halaman. */
    val melt: Float get() = if (isMoving) cover.value else 1f
    val coverRadius: Float get() = (origin?.radiusPx ?: 0f) * (1f - melt)

    /** Tanpa tempat pulang, sampulnya memudar saja. */
    val coverAlpha: Float get() = if (!isMoving || origin != null) 1f else backdrop.value

    /** Kotak sampul saat ini; [hero] = tempatnya di halaman. */
    fun coverRect(hero: Rect): Rect {
        if (!isMoving) return hero
        val home = root?.let { origin?.rectIn(it) } ?: return hero
        return lerp(home, hero, cover.value)
    }

    /** Kepala halaman lebih dulu, lalu baris lagunya menyusul satu per satu. */
    fun reveal(order: Int): Float = when {
        !isMoving -> 1f
        !isOpen -> content.value
        else -> Settle.transform(((content.value * REVEAL_MS - order.coerceAtMost(ROWS_IN_TURN) * ROW_GAP_MS) / ROW_MS).coerceIn(0f, 1f))
    }

    fun isAway(spot: CoverSpot) = isMoving && origin === spot

    fun add(spot: CoverSpot) = spots.add(spot)

    fun remove(spot: CoverSpot) {
        spots.remove(spot)
        if (origin === spot) origin = null
    }

    fun open(id: String) {
        if (isOpen && shownId == id) return
        if (shownId != id) readyItems = 0
        shownId = id
        isOpen = true
        fly { nearestSpot(id) }
    }

    /** [canFly] = sampulnya masih terlihat di halaman. */
    fun close(canFly: Boolean) {
        if (!isOpen) return
        isOpen = false
        fly { if (canFly) shownId?.let(::nearestSpot) else null }
    }

    /** Halaman mengikuti jari selama isyarat kembali; [amount] 0..1. */
    suspend fun lean(amount: Float, canFly: Boolean) {
        if (!isOpen) return
        if (!isMoving) {
            origin = if (canFly) shownId?.let(::nearestSpot) else null
            isMoving = true
        }
        flight?.cancel()
        cover.snapTo(1f - LEAN * amount)
        backdrop.snapTo(1f - LEAN * amount)
        content.snapTo(1f - LEAN * amount)
    }

    /** Isyarat kembali dibatalkan. */
    fun straighten() {
        if (isOpen && isMoving) fly { origin }
    }

    private fun nearestSpot(id: String): CoverSpot? {
        val base = root?.takeIf { it.isAttached } ?: return null
        val screen = base.size.toSize().toRect()
        return spots.filter { it.id == id }
            .mapNotNull { spot -> spot.rectIn(base)?.let { spot to it } }
            .filter { (_, rect) -> rect.overlaps(screen) }
            .minByOrNull { (_, rect) -> (rect.center - lastTouch).getDistanceSquared() }
            ?.first
    }

    private fun fly(from: () -> CoverSpot?) {
        flight?.cancel()
        // Dibalik di tengah jalan: tetap pulang ke tempat berangkatnya.
        if (!isMoving) origin = from()
        isMoving = true
        val opening = isOpen
        flight = scope.launch {
            val end = if (opening) 1f else 0f
            if (animate) {
                coroutineScope {
                    launch { cover.animateTo(end, tween(if (opening) OPEN_MS else CLOSE_MS, easing = Glide)) }
                    launch { backdrop.animateTo(end, if (opening) tween(224, easing = EaseOut) else tween(308, delayMillis = 60, easing = EaseOut)) }
                    launch { content.animateTo(end, if (opening) tween(REVEAL_MS.toInt(), delayMillis = 170, easing = LinearEasing) else tween(123, easing = EaseOut)) }
                    if (opening) launch { while (readyItems < ITEMS_IN_FLIGHT) withFrameNanos { readyItems++ } }
                }
            } else {
                listOf(cover, backdrop, content).forEach { it.snapTo(end) }
            }
            isMoving = false
            origin = null
            if (opening) {
                readyItems = Int.MAX_VALUE
            } else {
                shownId = null
                readyItems = 0
            }
        }
    }

    companion object {
        private const val OPEN_MS = 560
        private const val CLOSE_MS = 440
        private const val ROW_MS = 460f
        private const val ROW_GAP_MS = 30f
        private const val ROWS_IN_TURN = 8
        private const val REVEAL_MS = ROW_MS + ROW_GAP_MS * ROWS_IN_TURN
        private const val ITEMS_IN_FLIGHT = 14
        private const val LEAN = 0.16f
        private val Glide = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
        private val Settle = CubicBezierEasing(0.24f, 1.02f, 0.32f, 1f)
    }
}

internal val LocalCollectionPage = staticCompositionLocalOf<CollectionPageState?> { null }

@Composable
internal fun rememberCollectionPageState(): CollectionPageState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val animate = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
    return rememberSaveable(
        saver = Saver(
            save = { state -> state.shownId.takeIf { state.isOpen }.orEmpty() },
            restore = { CollectionPageState(scope, animate, it.ifEmpty { null }) },
        ),
    ) { CollectionPageState(scope, animate, restoredId = null) }
}

/** Dipasang di sampul koleksi [id] di daftar mana pun, supaya sampul itu sendiri yang terbang ke halamannya. */
@Composable
internal fun Modifier.fliesToPage(id: String, radius: Dp): Modifier {
    val page = LocalCollectionPage.current ?: return this
    val density = LocalDensity.current
    val spot = remember(id, radius, density) { CoverSpot(id, with(density) { radius.toPx() }) }
    DisposableEffect(page, spot) {
        page.add(spot)
        onDispose { page.remove(spot) }
    }
    return this
        .onGloballyPositioned { spot.at = it }
        .drawWithContent { if (!page.isAway(spot)) drawContent() }
}
