package com.xeno.mupa.ui.wrapped

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/**
 * Mupa v4.6.0 — Kartu Identitas Musik (*Music Passport*) di halaman Akun:
 * Menampilkan Persona Pendengar, Jam Puncak, Total Jam/Menit, Top Artis #1,
 * sparkbar ritme 7 hari terakhir, serta ekspor PNG Paspor Musik secara instan.
 */
@Composable
fun MupaMusicPassportCard(
    displayName: String,
    accentStart: Color,
    accentEnd: Color,
    stats: ListeningStatsSnapshot,
    onOpenWrapped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isExporting by remember { mutableStateOf(false) }

    val persona = remember(stats) { resolveListenerPersona(stats) }
    val topArtist = stats.topArtists.firstOrNull()?.artistName ?: "Belum tercatat"
    val topScene = stats.tasteProfile.topGenres.firstOrNull()?.scene?.tag ?: "#MUPA"
    val peakHourText = remember(stats.peakHour) { String.format("%02d:00", stats.peakHour) }
    val timeSummary = remember(stats.totalMinutes) {
        if (stats.totalMinutes >= 60) {
            "${stats.totalMinutes / 60}j ${stats.totalMinutes % 60}m"
        } else {
            "${stats.totalMinutes} mnt"
        }
    }
    val cardShape = RoundedCornerShape(22.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentStart.copy(alpha = 0.22f),
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        accentEnd.copy(alpha = 0.14f),
                    ),
                ),
            )
            .border(1.dp, accentStart.copy(alpha = 0.34f), cardShape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "MUPA MUSIC PASSPORT",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accentStart,
                )
                Text(
                    text = persona.first,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = persona.second,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(accentStart.copy(alpha = 0.18f))
                    .border(1.dp, accentStart.copy(alpha = 0.42f), MupaRadii.Pill)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = topScene,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MupaPalette.LogoCream,
                )
            }
        }

        // Baris 3 metrik kunci (tabular numbers)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PassportMetricChip(label = "Total Dengar", value = timeSummary, modifier = Modifier.weight(1f))
            PassportMetricChip(label = "Jam Puncak", value = peakHourText, modifier = Modifier.weight(1f))
            PassportMetricChip(label = "Top Artis", value = topArtist, modifier = Modifier.weight(1.25f))
        }

        // Sparkbar ritme 7 hari terakhir
        val days = stats.dailyMinutesLast7Days
        if (days.isNotEmpty()) {
            val maxMin = days.maxOf { it.minutes }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Ritme 7 Hari Terakhir · ${stats.totalPlays} putar · Streak ${stats.longestStreakDays} hari",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                ) {
                    val count = days.size.coerceAtLeast(1)
                    val gap = 8.dp.toPx()
                    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)
                    days.forEachIndexed { idx, d ->
                        val frac = (d.minutes.toFloat() / maxMin.toFloat()).coerceIn(0.14f, 1f)
                        val barH = size.height * frac
                        val x = idx * (barW + gap)
                        drawRoundRect(
                            color = if (d.minutes >= maxMin) accentStart else accentStart.copy(alpha = 0.42f),
                            topLeft = Offset(x, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(6f, 6f),
                        )
                    }
                }
            }
        }

        // Tombol aksi: Buka Wrapped & Bagikan Paspor PNG
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Pill)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                    .clickable(onClick = onOpenWrapped)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accentStart, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Kilas Balik",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(MupaRadii.Pill)
                    .background(accentStart)
                    .clickable(enabled = !isExporting) {
                        isExporting = true
                        scope.launch {
                            val ok = shareMusicPassportPng(
                                context = context,
                                displayName = displayName,
                                persona = persona,
                                accentArgb = accentStart.toArgb(),
                                stats = stats,
                            )
                            isExporting = false
                            if (!ok) {
                                Toast.makeText(context, "Gagal menyiapkan Paspor PNG", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = Color(0xFF0A0A0C), modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isExporting) "Menyiapkan..." else "Bagikan Paspor",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFF0A0A0C),
                )
            }
        }
    }
}

@Composable
private fun PassportMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = TABULAR_NUMS_FEATURE,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun resolveListenerPersona(stats: ListeningStatsSnapshot): Pair<String, String> {
    if (stats.totalPlays == 0) {
        return "Penjelajah Baru" to "Putar beberapa lagu untuk membentuk DNA musikmu"
    }
    val topArtistPlays = stats.topArtists.firstOrNull()?.playCount ?: 0
    val loyaltyRatio = if (stats.totalPlays > 0) topArtistPlays.toFloat() / stats.totalPlays.toFloat() else 0f
    return when {
        stats.peakHour >= 22 || stats.peakHour <= 3 ->
            "Burung Hantu Malam" to "Paling sering larut dalam musik di jam malam"
        stats.peakHour in 5..10 ->
            "Pencinta Melodi Pagi" to "Memulai hari dengan irama pilihan sejak pagi"
        loyaltyRatio >= 0.35f ->
            "Loyalis Artis Sejati" to "Setia memutar katalog artis favoritmu berulang kali"
        stats.longestStreakDays >= 7 ->
            "Penjaga Ritme Harian" to "Konsisten mendengarkan musik ${stats.longestStreakDays} hari beruntun"
        else ->
            "Kurator Bebas" to "Eksplorasi lintas genre dengan selera dinamis"
    }
}

private suspend fun shareMusicPassportPng(
    context: Context,
    displayName: String,
    persona: Pair<String, String>,
    accentArgb: Int,
    stats: ListeningStatsSnapshot,
): Boolean = runCatching {
    val year = Calendar.getInstance().get(Calendar.YEAR)
    val file = withContext(Dispatchers.Default) {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        canvas.drawColor(0xFF0A0A0D.toInt())

        val cardRect = RectF(72f, 84f, w - 72f, h - 84f)
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF14141A.toInt() }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardBg)
        canvas.drawRoundRect(cardRect, 48f, 48f, cardStroke)

        val monoBold = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        val sansBold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val sansReg = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            textSize = 30f
            typeface = monoBold
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF6F2EA.toInt()
            textSize = 62f
            typeface = sansBold
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFA1A1AA.toInt()
            textSize = 32f
            typeface = sansReg
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF6F2EA.toInt()
            textSize = 40f
            typeface = sansBold
        }

        val xL = 136f
        canvas.drawText("MUPA MUSIC PASSPORT · $year", xL, 186f, accentPaint)
        canvas.drawText(displayName.ifBlank { "Pendengar Mupa" }.take(20), xL, 280f, titlePaint)
        canvas.drawText(persona.first.uppercase(), xL, 344f, accentPaint)
        canvas.drawText(persona.second.take(44), xL, 396f, subPaint)

        val peakHourText = String.format("%02d:00", stats.peakHour)
        val rows = listOf(
            "TOTAL WAKTU" to "${stats.totalMinutes} menit (${stats.totalPlays} putar)",
            "JAM PUNCAK" to "${stats.favoriteWeekdayLabel} · $peakHourText",
            "TOP ARTIS" to (stats.topArtists.firstOrNull()?.artistName ?: "-").take(26),
            "TOP LAGU" to (stats.topTracks.firstOrNull()?.track?.title ?: "-").take(26),
            "STREAK TERPANJANG" to "${stats.longestStreakDays} hari",
        )
        var y = 520f
        rows.forEach { (k, v) ->
            canvas.drawText(k, xL, y, subPaint)
            canvas.drawText(v, xL, y + 48f, valPaint)
            y += 124f
        }

        canvas.drawText("MUPA BY KOVA · AUDIO PASSPORT", xL, h - 140f, subPaint)

        val dir = File(context.cacheDir, "wrapped").apply { mkdirs() }
        val out = File(dir, "mupa_passport_$year.png")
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
        putExtra(Intent.EXTRA_TEXT, "Mupa Music Passport — ${persona.first} (${stats.totalMinutes} menit mendengarkan)")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Bagikan Music Passport Mupa").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
}.getOrDefault(false)
