package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.xeno.mupa.core.designsystem.R
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import java.time.format.TextStyle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Kilas Balik sebagai deretan frame untuk video: gerakan sampulnya dari [MemoryCoverField] yang sama dengan layar,
 * dengan waktu yang maju tetap per frame. Teks digambar ulang di kanvas karena Compose hanya berjalan di waktu nyata.
 */
internal class WrappedVideoFrames(
    context: Context,
    private val stats: ListeningStatsSnapshot,
    covers: List<MemoryCover>,
    year: Int,
    displayName: String,
    private val initials: String,
    avatar: Bitmap?,
    private val width: Int,
    private val height: Int,
    private val pulse: FloatArray = FloatArray(0),
) {
    /** Tata letak dalam dp, seolah layarnya selebar 393 dp. */
    private val dp = width / 393f
    private val texts = WrappedTexts(stats, displayName, year)
    private val field = MemoryCoverField(density = dp)
    private val beats = WrappedBeat.entries
    private val bold = font(context, R.font.plus_jakarta_sans_bold)
    private val semibold = font(context, R.font.plus_jakarta_sans_semibold)
    private val medium = font(context, R.font.plus_jakarta_sans_medium)
    private val margin = 26 * dp
    private val contentWidth = width - margin * 2
    private val avatarPaint = avatar?.let { source ->
        val side = 72 * dp
        val scale = side / min(source.width, source.height)
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(-source.width * scale / 2, -source.height * scale / 2)
                    },
                )
            }
        }
    }

    private var beatIndex = 0
    private var beatTime = 0f
    private val pages = beats.map(::page)

    val totalSeconds: Float = SECONDS
    private var frame = 0

    init {
        field.setYear(year)
        field.setBars(stats.weekdayMinutes)
        field.setHours(stats.hourlyMinutes)
        field.fillFrom(covers, stats)
        field.resize(width.toFloat(), height.toFloat())
        field.burstOpen()
    }

    /** Memajukan cerita [seconds] detik lalu menggambarnya. */
    fun next(canvas: Canvas, seconds: Float) {
        beatTime += seconds
        if (beatIndex < beats.lastIndex && beatTime >= beats[beatIndex].videoSeconds) {
            beatTime -= beats[beatIndex].videoSeconds
            beatIndex++
            field.enter(beats[beatIndex])
        }
        field.setPulse(pulse.getOrElse(frame++) { 0f }, seconds)
        field.update(seconds)
        field.draw(canvas)
        val leaving = 1f - beatTime / 0.14f
        if (beatIndex > 0 && leaving > 0f) pages[beatIndex - 1].draw(canvas, 60f, leaving)
        pages[beatIndex].draw(canvas, beatTime, ((beatTime - 0.09f) / 0.36f).coerceIn(0f, 1f))
        // Penutup meredup supaya videonya tidak berhenti mendadak.
        val left = totalSeconds - elapsedBefore(beatIndex) - beatTime
        if (left < 0.5f) canvas.drawColor(((1f - max(0f, left) / 0.5f) * 255).toInt() shl 24)
    }

    private fun elapsedBefore(index: Int): Float {
        var sum = 0f
        for (i in 0 until index) sum += beats[i].videoSeconds
        return sum
    }

    private class Block(val height: Float, val draw: (canvas: Canvas, top: Float, time: Float) -> Unit)

    private inner class Page(private val draw: (Canvas, Float) -> Unit) {
        fun draw(canvas: Canvas, time: Float, alpha: Float) {
            if (alpha <= 0f) return
            val layer = if (alpha < 1f) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (alpha * 255).toInt()) else canvas.save()
            draw(canvas, time)
            canvas.restoreToCount(layer)
        }
    }

    private fun page(beat: WrappedBeat): Page = when (beat) {
        WrappedBeat.OPENING -> centered(avatar(), rising(texts.hello), rising(texts.intro), body(texts.summary))
        WrappedBeat.YEAR -> bottom(rising(texts.year))
        WrappedBeat.MINUTES -> centered(body(texts.minutesIntro), counting(stats.totalMinutes), body(texts.minutesBody, limit = 320 * dp))
        WrappedBeat.RHYTHM -> rhythm()
        WrappedBeat.PERSONA -> persona()
        WrappedBeat.ARTIST -> bottom(rising(texts.artistTitle), body(texts.artistBody), artists())
        WrappedBeat.SONG -> bottom(rising(texts.songTitle), body(texts.songBody))
        WrappedBeat.TOP_FIVE -> topFive()
        WrappedBeat.TASTE -> bottom(rising(texts.tasteTitle), genres(), body(texts.tasteMood, 14f, MUTED))
        WrappedBeat.FINALE -> bottom(rising(texts.finaleTitle), figures(), body("Mupa", 15f, MUTED))
    }

    private fun stack(blocks: List<Block>, top: Float) = Page { canvas, time ->
        var y = top
        blocks.forEach {
            it.draw(canvas, y, time)
            y += it.height + GAP * dp
        }
    }

    private fun heightOf(blocks: List<Block>) = blocks.sumOf { it.height.toDouble() }.toFloat() + (blocks.size - 1).coerceAtLeast(0) * GAP * dp

    private fun centered(vararg blocks: Block?) = blocks.filterNotNull().let { stack(it, (height - heightOf(it)) / 2) }

    private fun bottom(vararg blocks: Block?) = blocks.filterNotNull().let { stack(it, height - BOTTOM * dp - heightOf(it)) }

    private fun paint(size: Float, face: Typeface, color: Int = INK, align: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f) =
        TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            textSize = size * dp
            typeface = face
            this.color = color
            textAlign = align
            letterSpacing = spacing
        }

    private fun fit(text: String, paint: TextPaint, limit: Float) = TextUtils.ellipsize(text, paint, limit, TextUtils.TruncateAt.END).toString()

    private fun body(text: String?, size: Float = 17f, color: Int = INK, limit: Float = 340 * dp): Block? {
        if (text == null) return null
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint(size, semibold, color), min(limit, contentWidth).toInt())
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.1f)
            .build()
        return Block(layout.height.toFloat()) { canvas, top, _ ->
            canvas.save()
            canvas.translate((width - layout.width) / 2f, top)
            layout.draw(canvas)
            canvas.restore()
        }
    }

    /** Judul yang muncul kata demi kata, sama seperti RisingTitle di layar. */
    private fun rising(text: String, size: Float = 38f): Block {
        val paint = paint(size, bold, spacing = -0.034f)
        val gap = paint.measureText(" ")
        val words = ArrayList<String>()
        val shown = if (text.length > 60) text.take(58).trimEnd() + "\u2026" else text
        shown.split(' ').forEach { word ->
            var rest = word
            while (rest.isNotEmpty()) {
                val fits = paint.breakText(rest, true, contentWidth, null).coerceAtLeast(1)
                words += rest.take(fits)
                rest = rest.drop(fits)
            }
        }
        val lines = ArrayList<List<Int>>()
        var line = ArrayList<Int>()
        var used = 0f
        words.forEachIndexed { i, word ->
            val w = paint.measureText(word)
            if (line.isNotEmpty() && used + gap + w > contentWidth) {
                lines += line
                line = ArrayList()
                used = 0f
            }
            used += (if (line.isEmpty()) 0f else gap) + w
            line += i
        }
        lines += line
        val rowHeight = size * 1.08f * dp
        val x = FloatArray(words.size)
        lines.forEach { row ->
            var at = (width - row.sumOf { paint.measureText(words[it]).toDouble() }.toFloat() - gap * (row.size - 1)) / 2
            row.forEach {
                x[it] = at
                at += paint.measureText(words[it]) + gap
            }
        }
        return Block(rowHeight * lines.size) { canvas, top, time ->
            lines.forEachIndexed { row, items ->
                val baseline = top + rowHeight * row + rowHeight * 0.78f
                items.forEach { i ->
                    val start = i * 0.5f / words.size
                    val rest = (1f - ((time / 0.9f - start) / 0.5f).coerceIn(0f, 1f)).pow(3)
                    if (rest >= 1f) return@forEach
                    paint.alpha = ((1f - rest) * 255).toInt()
                    canvas.save()
                    canvas.translate(x[i], baseline + rest * 34 * dp)
                    canvas.rotate(rest * 5f)
                    canvas.drawText(words[i], 0f, 0f, paint)
                    canvas.restore()
                }
            }
        }
    }

    private fun counting(value: Int): Block {
        val size = if (texts.number(value).length > 6) 72f else 92f
        val paint = paint(size, bold, align = Paint.Align.CENTER, spacing = -0.045f).apply { fontFeatureSettings = "tnum" }
        return Block(size * 1.02f * dp) { canvas, top, time ->
            val done = 1f - (1f - ((time - 0.25f) / 1.3f).coerceIn(0f, 1f)).pow(4)
            canvas.drawText(texts.number((value * done).roundToInt()), width / 2f, top + size * 0.86f * dp, paint)
        }
    }

    private fun avatar(): Block {
        val radius = 36 * dp
        val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A30.toInt() }
        val letters = paint(22f, bold, align = Paint.Align.CENTER)
        return Block(radius * 2) { canvas, top, _ ->
            canvas.save()
            canvas.translate(width / 2f, top + radius)
            canvas.drawCircle(0f, 0f, radius, avatarPaint ?: back)
            if (avatarPaint == null) canvas.drawText(initials, 0f, 8 * dp, letters)
            canvas.restore()
        }
    }

    private fun rhythm(): Page {
        val head = stack(listOfNotNull(rising(texts.rhythmTitle(texts.peakDay)), body(texts.rhythmBody(texts.peakDay))), TOP * dp)
        val names = List(7) { texts.dayName(it, TextStyle.SHORT) }
        val plain = paint(14f, medium, MUTED, Paint.Align.CENTER)
        val strong = paint(14f, bold, INK, Paint.Align.CENTER)
        return Page { canvas, time ->
            head.draw(canvas, time, 1f)
            names.forEachIndexed { i, name ->
                canvas.drawText(name, width / 2f + (i - 3) * field.barStep(), field.barBase() + 28 * dp, if (i == texts.peakDay) strong else plain)
            }
        }
    }

    private fun persona(): Page {
        val text = bottom(rising(texts.persona.first), body(texts.persona.second))
        val hour = paint(30f, bold, align = Paint.Align.CENTER, spacing = -0.03f)
        val label = paint(13f, semibold, MUTED, Paint.Align.CENTER)
        return Page { canvas, time ->
            canvas.drawText(texts.peakHour, width / 2f, field.clockCenter() + 4 * dp, hour)
            canvas.drawText(texts.peakHourLabel, width / 2f, field.clockCenter() + 24 * dp, label)
            text.draw(canvas, time, 1f)
        }
    }

    private fun artists(): Block? {
        val rest = stats.topArtists.drop(1).take(4).ifEmpty { return null }
        val left = paint(17f, semibold)
        val right = paint(14f, semibold, MUTED, Paint.Align.RIGHT)
        val row = 33 * dp
        val names = rest.map { fit(it.artistName, left, contentWidth * 0.7f) }
        return Block(row * rest.size) { canvas, top, time ->
            rest.forEachIndexed { i, artist ->
                val y = top + row * (i + 0.7f) + arrive(time, i) * 18 * dp
                canvas.drawText(names[i], margin, y, left.faded(time, i))
                canvas.drawText(texts.plays(artist.playCount), width - margin, y, right.faded(time, i))
            }
        }
    }

    /** Sisa jalan baris ke-[i], 1 → 0; baris datang bergiliran. */
    private fun arrive(time: Float, i: Int) = (1f - ((time - 0.45f - i * 0.09f) / 0.45f).coerceIn(0f, 1f)).pow(3)

    private fun TextPaint.faded(time: Float, i: Int) = apply { alpha = ((1f - arrive(time, i)) * 255).toInt() }

    private fun topFive(): Page {
        val title = stack(listOf(rising(texts.fiveTitle, 30f)), TOP * dp)
        val name = paint(19f, bold)
        val detail = paint(14f, medium, MUTED)
        val x = width * 0.4f
        val limit = width - x - 16 * dp
        val rows = stats.topTracks.take(5).map {
            fit(it.track.title, name, limit) to fit("${it.track.artistName}, ${texts.plays(it.playCount)}", detail, limit)
        }
        val record = texts.record?.let { body(it, 15f) }
        return Page { canvas, time ->
            title.draw(canvas, time, 1f)
            rows.forEachIndexed { rank, (song, artist) ->
                val y = height * MemoryCoverField.fiveRowCenter(rank)
                val slide = arrive(time, rank) * 24 * dp
                canvas.drawText(song, x + slide, y - 2 * dp, name.faded(time, rank))
                canvas.drawText(artist, x + slide, y + 18 * dp, detail.faded(time, rank))
            }
            record?.draw?.invoke(canvas, height - 34 * dp - record.height, time)
        }
    }

    private fun genres(): Block? {
        val top = stats.tasteProfile.topGenres.take(4).ifEmpty { return null }
        val label = paint(15f, semibold)
        val percent = paint(14f, semibold, MUTED, Paint.Align.RIGHT)
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        val row = 28 * dp
        val barLeft = width * 0.52f
        val barRight = width - margin - 48 * dp
        val names = top.map { fit(it.scene.label, label, barLeft - margin - 10 * dp) }
        return Block(row * top.size) { canvas, y0, time ->
            top.forEachIndexed { i, genre ->
                val y = y0 + row * (i + 0.5f)
                val h = 4.5f * dp
                val grown = (1f - arrive(time, i)) * genre.percentage / top[0].percentage.coerceAtLeast(1)
                canvas.drawText(names[i], margin, y + 5 * dp, label)
                bar.color = 0x29FFFFFF
                canvas.drawRoundRect(barLeft, y - h, barRight, y + h, h, h, bar)
                bar.color = CORAL
                if (grown > 0.02f) canvas.drawRoundRect(barLeft, y - h, barLeft + (barRight - barLeft) * grown, y + h, h, h, bar)
                canvas.drawText("${genre.percentage}%", width - margin, y + 5 * dp, percent)
            }
        }
    }

    private fun figures(): Block {
        val value = paint(21f, bold, align = Paint.Align.CENTER)
        val label = paint(13f, medium, MUTED, Paint.Align.CENTER)
        val column = contentWidth / 3
        val items = texts.figures.map { (number, name) -> fit(number, value, column - 8 * dp) to name }
        return Block(60 * dp) { canvas, top, time ->
            items.forEachIndexed { i, (number, name) ->
                val x = margin + column * (i + 0.5f)
                val y = top + arrive(time, i) * 18 * dp
                canvas.drawText(number, x, y + 28 * dp, value.faded(time, i))
                canvas.drawText(name, x, y + 48 * dp, label.faded(time, i))
            }
        }
    }

    companion object {
        val SECONDS: Float = WrappedBeat.entries.sumOf { it.videoSeconds.toDouble() }.toFloat()

        private const val GAP = 10

        // Aplikasi story menaruh nama di atas dan kolom balasan di bawah.
        private const val TOP = 72
        private const val BOTTOM = 64
        private const val INK = 0xFFF6F4EF.toInt()
        private const val MUTED = 0xFFCBC6C3.toInt()
        private const val CORAL = 0xFFFF5A3C.toInt()

        private fun font(context: Context, id: Int): Typeface = ResourcesCompat.getFont(context, id) ?: Typeface.DEFAULT_BOLD
    }
}
