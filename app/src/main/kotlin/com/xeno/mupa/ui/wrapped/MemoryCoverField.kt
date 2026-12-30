package com.xeno.mupa.ui.wrapped

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.Stable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class CoverScene { TUNNEL, YEAR, WALL, BARS, HELIX, ORBIT, FIVE, CLOCK, GLOBE, HEART, CALENDAR, DAY }

/**
 * Puluhan sampul yang berpindah dari satu bentuk ke bentuk lain. Semua keadaan ada di array primitif dan
 * digambar ke satu kanvas, jadi satu frame tidak membuat objek baru dan tidak memicu rekomposisi.
 *
 * Tiap sampul = posisi di bentuknya + sisa jarak yang diredam pegas. Saat bentuk diganti di tengah gerakan,
 * jarak dan kecepatan terakhir diteruskan, jadi mengetuk secepat apa pun tidak membuat sampul melompat.
 */
@Stable
internal class MemoryCoverField(private val density: Float, private val animate: Boolean = true) {
    val covers = arrayOfNulls<MemoryCover>(COUNT)

    /** Sampul yang ditonjolkan di [CoverScene.HELIX]. */
    val featured = BooleanArray(COUNT)
    private var yearDots = FloatArray(0)
    private var barColumn = IntArray(COUNT) { -1 }
    private var barRow = IntArray(COUNT)
    private var peakColumn = 0

    /** Tengah x, tengah y, dan sisi tiap tanggal; sisi 0 berarti tanggal tanpa lagu. */
    val cells = FloatArray(31 * 3)
    var selectedDay = 0
    var dayX = 0f
    var dayY = 0f
    var daySize = 0f

    var width = 0f
        private set
    var height = 0f
        private set
    var scene = CoverScene.TUNNEL
        private set

    private var time = 0f
    private var yaw = 0f
    private var yawSpeed = 0f
    private var travel = 0f
    private var burst = 0f
    private var dragging = false

    private val phase = FloatArray(COUNT) { it * 2.39996f }
    private val r = FloatArray(COUNT)
    private val q = FloatArray(COUNT)
    private val tilt = FloatArray(COUNT)
    private val spin = FloatArray(COUNT)
    private val flip = FloatArray(COUNT)

    private val cur = FloatArray(COUNT * STRIDE)
    private val velocity = FloatArray(COUNT * STRIDE)
    private val rest = FloatArray(COUNT * STRIDE)
    private val restVelocity = FloatArray(COUNT * STRIDE)
    private val target = FloatArray(STRIDE)
    private val before = FloatArray(STRIDE)
    private val lastX = FloatArray(COUNT)
    private val lastY = FloatArray(COUNT)
    private val shape = arrayOfNulls<CoverScene>(COUNT)
    private val dayOf = IntArray(COUNT)
    private val switchAt = FloatArray(COUNT) { Float.MAX_VALUE }
    private val order = IntArray(COUNT) { it }

    /** Keras lagu 0..1 yang sudah dihaluskan; sampul berdenyut mengikutinya. */
    var pulse = 0f
        private set

    private var heartDots = FloatArray(0)
    private var heartColumns = 9
    private var hourOf = IntArray(COUNT) { -1 }
    private var hourRow = IntArray(COUNT)
    private var peakHour = 0

    private val starAngle = FloatArray(STARS)
    private val starRing = FloatArray(STARS)
    private val starDepth = FloatArray(STARS)
    private val starLines = FloatArray(STARS * 4)
    private var starGlow = 0f
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF6F4EF.toInt()
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.6f * density
    }

    private val rect = RectF()
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Warna latar dan tiap lapisan gelap mendekati nilainya sendiri, jadi tidak ada yang berganti mendadak.
    private var glowR = 90f
    private var glowG = 28f
    private var glowB = 18f
    private var lift = 0.5f
    private var vignette = Paint()
    private var scrims = emptyArray<Paint>()
    private val scrimAlpha = FloatArray(SCRIMS)

    init {
        val random = Random(11)
        for (i in 0 until COUNT) {
            r[i] = random.nextFloat()
            q[i] = random.nextFloat()
            tilt[i] = if (i % 3 == 0) 0f else (random.nextFloat() - 0.5f) * 1.1f
            spin[i] = if (i % 4 == 1) (random.nextFloat() - 0.5f) * 0.9f else 0f
            flip[i] = if (i % 5 == 2) 0.5f + random.nextFloat() * 0.6f else 0f
        }
        buildHeart()
        for (i in 0 until STARS) {
            starAngle[i] = random.nextFloat() * TAU
            starRing[i] = 0.12f + random.nextFloat() * 0.5f
            starDepth[i] = random.nextFloat()
        }
    }

    internal fun positionX(i: Int): Float = cur[i * STRIDE + X]
    internal fun positionY(i: Int): Float = cur[i * STRIDE + Y]
    internal fun alphaOf(i: Int): Float = cur[i * STRIDE + ALPHA]
    internal fun isFinite(): Boolean = cur.all { it.isFinite() }

    /** Petak-petak di dalam bentuk hati; bagian tengah dikosongkan untuk lagu nomor satu. */
    private fun buildHeart() {
        for (columns in 9..31 step 2) {
            val half = columns / 2
            val dots = ArrayList<Float>()
            for (row in -columns..columns) {
                for (column in -half..half) {
                    if (abs(column) <= 1 && abs(row) <= 1) continue
                    val x = column / (half + 0.5f) * 1.14f
                    val y = 0.12f - row / (half + 0.5f) * 1.14f
                    val edge = x * x + y * y - 1f
                    if (edge * edge * edge - x * x * y * y * y <= 0f) {
                        dots += column.toFloat()
                        dots += row.toFloat()
                    }
                }
            }
            if (dots.size / 2 > COUNT - 1) return
            heartDots = dots.toFloatArray()
            heartColumns = columns
        }
    }

    fun setYear(year: Int) {
        val dots = ArrayList<Float>()
        year.toString().padStart(4, '0').takeLast(4).forEachIndexed { n, digit ->
            GLYPHS[digit - '0'].forEachIndexed { k, c ->
                if (c == '1') {
                    dots += (n % 2) * 6f + k % 5 - 5f
                    dots += (n / 2) * 8.6f + k / 5 - 7.3f
                }
            }
        }
        yearDots = dots.toFloatArray()
    }

    fun setBars(values: List<Int>) {
        barColumn.fill(-1)
        val top = values.maxOrNull()?.coerceAtLeast(1) ?: 1
        peakColumn = values.indices.maxByOrNull { values[it] } ?: 0
        var i = 0
        values.forEachIndexed { column, value ->
            val rows = if (value <= 0) 0 else ceil(value * BAR_ROWS / top.toFloat()).toInt()
            repeat(rows) { row ->
                barColumn[i] = column
                barRow[i] = row
                i++
            }
        }
    }

    /** Jam mendengarkan jadi 24 jari-jari, makin sering makin panjang. */
    fun setHours(minutes: List<Int>) {
        hourOf.fill(-1)
        val top = minutes.maxOrNull()?.coerceAtLeast(1) ?: 1
        peakHour = minutes.indices.maxByOrNull { minutes[it] } ?: 0
        var i = 0
        minutes.take(24).forEachIndexed { hour, value ->
            repeat(1 + (value * (HOUR_ROWS - 1) / top.toFloat()).roundToInt()) { row ->
                hourOf[i] = hour
                hourRow[i] = row
                i++
            }
        }
    }

    fun setPulse(level: Float, seconds: Float) {
        val speed = if (level > pulse) 26f else 6f
        pulse += (level.coerceIn(0f, 1f) - pulse) * (1f - exp(-seconds * speed))
    }

    fun resize(w: Float, h: Float) {
        if (w == width && h == height) return
        width = w
        height = h
        buildBackdrop()
    }

    /** Sampul sudah punya posisi awal. */
    var isOpened = false
        private set

    /** [stagger] detik antara sampul pertama dan terakhir yang mulai berpindah. */
    fun go(next: CoverScene, stagger: Float, byIndex: Boolean = false) {
        scene = next
        isOpened = true
        for (i in 0 until COUNT) {
            val key = if (!byIndex) r[i] else if (next == CoverScene.CALENDAR) min(1f, i / 31f) else i / COUNT.toFloat()
            switchAt[i] = if (animate) time + key * stagger else time
        }
    }

    /** Sampul bermula sebagai tumpukan di tengah, lalu menyebar ke seluruh layar. */
    fun burstOpen() {
        val u = unit()
        for (i in 0 until COUNT) {
            placeStack(i, width / 2 + (r[i] - 0.5f) * u * 0.22f, height * 0.5f + (q[i] - 0.5f) * u * 0.2f, u * 0.5f, (r[i] - 0.5f) * 1.1f, if (i < 34) 1f else 0f)
        }
        travel = 0f
        rush()
        go(CoverScene.TUNNEL, 0.35f)
    }

    /** Dorongan singkat masuk ke terowongan. */
    fun rush() {
        burst = 1f
    }

    /** Ganti isi bulan: sampul baru dibagikan dari tengah seperti kartu. */
    fun dealCalendar() {
        for (i in 0 until COUNT) placeStack(i, width / 2, height * 0.5f, unit() * 0.34f, (r[i] - 0.5f) * 1.4f, 0f)
        go(CoverScene.CALENDAR, 0.4f, byIndex = true)
    }

    private fun placeStack(i: Int, x: Float, y: Float, size: Float, rot: Float, alpha: Float) {
        set(x, y, size, rot, 0f, alpha, -i.toFloat())
        target.copyInto(cur, i * STRIDE)
        velocity.fill(0f, i * STRIDE, (i + 1) * STRIDE)
        shape[i] = null
    }

    fun startDrag() {
        dragging = true
    }

    fun drag(dx: Float) {
        if (width <= 0f) return
        yawSpeed = dx / width * 2.4f
        yaw += yawSpeed
    }

    fun endDrag() {
        dragging = false
    }

    fun update(seconds: Float) {
        if (width <= 0f || height <= 0f) return
        val dt = if (animate) seconds else 0f
        time += dt
        travel += burst * dt * 0.55f
        burst *= exp(-dt * 1.7f)
        if (!dragging) {
            // yawSpeed dicatat per frame 60 Hz; dikalikan dt supaya sama di layar 60, 120, dan 144 Hz.
            yaw += yawSpeed * dt * 60f
            yawSpeed *= exp(-dt * 3f)
        }
        for (i in 0 until COUNT) move(i, dt)
        sortByDepth()
        updateStars(dt)
        updateBackdrop(if (animate) 1f - exp(-dt * 5f) else 1f)
    }

    private fun move(i: Int, dt: Float) {
        val o = i * STRIDE
        if (time >= switchAt[i]) {
            switchAt[i] = Float.MAX_VALUE
            dayOf[i] = selectedDay
            shape[i] = scene
            startSpring(i, scene, dt)
            lastX[i] = target[X]
            lastY[i] = target[Y]
        }
        // Belum pernah punya bentuk: tetap di tumpukan sampai gilirannya.
        val current = shape[i] ?: return
        place(i, current)
        // Bentuk yang berputar kembali ke awal hanya boleh melompat saat sampulnya tak terlihat. Kalau masih
        // terlihat (di tengah perpindahan), jaraknya dititipkan ke pegas supaya sampul terbang ke sana.
        val jumped = abs(target[X] - lastX[i]) > width * 0.12f || abs(target[Y] - lastY[i]) > height * 0.12f
        if (jumped && dt > 0f && cur[o + ALPHA] > 0.05f) {
            for (c in 0 until STRIDE) rest[o + c] = cur[o + c] - target[c]
        }
        lastX[i] = target[X]
        lastY[i] = target[Y]
        if (dt > 0f) settle(o, dt)
        for (c in 0 until STRIDE) {
            val next = target[c] + rest[o + c]
            // Sampul yang keluar layar lalu muncul lagi di sisi lain bukan gerakan nyata.
            val step = next - cur[o + c]
            velocity[o + c] = if (dt > 0f && !(c <= Y && abs(step) > width * 0.2f)) step / dt else 0f
            cur[o + c] = next
        }
    }

    private fun startSpring(i: Int, next: CoverScene, dt: Float) {
        val o = i * STRIDE
        if (!animate) {
            rest.fill(0f, o, o + STRIDE)
            restVelocity.fill(0f, o, o + STRIDE)
            return
        }
        val step = if (dt > 0f) dt else 1f / 120f
        time -= step
        place(i, next)
        target.copyInto(before)
        time += step
        place(i, next)
        val limit = width * 5f
        for (c in 0 until STRIDE) {
            var gap = cur[o + c] - target[c]
            if (c == ROT) gap = shortest(gap, TAU)
            if (c == FLIP) gap = shortest(gap, PI_F)
            rest[o + c] = gap
            val own = (target[c] - before[c]) / step
            val carried = velocity[o + c] - if (abs(own) > limit) 0f else own
            restVelocity[o + c] = if (c <= SIZE) carried.coerceIn(-limit, limit) else carried.coerceIn(-12f, 12f)
        }
        // Dorongan ke samping membuat lintasannya melengkung, bukan garis lurus.
        val bend = if (next == CoverScene.CALENDAR || next == CoverScene.DAY) 0.7f else 1.6f
        restVelocity[o + X] -= rest[o + Y] * bend
        restVelocity[o + Y] += rest[o + X] * bend
    }

    /** Pegas sedikit lentur untuk posisi, dan peredaman biasa untuk kejernihan serta kedalaman. */
    private fun settle(o: Int, dt: Float) {
        val steps = ceil(dt / MAX_STEP).toInt().coerceAtLeast(1)
        val h = dt / steps
        repeat(steps) {
            for (c in X..FLIP) {
                val pull = -STIFFNESS * rest[o + c] - DAMPING * restVelocity[o + c]
                restVelocity[o + c] += pull * h
                rest[o + c] += restVelocity[o + c] * h
            }
        }
        val fade = exp(-dt * 6f)
        rest[o + ALPHA] *= fade
        rest[o + Z] *= fade
    }

    private fun shortest(gap: Float, period: Float): Float = gap - floor(gap / period + 0.5f) * period

    private fun updateStars(dt: Float) {
        val visible = scene != CoverScene.CALENDAR && scene != CoverScene.WALL && scene != CoverScene.FIVE
        starGlow += ((if (visible) 1f else 0f) - starGlow) * if (animate) 1f - exp(-dt * 4f) else 1f
        val speed = 0.05f + burst * 0.9f
        val tail = 0.012f + burst * 0.09f
        for (i in 0 until STARS) {
            starDepth[i] = fraction(starDepth[i] - speed * dt)
            val a = starAngle[i] + yaw * 0.6f + time * 0.03f
            star(i * 4, a, starRing[i], starDepth[i])
            star(i * 4 + 2, a, starRing[i], starDepth[i] + tail)
        }
    }

    private fun star(at: Int, angle: Float, ring: Float, depth: Float) {
        val k = ring / (0.1f + depth * 1.4f)
        starLines[at] = width / 2 + cos(angle) * width * k
        starLines[at + 1] = height / 2 + sin(angle) * height * k
    }

    /** Hampir selalu sudah terurut dari frame sebelumnya, jadi insertion sort paling murah. */
    private fun sortByDepth() {
        for (n in 1 until COUNT) {
            val item = order[n]
            val z = cur[item * STRIDE + Z]
            var j = n - 1
            while (j >= 0 && cur[order[j] * STRIDE + Z] > z) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = item
        }
    }

    private fun unit() = min(width, height * 0.62f)

    private fun place(i: Int, scene: CoverScene) {
        when (scene) {
            CoverScene.TUNNEL -> tunnel(i)
            CoverScene.YEAR -> year(i)
            CoverScene.WALL -> wall(i, 0.34f, 0f)
            CoverScene.BARS -> bars(i)
            CoverScene.HELIX -> helix(i)
            CoverScene.ORBIT -> orbit(i)
            CoverScene.FIVE -> five(i)
            CoverScene.GLOBE -> globe(i)
            CoverScene.CLOCK -> clock(i)
            CoverScene.HEART -> heart(i)
            CoverScene.CALENDAR -> calendar(i)
            CoverScene.DAY -> day(i)
        }
    }

    private fun set(x: Float, y: Float, size: Float, rot: Float, turn: Float, alpha: Float, z: Float) {
        target[X] = x
        target[Y] = y
        target[SIZE] = size
        target[ROT] = rot
        target[FLIP] = turn
        target[ALPHA] = alpha
        target[Z] = z
    }

    private fun tunnel(i: Int) {
        val z = 1f - fraction(i / COUNT.toFloat() + time * 0.05f + travel)
        val d = 0.13f + z * z * 2.1f
        val k = 0.36f / d
        val a = phase[i] + yaw + time * 0.09f * if (i % 2 == 1) 1f else 0.55f
        val ring = 0.6f + r[i] * 0.24f
        val alpha = min(1f, (1f - z) * 4.5f) * min(1f, z * 14f) * (0.45f + 0.55f * min(1f, k * 1.4f))
        set(
            width / 2 + cos(a) * width * ring * k,
            height / 2 + sin(a) * height * ring * k * 0.86f,
            unit() * 0.4f * k * (0.75f + q[i] * 0.4f),
            tilt[i] + spin[i] * time, flip[i] * time, alpha, -d,
        )
    }

    private fun year(i: Int) {
        if (i * 2 >= yearDots.size) return rain(i, 0.13f, -9f)
        val dx = yearDots[i * 2]
        val dy = yearDots[i * 2 + 1]
        val cell = minOf(width * 0.86f / 11f, height * 0.62f / 16f, 52f * density)
        val sway = sin(time * 1.5f + dx * 0.35f + dy * 0.2f)
        val turn = max(0f, sin(time * 0.7f - dx * 0.16f - dy * 0.07f) - 0.9f) * 10f * PI_F
        set(width / 2 + dx * cell, height * 0.42f + dy * cell + sway * 2.5f * density, cell * 1.04f, if (i % 3 == 0) sway * 0.12f else 0f, turn, 1f, 0f)
    }

    private fun wall(i: Int, alpha: Float, z: Float) {
        val size = unit() * 0.27f
        val gap = size * 1.12f
        val columns = max(8, ceil(hypot(width, height) / gap).toInt() + 1)
        val rows = ceil(COUNT / columns.toFloat())
        val row = i / columns
        val span = columns * gap
        val shift = (time * 26f * density + yaw * width * 0.4f) * if (row % 2 == 1) 1f else -1f
        val u = fraction(((i % columns) * gap + shift) / span) * span - span / 2
        val v = (row - (rows - 1) / 2) * gap
        // Baris yang kembali ke awal memudar di tepi, jadi tidak terlihat melompat.
        val edge = ((span / 2 - abs(u)) / (gap * 0.5f)).coerceIn(0f, 1f)
        set(width / 2 + u * WALL_COS - v * WALL_SIN, height / 2 + u * WALL_SIN + v * WALL_COS, size, WALL_ANGLE, 0f, alpha * edge, z)
    }

    private fun bars(i: Int) {
        val column = barColumn[i]
        if (column < 0) return rain(i, 0.12f, -9f)
        val step = barStep()
        val size = min(step * 0.92f, height * 0.5f / BAR_ROWS)
        val peak = column == peakColumn
        set(
            width / 2 + (column - 3) * step,
            barBase() - barRow[i] * size * 0.98f - size / 2 + sin(time * 1.6f + column * 0.8f + barRow[i] * 0.2f) * 1.5f * density,
            size * if (peak) 1.06f else 0.94f,
            if (peak) sin(time + i) * 0.09f else 0f, 0f, if (peak) 1f else 0.5f, barRow[i].toFloat(),
        )
    }

    fun barStep(): Float = min(width * 0.88f, 520f * density) / 7f

    fun barBase(): Float = height * 0.82f

    private fun helix(i: Int) {
        val y = fraction(i / COUNT.toFloat() + time * 0.018f) * 1.3f - 0.15f
        val a = y * TAU * 1.7f + time * 0.55f + yaw + (i % 2) * PI_F
        val z = sin(a)
        val main = featured[i]
        // Titik awal dan akhir pilinan ada di luar layar; memudar di sana agar tidak muncul mendadak.
        val edge = (min(y + 0.15f, 1.15f - y) / 0.08f).coerceIn(0f, 1f)
        set(
            width / 2 + cos(a) * min(width * 0.4f, 330f * density), y * height,
            unit() * (if (main) 0.3f else 0.17f) * (1f + z * 0.35f), cos(a) * 0.22f, cos(a) * 0.9f,
            (if (main) 1f else 0.4f) * (if (z < 0f) 0.65f else 1f) * edge, z + if (main) 0.6f else 0f,
        )
    }

    private fun orbit(i: Int) {
        val cy = height * 0.4f
        if (i == HERO) return set(width / 2, cy, unit() * 0.56f, sin(time * 0.8f) * 0.05f, sin(time * 0.6f) * 0.35f, 1f, 0.15f)
        val lane = i % 4
        val a = phase[i] * 3f + time * ORBIT_SPEED[lane] + yaw
        val radius = ORBIT_RADIUS[lane] * unit()
        val z = sin(a)
        val x = cos(a) * radius
        val y = z * radius * (0.3f + lane * 0.13f)
        val c = cos(ORBIT_TILT[lane])
        val s = sin(ORBIT_TILT[lane])
        set(
            width / 2 + x * c - y * s, cy + x * s + y * c * 1.25f,
            unit() * 0.17f * (1f + z * 0.42f) * (0.8f + q[i] * 0.5f),
            tilt[i] + spin[i] * time, flip[i] * time, 0.72f + 0.28f * z, z,
        )
    }

    private fun five(i: Int) {
        val rank = i - HERO
        if (rank !in 0..4) return wall(i, 0.09f, -9f)
        val span = min(width, 480f * density)
        set(
            (width - span) / 2 + span * 0.21f, height * fiveRowCenter(rank), min(span * 0.25f, height * 0.115f),
            FIVE_TILT[rank] + sin(time + rank) * 0.02f, sin(time * 0.7f + rank) * 0.2f, 1f, 1f,
        )
    }

    private fun globe(i: Int) {
        val y = 1f - 2f * (i + 0.5f) / COUNT
        val ring = sqrt(1f - y * y)
        val a = phase[i] + time * 0.32f + yaw
        val z = sin(a) * ring
        val zoom = 1.55f / (1.55f - z * 0.62f)
        val radius = unit() * 0.43f * zoom
        set(
            width / 2 + cos(a) * ring * radius, height * 0.33f + y * radius, unit() * 0.115f * zoom * zoom,
            if (i % 3 == 0) tilt[i] * 0.4f else 0f, cos(a) * ring * 1.15f, 0.775f + 0.225f * z, z,
        )
    }

    private fun clock(i: Int) {
        val hour = hourOf[i]
        if (hour < 0) return rain(i, 0.1f, -9f)
        val a = hour / 24f * TAU - PI_F / 2
        val radius = unit() * 0.215f * HOUR_STEP.pow(hourRow[i]) * (1f + 0.02f * sin(time * 1.8f - hourRow[i] * 0.7f + hour * 0.5f))
        val peak = hour == peakHour
        set(
            width / 2 + cos(a) * radius, clockCenter() + sin(a) * radius,
            radius * TAU / 24f * if (peak) 1.08f else 0.9f, a + PI_F / 2, 0f, if (peak) 1f else 0.62f, if (peak) 1f else 0f,
        )
    }

    fun clockCenter(): Float = height * 0.37f

    private fun heart(i: Int) {
        val beat = max(0f, sin(time * 5.2f)).pow(6) * 0.045f + max(0f, sin(time * 5.2f - 0.9f)).pow(6) * 0.025f
        val cell = unit() * 0.92f / heartColumns * (1f + beat)
        val cy = height * 0.34f
        if (i == HERO) {
            return set(width / 2, cy, cell * 3.1f, sin(time * 0.8f) * 0.04f, sin(time * 0.6f) * 0.3f, 1f, 5f)
        }
        val n = if (i > HERO) i - 1 else i
        if (n * 2 >= heartDots.size) return rain(i, 0.1f, -9f)
        val sway = sin(time * 1.3f + n * 0.7f)
        set(
            width / 2 + heartDots[n * 2] * cell, cy + heartDots[n * 2 + 1] * cell, cell * 1.03f,
            if (i % 3 == 0) sway * 0.1f else 0f, max(0f, sin(time * 0.8f + n * 1.7f) - 0.95f) * 20f * PI_F, 1f, 0f,
        )
    }

    private fun rain(i: Int, alpha: Float, z: Float) {
        val y = fraction(q[i] + time * 0.045f * (0.6f + r[i])) * 1.4f - 0.2f
        set(width * fraction(phase[i] * 0.618f), y * height, unit() * (0.13f + r[i] * 0.2f), tilt[i] + spin[i] * time, flip[i] * time, alpha, z)
    }

    private fun calendar(i: Int) {
        if (i < 31 && cells[i * 3 + 2] > 0f) return set(cells[i * 3], cells[i * 3 + 1], cells[i * 3 + 2], 0f, 0f, 1f, 0f)
        set(width / 2 + cos(phase[i]) * width * 1.3f, height / 2 + sin(phase[i]) * height * 1.1f, unit() * 0.3f, phase[i] % TAU, 0f, 0f, -1f)
    }

    private fun day(i: Int) {
        val selectedDay = dayOf[i]
        if (i == selectedDay) return set(dayX, dayY, daySize, sin(time * 0.7f) * 0.025f, sin(time * 0.55f) * 0.22f, 1f, 9f)
        if (i >= 31 || cells[i * 3 + 2] <= 0f) return calendar(i)
        val a = atan2(cells[i * 3 + 1] - cells[selectedDay * 3 + 1], cells[i * 3] - cells[selectedDay * 3]) + (r[i] - 0.5f) * 0.3f + time * 0.03f
        set(
            width / 2 + cos(a) * width * (0.55f + q[i] * 0.2f), height * 0.3f + sin(a) * height * (0.42f + r[i] * 0.2f),
            cells[i * 3 + 2] * (1.2f + q[i]), tilt[i] + time * 0.05f, 0f, 0.16f, 0f,
        )
    }

    fun draw(canvas: Canvas) {
        if (width <= 0f || height <= 0f) return
        val lift = lift + pulse * 0.14f
        canvas.drawColor(
            (0xFF shl 24) or (mix(BASE_R, glowR, lift) shl 16) or (mix(BASE_G, glowG, lift) shl 8) or mix(BASE_B, glowB, lift),
        )
        canvas.drawRect(0f, 0f, width, height, vignette)
        if (starGlow > 0.01f) {
            starPaint.alpha = (starGlow * (70 + pulse * 80)).toInt()
            canvas.drawLines(starLines, starPaint)
        }
        for (n in 0 until COUNT) drawCover(canvas, order[n])
        for (k in scrims.indices) {
            if (scrimAlpha[k] <= 0.004f) continue
            scrims[k].alpha = (scrimAlpha[k] * 255).toInt()
            canvas.drawRect(0f, 0f, width, height, scrims[k])
        }
    }

    private fun mix(from: Float, to: Float, amount: Float): Int = (from + (to - from) * amount).toInt().coerceIn(0, 255)

    private fun drawCover(canvas: Canvas, i: Int) {
        val o = i * STRIDE
        val alpha = cur[o + ALPHA].coerceIn(0f, 1f)
        val size = max(1f, cur[o + SIZE]) * (1f + pulse * if (i == HERO) 0.09f else 0.05f)
        val reach = size * 0.75f
        val x = cur[o + X]
        val y = cur[o + Y]
        if (alpha < 0.01f || x < -reach || x > width + reach || y < -reach || y > height + reach) return
        val facing = abs(cos(cur[o + FLIP]))
        val half = size / 2
        val corner = size * MemoryCover.CORNER
        canvas.save()
        canvas.translate(x, y)
        canvas.rotate(cur[o + ROT] * DEGREES)
        canvas.scale(max(0.03f, facing), 1f)
        if (size > 90f * density && alpha > 0.6f && shape[i] != CoverScene.TUNNEL) {
            shadePaint.color = SHADE
            shadePaint.alpha = (alpha * 82).toInt()
            canvas.drawRoundRect(-half + size * 0.03f, -half + size * 0.07f, half + size * 0.03f, half + size * 0.07f, corner, corner, shadePaint)
        }
        rect.set(-half, -half, half, half)
        val cover = covers[i]
        val bitmap = cover?.bitmapFor(size)
        // Sampul yang sangat dekat dengan kamera jadi buram, seperti lensa sungguhan.
        val soft = cover?.soft
        val blur = if (soft == null || shape[i] != CoverScene.TUNNEL) 0f else ((size / unit() - 0.5f) / 0.3f).coerceIn(0f, 1f)
        if (bitmap != null) {
            if (blur > 0f) {
                val wide = half * MemoryCover.SOFT_SPREAD
                rect.set(-wide, -wide, wide, wide)
                bitmapPaint.alpha = (alpha * blur * 255).toInt()
                canvas.drawBitmap(soft!!, null, rect, bitmapPaint)
                rect.set(-half, -half, half, half)
            }
            bitmapPaint.alpha = (alpha * (1f - blur) * 255).toInt()
            if (blur < 1f) canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
        } else {
            shadePaint.color = cover?.argb ?: EMPTY[i % EMPTY.size]
            shadePaint.alpha = (alpha * 255).toInt()
            canvas.drawRoundRect(rect, corner, corner, shadePaint)
        }
        if (facing < 0.97f && blur < 0.5f) {
            shadePaint.color = SHADE
            shadePaint.alpha = (alpha * (1f - facing) * 128).toInt()
            canvas.drawRoundRect(rect, corner, corner, shadePaint)
        }
        canvas.restore()
    }

    private fun updateBackdrop(amount: Float) {
        val tint = when (scene) {
            CoverScene.DAY -> covers[selectedDay]?.glow
            CoverScene.HELIX -> covers[1]?.glow
            CoverScene.GLOBE -> covers[HERO + 2]?.glow
            CoverScene.CLOCK -> NIGHT_GLOW
            CoverScene.WALL, CoverScene.FIVE -> covers[HERO + 1]?.glow
            else -> covers[HERO]?.glow
        } ?: CORAL_GLOW
        val red = (tint shr 16 and 0xFF).toFloat()
        val green = (tint shr 8 and 0xFF).toFloat()
        val blue = (tint and 0xFF).toFloat()
        // Sampul yang sangat terang diredupkan supaya tulisan krem tetap terbaca.
        val dim = min(1f, 115f / max(1f, 0.3f * red + 0.59f * green + 0.11f * blue))
        glowR += (red * dim - glowR) * amount * 0.6f
        glowG += (green * dim - glowG) * amount * 0.6f
        glowB += (blue * dim - glowB) * amount * 0.6f
        lift += ((if (scene == CoverScene.CALENDAR || scene == CoverScene.FIVE) 0.34f else 0.55f) - lift) * amount
        val wanted = when (scene) {
            CoverScene.TUNNEL -> 0
            CoverScene.WALL -> 1
            CoverScene.ORBIT, CoverScene.HELIX, CoverScene.GLOBE, CoverScene.CLOCK, CoverScene.HEART -> 2
            CoverScene.YEAR -> 3
            CoverScene.DAY -> 4
            else -> -1
        }
        for (k in 0 until SCRIMS) scrimAlpha[k] += ((if (k == wanted) 1f else 0f) - scrimAlpha[k]) * amount
    }

    private fun buildBackdrop() {
        vignette = Paint().apply {
            isDither = true
            shader = RadialGradient(width / 2, height * 0.42f, max(width, height) * 0.7f, intArrayOf(BASE and 0x00FFFFFF, BASE), null, Shader.TileMode.CLAMP)
        }
        scrims = arrayOf(
            centerScrim(max(width * 0.62f, height * 0.3f)),
            centerScrim(max(width * 0.75f, height * 0.36f)),
            bottomScrim(0.55f, 0.74f),
            bottomScrim(0.7f, 0.82f),
            bottomScrim(0.36f, 0.56f),
        )
    }

    private fun centerScrim(radius: Float) = Paint().apply {
        isDither = true
        shader = RadialGradient(width / 2, height / 2, radius, intArrayOf(0xEB0C0B0E.toInt(), 0xB80C0B0E.toInt(), 0x000C0B0E), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }

    private fun bottomScrim(start: Float, solid: Float) = Paint().apply {
        isDither = true
        shader = LinearGradient(0f, height * start, 0f, height, intArrayOf(0x000C0B0E, 0xE00C0B0E.toInt(), 0xF70C0B0E.toInt()), floatArrayOf(0f, (solid - start) / (1f - start), 1f), Shader.TileMode.CLAMP)
    }

    companion object {
        const val COUNT = 96

        /** Lagu teratas ada di [HERO], lima besar di [HERO] sampai [HERO] + 4. */
        const val HERO = 90
        const val BAR_ROWS = 12
        private const val HOUR_ROWS = 4
        private const val HOUR_STEP = 1.27f
        private const val STARS = 72
        private const val SCRIMS = 5

        // Setara pegas dengan frekuensi 7 rad/dtk dan redaman 0,84: tiba dalam ±1 detik, sedikit memantul.
        private const val STIFFNESS = 49f
        private const val DAMPING = 11.8f
        private const val MAX_STEP = 1f / 90f

        fun fiveRowCenter(rank: Int): Float = 0.27f + rank * 0.122f

        private const val STRIDE = 7
        private const val X = 0
        private const val Y = 1
        private const val SIZE = 2
        private const val ROT = 3
        private const val FLIP = 4
        private const val ALPHA = 5
        private const val Z = 6
        private const val PI_F = PI.toFloat()
        private const val TAU = 2f * PI_F
        private const val DEGREES = 180f / PI_F
        private const val WALL_ANGLE = -0.3f
        private val WALL_COS = cos(WALL_ANGLE)
        private val WALL_SIN = sin(WALL_ANGLE)
        private val ORBIT_RADIUS = floatArrayOf(0.62f, 0.86f, 1.15f, 1.5f)
        private val ORBIT_SPEED = floatArrayOf(0.5f, -0.36f, 0.28f, -0.2f)
        private val ORBIT_TILT = floatArrayOf(-0.45f, 0.5f, -0.2f, 0.9f)
        private val FIVE_TILT = floatArrayOf(-0.09f, 0.07f, -0.05f, 0.1f, -0.07f)
        private const val BASE = 0xFF0C0B0E.toInt()
        private const val SHADE = 0xFF000000.toInt()
        private const val BASE_R = 12f
        private const val BASE_G = 11f
        private const val BASE_B = 14f
        private const val CORAL_GLOW = 0xFFB4391F.toInt()
        private const val NIGHT_GLOW = 0xFF3A3F9E.toInt()
        private val EMPTY = intArrayOf(0xFF3A2320.toInt(), 0xFF5A2A20.toInt(), 0xFF2A262E.toInt(), 0xFF7A3425.toInt())

        /** Angka 0-9 dari titik 5x7; tiap titik satu sampul. */
        private val GLYPHS = arrayOf(
            "01110100011000110001100011000101110", "00100011000010000100001000010001110",
            "01110100010000100110010001000011111", "11110000010000101110000010000111110",
            "00010001100101010010111110001000010", "11111100001111000001000011000101110",
            "01110100001000011110100011000101110", "11111000010001000100010000100001000",
            "01110100011000101110100011000101110", "01110100011000101111000010000101110",
        )

        private fun fraction(v: Float): Float = v - floor(v)
    }
}
