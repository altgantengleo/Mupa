package com.xeno.mupa.playback.fx

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Bola HRIR time-domain hemat RAM (~100 KB aset `MHR1`, ~210 KB di RAM) dengan lookup `FaceBsp`
 * dan interpolasi barycentric (clean-room port algoritma dari `mrdimas/hrtf`, MIT).
 *
 * Konvensi sumbu IRCAM (`IRC_1002_C`):
 * - `+X` = kiri pendengar, `-X` = kanan pendengar
 * - `+Y` = atas
 * - `-Z` = depan pendengar, `+Z` = belakang
 */
class MupaHrtfSphere private constructor(
    val sourceSampleRate: Int,
    val hrirLength: Int,
    private val posX: FloatArray,
    private val posY: FloatArray,
    private val posZ: FloatArray,
    private val leftHrirs: Array<FloatArray>,
    private val rightHrirs: Array<FloatArray>,
    private val faceA: IntArray,
    private val faceB: IntArray,
    private val faceC: IntArray,
    private val bspNodes: Array<BspNode>,
    val referenceFrontGain: Float,
) {
    val vertexCount: Int get() = posX.size

    /**
     * Membuat salinan sphere yang di-resample ke [targetSampleRate] memakai Catmull-Rom cubic Hermite.
     * Jika sample rate sama, langsung mengembalikan `this`.
     */
    fun resampleTo(targetSampleRate: Int): MupaHrtfSphere {
        val safeTarget = targetSampleRate.coerceIn(8_000, 192_000)
        if (safeTarget == sourceSampleRate) return this
        val ratio = safeTarget.toDouble() / sourceSampleRate.toDouble()
        val newLen = (hrirLength * ratio).toInt().coerceIn(32, 256)
        val newLeft = Array(vertexCount) { v -> resampleCubic(leftHrirs[v], newLen, sourceSampleRate.toDouble() / safeTarget.toDouble()) }
        val newRight = Array(vertexCount) { v -> resampleCubic(rightHrirs[v], newLen, sourceSampleRate.toDouble() / safeTarget.toDouble()) }
        val frontGain = computeFrontNormalizationGain(newLeft, newRight, posX, posY, posZ, bspNodes, faceA, faceB, faceC, newLen)
        return MupaHrtfSphere(
            sourceSampleRate = safeTarget,
            hrirLength = newLen,
            posX = posX,
            posY = posY,
            posZ = posZ,
            leftHrirs = newLeft,
            rightHrirs = newRight,
            faceA = faceA,
            faceB = faceB,
            faceC = faceC,
            bspNodes = bspNodes,
            referenceFrontGain = frontGain,
        )
    }

    /**
     * Interpolasi time-domain barycentric untuk arah 3D (x, y, z) ke buffer [outLeft] & [outRight] (0-GC).
     */
    fun sampleTimeDomain(
        dirX: Float,
        dirY: Float,
        dirZ: Float,
        outLeft: FloatArray,
        outRight: FloatArray,
    ) {
        val lenInv = 1f / sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ).coerceAtLeast(1e-6f)
        val nx = dirX * lenInv
        val ny = dirY * lenInv
        val nz = dirZ * lenInv

        val faceIdx = queryBsp(bspNodes, nx, ny, nz)
        if (faceIdx >= 0) {
            val a = faceA[faceIdx]
            val b = faceB[faceIdx]
            val c = faceC[faceIdx]
            val weights = computeBarycentric(
                nx * 10f, ny * 10f, nz * 10f,
                posX[a], posY[a], posZ[a],
                posX[b], posY[b], posZ[b],
                posX[c], posY[c], posZ[c],
            )
            if (weights != null) {
                val u = weights[0]
                val v = weights[1]
                val w = weights[2]
                val la = leftHrirs[a]; val lb = leftHrirs[b]; val lc = leftHrirs[c]
                val ra = rightHrirs[a]; val rb = rightHrirs[b]; val rc = rightHrirs[c]
                val n = minOf(hrirLength, outLeft.size, outRight.size)
                for (i in 0 until n) {
                    outLeft[i] = la[i] * u + lb[i] * v + lc[i] * w
                    outRight[i] = ra[i] * u + rb[i] * v + rc[i] * w
                }
                return
            }
        }

        // Fallback aman: pilih vertex dengan dot product terbesar
        var best = 0
        var bestDot = -2f
        for (i in 0 until vertexCount) {
            val d = posX[i] * nx + posY[i] * ny + posZ[i] * nz
            if (d > bestDot) {
                bestDot = d
                best = i
            }
        }
        val bl = leftHrirs[best]
        val br = rightHrirs[best]
        val n = minOf(hrirLength, outLeft.size, outRight.size)
        bl.copyInto(outLeft, 0, 0, n)
        br.copyInto(outRight, 0, 0, n)
    }

    private class BspNode(
        val nx: Float,
        val ny: Float,
        val nz: Float,
        val leftIdx: Int,
        val rightIdx: Int,
        val leafFace: Int, // >= -1 when leaf (isLeaf = leftIdx == -1)
    ) {
        val isLeaf: Boolean get() = leftIdx == -1
    }

    companion object {
        private const val MAGIC_MHR1 = "MHR1"
        private const val MAGIC_HRIR = "HRIR"
        private const val MAX_VERTICES = 2_048
        private const val MAX_INDEX_COUNT = 24_000
        private const val MAX_HRIR_LEN = 1_024
        private const val MAX_STREAM_BYTES = 16 * 1024 * 1024

        fun fromStream(input: InputStream): MupaHrtfSphere {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                total += n
                require(total <= MAX_STREAM_BYTES) { "HRTF stream too large (> $MAX_STREAM_BYTES B)" }
                out.write(buf, 0, n)
            }
            return fromBytes(out.toByteArray())
        }

        fun fromBytes(bytes: ByteArray): MupaHrtfSphere {
            require(bytes.size >= 20) { "HRIR data too short" }
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val magicBytes = ByteArray(4)
            buf.get(magicBytes)
            val magic = String(magicBytes, Charsets.US_ASCII)
            return when (magic) {
                MAGIC_MHR1 -> parseMhr1(buf)
                MAGIC_HRIR -> parseRawHrir(buf)
                else -> error("Unsupported HRTF sphere magic: $magic")
            }
        }

        private fun parseMhr1(buf: ByteBuffer): MupaHrtfSphere {
            val sampleRate = buf.int
            val hrirLen = buf.int
            val vertexCount = buf.int
            val indexCount = buf.int
            require(sampleRate in 8_000..192_000) { "Invalid sampleRate: $sampleRate" }
            require(hrirLen in 16..MAX_HRIR_LEN) { "Invalid hrirLen: $hrirLen" }
            require(vertexCount in 4..MAX_VERTICES) { "Invalid vertexCount: $vertexCount" }
            require(indexCount in 12..MAX_INDEX_COUNT && indexCount % 3 == 0) { "Invalid indexCount: $indexCount" }
            val expectedBytes = indexCount.toLong() * 2L + vertexCount.toLong() * (16L + hrirLen.toLong() * 4L)
            require(buf.remaining().toLong() >= expectedBytes) { "Truncated MHR1 payload" }

            val faceCount = indexCount / 3
            val faceA = IntArray(faceCount)
            val faceB = IntArray(faceCount)
            val faceC = IntArray(faceCount)
            for (f in 0 until faceCount) {
                val a = buf.short.toInt() and 0xFFFF
                val b = buf.short.toInt() and 0xFFFF
                val c = buf.short.toInt() and 0xFFFF
                require(a in 0 until vertexCount && b in 0 until vertexCount && c in 0 until vertexCount) { "Face index out of bounds" }
                faceA[f] = a
                faceB[f] = b
                faceC[f] = c
            }

            val posX = FloatArray(vertexCount)
            val posY = FloatArray(vertexCount)
            val posZ = FloatArray(vertexCount)
            val leftHrirs = Array(vertexCount) { FloatArray(hrirLen) }
            val rightHrirs = Array(vertexCount) { FloatArray(hrirLen) }
            for (v in 0 until vertexCount) {
                val px = buf.float; val py = buf.float; val pz = buf.float
                val scale = buf.float
                require(px.isFinite() && py.isFinite() && pz.isFinite() && scale.isFinite()) { "Non-finite MHR1 float" }
                posX[v] = px; posY[v] = py; posZ[v] = pz
                val lArr = leftHrirs[v]
                val rArr = rightHrirs[v]
                for (i in 0 until hrirLen) lArr[i] = (buf.short * scale).let { if (it.isFinite()) it else 0f }
                for (i in 0 until hrirLen) rArr[i] = (buf.short * scale).let { if (it.isFinite()) it else 0f }
            }
            return finalizeSphere(sampleRate, hrirLen, posX, posY, posZ, leftHrirs, rightHrirs, faceA, faceB, faceC)
        }

        private fun parseRawHrir(buf: ByteBuffer): MupaHrtfSphere {
            val sampleRate = buf.int
            val hrirLen = buf.int
            val vertexCount = buf.int
            val indexCount = buf.int
            require(sampleRate in 8_000..192_000) { "Invalid sampleRate: $sampleRate" }
            require(hrirLen in 16..MAX_HRIR_LEN) { "Invalid hrirLen: $hrirLen" }
            require(vertexCount in 4..MAX_VERTICES) { "Invalid vertexCount: $vertexCount" }
            require(indexCount in 12..MAX_INDEX_COUNT && indexCount % 3 == 0) { "Invalid indexCount: $indexCount" }
            val expectedBytes = indexCount.toLong() * 4L + vertexCount.toLong() * (12L + hrirLen.toLong() * 8L)
            require(buf.remaining().toLong() >= expectedBytes) { "Truncated HRIR payload" }

            val faceCount = indexCount / 3
            val faceA = IntArray(faceCount)
            val faceB = IntArray(faceCount)
            val faceC = IntArray(faceCount)
            for (f in 0 until faceCount) {
                val a = buf.int; val b = buf.int; val c = buf.int
                require(a in 0 until vertexCount && b in 0 until vertexCount && c in 0 until vertexCount) { "Face index out of bounds" }
                faceA[f] = a; faceB[f] = b; faceC[f] = c
            }

            val posX = FloatArray(vertexCount)
            val posY = FloatArray(vertexCount)
            val posZ = FloatArray(vertexCount)
            val leftHrirs = Array(vertexCount) { FloatArray(hrirLen) }
            val rightHrirs = Array(vertexCount) { FloatArray(hrirLen) }
            for (v in 0 until vertexCount) {
                val px = buf.float; val py = buf.float; val pz = buf.float
                require(px.isFinite() && py.isFinite() && pz.isFinite()) { "Non-finite HRIR pos" }
                posX[v] = px; posY[v] = py; posZ[v] = pz
                val lArr = leftHrirs[v]
                val rArr = rightHrirs[v]
                for (i in 0 until hrirLen) lArr[i] = buf.float.let { if (it.isFinite()) it else 0f }
                for (i in 0 until hrirLen) rArr[i] = buf.float.let { if (it.isFinite()) it else 0f }
            }
            return finalizeSphere(sampleRate, hrirLen, posX, posY, posZ, leftHrirs, rightHrirs, faceA, faceB, faceC)
        }

        private fun finalizeSphere(
            sampleRate: Int,
            hrirLen: Int,
            posX: FloatArray,
            posY: FloatArray,
            posZ: FloatArray,
            leftHrirs: Array<FloatArray>,
            rightHrirs: Array<FloatArray>,
            faceA: IntArray,
            faceB: IntArray,
            faceC: IntArray,
        ): MupaHrtfSphere {
            val allFaces = IntArray(faceA.size) { it }
            val nodes = ArrayList<BspNode>(faceA.size * 2)
            buildBsp(nodes, allFaces, faceA, faceB, faceC, posX, posY, posZ, depth = 0)
            val bspArray = nodes.toTypedArray()
            val frontGain = computeFrontNormalizationGain(
                leftHrirs, rightHrirs, posX, posY, posZ, bspArray, faceA, faceB, faceC, hrirLen,
            )
            return MupaHrtfSphere(
                sourceSampleRate = sampleRate,
                hrirLength = hrirLen,
                posX = posX,
                posY = posY,
                posZ = posZ,
                leftHrirs = leftHrirs,
                rightHrirs = rightHrirs,
                faceA = faceA,
                faceB = faceB,
                faceC = faceC,
                bspNodes = bspArray,
                referenceFrontGain = frontGain,
            )
        }

        private fun computeFrontNormalizationGain(
            leftHrirs: Array<FloatArray>,
            rightHrirs: Array<FloatArray>,
            posX: FloatArray,
            posY: FloatArray,
            posZ: FloatArray,
            bspNodes: Array<BspNode>,
            faceA: IntArray,
            faceB: IntArray,
            faceC: IntArray,
            hrirLen: Int,
        ): Float {
            // Pilih vertex paling dekat dengan depan (-Z) untuk kalibrasi loudness netral
            var best = 0
            var bestDot = -2f
            for (i in posX.indices) {
                val d = -posZ[i] - abs(posY[i]) * 0.25f - abs(posX[i]) * 0.25f
                if (d > bestDot) {
                    bestDot = d
                    best = i
                }
            }
            var eL = 0.0
            var eR = 0.0
            val l = leftHrirs[best]
            val r = rightHrirs[best]
            for (i in 0 until hrirLen) {
                eL += l[i] * l[i]
                eR += r[i] * r[i]
            }
            val rms = sqrt((eL + eR) * 0.5).toFloat().coerceAtLeast(0.05f)
            return (0.72f / rms).coerceIn(0.45f, 2.2f)
        }

        private fun resampleCubic(src: FloatArray, newLen: Int, srcStep: Double): FloatArray {
            val dst = FloatArray(newLen)
            val maxIdx = src.size - 1
            for (i in 0 until newLen) {
                val x = i * srcStep
                val i1 = x.toInt().coerceIn(0, maxIdx)
                val t = (x - i1).toFloat()
                val p0 = src[(i1 - 1).coerceIn(0, maxIdx)]
                val p1 = src[i1]
                val p2 = src[(i1 + 1).coerceIn(0, maxIdx)]
                val p3 = src[(i1 + 2).coerceIn(0, maxIdx)]
                // Catmull-Rom spline
                val a0 = -0.5f * p0 + 1.5f * p1 - 1.5f * p2 + 0.5f * p3
                val a1 = p0 - 2.5f * p1 + 2.0f * p2 - 0.5f * p3
                val a2 = -0.5f * p0 + 0.5f * p2
                val a3 = p1
                dst[i] = ((a0 * t + a1) * t + a2) * t + a3
            }
            return dst
        }

        private fun buildBsp(
            nodes: ArrayList<BspNode>,
            faces: IntArray,
            faceA: IntArray,
            faceB: IntArray,
            faceC: IntArray,
            posX: FloatArray,
            posY: FloatArray,
            posZ: FloatArray,
            depth: Int,
        ) {
            if (faces.isEmpty()) {
                nodes.add(BspNode(0f, 0f, 0f, -1, -1, -1))
                return
            }
            if (faces.size == 1 || depth > 28) {
                nodes.add(BspNode(0f, 0f, 0f, -1, -1, faces[0]))
                return
            }
            val edges = uniqueEdges(faces, faceA, faceB, faceC)
            val eps = 1e-6f
            for (edge in edges) {
                val u = (edge ushr 16) and 0xFFFF
                val v = edge and 0xFFFF
                val nx = posY[u] * posZ[v] - posZ[u] * posY[v]
                val ny = posZ[u] * posX[v] - posX[u] * posZ[v]
                val nz = posX[u] * posY[v] - posY[u] * posX[v]
                if (nx * nx + ny * ny + nz * nz < 1e-12f) continue

                val leftList = IntArray(faces.size)
                val rightList = IntArray(faces.size)
                var lc = 0
                var rc = 0
                for (f in faces) {
                    val a = faceA[f]; val b = faceB[f]; val c = faceC[f]
                    val da = nx * posX[a] + ny * posY[a] + nz * posZ[a]
                    val db = nx * posX[b] + ny * posY[b] + nz * posZ[b]
                    val dc = nx * posX[c] + ny * posY[c] + nz * posZ[c]
                    if (da > eps || db > eps || dc > eps) leftList[lc++] = f
                    if (da < -eps || db < -eps || dc < -eps) rightList[rc++] = f
                }
                if (lc == 0 || lc == faces.size || rc == 0 || rc == faces.size) continue

                val curIdx = nodes.size
                val leftIdx = nodes.size + 1
                nodes.add(BspNode(nx, ny, nz, leftIdx, 0, -1))
                buildBsp(nodes, leftList.copyOf(lc), faceA, faceB, faceC, posX, posY, posZ, depth + 1)
                val rightIdx = nodes.size
                val cur = nodes[curIdx]
                nodes[curIdx] = BspNode(cur.nx, cur.ny, cur.nz, cur.leftIdx, rightIdx, -1)
                buildBsp(nodes, rightList.copyOf(rc), faceA, faceB, faceC, posX, posY, posZ, depth + 1)
                return
            }
            // Fallback leaf jika tidak ada split valid
            nodes.add(BspNode(0f, 0f, 0f, -1, -1, faces[0]))
        }

        private fun uniqueEdges(faces: IntArray, faceA: IntArray, faceB: IntArray, faceC: IntArray): IntArray {
            val raw = IntArray(faces.size * 3)
            var p = 0
            for (f in faces) {
                val a = faceA[f]; val b = faceB[f]; val c = faceC[f]
                raw[p++] = packEdge(a, b)
                raw[p++] = packEdge(a, c)
                raw[p++] = packEdge(b, c)
            }
            raw.sort()
            val out = IntArray(raw.size)
            var count = 0
            for (i in raw.indices) {
                if (i == 0 || raw[i] != raw[i - 1]) out[count++] = raw[i]
            }
            val result = out.copyOf(count)
            if (result.size > 1) {
                val swapIdx = ((result.size.toLong() * 1664525L + 1013904223L) and 0xFFFF_FFFFL).mod(result.size.toLong()).toInt()
                val tmp = result[0]
                result[0] = result[swapIdx]
                result[swapIdx] = tmp
            }
            return result
        }

        private fun packEdge(i: Int, j: Int): Int {
            val lo = minOf(i, j)
            val hi = maxOf(i, j)
            return (lo shl 16) or hi
        }

        private fun queryBsp(nodes: Array<BspNode>, x: Float, y: Float, z: Float): Int {
            if (nodes.isEmpty()) return -1
            var idx = 0
            var guard = 0
            while (guard++ < 64) {
                val node = nodes[idx]
                if (node.isLeaf) return node.leafFace
                val dot = node.nx * x + node.ny * y + node.nz * z
                idx = if (dot > 0f) node.leftIdx else node.rightIdx
                if (idx !in nodes.indices) return -1
            }
            return -1
        }

        private fun computeBarycentric(
            dirX: Float, dirY: Float, dirZ: Float,
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
        ): FloatArray? {
            val bax = bx - ax; val bay = by - ay; val baz = bz - az
            val cax = cx - ax; val cay = cy - ay; val caz = cz - az
            var nx = bay * caz - baz * cay
            var ny = baz * cax - bax * caz
            var nz = bax * cay - bay * cax
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            if (nLen < 1e-8f) return null
            val nInv = 1f / nLen
            nx *= nInv; ny *= nInv; nz *= nInv
            val denomDir = dirX * nx + dirY * ny + dirZ * nz
            if (abs(denomDir) < 1e-7f) return null
            val t = (ax * nx + ay * ny + az * nz) / denomDir
            if (t < 0f || t > 1f) return null

            val px = dirX * t - ax; val py = dirY * t - ay; val pz = dirZ * t - az
            val d00 = bax * bax + bay * bay + baz * baz
            val d01 = bax * cax + bay * cay + baz * caz
            val d11 = cax * cax + cay * cay + caz * caz
            val d20 = px * bax + py * bay + pz * baz
            val d21 = px * cax + py * cay + pz * caz
            val denom = d00 * d11 - d01 * d01
            if (abs(denom) < 1e-10f) return null
            val invD = 1f / denom
            val v = (d11 * d20 - d01 * d21) * invD
            val w = (d00 * d21 - d01 * d20) * invD
            val u = 1f - v - w
            val eps = 1e-3f
            if (u < -eps || v < -eps || w < -eps) return null
            val cu = max(0f, u)
            val cv = max(0f, v)
            val cw = max(0f, w)
            val s = cu + cv + cw
            if (s < 1e-6f) return null
            return floatArrayOf(cu / s, cv / s, cw / s)
        }
    }
}
