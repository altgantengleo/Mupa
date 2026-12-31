package com.xeno.mupa.ui.kita

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Dua kelompok sampul yang digeser sampai menyatu lalu mendarat jadi daftar. Tiap sampul punya pegas sendiri dan
 * tujuannya boleh berganti kapan saja. Semua ukuran dalam piksel; angkanya sama dengan contoh yang disetujui.
 */
internal class MixKitaMotion(private val density: Float) {
    enum class Phase { APART, TOGETHER, LIST }

    /**
     * [order] = urutan di kelompoknya, [slot] = barisnya di daftar. Lagu yang sama-sama disukai punya dua sampul,
     * satu di tiap kelompok, yang bertemu jadi satu.
     */
    class Cover(val isTheirs: Boolean, val order: Int, val isShared: Boolean, val slot: Int, val track: Int) {
        var x = 0f
        var y = 0f
        var scale = 0.2f
        var turn = 0f
        var alpha = 0f
        internal var vx = 0f
        internal var vy = 0f
        internal var vs = 0f
        internal var vt = 0f
        internal var startAt = 0f
        internal var ring = 0
    }

    class Group {
        var x = 0f
        var y = 0f
        internal var homeX = 0f
        internal var homeY = 0f
    }

    var width = 0f
        private set
    var height = 0f
        private set
    var rowX = 0f
    val rowY = FloatArray(MAX_ROWS) { Float.NaN }
    val mine = Group()
    val theirs = Group()

    var covers: List<Cover> = emptyList()
        private set
    var phase = Phase.APART
        private set
    var percent = 0f
        private set
    var numberAlpha = 0f
        private set
    var numberScale = 0.7f
        private set
    private var numberSpeed = 0f
    var glow = 0f
        private set
    private val rows = FloatArray(MAX_ROWS)

    private var goalPercent = 0
    private var shared = 0
    private var ringSize = 1
    private var clock = 0f
    private var since = 0f
    private var held: Group? = null

    val age: Float get() = clock - since
    fun rowAlpha(at: Int) = rows[at.coerceIn(0, MAX_ROWS - 1)]

    fun resize(w: Float, h: Float) {
        if (w == width && h == height) return
        width = w
        height = h
        mine.homeX = w * .37f
        mine.homeY = h * .33f
        theirs.homeX = w * .63f
        theirs.homeY = h * .68f
        if (held == null) release()
    }

    fun start(all: List<Cover>, percent: Int, phase: Phase) {
        covers = all
        goalPercent = percent
        shared = all.count { it.isShared && !it.isTheirs }
        val ring = all.filter { !it.isShared }.sortedBy { it.slot }
        ring.forEachIndexed { i, cover -> cover.ring = i }
        ringSize = ring.size.coerceAtLeast(1)
        clock = 0f
        glow = 0f
        numberAlpha = 0f
        rows.fill(if (phase == Phase.LIST) 1f else 0f)
        all.forEach { c ->
            c.x = if (c.isTheirs) width + REST * density else width / 2
            c.y = height * if (c.isTheirs) .7f else .5f
        }
        go(phase)
    }

    fun go(next: Phase) {
        phase = next
        since = clock
        held = null
        when (next) {
            Phase.APART -> {
                release()
                covers.forEach { it.startAt = clock + it.order * .035f + if (it.isTheirs) .16f else 0f }
            }
            Phase.TOGETHER -> covers.forEach { it.startAt = clock }
            Phase.LIST -> covers.forEach { it.startAt = clock + it.slot * .036f }
        }
    }

    /** Dari daftar yang sudah diam: sampul mulai tepat di barisnya. */
    fun leaveList() {
        covers.forEach { c ->
            val y = rowY.getOrElse(c.slot) { Float.NaN }
            c.x = rowX
            c.y = if (y.isNaN()) -REST * density else y
            c.scale = ROW_ART / REST
            c.turn = 0f
            c.alpha = if (y.isNaN() || (c.isShared && c.isTheirs)) 0f else 1f
            c.vx = 0f
            c.vy = 0f
            c.vs = 0f
            c.vt = 0f
        }
        go(Phase.APART)
    }

    fun hold(x: Float, y: Float) {
        if (phase != Phase.APART) return
        held = if (hypot(x - mine.x, y - mine.y) < hypot(x - theirs.x, y - theirs.y)) mine else theirs
    }

    /** Kelompok yang dipegang ikut jari, yang lain mendekat dari seberang. */
    fun drag(dx: Float, dy: Float) {
        val moved = held ?: return
        val other = if (moved === mine) theirs else mine
        moved.x += dx
        moved.y += dy
        other.x -= dx * .55f
        other.y -= dy * .55f
        if (closeness() > .7f) go(Phase.TOGETHER)
    }

    fun letGo() {
        if (held == null || phase != Phase.APART) return
        if (closeness() > .45f) go(Phase.TOGETHER) else release()
    }

    private fun release() {
        held = null
        for (g in arrayOf(mine, theirs)) {
            g.x = g.homeX
            g.y = g.homeY
        }
    }

    /** 0 = di tempatnya, 1 = bertumpuk. */
    fun closeness(): Float {
        val apart = hypot(mine.homeX - theirs.homeX, mine.homeY - theirs.homeY)
        return if (apart == 0f) 0f else (1f - hypot(mine.x - theirs.x, mine.y - theirs.y) / apart).coerceIn(0f, 1f)
    }

    /** Daftar digeser saat sampul sedang mendarat. */
    fun followScroll(dy: Float) {
        if (phase == Phase.LIST && dy != 0f) covers.forEach { if (clock >= it.startAt) it.y += dy }
    }

    /** @return false bila daftar sudah diam. */
    fun step(seconds: Float): Boolean {
        val steps = ceil(seconds / MAX_STEP).toInt().coerceAtLeast(1)
        repeat(steps) { advance(seconds / steps) }
        return !(phase == Phase.LIST && isLanded())
    }

    private fun advance(dt: Float) {
        clock += dt
        covers.forEach { move(it, dt) }
        val glowGoal = if (phase == Phase.APART) maxOf(.3f, closeness()) else 1f
        glow += (glowGoal - glow) * min(1f, dt * 7f)
        val showsNumber = phase == Phase.TOGETHER && age > .3f
        numberAlpha += ((if (showsNumber) 1f else 0f) - numberAlpha) * min(1f, dt * if (showsNumber) 10f else 16f)
        numberSpeed += (((if (showsNumber) 1f else .7f) - numberScale) * 170f - numberSpeed * 15f) * dt
        numberScale += numberSpeed * dt
        percent = when (phase) {
            Phase.APART -> 0f
            Phase.TOGETHER -> goalPercent * (1f - (1f - ((age - .3f) / 1.15f).coerceIn(0f, 1f)).pow(3))
            Phase.LIST -> goalPercent.toFloat()
        }
        for (r in rows.indices) {
            val shows = phase == Phase.LIST && age > .2f + r.coerceAtMost(13) * .036f && isCovered(r)
            rows[r] += ((if (shows) 1f else 0f) - rows[r]) * min(1f, dt * if (shows) 11f else 30f)
        }
        if (phase == Phase.TOGETHER && age > TOGETHER_SECONDS) go(Phase.LIST)
    }

    /** Baris muncul saat sampulnya sudah menutupi tempatnya, supaya tidak terlihat dua sampul. */
    private fun isCovered(row: Int): Boolean {
        if (rows[row] > .02f || rowY[row].isNaN()) return true
        for (n in covers.indices) {
            val c = covers[n]
            if (c.slot == row && !(c.isShared && c.isTheirs)) return abs(c.x - rowX) + abs(c.y - rowY[row]) < 8f * density
        }
        return true
    }

    private fun move(c: Cover, dt: Float) {
        if (clock < c.startAt) return
        val side = if (c.isTheirs) -1f else 1f
        var x = width / 2
        var y = height * .5f
        var scale: Float
        var turn = 0f
        var alpha = 1f
        val pull: Float
        val drag: Float
        when (phase) {
            Phase.APART -> {
                val o = c.order.coerceIn(0, GROUP - 1) * 4
                val group = if (c.isTheirs) theirs else mine
                val sway = if (held != null) 0f else sin(clock * 1.1f + c.order * 1.7f + if (c.isTheirs) 2f else 0f) * 4f * density
                x = group.x + CLUSTER[o] * width * side
                y = group.y + CLUSTER[o + 1] * height * side + sway
                scale = CLUSTER[o + 2]
                turn = CLUSTER[o + 3] * side
                pull = 170f - c.order * 11f
                drag = 19f
            }
            Phase.TOGETHER -> if (c.isShared) {
                val fan = (c.order - (shared - 1) / 2f) * .6f
                x += sin(fan) * width * .27f
                y = height * .33f - cos(fan) * height * .17f
                scale = .95f
                turn = fan * .35f
                // Pasangan lagu yang sama bertemu, lalu jadi satu.
                alpha = if (c.isTheirs && age > .42f) 0f else 1f
                pull = 180f
                drag = 20f
            } else {
                val at = c.ring / ringSize.toFloat() * 2f * PI.toFloat() + age * 1.15f + .3f
                x += cos(at) * width * .39f
                y = height * .6f + sin(at) * height * .215f
                scale = .62f
                turn = sin(at) * .25f
                pull = 95f
                drag = 13f
            }
            Phase.LIST -> {
                val row = rowY.getOrElse(c.slot) { Float.NaN }
                x = rowX
                y = if (row.isNaN()) height + REST * density else row
                scale = ROW_ART / REST
                alpha = if (row.isNaN() || (c.isShared && c.isTheirs)) 0f else 1f
                pull = 200f
                drag = 24f
            }
        }
        c.vx += ((x - c.x) * pull - c.vx * drag) * dt
        c.vy += ((y - c.y) * pull - c.vy * drag) * dt
        c.vs += ((scale - c.scale) * pull - c.vs * drag) * dt
        c.vt += ((turn - c.turn) * pull - c.vt * drag) * dt
        c.x += c.vx * dt
        c.y += c.vy * dt
        c.scale += c.vs * dt
        c.turn += c.vt * dt
        c.alpha += (alpha - c.alpha) * min(1f, dt * if (alpha > 0f) 11f else 16f)
    }

    private fun isLanded(): Boolean {
        if (rows.any { it < .99f }) return false
        return covers.all { c ->
            if (clock < c.startAt) return false
            val row = rowY.getOrElse(c.slot) { Float.NaN }
            if (row.isNaN() || (c.isShared && c.isTheirs)) c.alpha < .02f else abs(c.x - rowX) < .5f && abs(c.y - row) < .5f && abs(c.scale - ROW_ART / REST) < .004f
        }
    }

    companion object {
        const val REST = 104f
        const val ROW_ART = 48f
        const val MAX_ROWS = 32

        /** Sampul per orang, dan lagu yang sama paling banyak. */
        const val GROUP = 8
        const val MAX_SHARED = 3
        const val TOGETHER_SECONDS = 2.25f
        private const val MAX_STEP = 1f / 240f

        /** Letak di kelompok: x dan y sebagai bagian layar, skala, putaran. */
        private val CLUSTER = floatArrayOf(
            0f, 0f, 1.02f, -.05f, -.23f, -.055f, .8f, -.2f, .22f, -.075f, .84f, .16f, .05f, -.145f, .66f, .1f,
            -.15f, .105f, .76f, .13f, .2f, .085f, .7f, -.17f, .02f, .155f, .58f, .05f, -.32f, .06f, .5f, -.28f,
        )
    }
}
