package com.xeno.mupa.ui.player

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaLiquidSlidingPillBar
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class LyricsCardTheme(
    val label: String,
    val bgTopArgb: Long,
    val bgBottomArgb: Long,
    val textArgb: Long,
    val subTextArgb: Long,
    val accentArgb: Long,
) {
    AURA_VINYL(
        label = "Aura Vinyl",
        bgTopArgb = 0xFF3E1F2A,
        bgBottomArgb = 0xFF121017,
        textArgb = 0xFFFDFBF7,
        subTextArgb = 0xFFC7BDC3,
        accentArgb = 0xFFF59E0B,
    ),
    MIDNIGHT_GLASS(
        label = "Midnight",
        bgTopArgb = 0xFF1B2336,
        bgBottomArgb = 0xFF0A0D14,
        textArgb = 0xFFF4F6FA,
        subTextArgb = 0xFF9FB0C9,
        accentArgb = 0xFF60A5FA,
    ),
    MINIMAL_CREAM(
        label = "Editorial",
        bgTopArgb = 0xFFF4EFE6,
        bgBottomArgb = 0xFFE6DEC9,
        textArgb = 0xFF181615,
        subTextArgb = 0xFF5D564E,
        accentArgb = 0xFFB45309,
    ),
    SPOTIFY_DARK(
        label = "Noir",
        bgTopArgb = 0xFF1F2A22,
        bgBottomArgb = 0xFF0D110F,
        textArgb = 0xFFFFFFFF,
        subTextArgb = 0xFFA7B8AD,
        accentArgb = 0xFF34D399,
    ),
}

object MupaLyricsCardHelper {
    const val MAX_SELECTED_LINES = 5

    fun toggleLineSelection(current: Set<Int>, index: Int): Set<Int> {
        if (index in current) {
            return if (current.size <= 1) current else current - index
        }
        if (current.size >= MAX_SELECTED_LINES) {
            val minExisting = current.minOrNull() ?: return current
            return (current - minExisting) + index
        }
        return current + index
    }

    fun buildSelectedSnippet(
        lines: List<LyricsLine>,
        selectedIndices: Set<Int>,
        extras: List<String?> = emptyList(),
    ): List<Pair<String, String?>> {
        return selectedIndices
            .filter { it in lines.indices }
            .sorted()
            .take(MAX_SELECTED_LINES)
            .mapNotNull { idx ->
                val main = lines[idx].text.trim()
                if (main.isBlank()) null
                else main to extras.getOrNull(idx)?.trim()?.takeIf { it.isNotBlank() }
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaLyricsCardSheet(
    track: Track,
    lines: List<LyricsLine>,
    initialSelectedIndex: Int,
    translatedLines: List<String> = emptyList(),
    romanizedLines: List<String?> = emptyList(),
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nonBlankIndices = remember(lines) { lines.indices.filter { lines[it].text.isNotBlank() } }
    val safeInitial = remember(initialSelectedIndex, nonBlankIndices) {
        if (initialSelectedIndex in nonBlankIndices) initialSelectedIndex
        else nonBlankIndices.firstOrNull() ?: 0
    }
    var selectedIndices by remember(safeInitial) {
        mutableStateOf(setOf(safeInitial))
    }
    val haptics = LocalMupaHaptics.current
    var activeTheme by remember { mutableStateOf(LyricsCardTheme.AURA_VINYL) }
    var includeTranslation by remember { mutableStateOf(translatedLines.any { it.isNotBlank() }) }
    var includeRomaji by remember { mutableStateOf(romanizedLines.any { !it.isNullOrBlank() } && !includeTranslation) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isExporting by remember { mutableStateOf(false) }

    val extras = remember(includeTranslation, includeRomaji, translatedLines, romanizedLines) {
        when {
            includeTranslation && translatedLines.isNotEmpty() -> translatedLines
            includeRomaji && romanizedLines.isNotEmpty() -> romanizedLines
            else -> emptyList()
        }
    }
    val previewSnippet = remember(lines, selectedIndices, extras) {
        MupaLyricsCardHelper.buildSelectedSnippet(lines, selectedIndices, extras)
    }

    // Warna kartu berganti tema sambil melebur, bukan melompat.
    val cardTop by animateColorAsState(Color(activeTheme.bgTopArgb), MupaMotion.standardTween(320), label = "cardTop")
    val cardBottom by animateColorAsState(Color(activeTheme.bgBottomArgb), MupaMotion.standardTween(320), label = "cardBottom")
    val cardText by animateColorAsState(Color(activeTheme.textArgb), MupaMotion.standardTween(320), label = "cardText")
    val cardSubText by animateColorAsState(Color(activeTheme.subTextArgb), MupaMotion.standardTween(320), label = "cardSubText")
    val cardAccent by animateColorAsState(Color(activeTheme.accentArgb), MupaMotion.standardTween(320), label = "cardAccent")

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141418),
        contentColor = Color.White,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mupaTr(id = "Kartu Lirik Mupa", en = "Mupa Lyric Card", zh = "Mupa 歌词卡片"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = mupaTr(
                            id = "Pilih ${selectedIndices.size}/${MupaLyricsCardHelper.MAX_SELECTED_LINES} baris lirik untuk dibagikan",
                            en = "Pick ${selectedIndices.size}/${MupaLyricsCardHelper.MAX_SELECTED_LINES} lyric lines to share",
                            zh = "选择 ${selectedIndices.size}/${MupaLyricsCardHelper.MAX_SELECTED_LINES} 行歌词以分享",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
                        tint = Color.White,
                    )
                }
            }

            // Pratinjau Kartu Lirik Live
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.ArtworkLarge)
                    .background(
                        Brush.verticalGradient(
                            listOf(cardTop, cardBottom),
                        ),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), MupaRadii.ArtworkLarge)
                    .padding(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MupaArtworkBox(
                            artworkUrl = track.artworkUrl,
                            contentDescription = track.title,
                            size = 44.dp,
                            shape = RoundedCornerShape(10.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cardText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artistName,
                                style = MaterialTheme.typography.bodySmall,
                                color = cardSubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = previewSnippet,
                        transitionSpec = {
                            fadeIn(MupaMotion.standardTween(260, delayMillis = 60)) togetherWith fadeOut(MupaMotion.standardTween(140)) using
                                SizeTransform(clip = false) { _, _ -> MupaMotion.emphasizedTween(300) }
                        },
                        label = "cardSnippet",
                    ) { snippet ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            snippet.forEach { (main, sub) ->
                                Text(
                                    text = main,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = cardText,
                                )
                                if (!sub.isNullOrBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cardSubText,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Mupa · KOVA",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = cardAccent,
                        )
                        track.albumTitle?.takeIf { it.isNotBlank() }?.let { alb ->
                            Text(
                                text = alb,
                                style = MaterialTheme.typography.labelSmall,
                                color = cardSubText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Pemilih Tema & Opsi Terjemahan/Romaji. Lembar ini selalu gelap, jadi warna chip mengikuti kartunya.
            MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(primary = cardAccent, onSurface = Color.White)) {
                MupaLiquidSlidingPillBar(
                    items = LyricsCardTheme.entries,
                    selectedItem = activeTheme,
                    labelOf = { it.label },
                    onSelect = {
                        haptics.tick()
                        activeTheme = it
                    },
                    revealSelection = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                val hasTranslation = translatedLines.any { it.isNotBlank() }
                val hasRomaji = romanizedLines.any { !it.isNullOrBlank() }
                AnimatedVisibility(visible = hasTranslation || hasRomaji) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasTranslation) {
                            MupaAppleTonalPill(
                                label = mupaTr(id = "Terjemahan ID", en = "ID Translation", zh = "印尼语翻译"),
                                selected = includeTranslation,
                                onClick = {
                                    haptics.tick()
                                    includeTranslation = !includeTranslation
                                    if (includeTranslation) includeRomaji = false
                                },
                            )
                        }
                        if (hasRomaji) {
                            MupaAppleTonalPill(
                                label = mupaTr(id = "Romaji", en = "Romaji", zh = "罗马音"),
                                selected = includeRomaji,
                                onClick = {
                                    haptics.tick()
                                    includeRomaji = !includeRomaji
                                    if (includeRomaji) includeTranslation = false
                                },
                            )
                        }
                    }
                }
            }

            // Daftar Baris Lirik untuk dipilih
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 170.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(lines, key = { idx, _ -> "card_ln_$idx" }) { idx, line ->
                    if (line.text.isNotBlank()) {
                        val isSelected = idx in selectedIndices
                        val picked by animateFloatAsState(
                            if (isSelected) 1f else 0f,
                            spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                            label = "linePicked",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .drawBehind {
                                    drawRect(lerp(Color.White.copy(alpha = 0.05f), cardAccent.copy(alpha = 0.22f), picked.coerceIn(0f, 1f)))
                                }
                                .semantics { selected = isSelected }
                                .clickable(role = Role.Checkbox) {
                                    haptics.tick()
                                    selectedIndices = MupaLyricsCardHelper.toggleLineSelection(selectedIndices, idx)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .drawBehind {
                                        drawCircle(Color.White.copy(alpha = 0.14f))
                                        drawCircle(cardAccent, radius = size.minDimension / 2 * picked.coerceAtLeast(0f))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(14.dp).graphicsLayer {
                                        alpha = picked.coerceIn(0f, 1f)
                                        scaleX = picked.coerceAtLeast(0f)
                                        scaleY = scaleX
                                    },
                                )
                            }
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color(0xFF34D399),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !isExporting && previewSnippet.isNotEmpty(),
                    onClick = {
                        isExporting = true
                        statusMessage = null
                        scope.launch {
                            val ok = saveLyricsCardToGallery(context, track, previewSnippet, activeTheme)
                            isExporting = false
                            statusMessage = if (ok) {
                                mupaText(
                                    id = "Kartu lirik tersimpan ke Galeri!",
                                    en = "Lyric card saved to Gallery!",
                                    zh = "歌词卡片已保存到相册！",
                                )
                            } else {
                                mupaText(
                                    id = "Gagal menyimpan gambar.",
                                    en = "Failed to save image.",
                                    zh = "保存图片失败。",
                                )
                            }
                        }
                    },
                    shape = MupaRadii.Pill,
                    modifier = Modifier.weight(1f).height(46.dp),
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(mupaTr(id = "Simpan", en = "Save", zh = "保存"), maxLines = 1)
                }

                Button(
                    enabled = !isExporting && previewSnippet.isNotEmpty(),
                    onClick = {
                        isExporting = true
                        statusMessage = null
                        scope.launch {
                            shareLyricsCardPng(context, track, previewSnippet, activeTheme)
                            isExporting = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(activeTheme.accentArgb),
                        contentColor = Color.Black,
                    ),
                    shape = MupaRadii.Pill,
                    modifier = Modifier.weight(1.3f).height(46.dp),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isExporting) {
                            mupaTr(id = "Membuat…", en = "Creating…", zh = "生成中…")
                        } else {
                            mupaTr(id = "Bagikan Kartu", en = "Share Card", zh = "分享卡片")
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private suspend fun renderLyricsCardBitmap(
    context: Context,
    track: Track,
    snippet: List<Pair<String, String?>>,
    theme: LyricsCardTheme,
): Bitmap = withContext(Dispatchers.IO) {
    val width = 1080
    val height = 1350
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    // Latar gradien premium
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(theme.bgTopArgb.toInt(), theme.bgBottomArgb.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    // Bingkai halus
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = 0x26FFFFFF
    }
    canvas.drawRoundRect(RectF(42f, 42f, width - 42f, height - 42f), 54f, 54f, borderPaint)

    // Cover Album (Coil offline-safe)
    val coverBmp = track.artworkUrl?.takeIf { it.isNotBlank() }?.let { url ->
        runSuspendCatching {
            val loader = SingletonImageLoader.get(context)
            val req = ImageRequest.Builder(context).data(url).allowHardware(false).size(240).build()
            (loader.execute(req) as? SuccessResult)?.image?.toBitmap()
        }.getOrNull()
    }
    val artRect = RectF(96f, 108f, 256f, 268f)
    if (coverBmp != null) {
        val path = android.graphics.Path().apply {
            addRoundRect(artRect, 28f, 28f, android.graphics.Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawBitmap(coverBmp, null, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()
    } else {
        val placeholderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
        canvas.drawRoundRect(artRect, 28f, 28f, placeholderPaint)
    }

    // Judul & Artis
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.textArgb.toInt()
        textSize = 42f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.subTextArgb.toInt()
        textSize = 32f
    }
    val metaWidth = width - 292 - 96
    drawStaticText(canvas, track.title, titlePaint, 292f, 134f, metaWidth, 1)
    drawStaticText(canvas, track.artistName, artistPaint, 292f, 198f, metaWidth, 1)

    // Garis Lirik + Terjemahan/Romaji
    val mainPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.textArgb.toInt()
        textSize = when {
            snippet.size <= 2 -> 60f
            snippet.size <= 3 -> 52f
            else -> 44f
        }
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.subTextArgb.toInt()
        textSize = 34f
    }
    val textWidth = width - 192
    var cursorY = 360f
    snippet.forEach { (main, sub) ->
        if (cursorY > height - 220f) return@forEach
        cursorY += drawStaticText(canvas, main, mainPaint, 96f, cursorY, textWidth, 4) + 14f
        if (!sub.isNullOrBlank() && cursorY < height - 180f) {
            cursorY += drawStaticText(canvas, sub, subPaint, 96f, cursorY, textWidth, 3) + 22f
        } else {
            cursorY += 16f
        }
    }

    // Watermark Mupa · KOVA
    val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.accentArgb.toInt()
        textSize = 30f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    canvas.drawText("Mupa · KOVA", 96f, height - 102f, brandPaint)
    track.albumTitle?.takeIf { it.isNotBlank() }?.let { alb ->
        val albPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.subTextArgb.toInt()
            textSize = 26f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(alb.take(36), width - 96f, height - 102f, albPaint)
    }
    bmp
}

private fun drawStaticText(
    canvas: Canvas,
    text: String,
    paint: TextPaint,
    x: Float,
    y: Float,
    widthPx: Int,
    maxLines: Int,
): Float {
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx.coerceAtLeast(100))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, 1.15f)
        .setMaxLines(maxLines)
        .build()
    canvas.save()
    canvas.translate(x, y)
    layout.draw(canvas)
    canvas.restore()
    return layout.height.toFloat()
}

private suspend fun shareLyricsCardPng(
    context: Context,
    track: Track,
    snippet: List<Pair<String, String?>>,
    theme: LyricsCardTheme,
) {
    val bmp = renderLyricsCardBitmap(context, track, snippet, theme)
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "lyric_cards").apply { mkdirs() }
        val file = File(dir, "mupa_lyrics_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
        }
        bmp.recycle()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "\"${track.title}\" — ${track.artistName} · via Mupa")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(
            intent,
            mupaText(id = "Bagikan Kartu Lirik", en = "Share Lyric Card", zh = "分享歌词卡片"),
        ),
    )
}

private suspend fun saveLyricsCardToGallery(
    context: Context,
    track: Track,
    snippet: List<Pair<String, String?>>,
    theme: LyricsCardTheme,
): Boolean = withContext(Dispatchers.IO) {
    runSuspendCatching {
        val bmp = renderLyricsCardBitmap(context, track, snippet, theme)
        val fileName = "Mupa_Lyrics_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mupa")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore null")
        resolver.openOutputStream(itemUri)?.use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
        }
        bmp.recycle()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
        }
        true
    }.getOrDefault(false)
}
