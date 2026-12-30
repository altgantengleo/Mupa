package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.compose.ui.graphics.toArgb
import com.xeno.mupa.core.designsystem.theme.UltraDynamicExtractor
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Sampul siap gambar: sudut sudah membulat di dalam bitmap, jadi tidak ada clip per frame.
 * [small] untuk sampul jauh, [large] untuk yang dekat, [hero] hanya untuk sampul utama.
 */
internal class MemoryCover(val track: Track) {
    var small: Bitmap? = null
        private set
    var large: Bitmap? = null
        private set
    var hero: Bitmap? = null
        private set

    var soft: Bitmap? = null
        private set

    /** Warna rata-rata; sebelum gambar dimuat, warna tetap dari judulnya. */
    var argb: Int = PLACEHOLDERS[Math.floorMod(track.id.hashCode(), PLACEHOLDERS.size)]
        private set

    /** Warna cahaya di belakang sampul: warna paling hidup dari gambarnya. */
    var glow: Int = argb
        private set

    suspend fun load(context: Context) {
        if (large != null) return
        val source = fetch(context, LARGE_PX) ?: return
        withContext(Dispatchers.Default) {
            val big = rounded(source, LARGE_PX)
            val tiny = rounded(source, SMALL_PX)
            val blurred = softened(tiny)
            val average = averageColor(source)
            val palette = UltraDynamicExtractor.extractFromBitmap(source)
            val vivid = if (palette.glowIntensity > 0.08f) palette.glow1.toArgb() else average
            withContext(Dispatchers.Main) {
                large = big
                small = tiny
                soft = blurred
                argb = average
                glow = vivid
            }
        }
    }

    suspend fun loadHero(context: Context) {
        if (hero != null) return
        val source = fetch(context, HERO_PX) ?: return
        hero = withContext(Dispatchers.Default) { rounded(source, HERO_PX) }
    }

    fun bitmapFor(sizePx: Float): Bitmap? = when {
        sizePx <= SMALL_PX * 1.15f -> small
        sizePx > LARGE_PX * 1.1f && hero != null -> hero
        else -> large
    }

    private suspend fun fetch(context: Context, px: Int): Bitmap? {
        val url = track.artworkUrl?.takeIf { it.isNotBlank() } ?: return null
        return withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context).data(url).size(px).allowHardware(false).build()
                SingletonImageLoader.get(context).execute(request).image?.toBitmap()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        }
    }

    companion object {
        const val SMALL_PX = 128
        const val LARGE_PX = 320
        const val HERO_PX = 720
        const val CORNER = 0.12f

        /** Lebar [soft] dibanding sampul aslinya, karena tepinya ikut melebar. */
        const val SOFT_SPREAD = 1.6f

        private val PLACEHOLDERS = intArrayOf(
            0xFFFF5A3C.toInt(), 0xFF2F6F8F.toInt(), 0xFFE0A93B.toInt(), 0xFF6A4FB3.toInt(),
            0xFF2B8C73.toInt(), 0xFFB23A6B.toInt(), 0xFF3C5BA9.toInt(), 0xFF8A5A3C.toInt(),
        )

        private fun rounded(source: Bitmap, px: Int): Bitmap {
            val side = minOf(source.width, source.height).toFloat()
            val scale = px / side
            val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            shader.setLocalMatrix(
                Matrix().apply {
                    setScale(scale, scale)
                    postTranslate((px - source.width * scale) / 2f, (px - source.height * scale) / 2f)
                },
            )
            val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
            android.graphics.Canvas(out).drawRoundRect(0f, 0f, px.toFloat(), px.toFloat(), px * CORNER, px * CORNER, paint)
            // Unggah ke GPU lebih awal supaya frame pertama tidak menunggu.
            out.prepareToDraw()
            return out
        }

        /** Buram murah: dikecilkan ke 10 px di kanvas 16 px, lalu dibesarkan bertahap. */
        private fun softened(source: Bitmap): Bitmap {
            val seed = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val small = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(source, 40, 40, true), 10, 10, true)
            android.graphics.Canvas(seed).drawBitmap(small, 3f, 3f, paint)
            val middle = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(seed, 24, 24, true), 48, 48, true)
            return Bitmap.createScaledBitmap(middle, 96, 96, true).apply { prepareToDraw() }
        }

        private fun averageColor(source: Bitmap): Int {
            val tiny = Bitmap.createScaledBitmap(source, 1, 1, true)
            return tiny.getPixel(0, 0) or 0xFF000000.toInt()
        }
    }
}

internal suspend fun List<MemoryCover>.loadAll(context: Context) = coroutineScope {
    val gate = Semaphore(6)
    forEach { cover -> launch { gate.withPermit { cover.load(context) } } }
}
