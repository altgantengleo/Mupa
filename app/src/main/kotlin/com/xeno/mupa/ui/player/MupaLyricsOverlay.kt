package com.xeno.mupa.ui.player

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaHighRefreshWhile
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.data.lyrics.LyricsSyncQuality
import com.xeno.mupa.data.lyrics.MupaLyricsRomanizer
import com.xeno.mupa.data.lyrics.MupaLyricsTranslator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.min
import java.util.Locale

/**
 * Panel Lirik inline premium di atas latar Ultra Dynamic Now Playing:
 * - Memprioritaskan Word-Synced nyata (`YouLyPlus`, `lrc.red`, `NetEase YRC`) per kata / suku kata ~30fps.
 * - Pill sumber lirik ringkas di atas untuk melihat status penyedia, ganti sumber manual, offset ±0,25 dtk, atau impor `.lrc`/`.ttml`/`.txt`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaInlineLyricsPanel(
    playerState: MupaPlayerUiState,
    positionProvider: () -> Long,
    onSeekTo: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onAutoSyncOffset: () -> Unit = {},
    onRetry: () -> Unit,
    onSelectProvider: (String) -> Unit = {},
    onImportLyricsUri: (Uri) -> Unit = {},
    showSourcesSheet: Boolean = false,
    onOpenSourcesSheet: () -> Unit = {},
    onDismissSourcesSheet: () -> Unit = {},
    showTranslation: Boolean = false,
    onToggleTranslation: () -> Unit = {},
    showRomaji: Boolean = false,
    onToggleRomaji: () -> Unit = {},
    isLandscapeMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hasCjkOrKorean = remember(playerState.lyrics) {
        MupaLyricsRomanizer.hasRomanizableScript(playerState.lyrics)
    }
    val lyricsFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportLyricsUri(uri)
            onDismissSourcesSheet()
        }
    }

    if (showSourcesSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissSourcesSheet,
            sheetState = sheetState,
            containerColor = Color(0xFF141418),
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Sumber Lirik",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Text(
                            text = "Utamakan Word Sync · Ketuk sumber hijau untuk pindah",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.62f),
                        )
                    }
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang semua sumber",
                            tint = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }

                // Kartu Tambah Lirik Manual (.lrc, .ttml, .txt)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.ArtworkMedium)
                        .background(Color.White.copy(alpha = 0.05f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), MupaRadii.ArtworkMedium)
                        .clickable {
                            lyricsFilePicker.launch(arrayOf("*/*"))
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tambah Lirik",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                        Text(
                            text = "File .lrc, .ttml atau .txt dari perangkat",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.58f),
                        )
                    }
                }

                // Daftar penyedia & status (mirip daftar status Word synced / Line synced / Plain / Not found)
                val attempts = playerState.lyricsProviderAttempts
                if (attempts.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        attempts.forEach { attempt ->
                            val isActive = playerState.lyricsProviderId == attempt.providerId
                            val dotColor = when {
                                attempt.isSearching -> MupaPalette.WarmAmber
                                attempt.isFound -> Color(0xFF4ADE80)
                                else -> Color(0xFFF87171)
                            }
                            val statusText = when {
                                attempt.isSearching -> "Mencari…"
                                isActive -> "In use · ${attempt.syncQuality?.badgeLabel ?: ""}".trimEnd(' ', '·')
                                attempt.isFound -> attempt.syncQuality?.badgeLabel ?: "Ditemukan"
                                else -> "Not found"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(
                                        if (isActive) Color.White.copy(alpha = 0.11f)
                                        else Color.White.copy(alpha = 0.045f),
                                    )
                                    .clickable(enabled = attempt.isFound) {
                                        onSelectProvider(attempt.providerId)
                                        onDismissSourcesSheet()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = attempt.providerLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (attempt.isFound) FontWeight.SemiBold else FontWeight.Normal,
                                        ),
                                        color = if (attempt.isFound || attempt.isSearching) {
                                            Color.White
                                        } else {
                                            Color.White.copy(alpha = 0.45f)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = attempt.detailNote
                                    if (!sub.isNullOrBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = when {
                                        isActive -> Color(0xFF4ADE80)
                                        attempt.isFound && attempt.syncQuality == LyricsSyncQuality.WORD_SYNCED -> Color.White.copy(alpha = 0.90f)
                                        attempt.isFound -> Color.White.copy(alpha = 0.72f)
                                        else -> Color.White.copy(alpha = 0.42f)
                                    },
                                )
                            }
                        }
                    }
                }

                // Toggle Terjemahan ID & Romaji rapi di dalam sheet Sumber Lirik (bukan mengambang di atas teks lirik!)
                if (playerState.lyrics.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.ArtworkSmall)
                            .background(Color.White.copy(alpha = 0.05f))
                            .clickable(onClick = onToggleTranslation)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = null,
                            tint = if (showTranslation) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Terjemahan Bahasa Indonesia",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                            Text(
                                text = "Terjemahkan setiap baris lirik secara otomatis",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.58f),
                            )
                        }
                        Switch(
                            checked = showTranslation,
                            onCheckedChange = { onToggleTranslation() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFFE6E4DE),
                                checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.44f),
                                checkedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                uncheckedThumbColor = Color.White.copy(alpha = 0.55f),
                                uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                                uncheckedBorderColor = Color.White.copy(alpha = 0.16f),
                            ),
                        )
                    }

                    if (hasCjkOrKorean) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(Color.White.copy(alpha = 0.05f))
                                .clickable(onClick = onToggleRomaji)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                tint = if (showRomaji) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Romaji (Jepang / Korea)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                                Text(
                                    text = "Tampilkan pelafalan alfabet di bawah lirik asli",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.58f),
                                )
                            }
                            Switch(
                                checked = showRomaji,
                                onCheckedChange = { onToggleRomaji() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFFE6E4DE),
                                    checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.44f),
                                    checkedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.55f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                                    uncheckedBorderColor = Color.White.copy(alpha = 0.16f),
                                ),
                            )
                        }
                    }
                }

                // Kontrol offset halus (-0.25s / reset / +0.25s)
                if (!playerState.lyricsIsPlain && playerState.lyrics.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MupaRadii.Pill)
                            .background(Color.White.copy(alpha = 0.06f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = "Sinkronisasi Waktu",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                            if (!playerState.lyricsAutoSyncNote.isNullOrBlank()) {
                                Text(
                                    text = playerState.lyricsAutoSyncNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(MupaRadii.Pill)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), MupaRadii.Pill)
                                    .clickable { onAutoSyncOffset() }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Auto",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustOffset(-250L) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Mundur 0.25 dtk", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            val secStr = String.format(Locale.US, "%+.2fs", playerState.lyricsOffsetMs / 1000f)
                            Text(
                                text = secStr,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (playerState.lyricsOffsetMs == 0L) Color.White.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { onResetOffset() }.padding(horizontal = 4.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { onAdjustOffset(250L) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Maju 0.25 dtk", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                playerState.lyricsLoading -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        repeat(5) { idx ->
                            val frac = listOf(0.85f, 0.65f, 0.92f, 0.58f, 0.78f)[idx]
                            MupaSkeletonBox(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(22.dp),
                                shape = CircleShape,
                            )
                        }
                    }
                }

                playerState.lyricsError != null -> {
                    MupaErrorState(
                        message = playerState.lyricsError,
                        onRetry = onRetry,
                    )
                }

                playerState.lyrics.isEmpty() -> {
                    MupaEmptyState(
                        icon = Icons.Rounded.Lyrics,
                        title = "Lirik tidak tersedia",
                        subtitle = "Belum ada lirik yang cocok untuk lagu ini.",
                        actionLabel = "Cari ulang",
                        onAction = onRetry,
                        secondaryActionLabel = "Impor File",
                        onSecondaryAction = onOpenSourcesSheet,
                    )
                }

                else -> {
                    MupaSyncedLyricsList(
                        lines = playerState.lyrics,
                        isPlain = playerState.lyricsIsPlain,
                        positionProvider = positionProvider,
                        offsetMs = playerState.lyricsOffsetMs,
                        isCinemaScale = false,
                        onSeekTo = onSeekTo,
                        isPlaying = playerState.isPlaying,
                        showTranslation = showTranslation,
                        showRomaji = showRomaji,
                        isLandscapeMode = isLandscapeMode,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Daftar lirik tersinkron bergaya Apple Music / Spotify:
 * - Ticker 33ms (~30fps) memberi sorotan kata-per-kata nyata (`wordTimings`) maupun estimasi kata halus.
 * - Hierarki kedalaman: baris aktif terang + glow lembut (scale 1.03f), baris berikutnya 0.62f,
 *   baris jauh 0.36f, baris lampau 0.25f.
 * - Masking gradasi tepi atas/bawah + indikator titik instrumental saat jeda panjang.
 */
@Composable
fun MupaSyncedLyricsList(
    lines: List<LyricsLine>,
    isPlain: Boolean,
    positionProvider: () -> Long,
    offsetMs: Long,
    isCinemaScale: Boolean,
    onSeekTo: (Long) -> Unit,
    isPlaying: Boolean = true,
    showTranslation: Boolean = false,
    showRomaji: Boolean = false,
    isLandscapeMode: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lyricHaptics = LocalMupaHaptics.current
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var lastUserScrollMs by remember { mutableLongStateOf(0L) }
    var userScrolledAway by remember { mutableStateOf(false) }

    var activeIndex by remember(lines) { mutableIntStateOf(-1) }
    var activeLineProgress by remember(lines) { mutableFloatStateOf(0f) }
    var liveEffectivePosMs by remember(lines) { mutableLongStateOf(0L) }

    val isAppForeground by com.xeno.mupa.performance.MupaAppLifecycle.isForeground.collectAsStateWithLifecycle()
    val isThermalSaver by com.xeno.mupa.performance.MupaThermalGovernor.isThermalSaverActive.collectAsStateWithLifecycle()
    LaunchedEffect(lines, offsetMs, isPlain, isAppForeground, isPlaying, isThermalSaver) {
        if (isPlain || lines.isEmpty()) {
            activeIndex = -1
            activeLineProgress = 0f
            return@LaunchedEffect
        }
        // Evaluasi 1x instan agar saat jeda / seek baris aktif tetap sinkron, lalu hentikan loop (0% CPU saat jeda!)
        val initialPos = positionProvider()
        val initialEff = (initialPos + offsetMs).coerceAtLeast(0L)
        liveEffectivePosMs = initialEff
        val initialComputed = LyricsSyncCalculator.compute(lines, initialPos, offsetMs)
        activeIndex = initialComputed.index
        activeLineProgress = initialComputed.lineProgress

        if (!isAppForeground || !isPlaying) return@LaunchedEffect

        while (true) {
            val pos = positionProvider()
            val eff = (pos + offsetMs).coerceAtLeast(0L)
            val computed = LyricsSyncCalculator.compute(lines, pos, offsetMs)
            val idxChanged = computed.index != activeIndex
            if (idxChanged) {
                activeIndex = computed.index
            }
            val activeLine = lines.getOrNull(computed.index)
            val hasWordSync = activeLine?.wordTimings?.isNotEmpty() == true
            val isIntroWait = computed.index < 0 && (lines.firstOrNull()?.timestampMs ?: 0L) >= 6_000L
            // Hemat rekomposisi Compose: perbarui liveEffectivePosMs terus-menerus HANYA saat word-sync atau intro/interlude!
            if (hasWordSync || idxChanged || isIntroWait || kotlin.math.abs(computed.lineProgress - activeLineProgress) >= 0.04f) {
                liveEffectivePosMs = eff
                activeLineProgress = computed.lineProgress
            }
            if (userScrolledAway && System.currentTimeMillis() - lastUserScrollMs >= 3_500L) {
                userScrolledAway = false
            }
            val tickMs = when {
                isThermalSaver -> 120L
                hasWordSync -> 50L
                else -> 140L
            }
            delay(tickMs)
        }
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            lastUserScrollMs = System.currentTimeMillis()
            userScrolledAway = true
        }
    }

    LaunchedEffect(activeIndex, viewportHeightPx, userScrolledAway, isLandscapeMode) {
        if (isPlain || activeIndex < 0 || viewportHeightPx <= 0 || userScrolledAway) return@LaunchedEffect
        val targetOffset = if (isLandscapeMode && !isCinemaScale) {
            (viewportHeightPx * 0.06f).toInt()
        } else {
            (viewportHeightPx * 0.32f).toInt()
        }
        listState.animateScrollToItem(index = activeIndex, scrollOffset = -targetOffset)
    }

    val appearance = LocalMupaAppearance.current
    val udPalette = appearance.effectiveUltraDynamicPalette
    val activeAccentColor = if (!appearance.shouldRenderUltraDynamic) {
        Color.White
    } else {
        LyricsSyncCalculator.ensureReadableWipeColor(udPalette.onAccent)
    }
    val canUseSoftlightBlend = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
        !appearance.isOledMode &&
        appearance.shouldRenderUltraDynamic &&
        !appearance.isPerformanceMode &&
        !isThermalSaver &&
        (udPalette.bgDeep.luminance() > 0.03f || udPalette.glow1.luminance() * udPalette.glowIntensity > 0.14f)
    val softlightPaint = remember { Paint().apply { blendMode = BlendMode.Softlight } }

    // Closed-form critically-damped LyricsStagger (v4.9.0): berjalan hanya ~480ms saat ganti baris aktif (0% CPU saat diam!)
    var prevActiveIdx by remember(lines) { mutableIntStateOf(-1) }
    var staggerDirection by remember(lines) { mutableFloatStateOf(1f) }
    var staggerElapsedMs by remember(lines) { mutableFloatStateOf(999f) }
    LaunchedEffect(activeIndex, isPlain, userScrolledAway, isThermalSaver) {
        if (isPlain || activeIndex < 0 || userScrolledAway || isThermalSaver) {
            prevActiveIdx = activeIndex
            staggerElapsedMs = 999f
            return@LaunchedEffect
        }
        val prev = prevActiveIdx
        prevActiveIdx = activeIndex
        if (prev < 0 || prev == activeIndex) return@LaunchedEffect
        staggerDirection = if (activeIndex > prev) 1f else -1f
        val startNs = withFrameNanos { it }
        staggerElapsedMs = 0f
        while (true) {
            val nowNs = withFrameNanos { it }
            val dtMs = ((nowNs - startNs) / 1_000_000f).coerceAtLeast(0f)
            staggerElapsedMs = dtMs
            if (dtMs >= 520f) {
                staggerElapsedMs = 999f
                break
            }
        }
    }
    val textSize = when {
        isCinemaScale -> 28.sp
        isLandscapeMode -> 24.5.sp
        else -> 23.sp
    }
    val lineHeight = when {
        isCinemaScale -> 38.sp
        isLandscapeMode -> 32.sp
        else -> 32.sp
    }
    val textAlign = if (isCinemaScale) TextAlign.Center else TextAlign.Start

    // Deteksi jeda instrumental intro yang benar-benar panjang (>= 6 detik sebelum vokal pertama)
    val firstLineTs = lines.firstOrNull()?.timestampMs ?: 0L
    val isIntroInstrumental = !isPlain && activeIndex < 0 && firstLineTs >= 6_000L && liveEffectivePosMs < (firstLineTs - 500L)

    // Mupa v3.9.0: Romaji akurat (instan offline -> upgrade otomatis online dt=rm penuh Kanji/Hangul/Pinyin)
    val hasCjkOrKorean = remember(lines) { MupaLyricsRomanizer.hasRomanizableScript(lines) }
    var romanizedLines by remember(lines, showRomaji, hasCjkOrKorean) {
        mutableStateOf<List<String?>>(
            if (!showRomaji || !hasCjkOrKorean) emptyList() else lines.map { MupaLyricsRomanizer.romanize(it.text) },
        )
    }
    LaunchedEffect(lines, showRomaji, hasCjkOrKorean) {
        if (!showRomaji || !hasCjkOrKorean || lines.isEmpty()) return@LaunchedEffect
        val res = MupaLyricsRomanizer.romanizeLinesOnline(lines)
        res.onSuccess { upgraded ->
            if (upgraded.size == lines.size) {
                romanizedLines = upgraded
            }
        }
    }

    var translatedLines by remember(lines) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(lines, showTranslation) {
        if (!showTranslation || lines.isEmpty()) return@LaunchedEffect
        if (translatedLines.size == lines.size) return@LaunchedEffect
        val res = MupaLyricsTranslator.translateLines(lines, targetLang = "id")
        res.onSuccess { translatedLines = it }
    }

    val hasActiveWordSync = remember(lines, activeIndex) {
        lines.getOrNull(activeIndex)?.wordTimings?.isNotEmpty() == true
    }

    Box(modifier = modifier) {
        MupaHighRefreshWhile(
            active = !isPlain && lines.isNotEmpty() && isAppForeground && isPlaying && !isThermalSaver &&
                (hasActiveWordSync || listState.isScrollInProgress),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height },
            contentPadding = if (isLandscapeMode && !isCinemaScale) {
                PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 140.dp)
            } else {
                PaddingValues(
                    horizontal = if (isCinemaScale) 24.dp else 6.dp,
                    vertical = if (isCinemaScale) 80.dp else 44.dp,
                )
            },
            verticalArrangement = Arrangement.spacedBy(
                when {
                    isCinemaScale -> 26.dp
                    isLandscapeMode -> 16.dp
                    else -> 20.dp
                },
            ),
        ) {
            if (isIntroInstrumental) {
                item(key = "lyrics_intro_dots", contentType = "lyrics_intro") {
                    val introProg = if (firstLineTs > 0L) {
                        (liveEffectivePosMs.toFloat() / firstLineTs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    InstrumentalPulseDots(
                        tint = activeAccentColor,
                        centered = isCinemaScale,
                        progress = introProg,
                        isPlaying = isPlaying,
                    )
                }
            }

            itemsIndexed(
                items = lines,
                key = { idx, line -> "${idx}_${line.timestampMs}" },
                contentType = { _, _ -> "lyric_line" },
            ) { index, line ->
                val isActive = !isPlain && index == activeIndex
                val isNext = !isPlain && activeIndex >= 0 && index == activeIndex + 1
                val isPast = !isPlain && activeIndex >= 0 && index < activeIndex
                val lineDistance = if (!isPlain && activeIndex >= 0) kotlin.math.abs(index - activeIndex) else 0

                val targetAlpha = when {
                    isPlain -> 0.92f
                    userScrolledAway -> if (isActive) 1.0f else 0.72f
                    isActive -> 1.0f
                    isNext -> if (isLandscapeMode && !isCinemaScale) 0.74f else 0.56f
                    isPast -> 0.24f
                    lineDistance == 2 -> if (isLandscapeMode && !isCinemaScale) 0.50f else 0.34f
                    else -> if (isLandscapeMode && !isCinemaScale) 0.32f else 0.26f
                }
                val targetScale = when {
                    isPlain -> 1.0f
                    isActive -> 1.045f
                    isNext -> 0.985f
                    else -> 0.95f
                }
                // Lyrics Stage 3.0 (v3.1): depth-of-field blur halus pada baris non-aktif (Android 12+),
                // otomatis hilang jadi 0dp saat user scroll manual agar tetap tajam saat mencari baris.
                val canDepthBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    !appearance.isPerformanceMode &&
                    !isThermalSaver &&
                    !isPlain &&
                    activeIndex >= 0 &&
                    !userScrolledAway
                val targetBlurDp = when {
                    !canDepthBlur || lineDistance == 0 -> 0.dp
                    isLandscapeMode && !isCinemaScale && isNext -> 0.dp
                    isLandscapeMode && !isCinemaScale && !isPast && lineDistance == 2 -> 0.6.dp
                    isLandscapeMode && !isCinemaScale -> 1.4.dp
                    lineDistance == 1 -> 1.1.dp
                    lineDistance == 2 -> 2.1.dp
                    else -> 3.0.dp
                }

                val animAlpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = MupaMotion.standardTween(240),
                    label = "lyrAlpha_$index",
                )
                val animScale by animateFloatAsState(
                    targetValue = targetScale,
                    animationSpec = MupaMotion.emphasizedTween(280),
                    label = "lyrScale_$index",
                )
                val animBlurDp by animateDpAsState(
                    targetValue = targetBlurDp,
                    animationSpec = MupaMotion.standardTween(260),
                    label = "lyrBlur_$index",
                )
                val baseInactiveColor by animateColorAsState(
                    targetValue = Color.White.copy(
                        alpha = if (canUseSoftlightBlend && !isActive && !isPlain) {
                            (animAlpha * 1.25f).coerceIn(0.28f, 0.92f)
                        } else {
                            animAlpha
                        },
                    ),
                    animationSpec = MupaMotion.standardTween(220),
                    label = "lyrColor_$index",
                )

                val useRowSoftlight = canUseSoftlightBlend && !isActive && !isPlain && !userScrolledAway
                val rowIdxOffset = if (isIntroInstrumental) index + 1 else index

                // v3.8.0 Fix: Titik 3 interlude HANYA muncul saat jeda instrumental BENAR-BENAR nyata (tidak pernah saat vokal masih menyanyi!)
                val nextLineTs = lines.getOrNull(index + 1)?.timestampMs
                val trimmedLine = line.text.trim()
                val isExplicitInstrumentalMarker = trimmedLine.isEmpty() || trimmedLine in setOf("♪", "♫", "...", "…", "•", "🎵")
                val (hasLongInterludeAfter, interludeProgress) = if (!isActive || nextLineTs == null) {
                    false to 0f
                } else if (isExplicitInstrumentalMarker) {
                    val gapDur = nextLineTs - line.timestampMs
                    val gapStart = line.timestampMs + 250L
                    val gapEnd = nextLineTs - 450L
                    val active = gapDur >= 4_000L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                } else if (line.wordTimings.isNotEmpty()) {
                    // Word-synced: kita tahu waktu berakhir kata terakhir secara eksak
                    val exactEndMs = line.wordTimings.maxOf { it.endMs }
                    val trueSilenceMs = nextLineTs - exactEndMs
                    val gapStart = exactEndMs + 700L
                    val gapEnd = nextLineTs - 600L
                    val active = trueSilenceMs >= 5_500L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                } else {
                    // Line-synced tanpa word-timing: hanya tampil pada jeda solo/bridge besar (>= 13 detik) setelah vokal pasti selesai
                    val lineToNextMs = nextLineTs - line.timestampMs
                    val safeVocalFinishMs = line.timestampMs + (trimmedLine.length * 145L).coerceIn(6_500L, 9_000L)
                    val gapStart = safeVocalFinishMs
                    val gapEnd = nextLineTs - 650L
                    val active = lineToNextMs >= 13_000L && (gapEnd - gapStart) >= 4_500L && liveEffectivePosMs in gapStart..gapEnd
                    val prog = if (active && gapEnd > gapStart) ((liveEffectivePosMs - gapStart).toFloat() / (gapEnd - gapStart).toFloat()).coerceIn(0f, 1f) else 0f
                    active to prog
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Mupa v3.7.0 Fix: Hapus .clip() sebelum graphicsLayer scale & beri headroom padding kanan 30dp
                    // agar baris aktif saat membesar (scaleX = 1.06f dari TransformOrigin kiri) TIDAK pernah terpotong!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isActive) Modifier.testTag("mupa_lyrics_active_line") else Modifier)
                            .clickable(enabled = !isPlain) {
                                userScrolledAway = false
                                lyricHaptics.tick()
                                onSeekTo(line.timestampMs)
                            }
                            .padding(
                                start = if (isCinemaScale) 16.dp else 4.dp,
                                end = if (isCinemaScale) 16.dp else 30.dp,
                                top = 4.dp,
                                bottom = 4.dp,
                            )
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                // Closed-form critically-damped LyricsStagger (0 overshoot, dibaca murni di draw phase!)
                                val staggerPx = if (!isPlain && !userScrolledAway && activeIndex >= 0 && lineDistance in 1..7 && staggerElapsedMs < 520f) {
                                    val tSec = staggerElapsedMs / 1000f
                                    val omega = 1000f / (55f * (1f + lineDistance * 0.42f))
                                    val u = omega * tSec
                                    val decay = (1f + u) * exp(-u)
                                    staggerDirection * (lineDistance * 8.5f) * decay
                                } else {
                                    0f
                                }
                                translationY = staggerPx

                                // Per-row edge fade tanpa full-screen LazyColumn Offscreen FBO (hemat VRAM & mendukung Softlight!)
                                val vh = viewportHeightPx.toFloat()
                                if (vh > 1f) {
                                    val itemInfo = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == rowIdxOffset }
                                    if (itemInfo != null) {
                                        val topFade = if (isLandscapeMode && !isCinemaScale) (vh * 0.04f).coerceIn(8f, 22f) else (vh * 0.13f).coerceIn(28f, 108f)
                                        val bottomFade = if (isLandscapeMode && !isCinemaScale) (vh * 0.15f).coerceIn(32f, 88f) else (vh * 0.13f).coerceIn(28f, 108f)
                                        val itemCenterY = itemInfo.offset + itemInfo.size * 0.5f
                                        val topFactor = (itemCenterY / topFade.coerceAtLeast(1f)).coerceIn(0.08f, 1f)
                                        val bottomFactor = ((vh - itemCenterY) / bottomFade.coerceAtLeast(1f)).coerceIn(0.08f, 1f)
                                        alpha = min(topFactor, bottomFactor)
                                    }
                                }
                                clip = false
                                transformOrigin = if (isCinemaScale) TransformOrigin.Center else TransformOrigin(0f, 0.5f)
                            }
                            .then(
                                if (useRowSoftlight) {
                                    Modifier.drawWithContent {
                                        drawIntoCanvas { canvas ->
                                            canvas.saveLayer(Rect(0f, 0f, size.width, size.height), softlightPaint)
                                            this@drawWithContent.drawContent()
                                            canvas.restore()
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (animBlurDp > 0.1.dp) {
                                    Modifier.blur(radius = animBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                } else {
                                    Modifier
                                },
                            ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (isActive) {
                            MupaKaraokeSweepText(
                                line = line,
                                positionProvider = positionProvider,
                                offsetMs = offsetMs,
                                lineProgress = activeLineProgress,
                                isPlaying = isPlaying,
                                isAppForeground = isAppForeground,
                                isThermalSaver = isThermalSaver,
                                litColor = activeAccentColor,
                                unlitColor = Color.White.copy(alpha = 0.40f),
                                textStyle = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = textSize,
                                    lineHeight = lineHeight,
                                    fontWeight = FontWeight.ExtraBold,
                                ),
                                glowShadow = Shadow(
                                    color = activeAccentColor.copy(alpha = if (isLandscapeMode && !isCinemaScale) 0.48f else 0.42f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = if (isLandscapeMode && !isCinemaScale) 22f else 18f,
                                ),
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Text(
                                text = line.text,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = textSize,
                                    lineHeight = lineHeight,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = baseInactiveColor,
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val romajiText = romanizedLines.getOrNull(index)
                        if (!romajiText.isNullOrBlank()) {
                            Text(
                                text = romajiText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (isCinemaScale) 15.sp else 13.sp,
                                    lineHeight = if (isCinemaScale) 20.sp else 18.sp,
                                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
                                ),
                                color = if (isActive) {
                                    activeAccentColor.copy(alpha = 0.86f)
                                } else {
                                    baseInactiveColor.copy(alpha = (animAlpha * 0.72f).coerceIn(0.18f, 0.65f))
                                },
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        val idTransText = if (showTranslation) translatedLines.getOrNull(index) else null
                        if (!idTransText.isNullOrBlank()) {
                            Text(
                                text = idTransText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (isCinemaScale) 14.5.sp else 13.sp,
                                    lineHeight = if (isCinemaScale) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = if (isActive) {
                                    Color.White.copy(alpha = 0.58f)
                                } else {
                                    baseInactiveColor.copy(alpha = (animAlpha * 0.48f).coerceIn(0.12f, 0.34f))
                                },
                                textAlign = textAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (hasLongInterludeAfter) {
                        InstrumentalPulseDots(
                            tint = activeAccentColor.copy(alpha = 0.90f),
                            centered = isCinemaScale,
                            progress = interludeProgress,
                            isPlaying = isPlaying,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = userScrolledAway && !isPlain && activeIndex >= 0,
            enter = fadeIn(MupaMotion.standardTween(180)),
            exit = fadeOut(MupaMotion.standardTween(160)),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 6.dp, bottom = 10.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MupaPalette.Surface2.copy(alpha = 0.90f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable {
                        userScrolledAway = false
                        val targetOffset = (viewportHeightPx * 0.32f).toInt()
                        scope.launch {
                            listState.animateScrollToItem(index = activeIndex.coerceAtLeast(0), scrollOffset = -targetOffset)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = "Kembali ke baris aktif",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Ikuti",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * Renderer Karaoke Sweep fase-draw (`clipRect` per baris visual) (v4.9.0):
 * - Menggerakkan sapuan cahaya mulus DI DALAM huruf/kata pada 60/120 Hz via `withFrameNanos`
 *   dengan 0 rekomposisi Compose per frame!
 * - Otomatis membeku saat jeda/background/Thermal Saver.
 */
@Composable
private fun MupaKaraokeSweepText(
    line: LyricsLine,
    positionProvider: () -> Long,
    offsetMs: Long,
    lineProgress: Float,
    isPlaying: Boolean,
    isAppForeground: Boolean,
    isThermalSaver: Boolean,
    litColor: Color,
    unlitColor: Color,
    textStyle: TextStyle,
    glowShadow: Shadow,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
) {
    val displayText = remember(line) {
        val words = line.wordTimings
        if (words.isEmpty()) {
            line.text
        } else {
            buildString {
                words.forEachIndexed { idx, w ->
                    if (idx > 0 && !w.attachToPrevious) append(' ')
                    append(w.text)
                }
            }
        }
    }

    val litCharFloatState = remember(line) { mutableFloatStateOf(0f) }
    var textLayout by remember(displayText) { mutableStateOf<TextLayoutResult?>(null) }

    LaunchedEffect(line, offsetMs, isPlaying, isAppForeground, isThermalSaver, lineProgress) {
        val totalChars = displayText.length.toFloat()
        if (totalChars <= 0f) {
            litCharFloatState.floatValue = 0f
            return@LaunchedEffect
        }
        val computeLitChars = { effMs: Long ->
            val words = line.wordTimings
            if (words.isNotEmpty()) {
                var cursor = 0f
                var lit = 0f
                for (idx in words.indices) {
                    val w = words[idx]
                    if (idx > 0 && !w.attachToPrevious) cursor += 1f
                    val len = w.text.length.toFloat()
                    when {
                        effMs >= w.endMs -> lit = cursor + len
                        effMs <= w.startMs -> {
                            lit = lit.coerceAtLeast(cursor)
                            break
                        }
                        else -> {
                            val frac = ((effMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L).toFloat())
                                .coerceIn(0f, 1f)
                            lit = cursor + len * frac
                            break
                        }
                    }
                    cursor += len
                }
                lit.coerceIn(0f, totalChars)
            } else {
                (totalChars * (lineProgress * 1.12f).coerceIn(0f, 1f))
            }
        }

        // Evaluasi instan (jeda / seek)
        litCharFloatState.floatValue = computeLitChars((positionProvider() + offsetMs).coerceAtLeast(0L))

        // Frame-clock sweep hanya untuk baris aktif yang punya wordTimings saat memutar & foreground
        if (!isPlaying || !isAppForeground || isThermalSaver || line.wordTimings.isEmpty()) {
            return@LaunchedEffect
        }

        var smoothPosMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
        var lastFrameNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val dtMs = ((nowNs - lastFrameNs) / 1_000_000.0).coerceIn(0.0, 64.0)
            lastFrameNs = nowNs
            val reportedMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
            // PLL lembut: maju mulus antar tick ExoPlayer, snap jika seek > 320ms
            smoothPosMs = if (kotlin.math.abs(reportedMs - smoothPosMs) > 320.0) {
                reportedMs
            } else {
                val predicted = smoothPosMs + dtMs
                predicted + (reportedMs - predicted) * 0.22
            }
            litCharFloatState.floatValue = computeLitChars(smoothPosMs.toLong())
        }
    }

    Box(modifier = modifier) {
        // Lapisan dasar unlit
        Text(
            text = displayText,
            style = textStyle,
            color = unlitColor,
            textAlign = textAlign,
            onTextLayout = { textLayout = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // Lapisan lit bersinar yang di-clip presisi per baris visual di fase draw (0 rekomposisi!)
        Text(
            text = displayText,
            style = textStyle.copy(shadow = glowShadow),
            color = litColor,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    val layout = textLayout
                    val litChars = litCharFloatState.floatValue
                    val totalLen = displayText.length
                    if (layout == null || totalLen == 0) {
                        drawContent()
                        return@drawWithContent
                    }
                    if (litChars <= 0.01f) return@drawWithContent
                    if (litChars >= totalLen - 0.01f) {
                        drawContent()
                        return@drawWithContent
                    }

                    val pad = 16f
                    for (lineIdx in 0 until layout.lineCount) {
                        val lineStart = layout.getLineStart(lineIdx)
                        val lineEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
                        if (litChars <= lineStart.toFloat()) break

                        val top = layout.getLineTop(lineIdx) - pad
                        val bottom = layout.getLineBottom(lineIdx) + pad
                        if (litChars >= lineEnd.toFloat()) {
                            clipRect(left = -pad, top = top, right = size.width + pad, bottom = bottom) {
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            val charFloor = floor(litChars).toInt().coerceIn(lineStart, (lineEnd - 1).coerceAtLeast(lineStart))
                            val charFrac = (litChars - charFloor.toFloat()).coerceIn(0f, 1f)
                            val box = layout.getBoundingBox(charFloor)
                            val sweepX = box.left + (box.right - box.left) * charFrac
                            val lineLeft = layout.getLineLeft(lineIdx) - pad
                            clipRect(
                                left = min(lineLeft, sweepX),
                                top = top,
                                right = sweepX.coerceAtLeast(lineLeft),
                                bottom = bottom,
                            ) {
                                this@drawWithContent.drawContent()
                            }
                            break
                        }
                    }
                },
        )
    }
}

@Composable
private fun InstrumentalPulseDots(
    tint: Color,
    centered: Boolean,
    progress: Float = 0f,
    isPlaying: Boolean = true,
) {
    val phase = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "instrumental_dots")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_500, easing = androidx.compose.animation.core.LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "interludePhase",
        ).value
    } else {
        0f
    }
    val finalePulse = if (progress >= 0.88f) {
        1f + 0.18f * kotlin.math.sin(((progress - 0.88f) / 0.12f) * Math.PI).toFloat().coerceAtLeast(0f)
    } else {
        1f
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = if (centered) Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            // Pengisian sekuensial 3 titik berdasarkan progres jeda (terinspirasi Mochy v10 LyricsInterludeDots)
            val dotStart = i / 3f
            val dotFill = ((progress - dotStart) * 3f).coerceIn(0f, 1f)
            val bobY = kotlin.math.sin(phase + i * 1.15f) * 2.2f
            val dotAlpha = (0.28f + 0.72f * dotFill).coerceIn(0.28f, 1f)
            val dotScale = (0.86f + 0.24f * dotFill) * finalePulse
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .graphicsLayer {
                        alpha = dotAlpha
                        scaleX = dotScale
                        scaleY = dotScale
                        translationY = bobY
                    }
                    .clip(CircleShape)
                    .background(tint),
            )
        }
    }
}
