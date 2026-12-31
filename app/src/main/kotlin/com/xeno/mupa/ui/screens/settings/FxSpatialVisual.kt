package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// ---------------------------------------------------------------------------
// 2. Spatial Audio — True 3D Perspective Studio Dummy-Head (Neumann KU-100)
//    Depth-Sorted 3D Spherical Sound Waves (Back -> 3D Bust -> Front)
//    Zero-GC Scratch Buffers + 0% CPU saat OFF + Robolectric-safe Canvas
// ---------------------------------------------------------------------------

internal class DummyHead3DScratch {
    companion object {
        const val HEAD_RINGS = 17
        const val HEAD_SLICES = 24
        const val HEAD_VERTS = HEAD_RINGS * HEAD_SLICES

        const val BUST_RINGS = 9
        const val BUST_SLICES = 20
        const val BUST_VERTS = BUST_RINGS * BUST_SLICES

        const val EAR_PTS = 14
        const val INNER_EAR_PTS = 8
        const val BROW_PTS = 11
        const val NOSE_PTS = 9

        const val RING_SEGS = 48
        const val RING_PTS = RING_SEGS + 1

        const val CAM_DIST = 6.2f
        const val TWO_PI = (PI * 2.0).toFloat()

        val BUST_LAT_RINGS = intArrayOf(2, 5, 7, BUST_RINGS - 1)
        val HEAD_LAT_ROWS = intArrayOf(3, 5, 7, 9, 11, 13)
    }

    // State rotasi kontinu (tersimpan lintas frame tanpa rekomposisi)
    var orbitYaw: Float = 0.32f

    // Mesh 3D lokal kepala dummy anatomis (dikomputasi sekali di init)
    val headLx = FloatArray(HEAD_VERTS)
    val headLy = FloatArray(HEAD_VERTS)
    val headLz = FloatArray(HEAD_VERTS)
    val headNx = FloatArray(HEAD_VERTS)
    val headNy = FloatArray(HEAD_VERTS)
    val headNz = FloatArray(HEAD_VERTS)

    // Buffer proyeksi layar kepala (diperbarui in-place per frame, 0 GC)
    val headSx = FloatArray(HEAD_VERTS)
    val headSy = FloatArray(HEAD_VERTS)
    val headRz = FloatArray(HEAD_VERTS)
    val headRnz = FloatArray(HEAD_VERTS)

    // Mesh 3D lokal leher & bahu studio acoustic bust (Neumann KU-100)
    val bustLx = FloatArray(BUST_VERTS)
    val bustLy = FloatArray(BUST_VERTS)
    val bustLz = FloatArray(BUST_VERTS)
    val bustNx = FloatArray(BUST_VERTS)
    val bustNy = FloatArray(BUST_VERTS)
    val bustNz = FloatArray(BUST_VERTS)

    // Buffer proyeksi layar leher & bahu
    val bustSx = FloatArray(BUST_VERTS)
    val bustSy = FloatArray(BUST_VERTS)
    val bustRz = FloatArray(BUST_VERTS)
    val bustRnz = FloatArray(BUST_VERTS)

    // Kontur siluet 2D hasil ekstraksi proyeksi (0 alloc)
    val silRightX = FloatArray(HEAD_RINGS)
    val silRightY = FloatArray(HEAD_RINGS)
    val silLeftX = FloatArray(HEAD_RINGS)
    val silLeftY = FloatArray(HEAD_RINGS)
    val bustSilRightX = FloatArray(BUST_RINGS)
    val bustSilRightY = FloatArray(BUST_RINGS)
    val bustSilLeftX = FloatArray(BUST_RINGS)
    val bustSilLeftY = FloatArray(BUST_RINGS)
    var bustBottomRightIdx: Int = 0
    var bustBottomLeftIdx: Int = 0

    // Pinna telinga 3D kiri & kanan + antihelix dalam
    val earLLx = FloatArray(EAR_PTS)
    val earLLy = FloatArray(EAR_PTS)
    val earLLz = FloatArray(EAR_PTS)
    val earRLx = FloatArray(EAR_PTS)
    val earRLy = FloatArray(EAR_PTS)
    val earRLz = FloatArray(EAR_PTS)
    val earLSx = FloatArray(EAR_PTS)
    val earLSy = FloatArray(EAR_PTS)
    val earLRz = FloatArray(EAR_PTS)
    val earRSx = FloatArray(EAR_PTS)
    val earRSy = FloatArray(EAR_PTS)
    val earRRz = FloatArray(EAR_PTS)

    val inEarLLx = FloatArray(INNER_EAR_PTS)
    val inEarLLy = FloatArray(INNER_EAR_PTS)
    val inEarLLz = FloatArray(INNER_EAR_PTS)
    val inEarRLx = FloatArray(INNER_EAR_PTS)
    val inEarRLy = FloatArray(INNER_EAR_PTS)
    val inEarRLz = FloatArray(INNER_EAR_PTS)
    val inEarLSx = FloatArray(INNER_EAR_PTS)
    val inEarLSy = FloatArray(INNER_EAR_PTS)
    val inEarRSx = FloatArray(INNER_EAR_PTS)
    val inEarRSy = FloatArray(INNER_EAR_PTS)

    // Posisi pusat mikrofon telinga (concha) & kedalaman hasil proyeksi
    var earLMicX = 0f
    var earLMicY = 0f
    var earLMicZ = 0f
    var earLPersp = 1f
    var earRMicX = 0f
    var earRMicY = 0f
    var earRMicZ = 0f
    var earRPersp = 1f

    // Kontur landmark wajah 3D (alis/visor + batang-ujung hidung)
    val browLx = FloatArray(BROW_PTS)
    val browLy = FloatArray(BROW_PTS)
    val browLz = FloatArray(BROW_PTS)
    val browSx = FloatArray(BROW_PTS)
    val browSy = FloatArray(BROW_PTS)
    val browRnz = FloatArray(BROW_PTS)

    val noseLx = FloatArray(NOSE_PTS)
    val noseLy = FloatArray(NOSE_PTS)
    val noseLz = FloatArray(NOSE_PTS)
    val noseSx = FloatArray(NOSE_PTS)
    val noseSy = FloatArray(NOSE_PTS)
    val noseRnz = FloatArray(NOSE_PTS)

    // Tabel trigonometri & buffer cincin gelombang bola 3D (reused untuk semua cincin)
    val ringAngle = FloatArray(RING_PTS)
    val ringCos = FloatArray(RING_PTS)
    val ringSin = FloatArray(RING_PTS)
    val ringSx = FloatArray(RING_PTS)
    val ringSy = FloatArray(RING_PTS)
    val ringRz = FloatArray(RING_PTS)

    // Path reusable (0 alloc di DrawScope)
    val bustSilhouettePath = Path()
    val headSilhouettePath = Path()
    val earPath = Path()
    val innerEarPath = Path()
    val browPath = Path()
    val nosePath = Path()
    val meshPath = Path()
    val wavePath = Path()
    val waveCrestPath = Path()
    val crossfeedLRPath = Path()
    val crossfeedRLPath = Path()

    // Scratch output kecil untuk proyeksi satu titik (0 alloc)
    val tmpPoint = FloatArray(4) // [sx, sy, rz, persp]

    // Konstanta hasil proyeksi posisi kepala
    var headTopY = 0f
    var headBotY = 0f
    var headCenterSx = 0f
    var headCenterSy = 0f
    var bustTopY = 0f
    var bustBotY = 0f

    init {
        buildHeadMesh()
        buildBustMesh()
        buildEarAndFaceLandmarks()
        for (i in 0 until RING_PTS) {
            val a = (i.toFloat() / RING_SEGS) * TWO_PI
            ringAngle[i] = a
            ringCos[i] = cos(a)
            ringSin[i] = sin(a)
        }
    }

    private fun gauss(x: Float, center: Float, width: Float): Float {
        val d = (x - center) / width
        return exp(-(d * d))
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun evalHeadSurface(lat: Float, u: Float, out: FloatArray) {
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val cosU = cos(u)
        val sinU = sin(u)
        val uFront = if (u > PI.toFloat()) u - TWO_PI else u
        val absU = abs(uFront)
        val frontMask = max(0f, cosU)
        val backMask = max(0f, -cosU)

        // Ketinggian anatomis kranium (-Y atas, +Y bawah)
        val chinDrop = frontMask * frontMask * gauss(lat, 0.78f, 0.34f) * 0.11f
        val y = sinLat * 0.88f - 0.16f + chinDrop

        // Lebar kepala: pelipis sedikit penuh, rahang & dagu meruncing halus ke bawah
        val templeFull = gauss(lat, -0.26f, 0.44f) * 0.055f
        val jawTaper = 1f - 0.31f * smoothstep(0.06f, 1.08f, lat)
        val cheekBone = gauss(absU, 0.62f, 0.28f) * gauss(lat, 0.15f, 0.22f) * 0.048f
        val x = sinU * ((0.69f * cosLat + templeFull) * jawTaper + cheekBone)

        // Kedalaman depan-belakang (+Z wajah/hidung, -Z oksiput belakang kepala)
        val zBase = cosU * (0.83f * cosLat)
        val occiputFull = backMask * gauss(lat, -0.18f, 0.46f) * 0.10f
        val napeTuck = backMask * smoothstep(0.32f, 1.05f, lat) * 0.15f

        val browRidge = frontMask * frontMask * gauss(lat, -0.16f, 0.11f) * 0.050f
        val eyeRecess = gauss(absU, 0.35f, 0.18f) * gauss(lat, -0.02f, 0.11f) * 0.062f * frontMask
        val noseWidth = gauss(uFront, 0f, 0.17f)
        val noseTip = gauss(lat, 0.16f, 0.10f) * 0.25f
        val noseBridge = gauss(lat, 0.01f, 0.14f) * 0.135f
        val noseBump = noseWidth * (noseTip + noseBridge) * frontMask
        val lipBump = gauss(uFront, 0f, 0.24f) * gauss(lat, 0.40f, 0.085f) * 0.055f * frontMask
        val chinBump = gauss(uFront, 0f, 0.34f) * gauss(lat, 0.68f, 0.16f) * 0.095f * frontMask

        val z = zBase + browRidge - eyeRecess + noseBump + lipBump + chinBump - occiputFull + napeTuck
        out[0] = x
        out[1] = y
        out[2] = z
    }

    private fun buildHeadMesh() {
        val p0 = FloatArray(3)
        val pu = FloatArray(3)
        val pv = FloatArray(3)
        val eps = 0.015f
        val latMin = -(PI.toFloat() * 0.5f) + 0.06f
        val latMax = (PI.toFloat() * 0.5f) - 0.06f

        for (r in 0 until HEAD_RINGS) {
            val v = r.toFloat() / (HEAD_RINGS - 1)
            val lat = latMin + v * (latMax - latMin)
            for (s in 0 until HEAD_SLICES) {
                val u = (s.toFloat() / HEAD_SLICES) * TWO_PI
                val idx = r * HEAD_SLICES + s
                evalHeadSurface(lat, u, p0)
                headLx[idx] = p0[0]
                headLy[idx] = p0[1]
                headLz[idx] = p0[2]

                // Normal permukaan keluar via diferensial hingga (finite difference)
                evalHeadSurface(lat, u + eps, pu)
                evalHeadSurface((lat + eps).coerceAtMost(latMax + 0.03f), u, pv)
                val dux = pu[0] - p0[0]
                val duy = pu[1] - p0[1]
                val duz = pu[2] - p0[2]
                val dvx = pv[0] - p0[0]
                val dvy = pv[1] - p0[1]
                val dvz = pv[2] - p0[2]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                // Pastikan arah normal selalu keluar dari pusat kepala (0, -0.16, 0)
                val dotOut = nx * p0[0] + ny * (p0[1] + 0.16f) + nz * p0[2]
                if (dotOut < 0f) {
                    nx = -nx
                    ny = -ny
                    nz = -nz
                }
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                headNx[idx] = nx / len
                headNy[idx] = ny / len
                headNz[idx] = nz / len
            }
        }
    }

    private fun evalBustSurface(t: Float, u: Float, out: FloatArray) {
        val sinU = sin(u)
        val cosU = cos(u)
        // Leher meruncing halus (t = 0..0.42) -> flare bahu acoustic bust (t = 0.42..0.86) -> alas pedestal (0.86..1.0)
        val flare = smoothstep(0.36f, 0.84f, t)
        val baseBevel = smoothstep(0.86f, 1.0f, t)
        val rx = (0.33f + 0.04f * t + flare * 0.72f) * (1f - 0.05f * baseBevel)
        val rz = (0.35f + 0.03f * t + flare * 0.20f) * (1f - 0.04f * baseBevel)
        val shoulderSlope = flare * sinU * sinU * 0.09f
        val y = 0.44f + t * 0.68f + shoulderSlope
        val zCenter = -0.07f * (1f - flare * 0.45f)
        out[0] = sinU * rx
        out[1] = y
        out[2] = zCenter + cosU * rz
    }

    private fun buildBustMesh() {
        val p0 = FloatArray(3)
        val pu = FloatArray(3)
        val pv = FloatArray(3)
        val eps = 0.02f

        for (r in 0 until BUST_RINGS) {
            val t = r.toFloat() / (BUST_RINGS - 1)
            for (s in 0 until BUST_SLICES) {
                val u = (s.toFloat() / BUST_SLICES) * TWO_PI
                val idx = r * BUST_SLICES + s
                evalBustSurface(t, u, p0)
                bustLx[idx] = p0[0]
                bustLy[idx] = p0[1]
                bustLz[idx] = p0[2]

                evalBustSurface(t, u + eps, pu)
                evalBustSurface((t + eps).coerceAtMost(1.02f), u, pv)
                val dux = pu[0] - p0[0]
                val duy = pu[1] - p0[1]
                val duz = pu[2] - p0[2]
                val dvx = pv[0] - p0[0]
                val dvy = pv[1] - p0[1]
                val dvz = pv[2] - p0[2]
                var nx = duy * dvz - duz * dvy
                var ny = duz * dvx - dux * dvz
                var nz = dux * dvy - duy * dvx
                val dotOut = nx * p0[0] + nz * (p0[2] + 0.05f)
                if (dotOut < 0f) {
                    nx = -nx
                    ny = -ny
                    nz = -nz
                }
                val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                bustNx[idx] = nx / len
                bustNy[idx] = ny / len
                bustNz[idx] = nz / len
            }
        }
    }

    private fun buildEarAndFaceLandmarks() {
        // Kontur helix C telinga anatomis dalam bidang YZ (ez > 0 depan, ez < 0 belakang; ey < 0 atas)
        val earZ = floatArrayOf(
            0.06f, 0.02f, -0.05f, -0.14f, -0.21f, -0.22f, -0.19f,
            -0.14f, -0.07f, 0.00f, 0.06f, 0.09f, 0.09f, 0.07f,
        )
        val earY = floatArrayOf(
            -0.21f, -0.29f, -0.32f, -0.28f, -0.17f, -0.03f, 0.11f,
            0.21f, 0.26f, 0.25f, 0.19f, 0.09f, -0.03f, -0.13f,
        )
        for (i in 0 until EAR_PTS) {
            val ez = earZ[i]
            val ey = earY[i] - 0.04f
            // Bagian helix belakang membuka sedikit keluar seperti pinna manusia asli
            val flareOut = ((-ez + 0.09f) / 0.31f).coerceIn(0f, 1f)
            val ex = 0.67f + flareOut * 0.17f
            val zWorld = ez - 0.06f
            earLLx[i] = -ex
            earLLy[i] = ey
            earLLz[i] = zWorld
            earRLx[i] = ex
            earRLy[i] = ey
            earRLz[i] = zWorld
        }

        // Antihelix dalam (lekukan akustik concha)
        val inZ = floatArrayOf(0.02f, -0.04f, -0.11f, -0.14f, -0.12f, -0.07f, -0.01f, 0.03f)
        val inY = floatArrayOf(-0.14f, -0.19f, -0.14f, -0.03f, 0.07f, 0.14f, 0.13f, 0.06f)
        for (i in 0 until INNER_EAR_PTS) {
            val ez = inZ[i]
            val ey = inY[i] - 0.04f
            val flareOut = ((-ez + 0.06f) / 0.24f).coerceIn(0f, 1f)
            val ex = 0.70f + flareOut * 0.10f
            val zWorld = ez - 0.06f
            inEarLLx[i] = -ex
            inEarLLy[i] = ey
            inEarLLz[i] = zWorld
            inEarRLx[i] = ex
            inEarRLy[i] = ey
            inEarRLz[i] = zWorld
        }

        // Garis alis / visor wajah 3D (halus, membantu arah hadap wajah terbaca seketika)
        val p = FloatArray(3)
        for (i in 0 until BROW_PTS) {
            val f = (i.toFloat() / (BROW_PTS - 1)) * 2f - 1f
            val u = f * 0.56f
            val uNorm = if (u < 0f) u + TWO_PI else u
            val lat = -0.15f + 0.035f * f * f
            evalHeadSurface(lat, uNorm, p)
            browLx[i] = p[0] * 1.015f
            browLy[i] = p[1]
            browLz[i] = p[2] * 1.015f
        }

        // Garis punggung & ujung hidung 3D (bridge -> tip -> philtrum)
        for (i in 0 until NOSE_PTS) {
            val f = i.toFloat() / (NOSE_PTS - 1)
            val lat = -0.14f + f * 0.42f
            evalHeadSurface(lat, 0f, p)
            noseLx[i] = p[0]
            noseLy[i] = p[1]
            noseLz[i] = p[2] + 0.012f
        }
    }

    fun projectSingle(
        lx: Float,
        ly: Float,
        lz: Float,
        cosY: Float,
        sinY: Float,
        cosX: Float,
        sinX: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val rx = lx * cosY + lz * sinY
        val rz1 = -lx * sinY + lz * cosY
        val ry = ly * cosX + rz1 * sinX
        val rz = -ly * sinX + rz1 * cosX
        val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
        tmpPoint[0] = cx + rx * scale * persp
        tmpPoint[1] = cy + ry * scale * persp
        tmpPoint[2] = rz
        tmpPoint[3] = persp
    }

    fun projectDummyBust(
        yaw: Float,
        headPitch: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosX = cos(headPitch)
        val sinX = sin(headPitch)

        // Pusat kepala untuk referensi shading
        projectSingle(0f, -0.16f, 0f, cosY, sinY, cosX, sinX, cx, cy, scale)
        headCenterSx = tmpPoint[0]
        headCenterSy = tmpPoint[1]

        // 1. Proyeksi mesh kepala + ekstrak siluet kiri/kanan per cincin
        var topX = cx
        var topY = Float.MAX_VALUE
        var botX = cx
        var botY = -Float.MAX_VALUE

        for (r in 0 until HEAD_RINGS) {
            val base = r * HEAD_SLICES
            var minX = Float.MAX_VALUE
            var minY = cy
            var maxX = -Float.MAX_VALUE
            var maxY = cy
            for (s in 0 until HEAD_SLICES) {
                val i = base + s
                val lx = headLx[i]
                val ly = headLy[i]
                val lz = headLz[i]
                val rx = lx * cosY + lz * sinY
                val rz1 = -lx * sinY + lz * cosY
                val ry = ly * cosX + rz1 * sinX
                val rz = -ly * sinX + rz1 * cosX
                val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
                val sx = cx + rx * scale * persp
                val sy = cy + ry * scale * persp
                headSx[i] = sx
                headSy[i] = sy
                headRz[i] = rz

                // Rotasi komponen Z dari normal untuk back-face culling & shading
                val nrz1 = -headNx[i] * sinY + headNz[i] * cosY
                headRnz[i] = -headNy[i] * sinX + nrz1 * cosX

                if (sx < minX) {
                    minX = sx
                    minY = sy
                }
                if (sx > maxX) {
                    maxX = sx
                    maxY = sy
                }
                if (r <= 3 && sy < topY) {
                    topY = sy
                    topX = sx
                }
                if (r >= HEAD_RINGS - 4 && sy > botY) {
                    botY = sy
                    botX = sx
                }
            }
            silLeftX[r] = minX
            silLeftY[r] = minY
            silRightX[r] = maxX
            silRightY[r] = maxY
        }
        headTopY = topY
        headBotY = botY

        // Bangun Path siluet kepala mulus tanpa celah antar-poligon (monotonik anti self-intersect)
        headSilhouettePath.reset()
        headSilhouettePath.moveTo(topX, topY)
        var lastY = topY
        for (r in 1 until HEAD_RINGS - 1) {
            val ry = silRightY[r]
            if (ry > lastY + 0.25f && ry < botY - 0.25f) {
                headSilhouettePath.lineTo(silRightX[r], ry)
                lastY = ry
            }
        }
        headSilhouettePath.lineTo(botX, botY)
        lastY = botY
        for (r in HEAD_RINGS - 2 downTo 1) {
            val ly = silLeftY[r]
            if (ly < lastY - 0.25f && ly > topY + 0.25f) {
                headSilhouettePath.lineTo(silLeftX[r], ly)
                lastY = ly
            }
        }
        headSilhouettePath.close()

        // 2. Proyeksi mesh leher & bahu studio + siluet alas pedestal melengkung 3D
        bustTopY = Float.MAX_VALUE
        bustBotY = -Float.MAX_VALUE
        for (r in 0 until BUST_RINGS) {
            val base = r * BUST_SLICES
            var minX = Float.MAX_VALUE
            var minY = cy
            var minS = 0
            var maxX = -Float.MAX_VALUE
            var maxY = cy
            var maxS = 0
            for (s in 0 until BUST_SLICES) {
                val i = base + s
                val lx = bustLx[i]
                val ly = bustLy[i]
                val lz = bustLz[i]
                val rx = lx * cosY + lz * sinY
                val rz1 = -lx * sinY + lz * cosY
                val ry = ly * cosX + rz1 * sinX
                val rz = -ly * sinX + rz1 * cosX
                val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
                val sx = cx + rx * scale * persp
                val sy = cy + ry * scale * persp
                bustSx[i] = sx
                bustSy[i] = sy
                bustRz[i] = rz

                val nrz1 = -bustNx[i] * sinY + bustNz[i] * cosY
                bustRnz[i] = -bustNy[i] * sinX + nrz1 * cosX

                if (sx < minX) {
                    minX = sx
                    minY = sy
                    minS = s
                }
                if (sx > maxX) {
                    maxX = sx
                    maxY = sy
                    maxS = s
                }
                if (sy < bustTopY) bustTopY = sy
                if (sy > bustBotY) bustBotY = sy
            }
            bustSilLeftX[r] = minX
            bustSilLeftY[r] = minY
            bustSilRightX[r] = maxX
            bustSilRightY[r] = maxY
            if (r == BUST_RINGS - 1) {
                bustBottomLeftIdx = minS
                bustBottomRightIdx = maxS
            }
        }

        // Siluet leher + bahu dengan busur alas pedestal depan 3D yang mulus
        bustSilhouettePath.reset()
        bustSilhouettePath.moveTo(bustSilLeftX[0], bustSilLeftY[0])
        bustSilhouettePath.lineTo(bustSilRightX[0], bustSilRightY[0])
        for (r in 1 until BUST_RINGS) {
            bustSilhouettePath.lineTo(bustSilRightX[r], bustSilRightY[r])
        }
        val botBase = (BUST_RINGS - 1) * BUST_SLICES
        var sWalk = bustBottomRightIdx
        var steps = 0
        while (sWalk != bustBottomLeftIdx && steps <= BUST_SLICES) {
            sWalk = (sWalk - 1 + BUST_SLICES) % BUST_SLICES
            bustSilhouettePath.lineTo(bustSx[botBase + sWalk], bustSy[botBase + sWalk])
            steps++
        }
        for (r in BUST_RINGS - 2 downTo 1) {
            bustSilhouettePath.lineTo(bustSilLeftX[r], bustSilLeftY[r])
        }
        bustSilhouettePath.close()

        // 3. Proyeksi pinna telinga L/R + titik pickup mikrofon concha
        for (i in 0 until EAR_PTS) {
            projectSingle(earLLx[i], earLLy[i], earLLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            earLSx[i] = tmpPoint[0]
            earLSy[i] = tmpPoint[1]
            earLRz[i] = tmpPoint[2]

            projectSingle(earRLx[i], earRLy[i], earRLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            earRSx[i] = tmpPoint[0]
            earRSy[i] = tmpPoint[1]
            earRRz[i] = tmpPoint[2]
        }
        for (i in 0 until INNER_EAR_PTS) {
            projectSingle(inEarLLx[i], inEarLLy[i], inEarLLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            inEarLSx[i] = tmpPoint[0]
            inEarLSy[i] = tmpPoint[1]

            projectSingle(inEarRLx[i], inEarRLy[i], inEarRLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            inEarRSx[i] = tmpPoint[0]
            inEarRSy[i] = tmpPoint[1]
        }
        projectSingle(-0.74f, -0.05f, -0.08f, cosY, sinY, cosX, sinX, cx, cy, scale)
        earLMicX = tmpPoint[0]
        earLMicY = tmpPoint[1]
        earLMicZ = tmpPoint[2]
        earLPersp = tmpPoint[3]

        projectSingle(0.74f, -0.05f, -0.08f, cosY, sinY, cosX, sinX, cx, cy, scale)
        earRMicX = tmpPoint[0]
        earRMicY = tmpPoint[1]
        earRMicZ = tmpPoint[2]
        earRPersp = tmpPoint[3]

        // 4. Proyeksi landmark alis & hidung
        for (i in 0 until BROW_PTS) {
            projectSingle(browLx[i], browLy[i], browLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            browSx[i] = tmpPoint[0]
            browSy[i] = tmpPoint[1]
            // Normal arah wajah (+Z lokal) terotasi
            val nrz1 = -browLx[i] * sinY + browLz[i] * cosY
            browRnz[i] = -browLy[i] * sinX + nrz1 * cosX
        }
        for (i in 0 until NOSE_PTS) {
            projectSingle(noseLx[i], noseLy[i], noseLz[i], cosY, sinY, cosX, sinX, cx, cy, scale)
            noseSx[i] = tmpPoint[0]
            noseSy[i] = tmpPoint[1]
            val nrz1 = -noseLx[i] * sinY + noseLz[i] * cosY
            noseRnz[i] = -noseLy[i] * sinX + nrz1 * cosX
        }
    }

    fun projectSphereRing(
        radius: Float,
        yOffset: Float,
        tiltZ: Float,
        spinY: Float,
        camTilt: Float,
        rippleAmp: Float,
        rippleFreq: Float,
        ripplePhase: Float,
        cx: Float,
        cy: Float,
        scale: Float,
    ) {
        val cosTZ = cos(tiltZ)
        val sinTZ = sin(tiltZ)
        val cosSp = cos(spinY)
        val sinSp = sin(spinY)
        val cosCam = cos(camTilt)
        val sinCam = sin(camTilt)

        for (i in 0 until RING_PTS) {
            val rMod = if (rippleAmp > 0.0005f) {
                radius * (1f + rippleAmp * sin(rippleFreq * ringAngle[i] + ripplePhase))
            } else {
                radius
            }
            val x0 = rMod * ringCos[i]
            val z0 = rMod * ringSin[i]
            val y0 = yOffset

            // 1. Miringkan bidang cincin di sumbu Z (membentuk cangkang meridian 3D)
            val x1 = x0 * cosTZ - y0 * sinTZ
            val y1 = x0 * sinTZ + y0 * cosTZ

            // 2. Presesi/rotasi perlahan mengelilingi sumbu vertikal Y
            val x2 = x1 * cosSp + z0 * sinSp
            val z2 = -x1 * sinSp + z0 * cosSp

            // 3. Kemiringan kamera panggung (sama persis dengan kamera dummy head)
            val ry = y1 * cosCam + z2 * sinCam
            val rz = -y1 * sinCam + z2 * cosCam

            val persp = CAM_DIST / (CAM_DIST - rz).coerceAtLeast(0.8f)
            ringSx[i] = cx + x2 * scale * persp
            ringSy[i] = cy + ry * scale * persp
            ringRz[i] = rz
        }
    }
}

private fun wrapAngleRad(angle: Float): Float {
    val twoPi = DummyHead3DScratch.TWO_PI
    var a = angle % twoPi
    if (a > PI.toFloat()) a -= twoPi
    if (a < -PI.toFloat()) a += twoPi
    return a
}

@Composable
internal fun SpatialStageVisual(
    config: MupaSpatialConfig,
    onSpeakerAngleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = Color.White
    val haptics = LocalMupaHaptics.current
    val latestConfig by rememberUpdatedState(config)
    val latestOnAngle by rememberUpdatedState(onSpeakerAngleChange)

    val animOn by animateFloatAsState(
        targetValue = if (config.enabled) config.amount else 0f,
        animationSpec = tween(360),
        label = "fxSpatialOn",
    )
    val isSpeakerOrHrtf = config.mode == MupaSpatialMode.VIRTUAL_SPEAKERS || config.mode == MupaSpatialMode.HRTF
    val isHrtf = config.mode == MupaSpatialMode.HRTF
    val animSpeakers by animateFloatAsState(
        targetValue = if (isSpeakerOrHrtf) 1f else 0f,
        animationSpec = tween(380),
        label = "fxSpatialSpeakers",
    )
    val animHrtf by animateFloatAsState(
        targetValue = if (isHrtf) 1f else 0f,
        animationSpec = tween(380),
        label = "fxSpatialHrtf",
    )
    val animMono by animateFloatAsState(
        targetValue = if (config.mode == MupaSpatialMode.MONO) 1f else 0f,
        animationSpec = tween(320),
        label = "fxSpatialMono",
    )
    val animAngle by animateFloatAsState(
        targetValue = config.speakerAngleDeg,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 170f),
        label = "fxSpatialAngle",
    )
    val animElevation by animateFloatAsState(
        targetValue = config.hrtfElevationDeg,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 170f),
        label = "fxSpatialElev",
    )

    val scratch = remember { DummyHead3DScratch() }
    val density = LocalDensity.current
    val crossfeedIntervals = remember(density) {
        val d = with(density) { 5.dp.toPx() }
        floatArrayOf(d, d)
    }
    val lastBucket = remember { intArrayOf((config.speakerAngleDeg / 5f).roundToInt()) }

    val maxAngleDeg = if (isHrtf) 75f else 60f
    val canDragSpeakers = config.enabled && isSpeakerOrHrtf

    val degLabel = config.speakerAngleDeg.roundToInt()
    val elLabel = config.hrtfElevationDeg.roundToInt()
    val elSignStr = if (elLabel > 0) "+$elLabel°" else "$elLabel°"
    val statusBadge = when {
        !config.enabled -> mupaTr(id = "Spatial · OFF", en = "Spatial · OFF", zh = "空间音频 · 关闭")
        isHrtf -> mupaTr(
            id = "HRTF 3D · ±$degLabel° · $elSignStr",
            en = "HRTF 3D · ±$degLabel° · $elSignStr",
            zh = "HRTF 3D · ±$degLabel° · $elSignStr",
        )
        config.mode == MupaSpatialMode.VIRTUAL_SPEAKERS -> mupaTr(
            id = "Speaker · ±$degLabel°",
            en = "Speakers · ±$degLabel°",
            zh = "虚拟音箱 · ±$degLabel°",
        )
        config.mode == MupaSpatialMode.CROSSFEED -> "Crossfeed · BS2B"
        else -> mupaTr(id = "Mono · Center", en = "Mono · Center", zh = "单声道 · 居中")
    }

    FxStageBox(
        modifier = modifier.pointerInput(canDragSpeakers, maxAngleDeg) {
            if (!canDragSpeakers) return@pointerInput
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val halfW = (size.width * 0.44f).coerceAtLeast(1f)
                    val dx = abs(change.position.x - size.width * 0.5f)
                    val norm = (dx / halfW).coerceIn(0f, 1f)
                    val deg = (10f + norm * (maxAngleDeg - 10f)).coerceIn(10f, maxAngleDeg)
                    val bucket = (deg / 5f).roundToInt()
                    if (bucket != lastBucket[0]) {
                        lastBucket[0] = bucket
                        haptics.tick()
                    }
                    latestOnAngle(deg)
                },
            )
        },
        height = 192.dp,
        hint = if (canDragSpeakers) {
            mupaTr(
                id = "Geser ↔ atur sudut speaker",
                en = "Drag ↔ adjust speaker angle",
                zh = "左右拖动调节音箱夹角",
            )
        } else null,
    ) {
        FxStageCanvas(animate = config.enabled) { clock ->
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@FxStageCanvas

            val cx = w * 0.5f
            val cy = h * 0.505f
            val unitScale = min(w * 0.195f, h * 0.210f).coerceAtLeast(16f)
            val pulse = clock.beatPulse
            val liveLevel = clock.liveLevel
            val t = clock.timeSec
            val dt = clock.dtSec

            val activeStereo = animOn * (1f - animMono)
            val speakerAmt = activeStereo * animSpeakers
            val crossfeedAmt = activeStereo * (1f - animSpeakers)
            val monoAmt = animOn * animMono
            val insideAmt = 1f - animOn
            val elevNorm = (animElevation / 45f).coerceIn(-0.67f, 1.0f)

            // Rotasi 3D otomatis sinematik 360° pada HRTF aktif; sway halus pada mode lain; diam 0% CPU saat OFF
            if (dt > 0f) {
                if (latestConfig.enabled && latestConfig.mode == MupaSpatialMode.HRTF) {
                    scratch.orbitYaw = wrapAngleRad(scratch.orbitYaw + dt * 0.42f)
                } else if (latestConfig.enabled) {
                    val targetYaw = sin(t * 0.85f) * 0.14f
                    val delta = wrapAngleRad(targetYaw - scratch.orbitYaw)
                    scratch.orbitYaw = wrapAngleRad(scratch.orbitYaw + delta * (1f - exp(-dt * 4.5f)))
                }
            }

            // Kamera panggung agak miring ke bawah agar cincin bola suara tampil elips 3D lega
            val camTilt = (0.28f - elevNorm * animHrtf * 0.08f).coerceIn(0.16f, 0.36f)
            // Kepala dummy mendongak/menunduk halus mengikuti hrtfElevationDeg (-30°..+45°)
            val headPitch = (camTilt - elevNorm * animHrtf * 0.22f).coerceIn(-0.14f, 0.42f)

            // Proyeksi seluruh geometri 3D dummy head + bahu + telinga + wajah (0 alloc)
            scratch.projectDummyBust(
                yaw = scratch.orbitYaw,
                headPitch = headPitch,
                cx = cx,
                cy = cy,
                scale = unitScale,
            )

            // Posisi 3D Speaker Virtual L & R di orbit bola suara (sesuai speakerAngleDeg & hrtfElevationDeg)
            val spOrbitR = 2.04f
            val elevRad = (animElevation * animHrtf) * PI.toFloat() / 180f
            val spAzDeg = 22f + ((animAngle - 10f).coerceIn(0f, 65f) / 65f) * 76f
            val spAzRad = spAzDeg * PI.toFloat() / 180f
            val cosEl = cos(elevRad)
            val spLocalX = spOrbitR * cosEl * sin(spAzRad)
            val spLocalY = -spOrbitR * sin(elevRad)
            val spLocalZ = -spOrbitR * cosEl * cos(spAzRad)

            val cosCam = cos(camTilt)
            val sinCam = sin(camTilt)
            scratch.projectSingle(-spLocalX, spLocalY, spLocalZ, 1f, 0f, cosCam, sinCam, cx, cy, unitScale)
            val spL = Offset(scratch.tmpPoint[0], scratch.tmpPoint[1])
            val spLRz = scratch.tmpPoint[2]
            val spLPersp = scratch.tmpPoint[3]

            scratch.projectSingle(spLocalX, spLocalY, spLocalZ, 1f, 0f, cosCam, sinCam, cx, cy, unitScale)
            val spR = Offset(scratch.tmpPoint[0], scratch.tmpPoint[1])
            val spRRz = scratch.tmpPoint[2]
            val spRPersp = scratch.tmpPoint[3]

            val sphereVisualR = (2.06f * unitScale).coerceAtLeast(1f)
            val sphereIntensity = max(animOn, 0.24f)
            val rippleAmp = (0.015f + 0.044f * pulse + 0.022f * liveLevel) * animOn
            val elevTint = if (elevNorm >= 0f) accent else LeftChannelColor

            // =================================================================
            // LAPISAN 1 — GELOMBANG BOLA SUARA BELAKANG (z < 0, di belakang dummy)
            // =================================================================
            val chamberGlowR = (sphereVisualR * (1.12f + 0.06f * pulse * animOn)).coerceAtLeast(1f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        elevTint.copy(alpha = (0.11f + 0.09f * pulse) * animOn + 0.04f),
                        LeftChannelColor.copy(alpha = 0.04f * activeStereo),
                        Color.Transparent,
                    ),
                    center = Offset(cx, cy),
                    radius = chamberGlowR,
                ),
                radius = chamberGlowR,
                center = Offset(cx, cy),
            )

            // Batas cangkang kaca bola suara luar yang halus
            drawCircle(
                color = ink.copy(alpha = 0.07f + 0.06f * animOn),
                radius = sphereVisualR,
                center = Offset(cx, cy),
                style = Stroke(width = 0.85.dp.toPx()),
            )

            // Cincin gelombang bola 3D — SISI BELAKANG (z < 0)
            drawSoundSphereShellLayer(
                scratch = scratch,
                drawFrontHalf = false,
                cx = cx,
                cy = cy,
                unitScale = unitScale,
                camTilt = camTilt,
                timeSec = t,
                beatPulse = pulse,
                rippleAmp = rippleAmp,
                animOn = animOn,
                activeStereo = activeStereo,
                animHrtf = animHrtf,
                monoAmt = monoAmt,
                elevRad = elevRad,
                accent = accent,
                elevTint = elevTint,
                ink = ink,
                sphereIntensity = sphereIntensity,
            )

            // Bayangan melayang lembut di bawah alas bahu dummy head
            val shadowCx = scratch.headCenterSx
            val shadowCy = scratch.bustBotY + 5.dp.toPx()
            val shadowR = (1.10f * unitScale).coerceAtLeast(1f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.56f), Color.Transparent),
                    center = Offset(shadowCx, shadowCy),
                    radius = shadowR,
                ),
                topLeft = Offset(shadowCx - shadowR, shadowCy - shadowR * 0.26f),
                size = Size(shadowR * 2f, shadowR * 0.52f),
            )

            // =================================================================
            // LAPISAN 2 — SPEAKER BELAKANG + KEPALA DUMMY 3D (NEUMANN KU-100)
            // =================================================================
            val earLPos = Offset(scratch.earLMicX, scratch.earLMicY)
            val earRPos = Offset(scratch.earRMicX, scratch.earRMicY)
            val headTarget = Offset(scratch.headCenterSx, scratch.headCenterSy)

            if (speakerAmt > 0.02f) {
                if (spLRz < 0f) {
                    draw3DStudioSpeaker(spL, headTarget, LeftChannelColor, speakerAmt, pulse, spLPersp)
                }
                if (spRRz < 0f) {
                    draw3DStudioSpeaker(spR, headTarget, RightChannelColor, speakerAmt, pulse, spRPersp)
                }
                // Sinar akustik langsung (ipsilateral terang) vs head-shadowed (kontralateral redup)
                drawFlowDots(spL, earLPos, LeftChannelColor.copy(alpha = 0.72f * speakerAmt), t, 0.90f)
                drawFlowDots(spL, earRPos, LeftChannelColor.copy(alpha = 0.18f * speakerAmt), t - 0.10f, 0.52f)
                drawFlowDots(spR, earRPos, RightChannelColor.copy(alpha = 0.72f * speakerAmt), t, 0.90f)
                drawFlowDots(spR, earLPos, RightChannelColor.copy(alpha = 0.18f * speakerAmt), t - 0.10f, 0.52f)
            }

            // 2a. Leher & Bahu Studio Acoustic Bust (3D shaded + wireframe collar)
            draw3DDummyNeckAndShoulders(
                scratch = scratch,
                unitScale = unitScale,
                ink = ink,
                accent = accent,
                activeStereo = activeStereo,
                pulse = pulse,
            )

            // 2b. Telinga belakang (yang sedang membelakangi kamera, teroklusi sebagian oleh kepala)
            if (scratch.earLMicZ < 0f) {
                draw3DPinnaEar(scratch, isLeft = true, color = LeftChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }
            if (scratch.earRMicZ < 0f) {
                draw3DPinnaEar(scratch, isLeft = false, color = RightChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }

            // 2c. Kranium, Wajah, Hidung & Rahang Kepala Dummy 3D
            draw3DDummyHeadShell(
                scratch = scratch,
                unitScale = unitScale,
                ink = ink,
                accent = accent,
                activeStereo = activeStereo,
                elevNorm = elevNorm * animHrtf,
                pulse = pulse,
            )

            // 2d. Telinga depan (tampil penuh dengan pickup mikrofon binaural berpendar)
            if (scratch.earLMicZ >= 0f) {
                draw3DPinnaEar(scratch, isLeft = true, color = LeftChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }
            if (scratch.earRMicZ >= 0f) {
                draw3DPinnaEar(scratch, isLeft = false, color = RightChannelColor, ink = ink, activeStereo = activeStereo, pulse = pulse)
            }

            // Mode Mono: energi suara menyatu di inti pusat kepala
            if (monoAmt > 0.02f) {
                val monoGlowR = (16.dp.toPx() + 4.dp.toPx() * pulse).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.46f * monoAmt), Color.Transparent),
                        center = headTarget,
                        radius = monoGlowR,
                    ),
                    radius = monoGlowR,
                    center = headTarget,
                )
                drawCircle(
                    color = ink.copy(alpha = 0.90f * monoAmt),
                    radius = 4.6.dp.toPx() + 1.8.dp.toPx() * pulse,
                    center = headTarget,
                )
            }

            // Mode OFF: indikator kanal telinga dalam lembut
            if (insideAmt > 0.02f) {
                drawCircle(
                    color = LeftChannelColor.copy(alpha = 0.56f * insideAmt),
                    radius = 3.2.dp.toPx(),
                    center = earLPos,
                )
                drawCircle(
                    color = RightChannelColor.copy(alpha = 0.56f * insideAmt),
                    radius = 3.2.dp.toPx(),
                    center = earRPos,
                )
            }

            // Mode Crossfeed BS2B: lengkung inter-aural antar pinna 3D L <-> R
            if (crossfeedAmt > 0.02f) {
                val cur = latestConfig
                val strength = (1f - (cur.feedDb - 1.5f) / 11f).coerceIn(0.22f, 1f)
                val lift = unitScale * 1.48f
                val dash = PathEffect.dashPathEffect(crossfeedIntervals, -t * 36.dp.toPx())
                scratch.crossfeedLRPath.reset()
                scratch.crossfeedLRPath.moveTo(earLPos.x, earLPos.y - 3.dp.toPx())
                scratch.crossfeedLRPath.cubicTo(
                    earLPos.x, earLPos.y - lift,
                    earRPos.x, earRPos.y - lift,
                    earRPos.x, earRPos.y - 3.dp.toPx(),
                )
                scratch.crossfeedRLPath.reset()
                scratch.crossfeedRLPath.moveTo(earRPos.x, earRPos.y - 3.dp.toPx())
                scratch.crossfeedRLPath.cubicTo(
                    earRPos.x, earRPos.y - lift * 0.78f,
                    earLPos.x, earLPos.y - lift * 0.78f,
                    earLPos.x, earLPos.y - 3.dp.toPx(),
                )
                drawPath(
                    path = scratch.crossfeedLRPath,
                    color = LeftChannelColor.copy(alpha = 0.70f * crossfeedAmt * strength),
                    style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawPath(
                    path = scratch.crossfeedRLPath,
                    color = RightChannelColor.copy(alpha = 0.58f * crossfeedAmt * strength),
                    style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash),
                )
                drawCircle(
                    color = LeftChannelColor.copy(alpha = 0.86f * crossfeedAmt),
                    radius = 4.2.dp.toPx() + 1.5.dp.toPx() * pulse,
                    center = Offset(earLPos.x - 10.dp.toPx(), earLPos.y),
                )
                drawCircle(
                    color = RightChannelColor.copy(alpha = 0.86f * crossfeedAmt),
                    radius = 4.2.dp.toPx() + 1.5.dp.toPx() * pulse,
                    center = Offset(earRPos.x + 10.dp.toPx(), earRPos.y),
                )
            }

            // =================================================================
            // LAPISAN 3 — GELOMBANG BOLA SUARA DEPAN (z >= 0) & SPEAKER DEPAN
            //             Melintas DI DEPAN kepala dummy -> efek dummy di dalam bola!
            // =================================================================
            drawSoundSphereShellLayer(
                scratch = scratch,
                drawFrontHalf = true,
                cx = cx,
                cy = cy,
                unitScale = unitScale,
                camTilt = camTilt,
                timeSec = t,
                beatPulse = pulse,
                rippleAmp = rippleAmp,
                animOn = animOn,
                activeStereo = activeStereo,
                animHrtf = animHrtf,
                monoAmt = monoAmt,
                elevRad = elevRad,
                accent = accent,
                elevTint = elevTint,
                ink = ink,
                sphereIntensity = sphereIntensity,
            )

            // Speaker depan (ketika sudut melebar mendekati ±75° & maju ke z >= 0)
            if (speakerAmt > 0.02f) {
                if (spLRz >= 0f) {
                    draw3DStudioSpeaker(spL, headTarget, LeftChannelColor, speakerAmt, pulse, spLPersp)
                }
                if (spRRz >= 0f) {
                    draw3DStudioSpeaker(spR, headTarget, RightChannelColor, speakerAmt, pulse, spRPersp)
                }
            }

            // Kilau halus permukaan kaca bola suara 3D (atas-kiri & bawah-kanan)
            val orbRectTopLeft = Offset(cx - sphereVisualR, cy - sphereVisualR)
            val orbSize = Size(sphereVisualR * 2f, sphereVisualR * 2f)
            drawArc(
                color = ink.copy(alpha = 0.16f + 0.10f * animOn),
                startAngle = -142f,
                sweepAngle = 56f,
                useCenter = false,
                topLeft = orbRectTopLeft,
                size = orbSize,
                style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = elevTint.copy(alpha = 0.14f * animOn + 0.04f),
                startAngle = 32f,
                sweepAngle = 44f,
                useCenter = false,
                topLeft = orbRectTopLeft,
                size = orbSize,
                style = Stroke(width = 1.0.dp.toPx(), cap = StrokeCap.Round),
            )
        }

        // Badge status pojok kiri atas yang bersih tanpa menutupi bola 3D di tengah
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 10.dp, top = 8.dp)
                .background(
                    color = Color.Black.copy(alpha = 0.38f),
                    shape = RoundedCornerShape(10.dp),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = statusBadge,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (config.enabled) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.50f),
            )
        }
    }
}
