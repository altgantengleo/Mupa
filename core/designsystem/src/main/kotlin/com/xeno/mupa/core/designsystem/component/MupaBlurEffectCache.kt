package com.xeno.mupa.core.designsystem.component

import android.graphics.Bitmap
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Cache RenderEffect blur terkuantisasi + FrostGrain 64x64 anti-banding (v4.9.0):
 * - Mengkuantisasi radius blur agar animasi/scroll tidak memicu realokasi render target Skia tiap frame.
 * - Membatasi radius maksimum 54px pada Android 12-14 (API 31-34) untuk mencegah multi-pass stall Skia,
 *   sambil membiarkan radius penuh pada Android 15-16 (API 35+).
 * - Mengembalikan null saat radius <= 0.5px agar layer blur offscreen dilepas total.
 */
object MupaBlurEffectCache {

    private const val API_31_34_MAX_RADIUS_PX = 54f
    private const val MAX_CACHE_ENTRIES = 48

    private val blurCache = ConcurrentHashMap<Int, Any>()

    @Volatile
    var clearGeneration: Int = 0
        private set

    @Volatile
    private var cachedFrostGrainBitmap: ImageBitmap? = null

    @Volatile
    private var cachedFrostGrainBrush: ShaderBrush? = null

    /**
     * v7.1.0 Creamy Glass: kompensasi radius blur saat backdrop di-downsample (mis. 0.5x)
     * agar ketebalan blur visual tetap identik tapi jauh lebih lembut & ~75% lebih hemat GPU.
     */
    fun compensatedDownsampledRadiusPx(
        rawRadiusPx: Float,
        downscale: Float = 0.5f,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): Float {
        if (!rawRadiusPx.isFinite() || rawRadiusPx <= 0.5f) return 0f
        val safeScale = downscale.coerceIn(0.25f, 1.0f)
        return quantizeRadiusPx((rawRadiusPx * safeScale).coerceAtLeast(2f), sdkInt)
    }

    /**
     * Kuantisasi radius blur (2px untuk radius kecil, 4px untuk besar)
     * agar jumlah varian RenderEffect di GPU selalu ringkas dan stabil.
     */
    fun quantizeRadiusPx(rawRadiusPx: Float, sdkInt: Int = Build.VERSION.SDK_INT): Float {
        if (!rawRadiusPx.isFinite() || rawRadiusPx <= 0.5f) return 0f
        val maxAllowed = if (sdkInt in Build.VERSION_CODES.S..Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            API_31_34_MAX_RADIUS_PX
        } else {
            120f
        }
        val clamped = rawRadiusPx.coerceAtMost(maxAllowed)
        val step = when {
            clamped <= 32f -> 2f
            else -> 4f
        }
        return ((clamped / step).roundToInt() * step).coerceIn(2f, maxAllowed)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    fun getBlurEffect(rawRadiusPx: Float): RenderEffect? {
        val q = quantizeRadiusPx(rawRadiusPx)
        if (q <= 0.5f) return null
        val key = (q * 10f).roundToInt()
        (blurCache[key] as? RenderEffect)?.let { return it }

        if (blurCache.size >= MAX_CACHE_ENTRIES) {
            blurCache.clear()
        }
        val effect = RenderEffect.createBlurEffect(q, q, Shader.TileMode.CLAMP)
        blurCache[key] = effect
        return effect
    }

    /** Bersihkan cache saat UI masuk background / TRIM_MEMORY_UI_HIDDEN agar VRAM tetap ramping. */
    fun clear() {
        blurCache.clear()
        clearGeneration++
    }

    /**
     * Tile noise 64x64 deterministik (1x alokasi seumur proses) untuk memutus color banding 8-bit
     * pada permukaan kaca buram / OLED gelap tanpa biaya shader tambahan.
     */
    fun getFrostGrainBrush(): ShaderBrush {
        cachedFrostGrainBrush?.let { return it }
        val bmp = cachedFrostGrainBitmap ?: buildFrostGrainTile().also { cachedFrostGrainBitmap = it }
        return ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated)).also {
            cachedFrostGrainBrush = it
        }
    }

    private fun buildFrostGrainTile(): ImageBitmap {
        val size = 64
        val pixels = IntArray(size * size)
        var seed = 0x51A7F3C9
        for (i in pixels.indices) {
            seed = seed xor (seed shl 13)
            seed = seed xor (seed ushr 17)
            seed = seed xor (seed shl 5)
            val v = (seed ushr 24) and 0xFF
            // Netral abu-abu halus alpha ~10/255 (~3.9%) untuk anti-banding frosted glass
            val a = 10
            pixels[i] = (a shl 24) or (v shl 16) or (v shl 8) or v
        }
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        return bitmap.asImageBitmap()
    }
}
