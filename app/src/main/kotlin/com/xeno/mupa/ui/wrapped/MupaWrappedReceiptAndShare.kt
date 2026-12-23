package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.UltraDynamicExtractor
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class WrappedReceiptTheme(
    val label: String,
    val paperColor: Color,
    val inkColor: Color,
    val mutedColor: Color,
    val paperArgb: Int,
    val inkArgb: Int,
    val mutedArgb: Int,
    val canvasArgb: Int,
    val dotArgb: Int,
) {
    THERMAL(
        label = "Thermal",
        paperColor = Color(0xFFEEECE6),
        inkColor = Color(0xFF17171B),
        mutedColor = Color(0xFF62605A),
        paperArgb = 0xFFEEECE6.toInt(),
        inkArgb = 0xFF17171B.toInt(),
        mutedArgb = 0xFF62605A.toInt(),
        canvasArgb = 0xFF0A0A0C.toInt(),
        dotArgb = 0xFF1A1A20.toInt(),
    ),
    OBSIDIAN(
        label = "Obsidian",
        paperColor = Color(0xFF121216),
        inkColor = Color(0xFFF6F2EA),
        mutedColor = Color(0xFFA1A1AA),
        paperArgb = 0xFF121216.toInt(),
        inkArgb = 0xFFF6F2EA.toInt(),
        mutedArgb = 0xFFA1A1AA.toInt(),
        canvasArgb = 0xFF050507.toInt(),
        dotArgb = 0xFF22222A.toInt(),
    ),
    EDITORIAL(
        label = "Krem",
        paperColor = Color(0xFFF6EFE4),
        inkColor = Color(0xFF261E18),
        mutedColor = Color(0xFF7C6D5E),
        paperArgb = 0xFFF6EFE4.toInt(),
        inkArgb = 0xFF261E18.toInt(),
        mutedArgb = 0xFF7C6D5E.toInt(),
        canvasArgb = 0xFF16110E.toInt(),
        dotArgb = 0xFF2A211B.toInt(),
    ),
}

@Composable
internal fun BeatThermalReceiptEditorial(
    stats: ListeningStatsSnapshot,
    displayName: String,
    yearLabel: String,
    theme: WrappedReceiptTheme,
    onSelectTheme: (WrappedReceiptTheme) -> Unit,
    enterProgress: () -> Float,
    isSharing: Boolean,
    onPlayTop5: (() -> Unit)?,
    onShareReceipt: () -> Unit,
) {
    val peakHourText = String.format("%02d:00", stats.peakHour)
    val receiptMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = theme.inkColor,
        fontFeatureSettings = TABULAR_NUMS_FEATURE,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Pemilih 3 Tema Struk Editorial (Thermal / Obsidian / Krem)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WrappedReceiptTheme.entries.forEach { option ->
                val selected = option == theme
                Box(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(if (selected) EditorialCream else Color.White.copy(alpha = 0.08f))
                        .border(
                            1.dp,
                            if (selected) EditorialCream else Color.White.copy(alpha = 0.14f),
                            MupaRadii.Pill,
                        )
                        .clickable { onSelectTheme(option) }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = option.label,
                        style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = if (selected) ObsidianCanvas else EditorialCream.copy(alpha = 0.82f),
                    )
                }
            }
        }

        // Efek thermal printer: kertas dicetak turun secara halus + meluncur ke tempatnya
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val reveal = easeOutCubic(enterProgress())
                    clipRect(top = 0f, bottom = size.height * reveal.coerceIn(0.02f, 1f)) {
                        this@drawWithContent.drawContent()
                    }
                }
                .graphicsLayer {
                    val e = easeOutCubic(enterProgress())
                    translationY = (1f - e) * 44.dp.toPx()
                }
                .clip(ZigzagReceiptShape)
                .background(theme.paperColor)
                .padding(horizontal = 20.dp, vertical = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "MUPA AUDIO RECEIPT",
                    style = receiptMono.copy(fontSize = 16.sp, fontWeight = FontWeight.Black, letterSpacing = 1.4.sp),
                )
                Text(
                    text = "ORDER #$yearLabel-${stats.totalPlays.toString().padStart(4, '0')} · ${displayName.ifBlank { "GUEST" }.uppercase().take(18)}",
                    style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor),
                )
            }

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("QTY  ITEM", style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Bold))
                Text("PLAYS", style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor, fontWeight = FontWeight.Bold))
            }

            if (stats.topTracks.isEmpty()) {
                Text("01   BELUM ADA DATA LAGU", style = receiptMono)
            } else {
                stats.topTracks.take(5).forEachIndexed { idx, t ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "0${idx + 1}   ${t.track.title.uppercase()}",
                                style = receiptMono.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "     ${t.track.artistName}",
                                style = receiptMono.copy(fontSize = 11.sp, color = theme.mutedColor),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${t.playCount}x",
                            style = receiptMono.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            ReceiptKeyValRow("TOTAL TIME", "${stats.totalMinutes} MIN", receiptMono)
            ReceiptKeyValRow("TOP ARTIST", (stats.topArtists.firstOrNull()?.artistName ?: "-").uppercase().take(18), receiptMono)
            ReceiptKeyValRow(
                "TOP SCENE",
                (stats.tasteProfile.topGenres.firstOrNull()?.let { "${it.scene.tag} ${it.percentage}%" } ?: "#MUPA").uppercase(),
                receiptMono,
            )
            ReceiptKeyValRow("PEAK TIME", "${stats.favoriteWeekdayLabel.uppercase()} $peakHourText", receiptMono)
            ReceiptKeyValRow("STREAK", "${stats.longestStreakDays} DAYS", receiptMono)

            ReceiptDashedLine(color = theme.mutedColor.copy(alpha = 0.45f))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(horizontal = 12.dp),
            ) {
                var seed = (stats.totalPlays * 7919 + stats.totalMinutes * 104729 + 0x4D555041)
                var x = 0f
                while (x < size.width) {
                    seed = seed * 1664525 + 1013904223
                    val barW = ((seed ushr 24) % 4 + 1) * 2.2f
                    val gapW = ((seed ushr 16) % 3 + 1) * 2.0f
                    if (x + barW <= size.width) {
                        drawRect(color = theme.inkColor, topLeft = Offset(x, 0f), size = Size(barW, size.height))
                    }
                    x += barW + gapW
                }
            }

            Text(
                text = "THANK YOU FOR LISTENING · MUPA BY KOVA",
                style = receiptMono.copy(fontSize = 10.sp, color = theme.mutedColor, letterSpacing = 1.sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MupaRadii.Pill)
                .background(EditorialCream)
                .clickable(enabled = !isSharing, onClick = onShareReceipt)
                .padding(horizontal = 20.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, tint = ObsidianCanvas, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isSharing) "Menyiapkan Struk PNG..." else "Bagikan Struk ${theme.label} (PNG)",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = ObsidianCanvas,
            )
        }

        if (onPlayTop5 != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Pill)
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), MupaRadii.Pill)
                    .clickable(onClick = onPlayTop5)
                    .padding(horizontal = 20.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = EditorialCream, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Putar Top 5 Saya",
                    style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                    color = EditorialCream,
                )
            }
        }
    }
}

@Composable
private fun ReceiptDashedLine(color: Color = PaperMuted.copy(alpha = 0.45f)) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp),
    ) {
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = color,
                start = Offset(x, 0f),
                end = Offset((x + 8f).coerceAtMost(size.width), 0f),
                strokeWidth = 2f,
            )
            x += 14f
        }
    }
}

@Composable
private fun ReceiptKeyValRow(key: String, value: String, style: TextStyle) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = key, style = style.copy(color = PaperMuted))
        Text(text = value, style = style.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
fun MupaWrappedBannerCard(
    stats: ListeningStatsSnapshot,
    onOpenWrapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val year = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val shape = MupaRadii.Card

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF131317))
            .mupaDotMatrix(dotColor = Color(0xFF22222A), spacing = 14.dp, radius = 1.dp)
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onOpenWrapped)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "KILAS BALIK · $year",
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                ),
                color = MupaPalette.LogoCoral,
            )
            Text(
                text = "Struk & Rekap Musikmu",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = EditorialCream,
            )
            Text(
                text = if (stats.totalPlays > 0) {
                    "${stats.totalMinutes} menit · ${stats.topArtists.firstOrNull()?.artistName ?: "${stats.totalPlays} putar"}"
                } else {
                    "Riwayat lokal, top lagu, ritme jam & struk audio"
                },
                style = MaterialTheme.typography.bodySmall,
                color = EditorialMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MupaPalette.LogoCoral),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowForward,
                contentDescription = "Buka Kilas Balik",
                tint = MupaPalette.LogoCharcoal,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

internal suspend fun shareThermalReceiptPng(
    context: Context,
    stats: ListeningStatsSnapshot,
    displayName: String,
    yearLabel: String,
    theme: WrappedReceiptTheme = WrappedReceiptTheme.THERMAL,
): Boolean = runCatching {
    val file = withContext(Dispatchers.Default) {
        val w = 1080
        val h = 1720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)

        canvas.drawColor(theme.canvasArgb)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.dotArgb }
        var gx = 24f
        while (gx < w) {
            var gy = 24f
            while (gy < h) {
                canvas.drawCircle(gx, gy, 2.2f, dotPaint)
                gy += 36f
            }
            gx += 36f
        }

        val left = 100f
        val right = w - 100f
        val top = 110f
        val bottom = h - 110f
        val teeth = 20
        val step = (right - left) / teeth
        val toothH = 22f
        val paperPath = AndroidPath().apply {
            moveTo(left, top + toothH)
            for (i in 0 until teeth) {
                lineTo(left + i * step + step / 2f, top)
                lineTo(left + (i + 1) * step, top + toothH)
            }
            lineTo(right, bottom - toothH)
            for (i in teeth downTo 1) {
                lineTo(left + i * step - step / 2f, bottom)
                lineTo(left + (i - 1) * step, bottom - toothH)
            }
            close()
        }
        val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.paperArgb }
        canvas.drawPath(paperPath, paperPaint)

        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val monoReg = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 44f
            typeface = monoBold
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedArgb
            textSize = 27f
            typeface = monoReg
            textAlign = Paint.Align.CENTER
        }
        val rowBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 31f
            typeface = monoBold
        }
        val rowMuted = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedArgb
            textSize = 26f
            typeface = monoReg
        }
        val rowRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.inkArgb
            textSize = 31f
            typeface = monoBold
            textAlign = Paint.Align.RIGHT
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (theme.mutedArgb and 0x00FFFFFF) or 0x88000000.toInt()
            strokeWidth = 3f
        }

        val cx = w / 2f
        val xL = left + 64f
        val xR = right - 64f

        fun drawDash(y: Float) {
            var dx = xL
            while (dx < xR) {
                canvas.drawLine(dx, y, (dx + 16f).coerceAtMost(xR), y, dashPaint)
                dx += 26f
            }
        }

        canvas.drawText("MUPA AUDIO RECEIPT", cx, top + 118f, headerPaint)
        canvas.drawText(
            "ORDER #$yearLabel-${stats.totalPlays.toString().padStart(4, '0')} · ${displayName.ifBlank { "GUEST" }.uppercase().take(18)}",
            cx,
            top + 166f,
            subPaint,
        )
        drawDash(top + 210f)

        var y = top + 276f
        if (stats.topTracks.isEmpty()) {
            canvas.drawText("01  BELUM ADA DATA LAGU", xL, y, rowBold)
        } else {
            stats.topTracks.take(5).forEachIndexed { idx, t ->
                canvas.drawText("0${idx + 1}  ${t.track.title.uppercase().take(22)}", xL, y, rowBold)
                canvas.drawText("${t.playCount}x", xR, y, rowRight)
                canvas.drawText("    ${t.track.artistName.take(28)}", xL, y + 36f, rowMuted)
                y += 108f
            }
        }

        val summaryTop = (y + 36f).coerceAtLeast(top + 860f)
        drawDash(summaryTop)
        val peakHourText = String.format("%02d:00", stats.peakHour)
        val rows = listOf(
            "TOTAL TIME" to "${stats.totalMinutes} MIN",
            "TOTAL PLAYS" to "${stats.totalPlays}x",
            "TOP ARTIST" to (stats.topArtists.firstOrNull()?.artistName ?: "-").uppercase().take(18),
            "TOP SCENE" to (stats.tasteProfile.topGenres.firstOrNull()?.let { "${it.scene.tag} ${it.percentage}%" } ?: "#MUPA").uppercase(),
            "PEAK TIME" to "${stats.favoriteWeekdayLabel.uppercase()} $peakHourText",
            "STREAK" to "${stats.longestStreakDays} DAYS",
        )
        var sy = summaryTop + 56f
        rows.forEach { (k, v) ->
            canvas.drawText(k, xL, sy, rowMuted)
            canvas.drawText(v, xR, sy, rowRight)
            sy += 52f
        }

        drawDash(sy + 14f)

        val barTop = sy + 54f
        val barH = 104f
        val barPaint = Paint().apply { color = theme.inkArgb }
        var seed = (stats.totalPlays * 7919 + stats.totalMinutes * 104729 + 0x4D555041)
        var bx = xL + 16f
        while (bx < xR - 16f) {
            seed = seed * 1664525 + 1013904223
            val bw = ((seed ushr 24) % 4 + 1) * 5.2f
            val gw = ((seed ushr 16) % 3 + 1) * 4.5f
            if (bx + bw <= xR - 16f) {
                canvas.drawRect(bx, barTop, bx + bw, barTop + barH, barPaint)
            }
            bx += bw + gw
        }

        canvas.drawText("THANK YOU FOR LISTENING · MUPA BY KOVA", cx, bottom - 68f, subPaint)

        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        val out = File(dir, "mupa_receipt_$yearLabel.png")
        FileOutputStream(out).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bmp.recycle()
        out
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Struk Musik Mupa by KOVA $yearLabel — ${stats.totalMinutes} menit mendengarkan!")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Bagikan Struk Musik Mupa").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
