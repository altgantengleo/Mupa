package com.xeno.mupa.ui.wrapped

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.xeno.mupa.core.designsystem.R
import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.util.Locale

internal fun posterFont(context: Context, bold: Boolean): Typeface =
    ResourcesCompat.getFont(context, if (bold) R.font.plus_jakarta_sans_bold else R.font.plus_jakarta_sans_medium)
        ?: Typeface.DEFAULT

/** Membuka daftar aplikasi; WhatsApp dan Instagram menawarkan status/story dari sana. */
internal fun shareStoryFile(context: Context, file: File, mime: String): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(send, mupaText("Bagikan ke story", "Share to story", "分享到动态")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}.isSuccess

/** Menyalin video ke galeri (Movies/Mupa). Sebelum Android 10 perlu izin penyimpanan, jadi di sana hanya bisa dibagikan. */
internal suspend fun saveVideoToGallery(context: Context, file: File): Uri? = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < 29) return@withContext null
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "${file.nameWithoutExtension}_${System.currentTimeMillis() / 1000}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Mupa")
        put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    var uri: Uri? = null
    try {
        val item = resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values) ?: return@withContext null
        uri = item
        resolver.openOutputStream(item)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        resolver.update(item, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        item
    } catch (e: Exception) {
        uri?.let { quietly { resolver.delete(it, null, null) } }
        if (e is CancellationException) throw e
        null
    }
}

internal suspend fun sharePoster(context: Context, name: String, draw: () -> Bitmap): Boolean = try {
    val file = withContext(Dispatchers.Default) {
        val bitmap = draw()
        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        File(dir, name).also { target ->
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bitmap.recycle()
        }
    }
    shareStoryFile(context, file, "image/png")
} catch (ce: CancellationException) {
    throw ce
} catch (_: Exception) {
    false
}

internal suspend fun shareWrappedPoster(context: Context, stats: ListeningStatsSnapshot, field: MemoryCoverField, year: Int): Boolean {
    val covers = field.covers.copyOf()
    return sharePoster(context, "mupa_kilas_balik_$year.png") { drawWrappedPoster(context, stats, covers, year) }
}

/** Hati dari sampul, digambar oleh mesin yang sama dengan layarnya. */
internal fun drawWrappedPoster(context: Context, stats: ListeningStatsSnapshot, covers: Array<MemoryCover?>, year: Int): Bitmap {
    val width = 1080
    val height = 1920
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    MemoryCoverField(density = 2.75f, animate = false).apply {
        covers.copyInto(this.covers)
        resize(width.toFloat(), height.toFloat())
        go(CoverScene.HEART, 0f)
        update(0f)
        draw(canvas)
    }
    val locale = Locale.forLanguageTag(MupaAppLanguageState.current.bcp47Tag)
    val n = NumberFormat.getIntegerInstance(locale)
    val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF6F4EF.toInt()
        typeface = posterFont(context, bold = true)
        textAlign = Paint.Align.CENTER
    }
    val muted = TextPaint(ink).apply {
        color = 0xFFCBC6C3.toInt()
        typeface = posterFont(context, bold = false)
        textSize = 34f
    }
    val middle = width / 2f
    fun line(value: String, y: Float, size: Float, limit: Float = width - 140f, x: Float = middle) {
        ink.textSize = size
        canvas.drawText(TextUtils.ellipsize(value, ink, limit, TextUtils.TruncateAt.END).toString(), x, y, ink)
    }
    line(year.toString(), 1_330f, 150f)
    val top = stats.topTracks.firstOrNull()?.track
    if (top != null) {
        canvas.drawText(mupaText("Lagu nomor satuku", "My number one song", "我的第一名"), middle, 1_410f, muted)
        line("${top.title}, ${top.artistName}", 1_475f, 48f)
    }
    val column = (width - 120f) / 3
    listOf(
        n.format(stats.totalMinutes) to mupaText("menit", "minutes", "分钟"),
        n.format(stats.totalPlays) to mupaText("putaran", "plays", "次播放"),
        (stats.topArtists.firstOrNull()?.artistName ?: "-") to mupaText("artis teratas", "top artist", "最爱歌手"),
    ).forEachIndexed { i, (value, label) ->
        val x = 60f + column * (i + 0.5f)
        line(value, 1_640f, 56f, column - 20f, x)
        canvas.drawText(label, x, 1_692f, muted)
    }
    canvas.drawText(mupaText("Kilas balik dari Mupa", "Replay by Mupa", "来自 Mupa 的回顾"), middle, 1_830f, muted)
    return bitmap
}
