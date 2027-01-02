package com.xeno.mupa.ui.screens.settings

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val TAU = (2 * PI).toFloat()
private const val HALF_TURN = PI.toFloat()

/**
 * Gambar hidup satu suasana Audio Lab.
 *
 * `time` dalam detik; `energy` 0 untuk jendela kecil yang nyaris diam, 1 untuk suasana yang dipilih.
 * Warna dan bentuk yang tetap dibuat sekali per ukuran, jadi tiap frame tidak meninggalkan sampah memori.
 */
internal abstract class LabSceneArt(private val sky: Array<Pair<Float, Color>>) {
    private var builtFor = Size.Unspecified
    private lateinit var skyBrush: Brush

    /** Satuan desain: tinggi gambar 128. */
    protected var unit = 1f

    fun DrawScope.render(time: Float, energy: Float) {
        if (size.width < 1f || size.height < 1f) return
        if (size != builtFor) {
            builtFor = size
            unit = size.height / 128f
            skyBrush = Brush.verticalGradient(*sky, endY = size.height)
            build(size)
        }
        drawRect(skyBrush)
        paint(time, energy)
    }

    protected abstract fun build(size: Size)
    protected abstract fun DrawScope.paint(time: Float, energy: Float)

    companion object {
        fun of(scene: MupaFxScenePreset): LabSceneArt = when (scene) {
            MupaFxScenePreset.OFF -> CalmLine()
            MupaFxScenePreset.SLOWED_REVERB -> EchoWaves()
            MupaFxScenePreset.STUDIO_WARM -> WarmBars()
            MupaFxScenePreset.HEADPHONE_AIR -> AirRipples()
            MupaFxScenePreset.LATE_NIGHT -> NightSky()
            MupaFxScenePreset.EIGHT_D_ORBIT -> HeadOrbit()
        }
    }
}

/** Cahaya bulat yang memudar; digeser dan dibesarkan lewat transformasi supaya gradiennya cukup dibuat sekali. */
private class Glow(color: Color) {
    private val brush = Brush.radialGradient(0f to color, 0.45f to color.copy(alpha = color.alpha * 0.32f), 1f to color.copy(alpha = 0f), center = Offset.Zero, radius = 1f)

    fun DrawScope.at(center: Offset, radius: Float, alpha: Float) {
        if (alpha <= 0.003f || radius < 1f) return
        translate(center.x, center.y) {
            scale(radius, radius, Offset.Zero) { drawCircle(brush, 1f, Offset.Zero, alpha.coerceAtMost(1f)) }
        }
    }
}

private fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t

/** Kepala dengan headphone, dipakai dua suasana. */
private fun DrawScope.head(center: Offset, radius: Float, skin: Color, cup: Color) {
    drawCircle(skin, radius, center)
    val band = radius * 1.2f
    drawArc(
        cup, 190.8f, 158.4f, false,
        center - Offset(band, band), Size(band * 2, band * 2),
        style = Stroke(radius * 0.24f, cap = StrokeCap.Round),
    )
    for (side in -1..1 step 2) {
        drawRoundRect(
            cup,
            Offset(center.x + side * radius * 1.16f - radius * 0.26f, center.y - radius * 0.4f),
            Size(radius * 0.52f, radius * 0.96f),
            CornerRadius(radius * 0.24f),
        )
    }
}

/** Mati: garis tenang yang nyaris tidak bergerak. */
private class CalmLine : LabSceneArt(arrayOf(0f to Color(0xFF2A2D36), 1f to Color(0xFF15171D))) {
    private val glow = Glow(Color(0xFFDCE4F5))
    private val path = Path()
    private lateinit var line: Brush
    private lateinit var stroke: Stroke

    override fun build(size: Size) {
        val cream = Color(0xFFF5F3EE)
        line = Brush.horizontalGradient(0f to cream.copy(alpha = 0f), 0.28f to cream, 0.72f to cream, 1f to cream.copy(alpha = 0f), endX = size.width)
        stroke = Stroke(2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    override fun DrawScope.paint(time: Float, energy: Float) {
        val y = size.height * 0.4f
        with(glow) { at(Offset(size.width / 2, y), size.height * 0.5f, 0.07f + 0.07f * energy) }
        val tall = (0.7f + energy * 1.9f) * unit
        path.rewind()
        for (i in 0..STEPS) {
            val k = i / STEPS.toFloat()
            val py = y + sin(k * TAU * 1.5f - time * 0.9f) * tall * sin(k * HALF_TURN)
            if (i == 0) path.moveTo(0f, py) else path.lineTo(size.width * k, py)
        }
        drawPath(path, line, 0.6f + 0.35f * energy, stroke)
    }

    private companion object { const val STEPS = 48 }
}

/** Slowed + Reverb: satu gelombang pelan dengan gema yang memudar di bawahnya. */
private class EchoWaves : LabSceneArt(arrayOf(0f to Color(0xFF3A2670), 0.55f to Color(0xFF241748), 1f to Color(0xFF150E2C))) {
    private val glow = Glow(Color(0xFFB280FF))
    private val path = Path()
    private lateinit var main: Brush
    private lateinit var echo: Brush
    private lateinit var mainStroke: Stroke
    private lateinit var echoStroke: Stroke

    override fun build(size: Size) {
        main = Brush.horizontalGradient(0f to Color(0x00C4A0FF), 0.18f to Color(0xFFF4ECFF), 0.75f to Color(0xFFFFD9F4), 1f to Color(0x00FFBEEB), endX = size.width)
        echo = Brush.horizontalGradient(0f to Color(0x00C4A0FF), 0.18f to Color(0xFFBA96FF), 0.75f to Color(0xCCE296EB), 1f to Color(0x00FFBEEB), endX = size.width)
        mainStroke = Stroke(2.6f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        echoStroke = Stroke(2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }

    override fun DrawScope.paint(time: Float, energy: Float) {
        val cy = size.height * 0.36f
        with(glow) { at(Offset(size.width * 0.34f, cy), size.height * 0.85f, 0.3f + 0.12f * energy) }
        for (k in 4 downTo 0) {
            val tall = size.height * 0.135f * (1 - k * 0.07f)
            path.rewind()
            for (i in 0..STEPS) {
                val v = i / STEPS.toFloat()
                val y = cy + k * 7.5f * unit + sin(v * TAU * 1.12f - time * 0.85f + k * 0.5f) * tall * (0.35f + 0.65f * sin(v * HALF_TURN))
                if (i == 0) path.moveTo(0f, y) else path.lineTo(size.width * v, y)
            }
            if (k == 0) drawPath(path, main, style = mainStroke) else drawPath(path, echo, FADE[k], echoStroke)
        }
    }

    private companion object {
        const val STEPS = 48
        val FADE = floatArrayOf(1f, 0.46f, 0.27f, 0.15f, 0.08f)
    }
}

/** Studio Warm: batang yang naik turun pelan dalam cahaya lampu studio. */
private class WarmBars : LabSceneArt(arrayOf(0f to Color(0xFF5B2E15), 0.55f to Color(0xFF33190D), 1f to Color(0xFF1B0E08))) {
    private val glow = Glow(Color(0xFFFF9642))
    private lateinit var bar: Brush
    private var tall = FloatArray(0)

    override fun build(size: Size) {
        val cy = size.height * 0.4f
        bar = Brush.verticalGradient(0f to Color(0xFFFFF0C9), 0.5f to Color(0xFFFFB35E), 1f to Color(0xFFE9702F), startY = cy - size.height * 0.32f, endY = cy + size.height * 0.32f)
        tall = FloatArray((size.width / (15f * unit)).roundToInt().coerceIn(7, 40))
    }

    override fun DrawScope.paint(time: Float, energy: Float) {
        val cy = size.height * 0.4f
        val gap = size.width / (tall.size + 1)
        var level = 0f
        for (i in tall.indices) {
            val bell = 0.34f + 0.66f * sin((i + 0.5f) / tall.size * HALF_TURN)
            val v = (0.5f + 0.5f * sin(time * 0.95f + i * 0.72f)) * (0.62f + 0.38f * sin(time * 0.51f + i * 1.9f))
            tall[i] = (0.14f + 0.5f * v) * bell
            level += v
        }
        with(glow) { at(Offset(size.width / 2, cy), size.height * 0.95f, 0.26f + 0.2f * (level / tall.size) * (0.5f + 0.5f * energy)) }
        val width = min(7f * unit, gap * 0.5f)
        for (i in tall.indices) {
            val x = gap * (i + 1)
            val half = tall[i] * size.height * 0.5f
            drawLine(bar, Offset(x, cy - half), Offset(x, cy + half), width, StrokeCap.Round)
        }
    }
}

/** Headphone Air: riak udara keluar dari kedua telinga. */
private class AirRipples : LabSceneArt(arrayOf(0f to Color(0xFF1A6283), 0.55f to Color(0xFF0F3A52), 1f to Color(0xFF08202F))) {
    private val glow = Glow(Color(0xFF8CDCFF))

    override fun build(size: Size) = Unit

    override fun DrawScope.paint(time: Float, energy: Float) {
        val r = 13.5f * unit
        val centre = Offset(size.width / 2, size.height * 0.385f + sin(time * 1.1f) * 1.1f * unit * energy)
        with(glow) { at(centre, size.height * 0.7f, 0.22f + 0.1f * energy) }
        for (k in 0 until 4) {
            val p = (time * 0.24f + k / 4f) % 1f
            val reach = mix(r * 0.9f, size.height * 0.5f + size.width * 0.1f, p)
            val alpha = (1 - p).pow(1.5f) * (0.42f + 0.5f * energy) * min(1f, p * 7)
            val stroke = Stroke(mix(3f, 1.3f, p) * unit, cap = StrokeCap.Round)
            for (side in -1..1 step 2) {
                val c = Offset(centre.x + side * r * 0.7f, centre.y)
                drawArc(RIPPLE, if (side > 0) -47f else 133f, 94f, false, c - Offset(reach, reach), Size(reach * 2, reach * 2), alpha, stroke)
            }
        }
        head(centre, r, Color(0xFFF2FBFF), Color(0xFF8FD6F7))
    }

    private companion object { val RIPPLE = Color(0xFFD6F2FF) }
}

/** Late Night: bintang berkelip dan bergeser pelan, sesekali satu melintas. */
private class NightSky : LabSceneArt(arrayOf(0f to Color(0xFF080D2B), 0.5f to Color(0xFF151C4D), 1f to Color(0xFF3A3474))) {
    private class Star(val x: Float, val y: Float, val size: Float, val rate: Float, val phase: Float, val tint: Float)

    private val glow = Glow(Color(0xFFFFE8BC))
    private val moon = Path()
    private val hills = Array(2) { Path() }
    private var isWide = false

    override fun build(size: Size) {
        isWide = size.width > size.height * 1.5f
        val r = moonRadius()
        val c = moonCentre(size)
        val full = Path().apply { addOval(Rect(c, r)) }
        val bite = Path().apply { addOval(Rect(c + Offset(r * 0.62f, -r * 0.32f), r * 0.9f)) }
        moon.rewind()
        moon.op(full, bite, PathOperation.Difference)
        for (k in hills.indices) {
            val base = if (k == 0) 0.73f else 0.84f
            val bend = if (k == 0) 1.3f else 1.9f
            val shift = if (k == 0) 0f else 2.1f
            hills[k].rewind()
            hills[k].moveTo(0f, size.height)
            for (i in 0..HILL_STEPS) {
                val x = size.width * i / HILL_STEPS
                val q = x / size.height * bend
                hills[k].lineTo(x, size.height * (base + sin(q + shift) * 0.05f + sin(q * 2.3f + shift * 2) * 0.02f))
            }
            hills[k].lineTo(size.width, size.height)
            hills[k].close()
        }
    }

    private fun moonRadius() = (if (isWide) 20f else 12.5f) * unit
    private fun moonCentre(size: Size) = Offset(size.width * (if (isWide) 0.8f else 0.7f), size.height * 0.29f)

    override fun DrawScope.paint(time: Float, energy: Float) {
        val span = size.width + 16f * unit
        val count = if (isWide) STARS.size else STARS.size / 2
        for (i in 0 until count) {
            val s = STARS[i]
            val x = (s.x * span + time * (0.5f + s.tint * 1.5f) * unit) % span - 8f * unit
            val y = s.y * size.height * 0.62f + 2f * unit
            val twinkle = 0.5f + 0.5f * sin(time * s.rate * 1.25f + s.phase)
            val alpha = (0.22f + 0.78f * twinkle * twinkle) * (0.62f + 0.38f * energy)
            val color = if (s.tint > 0.72f) WARM_STAR else COOL_STAR
            drawCircle(color, (0.55f + s.size * s.size * 1.15f) * unit, Offset(x, y), alpha)
            if (s.size > 0.8f && twinkle > 0.6f) {
                val ray = (twinkle - 0.6f) * 13f * unit
                drawLine(color, Offset(x - ray, y), Offset(x + ray, y), 0.8f * unit, alpha = alpha * 0.55f)
                drawLine(color, Offset(x, y - ray), Offset(x, y + ray), 0.8f * unit, alpha = alpha * 0.55f)
            }
        }
        with(glow) { at(moonCentre(size), moonRadius() * 4.2f, 0.34f + 0.05f * sin(time * 0.7f)) }
        drawPath(moon, MOON)
        val sinceLast = (time + 3.5f) % SHOOTING_EVERY
        if (sinceLast < SHOOTING_TIME && energy > 0.3f) shootingStar(sinceLast / SHOOTING_TIME)
        drawPath(hills[0], FAR_HILL)
        drawPath(hills[1], NEAR_HILL)
    }

    private fun DrawScope.shootingStar(p: Float) {
        val strength = sin(p * HALF_TURN)
        val head = Offset(mix(size.width * 0.06f, size.width * 0.6f, p), mix(size.height * 0.05f, size.height * 0.38f, p))
        // Ekornya beberapa ruas yang makin tipis: tanpa gradien baru tiap frame.
        val step = Offset(-40f, -24.8f) * (unit * strength / TAIL)
        for (k in 0 until TAIL) {
            drawLine(Color.White, head + step * k.toFloat(), head + step * (k + 1f), 1.8f * unit, StrokeCap.Round, alpha = strength * (1f - k / TAIL.toFloat()).pow(1.6f))
        }
    }

    private companion object {
        const val HILL_STEPS = 40
        const val SHOOTING_EVERY = 6.5f
        const val SHOOTING_TIME = 0.8f
        const val TAIL = 8
        val WARM_STAR = Color(0xFFFFE7BF)
        val COOL_STAR = Color(0xFFE3E9FF)
        val MOON = Color(0xFFFFF2D8)
        val FAR_HILL = Color(0xFF1C2053)
        val NEAR_HILL = Color(0xFF0D102E)
        val STARS = Random(77).let { r -> Array(60) { Star(r.nextFloat(), r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat() * 1.7f, r.nextFloat() * TAU, r.nextFloat()) } }
    }
}

/** 8D Orbit: titik suara mengelilingi kepala, secepat putaran aslinya (0,12 putaran per detik). */
private class HeadOrbit : LabSceneArt(arrayOf(0f to Color(0xFF14574F), 0.55f to Color(0xFF0D3433), 1f to Color(0xFF071C1D))) {
    private val glow = Glow(Color(0xFF6EFFD6))
    private val spark = Glow(Color(0xFFBEFFE8))

    override fun build(size: Size) = Unit

    override fun DrawScope.paint(time: Float, energy: Float) {
        val centre = Offset(size.width / 2, size.height * 0.385f)
        val rx = min(size.width * 0.39f, size.height * 0.74f)
        val ry = size.height * 0.135f
        val angle = time * TAU * TURNS_PER_SECOND + 1.1f
        with(glow) { at(centre, size.height * 0.7f, 0.17f + 0.1f * energy) }
        rotate(TILT_DEGREES, centre) {
            drawOval(ORBIT, centre - Offset(rx, ry), Size(rx * 2, ry * 2), 0.16f + 0.1f * energy, Stroke(1.5f * unit))
        }
        trail(centre, rx, ry, angle, energy, isFront = false)
        head(centre, 12.5f * unit, Color(0xFFEAFFF8), Color(0xFF79DCC0))
        trail(centre, rx, ry, angle, energy, isFront = true)
    }

    private fun point(centre: Offset, rx: Float, ry: Float, angle: Float): Offset {
        val px = cos(angle) * rx
        val py = sin(angle) * ry
        return Offset(centre.x + px * TILT_COS - py * TILT_SIN, centre.y + px * TILT_SIN + py * TILT_COS)
    }

    private fun DrawScope.trail(centre: Offset, rx: Float, ry: Float, angle: Float, energy: Float, isFront: Boolean) {
        for (i in TAIL downTo 1) {
            val a = angle - i * 0.055f
            if ((sin(a) > 0) != isFront) continue
            val near = 1f - i / (TAIL + 1f)
            drawLine(
                TRAIL, point(centre, rx, ry, a), point(centre, rx, ry, a + 0.06f),
                mix(1f, 5.5f, near) * unit * (0.72f + 0.28f * sin(a)), StrokeCap.Round,
                alpha = near.pow(1.6f) * (0.5f + 0.5f * energy),
            )
        }
        if ((sin(angle) > 0) == isFront) {
            val p = point(centre, rx, ry, angle)
            val near = 0.78f + 0.3f * sin(angle)
            with(spark) { at(p, 17f * unit * near, 0.75f) }
            drawCircle(Color.White, 4.7f * unit * near, p)
        }
    }

    private companion object {
        const val TURNS_PER_SECOND = 0.12f
        const val TAIL = 30
        const val TILT = -0.2f
        const val TILT_DEGREES = TILT * 180f / HALF_TURN
        val TILT_COS = cos(TILT)
        val TILT_SIN = sin(TILT)
        val ORBIT = Color(0xFFBEFFEC)
        val TRAIL = Color(0xFFBEFFE8)
    }
}

/** Jari-jari yang menutup seluruh gambar dari satu titik di tepi bawah; dipakai saat suasana berganti. */
internal fun labRevealRadius(size: Size, originX: Float, progress: Float): Float =
    hypot(maxOf(originX, size.width - originX), size.height) * (1f - (1f - progress).pow(3))

/** Warna garis gambar kecil efek: abu saat mati, terang saat menyala. */
internal fun labGlyphColor(energy: Float): Color = lerp(Color(0xFF7A7D85), Color(0xFFEEF2FA), energy)
