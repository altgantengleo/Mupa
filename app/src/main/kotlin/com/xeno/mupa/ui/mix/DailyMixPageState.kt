package com.xeno.mupa.ui.mix

import android.provider.Settings
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.mix.DailyMix

/** Mix mana yang terbuka, dan gerakan sampul yang membuka atau menutupnya. */
@Stable
internal class DailyMixPageState(density: Float, private val animate: Boolean, restoredId: String?) {
    val motion = MixMotion(density)

    /** Mix di layar, termasuk selama animasi menutup. */
    var shownId by mutableStateOf(restoredId)
        private set
    var isOpen by mutableStateOf(restoredId != null)
        private set

    /** Sampul sedang terbang. */
    var isMoving by mutableStateOf(false)
        private set

    /** Daftar dilepas begitu tak terlihat saat menutup, supaya Beranda langsung bisa disentuh. */
    var hasList by mutableStateOf(restoredId != null)
        private set
    var flying by mutableStateOf<List<Track>>(emptyList())
        private set
    var list by mutableStateOf(LazyListState())
        private set

    /** Naik tiap frame; hanya dibaca di fase gambar. */
    var frame by mutableLongStateOf(0L)
        private set

    /**
     * Berapa baris daftar yang sudah disusun; -1 = kepala halaman pun belum. Selama sampul terbang barisnya disusun
     * satu per frame, supaya frame pertama tidak menanggung semuanya.
     */
    var readyRows by mutableIntStateOf(ALL_ROWS)
        private set

    private val rowsBefore = FloatArray(MixMotion.MAX_ROWS + HEADER_ITEMS) { Float.NaN }
    private val cards = HashMap<String, LayoutCoordinates>()
    var root: LayoutCoordinates? = null

    fun placeCard(id: String, at: LayoutCoordinates) {
        cards[id] = at
    }

    /** Kartu yang sampulnya sedang keluar tidak digambar dua kali. */
    fun isCardEmpty(id: String) = id == shownId && isMoving

    fun open(mix: DailyMix) {
        if (isOpen && shownId == mix.id) return
        val isSame = isMoving && shownId == mix.id
        isOpen = true
        if (isSame && hasList) {
            motion.reopen()
            return
        }
        hasList = true
        list = LazyListState()
        readyRows = if (animate) -1 else ALL_ROWS
        rowsBefore.fill(Float.NaN)
        if (isSame) {
            motion.reopen()
            return
        }
        shownId = mix.id
        flying = mix.tracks.take(MixMotion.MAX)
        readCard()
        motion.openFromCard(flying.size)
        isMoving = animate
    }

    /** [shown] = urutan lagu di daftar saat ini. */
    fun close(mix: DailyMix?, shown: List<Track>) {
        if (!isOpen) return
        isOpen = false
        if (isMoving) {
            motion.close()
            return
        }
        if (!animate || mix == null) return finish()
        rowsBefore.fill(Float.NaN)
        readRows()
        // Empat sampul pertama selalu pulang ke kartunya, ditemani baris yang sedang terlihat.
        val rowOf = shown.withIndex().associate { it.value.id to it.index }
        val visible = shown.indices.filter { it < MixMotion.MAX_ROWS && !motion.rowY[it].isNaN() }
        val homes = LinkedHashSet<Int>()
        mix.tracks.indices.take(4).forEach { homes += it }
        val homeOf = mix.tracks.withIndex().associate { it.value.id to it.index }
        visible.forEach { r -> homeOf[shown[r].id]?.let { if (homes.size < MixMotion.MAX) homes += it } }
        flying = homes.map { mix.tracks[it] }
        readCard()
        motion.closeFromList(homes.toIntArray(), IntArray(flying.size) { rowOf[flying[it].id] ?: MixMotion.MAX_ROWS })
        isMoving = true
    }

    fun onFrame(seconds: Float) {
        if (hasList && readyRows < ALL_ROWS) readyRows = if (readyRows >= FIRST_ROWS) ALL_ROWS else readyRows + 1
        followTouch()
        val moves = motion.step(seconds)
        if (!isOpen && hasList && motion.rowAlpha(0) < 0.01f && motion.head < 0.01f) hasList = false
        if (!moves) {
            if (isOpen) {
                isMoving = false
                readyRows = ALL_ROWS
                flying = emptyList()
            } else {
                finish()
            }
        }
        frame++
    }

    /** Juga dipanggil saat menggambar: posisi daftar di frame ini baru pasti setelah tata letak selesai. */
    fun followTouch() {
        motion.followScroll(readRows())
        val x = motion.cardX
        val y = motion.cardY
        readCard()
        motion.followCard(motion.cardX - x, motion.cardY - y)
    }

    private fun finish() {
        isMoving = false
        hasList = false
        flying = emptyList()
        shownId = null
    }

    /** @return seberapa jauh isi daftar bergeser sejak dibaca terakhir. */
    private fun readRows(): Float {
        motion.rowY.fill(Float.NaN)
        val info = list.layoutInfo
        val items = info.visibleItemsInfo
        var moved = Float.NaN
        for (n in items.indices) {
            val item = items[n]
            val top = (item.offset - info.viewportStartOffset).toFloat()
            if (moved.isNaN() && item.index in rowsBefore.indices) moved = top - rowsBefore[item.index]
            val row = item.index - HEADER_ITEMS
            if (row in motion.rowY.indices) motion.rowY[row] = top + rowArtCentre
        }
        motion.firstRow = (items.firstOrNull()?.index ?: 0) - HEADER_ITEMS
        rowsBefore.fill(Float.NaN)
        for (n in items.indices) {
            val item = items[n]
            if (item.index in rowsBefore.indices) rowsBefore[item.index] = (item.offset - info.viewportStartOffset).toFloat()
        }
        return if (moved.isNaN()) 0f else moved
    }

    /** Jarak dari atas baris ke tengah sampulnya. */
    var rowArtCentre = 0f

    private fun readCard() {
        val card = cards[shownId]?.takeIf { it.isAttached }
        val base = root?.takeIf { it.isAttached }
        if (card != null && base != null) {
            val at = base.localPositionOf(card, Offset.Zero)
            motion.cardX = at.x
            motion.cardY = at.y
            motion.cardWidth = card.size.width.toFloat()
            motion.cardHeight = card.size.height.toFloat()
        } else if (motion.cardWidth == 0f) {
            // Kartunya belum pernah tergambar, misalnya setelah aplikasi dipulihkan.
            motion.cardWidth = motion.width * 0.4f
            motion.cardHeight = motion.cardWidth * 1.2f
            motion.cardX = motion.width * 0.3f
            motion.cardY = motion.height * 0.5f
        }
    }

    companion object {
        const val HEADER_ITEMS = 1
        const val ALL_ROWS = Int.MAX_VALUE

        /** Cukup untuk memenuhi layar; sisanya disusun daftar itu sendiri saat digeser. */
        private const val FIRST_ROWS = 14

        fun saver(density: Float, animate: Boolean) = Saver<DailyMixPageState, String>(
            save = { state -> state.shownId.takeIf { state.isOpen }.orEmpty() },
            restore = { DailyMixPageState(density, animate, it.ifEmpty { null }) },
        )
    }
}

@Composable
internal fun rememberDailyMixPageState(): DailyMixPageState {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val animate = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    return rememberSaveable(density, saver = DailyMixPageState.saver(density, animate)) {
        DailyMixPageState(density, animate, restoredId = null)
    }
}
