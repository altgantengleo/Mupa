package com.xeno.mupa.ui.player

import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.data.lyrics.LyricsProviderAttempt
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
    var shareCardLineIndex by remember(playerState.currentTrack?.id) { mutableStateOf<Int?>(null) }
    var cardTranslatedLines by remember(playerState.lyrics) { mutableStateOf<List<String>>(emptyList()) }
    var cardRomajiLines by remember(playerState.lyrics) { mutableStateOf<List<String?>>(emptyList()) }
    LaunchedEffect(shareCardLineIndex, playerState.lyrics) {
        if (shareCardLineIndex != null && playerState.lyrics.isNotEmpty()) {
            if (cardTranslatedLines.size != playerState.lyrics.size) {
                MupaLyricsTranslator.translateLines(playerState.lyrics, "id").onSuccess { cardTranslatedLines = it }
            }
            if (hasCjkOrKorean && cardRomajiLines.size != playerState.lyrics.size) {
                MupaLyricsRomanizer.romanizeLinesOnline(playerState.lyrics).onSuccess { cardRomajiLines = it }
            }
        }
    }

    val currentTrack = playerState.currentTrack
    val openCardIdx = shareCardLineIndex
    if (openCardIdx != null && currentTrack != null && playerState.lyrics.isNotEmpty()) {
        MupaLyricsCardSheet(
            track = currentTrack,
            lines = playerState.lyrics,
            initialSelectedIndex = openCardIdx,
            translatedLines = cardTranslatedLines,
            romanizedLines = cardRomajiLines,
            onDismiss = { shareCardLineIndex = null },
        )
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
        val sheetScope = rememberCoroutineScope()
        val configuration = LocalConfiguration.current
        val isLandscapeSheet = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE || isLandscapeMode
        val maxSheetHeight = (configuration.screenHeightDp * if (isLandscapeSheet) 0.80f else 0.58f).dp
        var showUnavailableProviders by remember(playerState.currentTrack?.id, showSourcesSheet) {
            mutableStateOf(false)
        }
        val dismissSmoothly: () -> Unit = {
            sheetScope.launch {
                runCatching { sheetState.hide() }
                onDismissSourcesSheet()
            }
        }
        ModalBottomSheet(
            onDismissRequest = onDismissSourcesSheet,
            sheetState = sheetState,
            containerColor = Color(0xFF141418),
            contentColor = Color.White,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxSheetHeight)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp),
            ) {
                // Header sticky agar Refresh & Close (X) selalu terjangkau tanpa perlu scroll ke atas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mupaTr(id = "Sumber Lirik", en = "Lyrics Sources", zh = "歌词来源"),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                        )
                        Text(
                            text = mupaTr(
                                id = "Ketuk sumber hijau untuk berpindah",
                                en = "Tap a green source to switch",
                                zh = "轻点绿色来源即可切换",
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.60f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onRetry, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = mupaTr(
                                    id = "Muat ulang semua sumber",
                                    en = "Refresh all sources",
                                    zh = "刷新全部来源",
                                ),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(onClick = dismissSmoothly, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = mupaTr(
                                    id = "Tutup sumber lirik",
                                    en = "Close lyrics sources",
                                    zh = "关闭歌词来源",
                                ),
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp)
                        .animateContentSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Aksi cepat ringkas berdampingan (Bagikan Kartu & Impor File)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (playerState.lyrics.isNotEmpty() && playerState.currentTrack != null) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f), MupaRadii.ArtworkSmall)
                                    .clickable {
                                        onDismissSourcesSheet()
                                        val posIdx = LyricsSyncCalculator.compute(
                                            playerState.lyrics,
                                            positionProvider(),
                                            playerState.lyricsOffsetMs,
                                        ).index.coerceAtLeast(0)
                                        shareCardLineIndex = posIdx
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = mupaTr(id = "Bagikan Kartu", en = "Share Card", zh = "分享卡片"),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MupaRadii.ArtworkSmall)
                                .background(Color.White.copy(alpha = 0.055f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), MupaRadii.ArtworkSmall)
                                .clickable {
                                    lyricsFilePicker.launch(arrayOf("*/*"))
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = mupaTr(id = "Impor File", en = "Import File", zh = "导入文件"),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Daftar penyedia terurut: Aktif -> Ditemukan (hijau) -> Mencari -> Tidak ditemukan (dilipat otomatis)
                    val attempts = playerState.lyricsProviderAttempts
                    if (attempts.isNotEmpty()) {
                        val isAnySearching = attempts.any { it.isSearching }
                        val prioritized = attempts.filter {
                            playerState.lyricsProviderId == it.providerId || it.isFound || it.isSearching
                        }.sortedBy {
                            when {
                                playerState.lyricsProviderId == it.providerId -> 0
                                it.isFound -> 1
                                else -> 2
                            }
                        }
                        val unavailable = attempts.filter {
                            playerState.lyricsProviderId != it.providerId && !it.isFound && !it.isSearching
                        }
                        val collapseUnavailable = prioritized.isNotEmpty() && !isAnySearching

                        val renderAttemptRow: @Composable (LyricsProviderAttempt) -> Unit = { attempt ->
                            val isActive = playerState.lyricsProviderId == attempt.providerId
                            val dotColor = when {
                                attempt.isSearching -> MupaPalette.WarmAmber
                                attempt.isFound -> Color(0xFF4ADE80)
                                else -> Color(0xFFF87171)
                            }
                            val statusText = when {
                                attempt.isSearching -> mupaTr(id = "Mencari…", en = "Searching…", zh = "搜索中…")
                                isActive -> {
                                    val quality = attempt.syncQuality?.badgeLabel.orEmpty()
                                    val idBase = "Dipakai · $quality".trimEnd(' ', '·')
                                    val enBase = "In use · $quality".trimEnd(' ', '·')
                                    val zhBase = "使用中 · $quality".trimEnd(' ', '·')
                                    mupaTr(id = idBase, en = enBase, zh = zhBase)
                                }
                                attempt.isFound -> attempt.syncQuality?.badgeLabel ?: mupaTr(
                                    id = "Ditemukan",
                                    en = "Found",
                                    zh = "已找到",
                                )
                                else -> mupaTr(id = "Not found", en = "Not found", zh = "未找到")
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
                                        dismissSmoothly()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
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
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = when {
                                        isActive -> Color(0xFF4ADE80)
                                        attempt.isFound && attempt.syncQuality == LyricsSyncQuality.WORD_SYNCED -> Color.White.copy(alpha = 0.90f)
                                        attempt.isFound -> Color.White.copy(alpha = 0.72f)
                                        else -> Color.White.copy(alpha = 0.42f)
                                    },
                                    maxLines = 1,
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            prioritized.forEach { renderAttemptRow(it) }
                            if (unavailable.isNotEmpty()) {
                                if (collapseUnavailable) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MupaRadii.ArtworkSmall)
                                            .background(Color.White.copy(alpha = 0.03f))
                                            .clickable { showUnavailableProviders = !showUnavailableProviders }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = mupaTr(
                                                id = "Tidak ditemukan (${unavailable.size})",
                                                en = "Not found (${unavailable.size})",
                                                zh = "未找到 (${unavailable.size})",
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White.copy(alpha = 0.56f),
                                        )
                                        Icon(
                                            imageVector = if (showUnavailableProviders) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = 0.56f),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    if (showUnavailableProviders) {
                                        unavailable.forEach { renderAttemptRow(it) }
                                    }
                                } else {
                                    unavailable.forEach { renderAttemptRow(it) }
                                }
                            }
                        }
                    }

                    // Toggle Terjemahan ID & Romanisasi dalam 1 kartu grup ringkas
                    if (playerState.lyrics.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.ArtworkSmall)
                                .background(Color.White.copy(alpha = 0.05f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onToggleTranslation)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = if (showTranslation) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = mupaTr(
                                        id = "Terjemahan Bahasa Indonesia",
                                        en = "Indonesian Translation",
                                        zh = "印尼语翻译",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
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
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    thickness = 0.5.dp,
                                    color = Color.White.copy(alpha = 0.08f),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onToggleRomaji)
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lyrics,
                                        contentDescription = null,
                                        tint = if (showRomaji) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = mupaTr(
                                            id = "Romanisasi (KR / JP / ZH)",
                                            en = "Romanization (KR / JP / ZH)",
                                            zh = "罗马音（韩 / 日 / 中）",
                                        ),
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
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
                    }

                    // Kontrol offset halus (-0.25s / reset / +0.25s)
                    if (!playerState.lyricsIsPlain && playerState.lyrics.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MupaRadii.Pill)
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = mupaTr(id = "Sinkronisasi Waktu", en = "Timing Sync", zh = "时间轴同步"),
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
                                        overflow = TextOverflow.Ellipsis,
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
                                        text = mupaTr(id = "Auto", en = "Auto", zh = "自动"),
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
                                    Icon(
                                        Icons.Rounded.Remove,
                                        contentDescription = mupaTr(
                                            id = "Mundur 0.25 dtk",
                                            en = "Shift -0.25s",
                                            zh = "偏移 -0.25 秒",
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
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
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = mupaTr(
                                            id = "Maju 0.25 dtk",
                                            en = "Shift +0.25s",
                                            zh = "偏移 +0.25 秒",
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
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
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.xeno.mupa.ui.components.MupaPoppingMascot(
                            pose = com.xeno.mupa.ui.components.MiyuPose.HERO_VINYL,
                            size = 104.dp,
                            quips = listOf(
                                mupaTr(id = "Nikmati musiknya aja~", en = "Just enjoy the music~", zh = "先享受音乐吧~"),
                                mupaTr(id = "Lirik lagi dicari :3", en = "Still hunting lyrics :3", zh = "正在找歌词 :3"),
                                mupaTr(id = "Instrumental vibes!", en = "Instrumental vibes!", zh = "纯音乐氛围！"),
                            ),
                        )
                        MupaEmptyState(
                            icon = Icons.Rounded.Lyrics,
                            title = mupaTr(id = "Lirik tidak tersedia", en = "Lyrics unavailable", zh = "暂无歌词"),
                            subtitle = mupaTr(
                                id = "Belum ada lirik yang cocok untuk lagu ini.",
                                en = "No matching lyrics found for this track.",
                                zh = "暂未找到适合此曲的歌词。",
                            ),
                            actionLabel = mupaTr(id = "Cari ulang", en = "Search again", zh = "重试搜索"),
                            onAction = onRetry,
                            secondaryActionLabel = mupaTr(id = "Impor File", en = "Import File", zh = "导入文件"),
                            onSecondaryAction = onOpenSourcesSheet,
                        )
                    }
                }

                else -> {
                    MupaSyncedLyricsList(
                        lines = playerState.lyrics,
                        isPlain = playerState.lyricsIsPlain,
                        positionProvider = positionProvider,
                        offsetMs = playerState.lyricsOffsetMs,
                        playbackSpeed = playerState.playbackSpeed,
                        isCinemaScale = false,
                        onSeekTo = onSeekTo,
                        isPlaying = playerState.isPlaying,
                        showTranslation = showTranslation,
                        showRomaji = showRomaji,
                        isLandscapeMode = isLandscapeMode,
                        onLongPressLine = { lineIdx -> shareCardLineIndex = lineIdx },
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MupaSyncedLyricsList(
    lines: List<LyricsLine>,
    isPlain: Boolean,
    positionProvider: () -> Long,
    offsetMs: Long,
    isCinemaScale: Boolean,
    onSeekTo: (Long) -> Unit,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1.0f,
    showTranslation: Boolean = false,
    showRomaji: Boolean = false,
    isLandscapeMode: Boolean = false,
    onLongPressLine: ((Int) -> Unit)? = null,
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
            val nextTsForInterlude = lines.getOrNull(computed.index + 1)?.timestampMs
            val maybeInterlude = activeLine != null && nextTsForInterlude != null &&
                (nextTsForInterlude - activeLine.timestampMs) >= 4_000L
            // v5.0.1: MupaKaraokeSweepText menjalankan frame-clock PLL sendiri (0 rekomposisi parent).
            // Parent hanya memperbarui state saat baris aktif berubah atau jeda intro/interlude aktif.
            if (idxChanged || isIntroWait || maybeInterlude) {
                liveEffectivePosMs = eff
                activeLineProgress = computed.lineProgress
            }
            if (userScrolledAway && isPlaying && android.os.SystemClock.elapsedRealtime() - lastUserScrollMs >= 3_500L) {
                userScrolledAway = false
            }
            val tickMs = when {
                isThermalSaver -> 140L
                hasWordSync -> 60L
                isIntroWait || maybeInterlude -> 90L
                else -> 110L
            }
            delay(tickMs)
        }
    }

    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isUserDragging) {
        if (isUserDragging) {
            lastUserScrollMs = android.os.SystemClock.elapsedRealtime()
            userScrolledAway = true
        }
    }
    // Saat jeda -> putar ulang, reset timer scroll agar tidak langsung melompat di tick pertama
    LaunchedEffect(isPlaying) {
        if (isPlaying && userScrolledAway) {
            lastUserScrollMs = android.os.SystemClock.elapsedRealtime()
        }
    }

    val appearance = LocalMupaAppearance.current
    val udPalette = appearance.effectiveUltraDynamicPalette
    val activeAccentColor = if (!appearance.shouldRenderUltraDynamic) {
        Color.White
    } else {
        LyricsSyncCalculator.ensureReadableWipeColor(udPalette.onAccent)
    }
    val textSize = when {
        isCinemaScale -> 28.sp
        isLandscapeMode -> 24.sp
        else -> 23.sp
    }
    val lineHeight = when {
        isCinemaScale -> 40.sp
        isLandscapeMode -> 35.sp
        else -> 34.sp
    }
    val lookSpec = com.xeno.mupa.core.designsystem.theme.LocalMupaLookSpec.current
    val isTerminalLyrics = lookSpec.terminalLyrics
    val textAlign = if (isCinemaScale && !isTerminalLyrics) TextAlign.Center else TextAlign.Start
    // v6.2.0: Elastic Spring Cascade (100% draw-phase graphicsLayer, 0 Animatable per baris!)
    val lyricsStagger = remember { MupaLyricsStagger() }
    val staggerFrameNanos = remember { mutableLongStateOf(0L) }
    val allowStagger = !isPlain && !userScrolledAway && !appearance.isPerformanceMode && !isThermalSaver
    LaunchedEffect(activeIndex, allowStagger) {
        if (!allowStagger || activeIndex < 0) return@LaunchedEffect
        val startNs = androidx.compose.runtime.withFrameNanos { it }
        lyricsStagger.onActiveIndexChanged(activeIndex, startNs)
        staggerFrameNanos.longValue = startNs
        while (!lyricsStagger.isSettled(staggerFrameNanos.longValue)) {
            androidx.compose.runtime.withFrameNanos { frameNs ->
                staggerFrameNanos.longValue = frameNs
            }
        }
    }
    // v6.3.0 Adaptive Long-Line Typography (0 reflow: style identik antara aktif & non-aktif + LineHeightStyle seragam!)
    val baseTitleLarge = MaterialTheme.typography.titleLarge
    val uniformLineHeightStyle = remember {
        androidx.compose.ui.text.style.LineHeightStyle(
            alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        )
    }
    val activeMainTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize, lineHeight = lineHeight, fontWeight = FontWeight.ExtraBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val inactiveMainTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize, lineHeight = lineHeight, fontWeight = FontWeight.SemiBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val activeLongTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.89f, lineHeight = lineHeight * 0.90f, fontWeight = FontWeight.ExtraBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val inactiveLongTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.89f, lineHeight = lineHeight * 0.90f, fontWeight = FontWeight.SemiBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val activeExtraLongTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.81f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.ExtraBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val inactiveExtraLongTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.81f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.SemiBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val activeBgTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.80f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.ExtraBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val inactiveBgTextStyle = remember(baseTitleLarge, textSize, lineHeight) {
        baseTitleLarge.copy(fontSize = textSize * 0.80f, lineHeight = lineHeight * 0.84f, fontWeight = FontWeight.SemiBold, lineHeightStyle = uniformLineHeightStyle)
    }
    val activeGlowShadow = remember(activeAccentColor, isLandscapeMode, isCinemaScale) {
        Shadow(
            color = activeAccentColor.copy(alpha = if (isLandscapeMode && !isCinemaScale) 0.48f else 0.42f),
            offset = Offset(0f, 2f),
            blurRadius = if (isLandscapeMode && !isCinemaScale) 22f else 18f,
        )
    }

    // Deteksi jeda instrumental intro yang benar-benar panjang (>= 6 detik sebelum vokal pertama)
    val firstLineTs = lines.firstOrNull()?.timestampMs ?: 0L
    val isIntroInstrumental = !isPlain && activeIndex < 0 && firstLineTs >= 6_000L && liveEffectivePosMs < (firstLineTs - 500L)

    val lyricsLiftEasing = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    LaunchedEffect(activeIndex, viewportHeightPx, userScrolledAway, isLandscapeMode, isIntroInstrumental, isTerminalLyrics) {
        if (isPlain || activeIndex < 0 || viewportHeightPx <= 0 || userScrolledAway) return@LaunchedEffect
        val targetOffset = if (isLandscapeMode && !isCinemaScale) {
            (viewportHeightPx * 0.06f).toInt()
        } else {
            (viewportHeightPx * 0.32f).toInt()
        }
        val extraHeaderItems = (if (isIntroInstrumental) 1 else 0) + (if (isTerminalLyrics) 1 else 0)
        val lazyItemIndex = activeIndex + extraHeaderItems
        val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == lazyItemIndex }
        if (visibleItem != null) {
            val deltaPx = (visibleItem.offset - targetOffset).toFloat()
            if (kotlin.math.abs(deltaPx) > 1.5f) {
                listState.animateScrollBy(
                    value = deltaPx,
                    animationSpec = tween(durationMillis = 480, easing = lyricsLiftEasing),
                )
            }
        } else {
            listState.animateScrollToItem(index = lazyItemIndex, scrollOffset = -targetOffset)
        }
    }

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

    Box(modifier = modifier) {
        MupaHighRefreshWhile(
            active = !isPlain && lines.isNotEmpty() && isAppForeground && isPlaying && !isThermalSaver &&
                (activeIndex >= 0 || listState.isScrollInProgress),
        )
        val viewportHeightDp = with(LocalDensity.current) { viewportHeightPx.toDp() }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportHeightPx = it.height }
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    val topFade = if (isLandscapeMode && !isCinemaScale) {
                        (size.height * 0.04f).coerceIn(8f, 20f)
                    } else {
                        (size.height * 0.11f).coerceIn(24f, 88f)
                    }
                    val bottomFade = if (isLandscapeMode && !isCinemaScale) {
                        (size.height * 0.15f).coerceIn(32f, 84f)
                    } else {
                        (size.height * 0.11f).coerceIn(24f, 88f)
                    }
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startY = 0f,
                            endY = topFade,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - bottomFade,
                            endY = size.height,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentPadding = if (isLandscapeMode && !isCinemaScale) {
                PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 140.dp)
            } else {
                val horizontalPad = if (isCinemaScale) 24.dp else 6.dp
                PaddingValues(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = if (isCinemaScale) 80.dp else 44.dp,
                    bottom = if (viewportHeightPx > 0) (viewportHeightDp * 0.42f).coerceIn(140.dp, 260.dp) else 160.dp,
                )
            },
            verticalArrangement = Arrangement.spacedBy(
                when {
                    isCinemaScale -> 28.dp
                    isLandscapeMode -> 20.dp
                    else -> 24.dp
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
                        isPlaying = isPlaying && isAppForeground && !isThermalSaver,
                    )
                }
            }

            if (isTerminalLyrics) {
                item(key = "tty_lyrics_header") {
                    Text(
                        text = "LYRICS://TTY0 · SYNC=${if (isPlain) "PLAIN" else "LIVE"}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
            }

            itemsIndexed(
                items = lines,
                key = { idx, line -> "${idx}_${line.timestampMs}" },
                contentType = { _, _ -> "lyric_line" },
            ) { index, line ->
                val canonicalText = remember(line) { line.canonicalDisplayText() }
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
                    isActive -> 1.0f
                    isNext -> 0.985f
                    else -> 0.965f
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
                val baseInactiveColor = Color.White.copy(alpha = animAlpha)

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
                    val effectiveLineAlign = when {
                        isCinemaScale -> TextAlign.Center
                        line.isSecondaryVoice -> TextAlign.End
                        else -> textAlign
                    }
                    val rowActiveTextStyle = when {
                        line.isBackgroundVocal -> activeBgTextStyle
                        canonicalText.length > 110 -> activeExtraLongTextStyle
                        canonicalText.length >= 68 -> activeLongTextStyle
                        else -> activeMainTextStyle
                    }
                    val rowInactiveTextStyle = when {
                        line.isBackgroundVocal -> inactiveBgTextStyle
                        canonicalText.length > 110 -> inactiveExtraLongTextStyle
                        canonicalText.length >= 68 -> inactiveLongTextStyle
                        else -> inactiveMainTextStyle
                    }
                    val hasSubLines = !romanizedLines.getOrNull(index).isNullOrBlank() ||
                        (showTranslation && !translatedLines.getOrNull(index).isNullOrBlank())
                    val adaptiveBottomPad = when {
                        line.isBackgroundVocal -> 4.dp
                        canonicalText.length > 110 -> if (hasSubLines) 18.dp else 14.dp
                        canonicalText.length >= 68 -> if (hasSubLines) 14.dp else 10.dp
                        hasSubLines -> 8.dp
                        else -> 4.dp
                    }

                    // Mupa v3.7.0 + v5.5.0 + v6.3.0: Duet right-align (`v2`) + vokal latar (`x-bg`) + Adaptive Long-Line Spacing!
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isActive) Modifier.testTag("mupa_lyrics_active_line") else Modifier)
                            .combinedClickable(
                                enabled = !isPlain || onLongPressLine != null,
                                onClick = {
                                    if (!isPlain) {
                                        userScrolledAway = false
                                        lyricHaptics.tick()
                                        onSeekTo(line.timestampMs)
                                    }
                                },
                                onLongClick = onLongPressLine?.let { cb ->
                                    {
                                        lyricHaptics.confirm()
                                        cb(index)
                                    }
                                },
                            )
                            .padding(
                                start = when {
                                    isCinemaScale -> 16.dp
                                    line.isSecondaryVoice -> 30.dp
                                    else -> 4.dp
                                },
                                end = when {
                                    isCinemaScale -> 16.dp
                                    line.isSecondaryVoice -> 4.dp
                                    else -> 30.dp
                                },
                                top = if (line.isBackgroundVocal) 2.dp else 4.dp,
                                bottom = adaptiveBottomPad,
                            )
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                if (allowStagger) {
                                    translationY = lyricsStagger.computeOffsetPx(
                                        lineIndex = index,
                                        nowNanos = staggerFrameNanos.longValue,
                                        density = density,
                                    )
                                }
                                clip = false
                                transformOrigin = when {
                                    isCinemaScale -> TransformOrigin(0.5f, 0f)
                                    line.isSecondaryVoice -> TransformOrigin(1f, 0f)
                                    else -> TransformOrigin(0f, 0f)
                                }
                            }
                            .then(
                                if (animBlurDp > 0.1.dp) {
                                    Modifier.blur(radius = animBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                                } else {
                                    Modifier
                                },
                            ),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isTerminalLyrics) {
                            val totalSec = (line.timestampMs / 1000L).coerceAtLeast(0L)
                            val mm = (totalSec / 60L).toString().padStart(2, '0')
                            val ss = (totalSec % 60L).toString().padStart(2, '0')
                            val ttyLine = if (isActive) {
                                "> [$mm:$ss] ${line.text} █"
                            } else {
                                "  [$mm:$ss] ${line.text}"
                            }
                            Text(
                                text = ttyLine,
                                style = (if (isActive) rowActiveTextStyle else rowInactiveTextStyle).copy(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                    fontSize = (textSize * 0.78f),
                                    lineHeight = (lineHeight * 0.84f),
                                ),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = animAlpha * 0.62f)
                                },
                                textAlign = TextAlign.Start,
                            )
                        } else if (isActive) {
                            MupaKaraokeSweepText(
                                line = line,
                                nextLineTimestampMs = nextLineTs,
                                positionProvider = positionProvider,
                                offsetMs = offsetMs,
                                playbackSpeed = playbackSpeed,
                                isPlaying = isPlaying,
                                isAppForeground = isAppForeground,
                                isThermalSaver = isThermalSaver,
                                litColor = if (line.isBackgroundVocal) activeAccentColor.copy(alpha = 0.82f) else activeAccentColor,
                                unlitColor = Color.White.copy(alpha = if (line.isBackgroundVocal) 0.30f else 0.40f),
                                textStyle = rowActiveTextStyle,
                                glowShadow = activeGlowShadow,
                                textAlign = effectiveLineAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            // v5.5.0 Reflow-Free Bold Bounds (PixelPlayer pattern):
                            // Cadangkan bounding box ExtraBold tak terlihat agar transisi ke aktif 0 layout reflow di 120 Hz!
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = canonicalText,
                                    style = rowActiveTextStyle,
                                    color = Color.Transparent,
                                    textAlign = effectiveLineAlign,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = canonicalText,
                                    style = rowInactiveTextStyle,
                                    color = if (line.isBackgroundVocal) baseInactiveColor.copy(alpha = (animAlpha * 0.78f).coerceIn(0.14f, 0.72f)) else baseInactiveColor,
                                    textAlign = effectiveLineAlign,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        val romajiText = romanizedLines.getOrNull(index)
                        if (!romajiText.isNullOrBlank()) {
                            Text(
                                text = romajiText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = if (isCinemaScale) 15.sp else 13.sp,
                                    lineHeight = if (isCinemaScale) 20.sp else 18.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (isActive) {
                                    activeAccentColor.copy(alpha = 0.86f)
                                } else {
                                    baseInactiveColor.copy(alpha = (animAlpha * 0.72f).coerceIn(0.18f, 0.65f))
                                },
                                textAlign = effectiveLineAlign,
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
                                textAlign = effectiveLineAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (hasLongInterludeAfter) {
                        InstrumentalPulseDots(
                            tint = activeAccentColor.copy(alpha = 0.90f),
                            centered = isCinemaScale,
                            progress = interludeProgress,
                            isPlaying = isPlaying && isAppForeground && !isThermalSaver,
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
                        val targetOffset = if (isLandscapeMode && !isCinemaScale) {
                            (viewportHeightPx * 0.06f).toInt()
                        } else {
                            (viewportHeightPx * 0.32f).toInt()
                        }
                        val extraHeaderItems = (if (isIntroInstrumental) 1 else 0) + (if (isTerminalLyrics) 1 else 0)
                        val lazyItemIndex = activeIndex.coerceAtLeast(0) + extraHeaderItems
                        scope.launch {
                            listState.animateScrollToItem(index = lazyItemIndex, scrollOffset = -targetOffset)
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MyLocation,
                    contentDescription = mupaTr(
                        id = "Kembali ke baris aktif",
                        en = "Back to active line",
                        zh = "回到当前行",
                    ),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = mupaTr(id = "Ikuti", en = "Sync", zh = "跟随"),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * Renderer Karaoke Sweep fase-draw dengan feathered gradient mask (`BlendMode.DstIn`) per baris visual (v5.0.1):
 * - Menjalankan frame-clock PLL 60/120 Hz (`withFrameNanos`) untuk Word-Sync MAUPUN Line-Sync
 *   tanpa pernah memutus coroutine saat progres berjalan (0 rekomposisi Compose per frame!).
 * - Tepi kanan sapuan menggunakan gradasi halus (feathered light sweep ~22dp) agar huruf Hangul/CJK/Latin
 *   menyala lembut seperti cahaya cair, bukan terpotong tajam seperti pisau.
 * - Otomatis membeku saat jeda/background/Thermal Saver.
 */
internal fun estimateLineVocalSpanMs(text: String, rawSpanMs: Long): Long {
    val safeRaw = rawSpanMs.coerceAtLeast(450L)
    if (text.isBlank()) return safeRaw
    var estimatedMs = 0L
    for (ch in text) {
        val c = ch.code
        estimatedMs += when {
            ch.isWhitespace() -> 28L
            c in 0xAC00..0xD7A3 -> 245L // Suku kata Hangul Korea
            c in 0x3040..0x30FF -> 215L // Hiragana / Katakana Jepang
            c in 0x4E00..0x9FFF -> 265L // Kanji / Hanzi CJK
            else -> 76L // Karakter alfabet Latin / lainnya
        }
    }
    // Jaga agar baris yang diikuti jeda instrumental panjang tetap selesai tepat saat vokal berakhir
    val upperBound = (estimatedMs + 900L).coerceAtLeast(1_200L)
    return safeRaw.coerceAtMost(upperBound).coerceAtLeast(min(safeRaw, 700L))
}

@Composable
private fun MupaKaraokeSweepText(
    line: LyricsLine,
    nextLineTimestampMs: Long?,
    positionProvider: () -> Long,
    offsetMs: Long,
    playbackSpeed: Float,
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
    val displayText = remember(line) { line.canonicalDisplayText() }

    val litCharFloatState = remember(line) { mutableFloatStateOf(0f) }
    var textLayout by remember(displayText) { mutableStateOf<TextLayoutResult?>(null) }
    val hostView = LocalView.current

    val lineVocalSpanMs = remember(line, nextLineTimestampMs, displayText) {
        val explicitEnd = line.endTimestampMs?.takeIf { it > line.timestampMs + 250L }
        val fallbackEnd = explicitEnd ?: nextLineTimestampMs ?: (line.timestampMs + 3_500L)
        val rawSpan = (fallbackEnd - line.timestampMs).coerceAtLeast(450L)
        if (explicitEnd != null) rawSpan else estimateLineVocalSpanMs(displayText, rawSpan)
    }

    LaunchedEffect(line, nextLineTimestampMs, offsetMs, playbackSpeed, isPlaying, isAppForeground, isThermalSaver) {
        val safeSpeed = playbackSpeed.coerceIn(0.50f, 2.0f).toDouble()
        val totalChars = displayText.length.toFloat()
        if (totalChars <= 0f) {
            litCharFloatState.floatValue = 0f
            return@LaunchedEffect
        }
        val computeLitChars = { effMs: Double ->
            val words = line.wordTimings
            if (words.isNotEmpty()) {
                var cursor = 0f
                var lit = 0f
                for (idx in words.indices) {
                    val w = words[idx]
                    if (idx > 0 && !w.attachToPrevious) cursor += 1f
                    val len = w.text.length.toFloat()
                    when {
                        effMs >= w.endMs.toDouble() -> {
                            lit = cursor + len
                            val nextWord = words.getOrNull(idx + 1)
                            if (nextWord != null && effMs < nextWord.startMs.toDouble()) {
                                val gapMs = (nextWord.startMs - w.endMs).toDouble()
                                if (gapMs > 0.0 && !nextWord.attachToPrevious) {
                                    val t = ((effMs - w.endMs.toDouble()) / gapMs).toFloat().coerceIn(0f, 1f)
                                    lit = cursor + len + (t * t * (3f - 2f * t))
                                }
                                break
                            }
                        }
                        effMs <= w.startMs.toDouble() -> {
                            lit = lit.coerceAtLeast(cursor)
                            break
                        }
                        else -> {
                            val frac = ((effMs - w.startMs.toDouble()) / (w.endMs - w.startMs).coerceAtLeast(1L).toDouble())
                                .toFloat()
                                .coerceIn(0f, 1f)
                            lit = cursor + len * frac
                            break
                        }
                    }
                    cursor += len
                }
                lit.coerceIn(0f, totalChars)
            } else {
                val elapsed = (effMs - line.timestampMs.toDouble()).coerceAtLeast(0.0)
                val linear = (elapsed / lineVocalSpanMs.toDouble()).toFloat().coerceIn(0f, 1f)
                (totalChars * linear).coerceIn(0f, totalChars)
            }
        }

        // Evaluasi instan saat baris baru aktif / jeda / seek
        var smoothPosMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
        litCharFloatState.floatValue = computeLitChars(smoothPosMs)

        // Frame-clock sweep halus 60/120 Hz hanya pada perangkat nyata saat memutar & foreground
        // (lewati infinite Choreographer loop pada Robolectric test harness)
        val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (!isPlaying || !isAppForeground || !hostView.isHardwareAccelerated || isRobolectric) {
            return@LaunchedEffect
        }

        var lastFrameNs = withFrameNanos { it }
        var lastReportedMs = smoothPosMs
        var lastReportChangeNs = lastFrameNs
        var stalledMs = 0.0
        var thermalSkip = false
        while (true) {
            val nowNs = withFrameNanos { it }
            val dtMs = ((nowNs - lastFrameNs) / 1_000_000.0).coerceIn(0.0, 64.0)
            lastFrameNs = nowNs
            if (isThermalSaver) {
                thermalSkip = !thermalSkip
                if (thermalSkip) {
                    smoothPosMs += dtMs * safeSpeed
                    continue
                }
            }
            val reportedMs = (positionProvider() + offsetMs).coerceAtLeast(0L).toDouble()
            if (kotlin.math.abs(reportedMs - lastReportedMs) < 0.5) {
                stalledMs += dtMs
            } else {
                // Mid-interval carry ala Mochy PlaybackClock: tempatkan perubahan posisi di tengah jeda antar frame
                lastReportedMs = reportedMs
                lastReportChangeNs = nowNs - ((dtMs * 0.5) * 1_000_000.0).toLong()
                stalledMs = 0.0
            }
            val carryMs = ((nowNs - lastReportChangeNs) / 1_000_000.0).coerceIn(0.0, 2_000.0)
            val heardMs = reportedMs + carryMs * safeSpeed
            // Periksa stall buffering PALING ATAS agar carryMs tidak memicu snap maju di atas guard buffering!
            smoothPosMs = if (stalledMs >= 320.0) {
                reportedMs
            } else if (kotlin.math.abs(heardMs - smoothPosMs) > 250.0) {
                heardMs
            } else {
                val predicted = smoothPosMs + dtMs * safeSpeed
                val alpha = 1.0 - exp(-dtMs / 60.0)
                predicted + (heardMs - predicted) * alpha
            }
            val nextLit = computeLitChars(smoothPosMs)
            litCharFloatState.floatValue = nextLit
            // Hemat Choreographer wakeup saat buffering atau baris sudah 100% menyala penuh
            if (stalledMs >= 320.0 || (nextLit >= totalChars && reportedMs >= line.timestampMs + lineVocalSpanMs)) {
                delay(160L)
                lastFrameNs = System.nanoTime()
                lastReportChangeNs = lastFrameNs
            }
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
        // Lapisan lit bersinar dengan Luminous Bloom & feathered sweep (100% pixel-aligned tanpa double-vision!)
        Text(
            text = displayText,
            style = textStyle.copy(shadow = glowShadow),
            color = litColor,
            textAlign = textAlign,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    val layout = textLayout
                    val litChars = litCharFloatState.floatValue
                    val totalLen = displayText.length
                    if (layout == null || totalLen == 0) {
                        drawContent()
                        return@drawWithContent
                    }
                    if (litChars <= 0.005f) return@drawWithContent
                    if (litChars >= totalLen - 0.005f) {
                        drawContent()
                        return@drawWithContent
                    }

                    drawContent()

                    val pad = 20f
                    val featherPx = 22.dp.toPx().coerceAtLeast(14f)
                    for (lineIdx in 0 until layout.lineCount) {
                        val lineStart = layout.getLineStart(lineIdx)
                        val lineEnd = layout.getLineEnd(lineIdx, visibleEnd = true)
                        val top = if (lineIdx == 0) -pad else layout.getLineTop(lineIdx)
                        val bottom = if (lineIdx == layout.lineCount - 1) size.height + pad else layout.getLineBottom(lineIdx)
                        val bandHeight = (bottom - top).coerceAtLeast(1f)

                        if (litChars >= lineEnd.toFloat()) {
                            // Baris ini sudah 100% menyala — pertahankan penuh
                            continue
                        } else if (litChars <= lineStart.toFloat()) {
                            // Baris ini belum tersentuh — hapus bersih dari lapisan lit
                            drawRect(
                                color = Color.Transparent,
                                topLeft = Offset(-pad, top),
                                size = androidx.compose.ui.geometry.Size(size.width + pad * 2f, bandHeight),
                                blendMode = BlendMode.Clear,
                            )
                        } else {
                            // Baris sedang disapu kiri -> kanan dengan tepi gradasi halus (liquid feather)
                            val isRtlLine = layout.getParagraphDirection(
                                lineStart.coerceIn(0, (totalLen - 1).coerceAtLeast(0)),
                            ) == androidx.compose.ui.text.style.ResolvedTextDirection.Rtl
                            val charFloor = floor(litChars).toInt().coerceIn(lineStart, (lineEnd - 1).coerceAtLeast(lineStart))
                            val charFrac = (litChars - charFloor.toFloat()).coerceIn(0f, 1f)
                            val box = layout.getBoundingBox(charFloor)
                            val charLeft = min(box.left, box.right)
                            val charRight = kotlin.math.max(box.left, box.right)
                            val charWidth = charRight - charLeft

                            if (isRtlLine) {
                                val sweepX = charRight - charWidth * charFrac
                                val fadeStart = (sweepX - featherPx * 0.45f).coerceAtLeast(-pad)
                                val fadeEnd = (sweepX + featherPx * 0.55f).coerceAtLeast(fadeStart + 2f)
                                // Bersihkan sisi kiri yang belum tersapu (RTL)
                                val clearLeftWidth = (fadeStart + pad).coerceAtLeast(0f)
                                if (clearLeftWidth > 0f) {
                                    drawRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(-pad, top),
                                        size = androidx.compose.ui.geometry.Size(clearLeftWidth, bandHeight),
                                        blendMode = BlendMode.Clear,
                                    )
                                }
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Transparent, Color.Black),
                                        startX = fadeStart,
                                        endX = fadeEnd,
                                    ),
                                    topLeft = Offset(fadeStart, top),
                                    size = androidx.compose.ui.geometry.Size((fadeEnd - fadeStart).coerceAtLeast(1f), bandHeight),
                                    blendMode = BlendMode.DstIn,
                                )
                            } else {
                                val sweepX = charLeft + charWidth * charFrac
                                val fadeStart = (sweepX - featherPx * 0.55f).coerceAtLeast(-pad)
                                val fadeEnd = (sweepX + featherPx * 0.45f).coerceAtLeast(fadeStart + 2f)
                                // Gradasi lembut pada zona sapuan
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(Color.Black, Color.Transparent),
                                        startX = fadeStart,
                                        endX = fadeEnd,
                                    ),
                                    topLeft = Offset(fadeStart, top),
                                    size = androidx.compose.ui.geometry.Size((fadeEnd - fadeStart).coerceAtLeast(1f), bandHeight),
                                    blendMode = BlendMode.DstIn,
                                )
                                // Bersihkan sisi kanan setelah fadeEnd
                                val clearRightWidth = (size.width + pad - fadeEnd).coerceAtLeast(0f)
                                if (clearRightWidth > 0f) {
                                    drawRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(fadeEnd, top),
                                        size = androidx.compose.ui.geometry.Size(clearRightWidth, bandHeight),
                                        blendMode = BlendMode.Clear,
                                    )
                                }
                            }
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
