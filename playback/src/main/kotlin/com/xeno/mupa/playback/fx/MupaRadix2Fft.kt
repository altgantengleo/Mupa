package com.xeno.mupa.playback.fx

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * In-place Radix-2 Cooley-Tukey FFT (Pure Kotlin, 0-GC setelah konstruksi).
 * Digunakan oleh MupaHrtfProcessor untuk overlap-save konvolusi binaural.
 */
internal class MupaRadix2Fft(val size: Int) {
    private val bitRev = IntArray(size)
    private val cosTable = FloatArray(size / 2)
    private val sinTable = FloatArray(size / 2)
    private val invSize = 1f / size.toFloat()

    init {
        require(size >= 2 && (size and (size - 1)) == 0) { "FFT size must be a power of 2, got $size" }
        val logN = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            var x = i
            var r = 0
            for (b in 0 until logN) {
                r = (r shl 1) or (x and 1)
                x = x ushr 1
            }
            bitRev[i] = r
        }
        val half = size / 2
        for (k in 0 until half) {
            val angle = -2.0 * PI * k / size
            cosTable[k] = cos(angle).toFloat()
            sinTable[k] = sin(angle).toFloat()
        }
    }

    fun forward(re: FloatArray, im: FloatArray) {
        transform(re, im, inverse = false)
    }

    fun inverse(re: FloatArray, im: FloatArray) {
        transform(re, im, inverse = true)
        for (i in 0 until size) {
            re[i] *= invSize
            im[i] *= invSize
        }
    }

    private fun transform(re: FloatArray, im: FloatArray, inverse: Boolean) {
        val n = size
        for (i in 0 until n) {
            val j = bitRev[i]
            if (j > i) {
                val tr = re[i]
                re[i] = re[j]
                re[j] = tr
                val ti = im[i]
                im[i] = im[j]
                im[j] = ti
            }
        }
        val sinSign = if (inverse) -1f else 1f
        var len = 2
        while (len <= n) {
            val half = len ushr 1
            val step = n / len
            var i = 0
            while (i < n) {
                var k = 0
                for (j in 0 until half) {
                    val wr = cosTable[k]
                    val wi = sinTable[k] * sinSign
                    val idx1 = i + j
                    val idx2 = idx1 + half
                    val ur = re[idx1]
                    val ui = im[idx1]
                    val vr = re[idx2] * wr - im[idx2] * wi
                    val vi = re[idx2] * wi + im[idx2] * wr
                    re[idx1] = ur + vr
                    im[idx1] = ui + vi
                    re[idx2] = ur - vr
                    im[idx2] = ui - vi
                    k += step
                }
                i += len
            }
            len = len shl 1
        }
    }
}
