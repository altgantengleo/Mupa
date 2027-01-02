package com.xeno.mupa.ui.player

import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaEmptyState
import com.xeno.mupa.core.designsystem.component.MupaErrorState
import com.xeno.mupa.core.designsystem.component.MupaLiquidSpan
import com.xeno.mupa.core.designsystem.component.MupaSkeletonBox
import com.xeno.mupa.core.designsystem.component.mupaAllowsLiquidMotion
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.lyrics.LyricsProviderAttempt
import com.xeno.mupa.data.lyrics.LyricsSyncQuality
import com.xeno.mupa.data.lyrics.MupaLyricsRomanizer
import com.xeno.mupa.data.lyrics.MupaLyricsTranslator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    val translationLang = LocalMupaLanguage.current.bcp47Tag
    var cardTranslatedLines by remember(playerState.lyrics, translationLang) { mutableStateOf<List<String>>(emptyList()) }
    var cardRomajiLines by remember(playerState.lyrics) { mutableStateOf<List<String?>>(emptyList()) }
    LaunchedEffect(shareCardLineIndex, playerState.lyrics, translationLang) {
        if (shareCardLineIndex != null && playerState.lyrics.isNotEmpty()) {
            if (cardTranslatedLines.size != playerState.lyrics.size) {
                MupaLyricsTranslator.translateLines(playerState.lyrics, translationLang).onSuccess { cardTranslatedLines = it }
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
                quietly { sheetState.hide() }
                onDismissSourcesSheet()
            }
        }
        val haptics = LocalMupaHaptics.current
        val liquid = mupaAllowsLiquidMotion()
        // Urutannya dikunci selama lembar terbuka; sumber yang diketuk tidak meloncat ke atas.
        val leadProviderId = remember(playerState.currentTrack?.id, playerState.lyricsProviderId == null) { playerState.lyricsProviderId }
        val rowBounds = remember { mutableStateMapOf<String, Pair<Float, Float>>() }
        val activeGlow = remember { MupaLiquidSpan(0f, 0f) }
        val activeBounds = playerState.lyricsProviderId?.let { rowBounds[it] }
        LaunchedEffect(activeBounds) {
            val (top, bottom) = activeBounds ?: return@LaunchedEffect
            activeGlow.moveTo(top, bottom, animate = liquid && activeGlow.length > 0f)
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
                                leadProviderId == it.providerId -> 0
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
                                    .onGloballyPositioned {
                                        val top = it.positionInParent().y
                                        rowBounds[attempt.providerId] = top to top + it.size.height
                                    }
                                    .clip(MupaRadii.ArtworkSmall)
                                    .background(Color.White.copy(alpha = 0.045f))
                                    .clickable(enabled = attempt.isFound) {
                                        haptics.tick()
                                        onSelectProvider(attempt.providerId)
                                        sheetScope.launch {
                                            // Sorotan sempat sampai ke sumber baru sebelum lembar turun.
                                            if (!isActive && liquid) delay(300)
                                            dismissSmoothly()
                                        }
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

                        Column(
                            modifier = Modifier.drawBehind {
                                if (activeBounds == null || activeGlow.length <= 0f) return@drawBehind
                                drawRoundRect(
                                    Color.White.copy(alpha = 0.10f),
                                    Offset(0f, activeGlow.start),
                                    Size(size.width, activeGlow.length),
                                    CornerRadius(12.dp.toPx()),
                                )
                            },
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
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
                                        id = "Terjemahan Lirik",
                                        en = "Lyrics Translation",
                                        zh = "歌词翻译",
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
            // Ganti sumber, ganti lagu, dan lirik yang baru datang sama-sama melebur; isi lama tetap utuh sampai hilang.
            AnimatedContent(
                targetState = playerState.toLyricsStage(),
                contentKey = { it.key },
                transitionSpec = {
                    fadeIn(MupaMotion.standardTween(300, delayMillis = 60)) togetherWith fadeOut(MupaMotion.standardTween(180)) using null
                },
                contentAlignment = Alignment.Center,
                label = "lyricsStage",
                modifier = Modifier.fillMaxSize(),
            ) { stage ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    when {
                        stage.isLoading -> {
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

                        stage.error != null -> {
                            MupaErrorState(
                                message = stage.error,
                                onRetry = onRetry,
                            )
                        }

                        stage.lines.isEmpty() -> {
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
                                lines = stage.lines,
                                isPlain = stage.isPlain,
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
    }
}

private data class LyricsStage(
    val key: String,
    val isLoading: Boolean,
    val error: String?,
    val lines: List<LyricsLine>,
    val isPlain: Boolean,
)

private fun MupaPlayerUiState.toLyricsStage(): LyricsStage {
    val kind = when {
        lyricsLoading -> "loading"
        lyricsError != null -> "error"
        lyrics.isEmpty() -> "empty"
        else -> "lines:$lyricsProviderId"
    }
    return LyricsStage("${currentTrack?.id}:$kind", lyricsLoading, lyricsError, lyrics, lyricsIsPlain)
}
