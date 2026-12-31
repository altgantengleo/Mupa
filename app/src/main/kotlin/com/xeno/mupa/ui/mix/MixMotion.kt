package com.xeno.mupa.ui.mix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * Gerakan sampul dari kartu mix ke daftar lagu dan kembali. Tiap sampul punya pegas sendiri dan tujuannya boleh
 * berganti kapan saja: kecepatan yang sedang berjalan diteruskan, jadi ketukan cepat tidak membuat lompatan.
 * Semua ukuran dalam piksel; angka-angkanya sama dengan contoh gerakan yang disetujui.
 */
internal class MixMotion(private val density: Float) {
    var width = 0f
    var height = 0f

    var cardX = 0f
    var cardY = 0f
    var cardWidth = 0f
    var cardHeight = 0f

    /** Titik tengah sampul di baris daftar. */
    var rowX = 0f

    /** Titik tengah tiap baris; NaN bila barisnya sedang tidak terlihat. */
    val rowY = FloatArray(MAX_ROWS) { Float.NaN }

    /** Baris pertama yang terlihat; sampul milik baris sebelumnya keluar lewat atas. */
    var firstRow = 0

    var count = 0
        private set
    var isOpen = false
        private set

    /** Seberapa jauh halaman menutupi Beranda, 0..1. */
    var page = 0f
        private set
    private var pageVelocity = 0f
    var head = 0f
        private set

    private val home = IntArray(MAX)
    private val row = IntArray(MAX)
    private val landAt = FloatArray(MAX)
    private val rows = FloatArray(MAX_ROWS)
    private val landed = BooleanArray(MAX_ROWS)
    private val cur = FloatArray(MAX * STRIDE)
    private val speed = FloatArray(MAX * STRIDE)
    private val goal = FloatArray(STRIDE)
    private var clock = 0f
    private var openedAt = 0f

    fun x(i: Int) = cur[i * STRIDE + X]
    fun y(i: Int) = cur[i * STRIDE + Y]
    fun scale(i: Int) = cur[i * STRIDE + SCALE].coerceAtLeast(0.01f)
    fun turn(i: Int) = cur[i * STRIDE + TURN]
    fun tilt(i: Int) = cur[i * STRIDE + TILT]

    /** 1 = terpotong seperti petak di kartu, 0 = persegi utuh. */
    fun crop(i: Int) = cur[i * STRIDE + CROP].coerceIn(0f, 1f)
    fun alpha(i: Int) = cur[i * STRIDE + ALPHA].coerceIn(0f, 1f)
    fun home(i: Int) = home[i]
    fun rowAlpha(at: Int) = if (at < MAX_ROWS) rows[at] else rows[MAX_ROWS - 1]

    /** Mulai dari kartu: sampul ke-n adalah lagu ke-n. */
    fun openFromCard(covers: Int) {
        count = min(covers, MAX)
        clock = 0f
        page = 0f
        pageVelocity = 0f
        head = 0f
        rows.fill(0f)
        speed.fill(0f)
        for (i in 0 until count) {
            home[i] = i
            row[i] = i
            aimHome(i)
            goal.copyInto(cur, i * STRIDE)
        }
        reopen()
    }

    /** Membuka lagi saat sampul masih terbang pulang. */
    fun reopen() {
        isOpen = true
        openedAt = clock
        landed.fill(false)
        for (i in 0 until count) landAt[i] = clock + 0.24f + row[i].coerceAtMost(MAX) * 0.032f
    }

    /** Mulai dari halaman yang sudah diam. [homes] = urutan lagu di mix, [rowsOf] = barisnya di daftar. */
    fun closeFromList(homes: IntArray, rowsOf: IntArray) {
        count = min(homes.size, MAX)
        page = 1f
        pageVelocity = 0f
        head = 1f
        rows.fill(1f)
        speed.fill(0f)
        for (i in 0 until count) {
            home[i] = homes[i]
            row[i] = rowsOf[i]
            aimRow(i)
            // Sampul yang barisnya sudah tergulir ke atas pulang dari tepi atas.
            if (goal[ALPHA] == 0f) goal[Y] = -REST * density
            goal.copyInto(cur, i * STRIDE)
        }
        close()
    }

    fun close() {
        if (!isOpen && page < 1f) return
        isOpen = false
        landed.fill(false)
        for (i in 0 until count) {
            val side = if (home[i] % 2 == 1) 1f else -1f
            val o = i * STRIDE
            if (home[i] >= 4) {
                speed[o + X] += side * (500f + home[i].coerceAtMost(MAX) * 70f) * density
                speed[o + TURN] += side * 7f
            } else {
                speed[o + TURN] += side * 3f
            }
        }
    }

    /** Daftar digeser: sampul yang menuju barisnya ikut bergeser saat itu juga, tidak mengejar dari belakang. */
    fun followScroll(dy: Float) {
        if (!isOpen || dy == 0f) return
        for (i in 0 until count) if (clock >= landAt[i]) cur[i * STRIDE + Y] += dy
    }

    /** Beranda atau rak mix digeser saat sampul sedang pulang. */
    fun followCard(dx: Float, dy: Float) {
        if (isOpen || (dx == 0f && dy == 0f)) return
        for (i in 0 until count) {
            cur[i * STRIDE + X] += dx
            cur[i * STRIDE + Y] += dy
        }
    }

    /** @return true selama masih ada yang bergerak. */
    fun step(seconds: Float): Boolean {
        val steps = ceil(seconds / MAX_STEP).toInt().coerceAtLeast(1)
        repeat(steps) { advance(seconds / steps) }
        return !isSettled()
    }

    private fun advance(dt: Float) {
        clock += dt
        val pageGoal = if (isOpen) 1f else 0f
        pageVelocity += ((pageGoal - page) * (if (isOpen) 190f else 110f) - pageVelocity * (if (isOpen) 27f else 21f)) * dt
        page += pageVelocity * dt
        val showsHead = isOpen && clock - openedAt > 0.27f
        head += ((if (showsHead) 1f else 0f) - head) * min(1f, dt * if (showsHead) 7f else 34f)

        for (i in 0 until count) {
            val scattered = isOpen && clock < landAt[i]
            when {
                !isOpen -> aimHome(i)
                scattered -> aimScatter(i)
                else -> aimRow(i)
            }
            val pull = if (!isOpen) 210f else if (scattered) 130f else 250f
            val drag = if (!isOpen) 27f else if (scattered) 18f else 27f
            val o = i * STRIDE
            for (c in 0 until STRIDE) {
                val k = if (c == ALPHA) (if (isOpen) 300f else 420f) else pull
                val d = if (c == ALPHA) (if (isOpen) 34f else 40f) else drag
                speed[o + c] += ((goal[c] - cur[o + c]) * k - speed[o + c] * d) * dt
                cur[o + c] += speed[o + c] * dt
            }
        }
        for (r in rows.indices) {
            val shown = isOpen && isRowReady(r)
            rows[r] += ((if (shown) 1f else 0f) - rows[r]) * min(1f, dt * if (shown) 12f else 32f)
        }
    }

    /** Baris baru muncul saat sampulnya sudah menutupi tempatnya, supaya tidak terlihat dua sampul. */
    private fun isRowReady(r: Int): Boolean {
        for (i in 0 until count) {
            if (row[i] != r) continue
            if (clock < landAt[i]) return false
            if (landed[r] || rowY[r].isNaN()) return true
            landed[r] = abs(x(i) - rowX) + abs(y(i) - rowY[r]) < LANDED * density
            return landed[r]
        }
        return clock - openedAt > 0.5f
    }

    private fun aimHome(i: Int) {
        val at = home[i]
        val isTile = at < 4
        goal[X] = cardX + cardWidth * if (!isTile) 0.5f else if (at % 2 == 1) 0.75f else 0.25f
        goal[Y] = cardY + cardHeight * if (!isTile) 0.5f else if (at > 1) 0.75f else 0.25f
        goal[SCALE] = if (isTile) cardHeight / 2f / (REST * density) else 0.25f
        goal[TURN] = 0f
        goal[TILT] = 0f
        goal[CROP] = if (isTile) 1f else 0f
        goal[ALPHA] = if (isTile) 1f else 0f
    }

    private fun aimScatter(i: Int) {
        val o = i * 5
        goal[X] = SCATTER[o] * width
        goal[Y] = SCATTER[o + 1] * height * 0.9f
        goal[SCALE] = SCATTER[o + 2]
        goal[TURN] = SCATTER[o + 3]
        goal[TILT] = SCATTER[o + 4]
        goal[CROP] = 0f
        goal[ALPHA] = 1f
    }

    private fun aimRow(i: Int) {
        val y = if (row[i] < MAX_ROWS) rowY[row[i]] else Float.NaN
        val isVisible = !y.isNaN()
        goal[X] = rowX
        goal[Y] = if (isVisible) y else if (row[i] < firstRow) -REST * density else height + REST * density
        goal[SCALE] = ROW_ART / REST
        goal[TURN] = 0f
        goal[TILT] = 0f
        goal[CROP] = 0f
        goal[ALPHA] = if (isVisible) 1f else 0f
    }

    private fun isSettled(): Boolean {
        if (abs((if (isOpen) 1f else 0f) - page) > 0.004f || abs(pageVelocity) > 0.05f) return false
        if (isOpen) {
            if (head < 0.99f || rows.any { it < 0.99f }) return false
        }
        for (i in 0 until count) {
            if (isOpen) {
                if (clock < landAt[i]) return false
                aimRow(i)
            } else {
                aimHome(i)
            }
            val o = i * STRIDE
            if (cur[o + ALPHA] < 0.02f && goal[ALPHA] == 0f) continue
            if (abs(goal[X] - cur[o + X]) > 0.5f || abs(goal[Y] - cur[o + Y]) > 0.5f) return false
            if (abs(goal[SCALE] - cur[o + SCALE]) > 0.004f || abs(goal[TURN] - cur[o + TURN]) > 0.004f) return false
            if (abs(goal[CROP] - cur[o + CROP]) > 0.01f || abs(goal[ALPHA] - cur[o + ALPHA]) > 0.02f) return false
        }
        return true
    }

    companion object {
        /** Sampul terbang paling banyak. */
        const val MAX = 12
        const val MAX_ROWS = 32

        /** Sisi sampul pada skala 1, dan di baris daftar, dalam dp. */
        const val REST = 104f
        const val ROW_ART = 48f
        private const val LANDED = 7f
        private const val MAX_STEP = 1f / 240f

        private const val X = 0
        private const val Y = 1
        private const val SCALE = 2
        private const val TURN = 3
        private const val TILT = 4
        private const val CROP = 5
        private const val ALPHA = 6
        private const val STRIDE = 7

        /** Titik sebar: x dan y sebagai bagian layar, skala, putaran, kemiringan (radian). */
        private val SCATTER = floatArrayOf(
            .20f, .24f, 1.55f, -.24f, .5f, .80f, .20f, 1.25f, .22f, -.6f, .24f, .68f, 1.35f, .2f, .55f,
            .80f, .60f, 1.7f, -.16f, -.45f, .52f, .09f, .8f, .12f, .3f, .50f, .44f, 1.0f, -.08f, 0f,
            .06f, .46f, .8f, .3f, .8f, .96f, .40f, .75f, -.3f, -.8f, .52f, .80f, 1.05f, .14f, .2f,
            .10f, .92f, .75f, -.2f, .5f, .93f, .86f, .85f, .24f, -.5f, .36f, .33f, .6f, -.1f, .3f,
        )
    }
}
