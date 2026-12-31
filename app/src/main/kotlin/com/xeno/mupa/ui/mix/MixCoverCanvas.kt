package com.xeno.mupa.ui.mix

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min

/**
 * Menggambar semua sampul terbang dalam satu lapisan: tanpa komponen per sampul, tanpa pemotongan bentuk, dan tanpa
 * alokasi per frame. Gambarnya diambil langsung dari memori yang sudah dipakai kartu dan daftar.
 */
internal class MixCoverCanvas(private val tracks: List<Track>, private val density: Float, rowArtPx: Int, context: Context) {
    private val side = MixMotion.REST * density
    private val paints = arrayOfNulls<Paint>(tracks.size)
    private val shown = FloatArray(tracks.size)
    private val placeholder = Paint(Paint.ANTI_ALIAS_FLAG)
    private val camera = Camera().apply { setLocation(0f, 0f, -14f) }
    private val matrix = Matrix()
    private val path = Path()
    private val radii = FloatArray(8)

    init {
        val memory = SingletonImageLoader.get(context).memoryCache
        tracks.forEachIndexed { i, track ->
            val url = track.artworkUrl?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
            val image = SIZES.firstNotNullOfOrNull { memory?.get(MemoryCache.Key(mixArtKey(url, it)))?.image }
                ?: memory?.get(MemoryCache.Key(mixArtKey(url, rowArtPx)))?.image
            if (image != null) {
                paints[i] = coverPaint(image.toBitmap(), side)
                shown[i] = 1f
            }
        }
    }

    suspend fun loadMissing(context: Context) = coroutineScope {
        val loader = SingletonImageLoader.get(context)
        tracks.forEachIndexed { i, track ->
            val url = track.artworkUrl?.takeIf { it.isNotBlank() }
            if (paints[i] == null && url != null) {
                launch { loader.execute(mixArtRequest(context, url, isExtra = true)).image?.let { paints[i] = coverPaint(it.toBitmap(), side) } }
            }
        }
    }

    /** Gambar yang datang di tengah animasi muncul halus, tidak mendadak. */
    fun step(seconds: Float) {
        for (i in shown.indices) if (paints[i] != null) shown[i] = min(1f, shown[i] + seconds * 7f)
    }

    fun draw(canvas: Canvas, motion: MixMotion, placeholderArgb: Int) {
        // Lagu pertama paling depan.
        for (i in min(motion.count, tracks.size) - 1 downTo 0) {
            val alpha = motion.alpha(i)
            val scale = motion.scale(i)
            val reach = side * scale
            if (alpha < 0.01f || motion.y(i) < -reach || motion.y(i) > motion.height + reach) continue
            val isTile = motion.home(i) < 4
            val paint = paints[i]
            if (paint == null && !isTile) continue
            canvas.save()
            canvas.translate(motion.x(i), motion.y(i))
            canvas.scale(scale, scale)
            canvas.rotate(motion.turn(i) * DEGREES)
            val tilt = motion.tilt(i)
            if (tilt > 0.004f || tilt < -0.004f) {
                camera.save()
                camera.rotateY(tilt * DEGREES)
                camera.getMatrix(matrix)
                camera.restore()
                canvas.concat(matrix)
            }
            canvas.translate(-side / 2f, -side / 2f)
            if (isTile && (paint == null || shown[i] < 1f)) {
                placeholder.color = placeholderArgb
                placeholder.alpha = (alpha * 255).toInt()
                drawShape(canvas, motion, i, scale, placeholder)
            }
            if (paint != null) {
                paint.alpha = (alpha * shown[i] * 255).toInt()
                drawShape(canvas, motion, i, scale, paint)
            }
            canvas.restore()
        }
    }

    /** Persegi membulat yang di kartu menyempit jadi petak, dengan hanya sudut luar kartu yang membulat. */
    private fun drawShape(canvas: Canvas, motion: MixMotion, i: Int, scale: Float, paint: Paint) {
        val crop = motion.crop(i)
        val radius = CORNER * density * (1f - crop)
        if (crop < 0.004f) {
            canvas.drawRoundRect(0f, 0f, side, side, radius, radius, paint)
            return
        }
        val inset = max(0f, (side - motion.cardWidth / 2f / scale) / 2f) * crop
        radii.fill(radius)
        val corner = OUTER_CORNER[motion.home(i).coerceIn(0, 4)]
        if (corner >= 0) {
            val outer = radius + CARD_RADIUS * density / scale * crop
            radii[corner] = outer
            radii[corner + 1] = outer
        }
        path.rewind()
        path.addRoundRect(inset, 0f, side - inset, side, radii, Path.Direction.CW)
        canvas.drawPath(path, paint)
    }

    private companion object {
        const val CORNER = 17f
        const val DEGREES = (180.0 / PI).toFloat()
        val SIZES = intArrayOf(384, 256).toList()

        /** Posisi sudut luar tiap petak di [Path.addRoundRect]: kiri atas, kanan atas, kiri bawah, kanan bawah. */
        val OUTER_CORNER = intArrayOf(0, 2, 6, 4, -1)
    }
}

/** Kuas berisi gambar yang mengisi persegi bersisi [side]. */
internal fun coverPaint(bitmap: Bitmap, side: Float): Paint {
    val scale = side / min(bitmap.width, bitmap.height)
    val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(
        Matrix().apply {
            setScale(scale, scale)
            postTranslate((side - bitmap.width * scale) / 2f, (side - bitmap.height * scale) / 2f)
        },
    )
    return Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
}
