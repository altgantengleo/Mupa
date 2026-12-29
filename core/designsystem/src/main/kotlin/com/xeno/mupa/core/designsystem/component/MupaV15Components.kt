package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import java.io.File

/**
 * Kolase sampul 2×2 otomatis untuk playlist & koleksi (v1.5).
 * Jika hanya 1 gambar -> render tunggal penuh. Jika 0 gambar -> ikon tenang.
 */
@Composable
fun MupaCollageCover(
    artworkUrls: List<String?>,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = MupaRadii.ArtworkMedium,
    emptyIcon: ImageVector = Icons.AutoMirrored.Rounded.QueueMusic,
) {
    val valid = artworkUrls.filterNotNull().filter { it.isNotBlank() }.distinct().take(4)
    val context = LocalContext.current
    val cellPx = with(LocalDensity.current) { (size / 2f).roundToPx().coerceIn(72, 256) }

    if (valid.size < 2) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (valid.size == 1) {
                val url = valid.first()
                val model: Any = if (url.startsWith("/")) File(url) else url
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(model)
                        .size((cellPx * 2).coerceIn(128, 384))
                        .crossfade(160)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = emptyIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size((size * 0.40f).coerceIn(18.dp, 36.dp)),
                )
            }
        }
        return
    }

    val padded = List(4) { idx -> valid[idx % valid.size] }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(0.75.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                CollageCell(url = padded[0], cellPx = cellPx, modifier = Modifier.weight(1f).fillMaxHeight())
                CollageCell(url = padded[1], cellPx = cellPx, modifier = Modifier.weight(1f).fillMaxHeight())
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                CollageCell(url = padded[2], cellPx = cellPx, modifier = Modifier.weight(1f).fillMaxHeight())
                CollageCell(url = padded[3], cellPx = cellPx, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun CollageCell(
    url: String,
    cellPx: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val model: Any = if (url.startsWith("/")) File(url) else url
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(model)
            .size(cellPx)
            .crossfade(140)
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/**
 * Kartu Jelajahi Mood & Genre bergaya Ember Editorial (v1.5):
 * gradien warna tenang + emblem miring dekoratif di pojok kanan-bawah.
 */
@Composable
fun MupaGenreCard(
    title: String,
    subtitle: String,
    gradientStart: Color,
    gradientEnd: Color,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(92.dp)
            .clip(MupaRadii.Tile)
            .background(
                Brush.linearGradient(
                    colors = listOf(gradientStart, gradientEnd),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.12f), MupaRadii.Tile)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // Emblem dekoratif miring di kanan-bawah
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 12.dp, y = 12.dp)
                .size(54.dp)
                .graphicsLayer { rotationZ = 16f }
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black.copy(alpha = 0.22f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(26.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth(0.78f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MupaPalette.LogoCream,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MupaPalette.LogoCream.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Baris lagu berperingkat untuk "Lagi Ramai" di Cari & "Top Lagu" di Akun (v1.5).
 * Peringkat 1–3 menonjol dengan aksen Coral, angka tabular rapi.
 */
@Composable
fun MupaRankedTrackRow(
    rank: Int,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingMeta: String? = null,
    isPlaying: Boolean = false,
    onMoreClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 62.dp)
            .clip(MupaRadii.ArtworkMedium)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "$rank",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                fontSize = if (rank <= 3) 18.sp else 15.sp,
            ),
            color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(26.dp),
        )
        MupaArtworkBox(
            artworkUrl = artworkUrl,
            contentDescription = title,
            size = 46.dp,
            shape = MupaRadii.ArtworkSmall,
            iconSize = 18.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!trailingMeta.isNullOrBlank()) {
            Text(
                text = trailingMeta,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (onMoreClick != null) {
            IconButton(
                onClick = onMoreClick,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Opsi lainnya", "More options", "更多选项"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Grafik batang 7 hari ringan berbasis Compose Canvas untuk halaman Akun (v1.5).
 */
@Composable
fun MupaWeeklyBarChart(
    dayLabels: List<String>,
    dayMinutes: List<Int>,
    todayIndex: Int,
    modifier: Modifier = Modifier,
) {
    val count = minOf(dayLabels.size, dayMinutes.size)
    if (count == 0) return
    val maxVal = (dayMinutes.maxOrNull() ?: 0).coerceAtLeast(10)
    val trackBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val normalBar = MupaPalette.WarmAmber.copy(alpha = 0.72f)
    val todayBar = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp),
        ) {
            val slotW = size.width / count
            val barW = (slotW * 0.44f).coerceIn(12.dp.toPx(), 26.dp.toPx())
            val radius = CornerRadius(barW / 2f, barW / 2f)

            for (i in 0 until count) {
                val left = slotW * i + (slotW - barW) / 2f
                // Latar batang penuh samar
                drawRoundRect(
                    color = trackBg,
                    topLeft = Offset(left, 0f),
                    size = Size(barW, size.height),
                    cornerRadius = radius,
                )
                val mins = dayMinutes[i].coerceAtLeast(0)
                if (mins > 0) {
                    val frac = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.10f, 1f)
                    val h = size.height * frac
                    drawRoundRect(
                        color = if (i == todayIndex) todayBar else normalBar,
                        topLeft = Offset(left, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (i in 0 until count) {
                Text(
                    text = dayLabels[i],
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (i == todayIndex) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (i == todayIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * Bottom Sheet aksi lagu **Soft Glass Apple-Clean** seragam lintas Pustaka, Cari, dan Beranda (v8.3.0).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaTrackContextSheet(
    visible: Boolean,
    title: String,
    subtitle: String,
    artworkUrl: String?,
    isFavorite: Boolean,
    onDismiss: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: (() -> Unit)? = null,
    isDownloaded: Boolean = false,
    isAlreadyInLocal: Boolean = false,
    downloadProgress: Float? = null,
    onToggleDownload: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    onAddToQueue: (() -> Unit)? = null,
    onOpenArtist: (() -> Unit)? = null,
    onRemoveLocal: (() -> Unit)? = null,
    removeLabel: String = com.xeno.mupa.core.designsystem.theme.mupaText("Hapus dari pustaka lokal", "Remove from local library", "从本地音乐库移除"),
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val contentReveal = remember { Animatable(0f) }
    val density = LocalDensity.current
    val slideStartPx = with(density) { 16.dp.toPx() }
    val isOled = LocalMupaAppearance.current.isOledMode
    val sheetContainerColor = if (isOled) Color(0xFF0C0E14) else Color(0xFF13151C)
    LaunchedEffect(Unit) {
        contentReveal.animateTo(
            targetValue = 1f,
            animationSpec = MupaMotion.spatialDefaultSpring(),
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetContainerColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        val accent = MaterialTheme.colorScheme.primary
        val actionEntries = buildList<Triple<ImageVector, String, Pair<Color, () -> Unit>>> {
            if (onAddToPlaylist != null) {
                add(
                    Triple(
                        Icons.AutoMirrored.Rounded.QueueMusic,
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Tambahkan ke Playlist", "Add to Playlist", "添加到歌单"),
                        MaterialTheme.colorScheme.onSurface to {
                            onAddToPlaylist()
                            onDismiss()
                        },
                    ),
                )
            }
            if (onAddToQueue != null) {
                add(
                    Triple(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Tambahkan ke antrean", "Add to queue", "添加到播放队列"),
                        MaterialTheme.colorScheme.onSurface to {
                            onAddToQueue()
                            onDismiss()
                        },
                    ),
                )
            }
            if (onOpenArtist != null) {
                add(
                    Triple(
                        Icons.Rounded.Person,
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Lihat profil artis", "View artist profile", "查看歌手主页"),
                        MaterialTheme.colorScheme.onSurface to {
                            onOpenArtist()
                            onDismiss()
                        },
                    ),
                )
            }
            if (onToggleDownload != null && (isDownloaded || isAlreadyInLocal)) {
                add(
                    Triple(
                        Icons.Rounded.DownloadDone,
                        if (isDownloaded) {
                            com.xeno.mupa.core.designsystem.theme.mupaTr("Tersimpan Offline (Hapus Unduhan)", "Saved Offline (Remove Download)", "已离线保存（删除下载）")
                        } else {
                            com.xeno.mupa.core.designsystem.theme.mupaTr("Sudah Ada di Perangkat (Impor Lokal)", "Already on Device (Import Local)", "已在设备中（本地导入）")
                        },
                        (if (isDownloaded) accent else MupaPalette.WarmAmber) to {
                            if (downloadProgress == null) {
                                onToggleDownload()
                                onDismiss()
                            }
                        },
                    ),
                )
            }
            if (onRemoveLocal != null) {
                add(
                    Triple(
                        Icons.Rounded.DeleteOutline,
                        removeLabel,
                        accent to {
                            onRemoveLocal()
                            onDismiss()
                        },
                    ),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = contentReveal.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = slideStartPx * (1f - p)
                }
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header lagu borderless bersih + hairline pemisah
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaArtworkBox(
                        artworkUrl = artworkUrl,
                        contentDescription = title,
                        size = 52.dp,
                        shape = RoundedCornerShape(12.dp),
                        iconSize = 22.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                MupaHairlineDivider()
            }

            // Baris Aksi Cepat 1-Jempol Soft Glass borderless (Favorit · Putar Berikutnya · Simpan Offline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ContextQuickTile(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isFavorite) {
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Favorit", "Favorited", "已收藏")
                    } else {
                        com.xeno.mupa.core.designsystem.theme.mupaTr("Suka", "Like", "喜欢")
                    },
                    active = isFavorite,
                    onClick = {
                        onToggleFavorite()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                if (onPlayNext != null) {
                    ContextQuickTile(
                        icon = Icons.Rounded.QueuePlayNext,
                        label = com.xeno.mupa.core.designsystem.theme.mupaTr("Berikutnya", "Play Next", "下一首"),
                        active = false,
                        onClick = {
                            onPlayNext()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (onToggleDownload != null) {
                    val quickDlLabel = when {
                        downloadProgress != null -> "${(downloadProgress * 100).toInt().coerceIn(1, 99)}%"
                        isDownloaded -> com.xeno.mupa.core.designsystem.theme.mupaTr("Offline", "Offline", "已离线")
                        isAlreadyInLocal -> com.xeno.mupa.core.designsystem.theme.mupaTr("Lokal", "Local", "本地")
                        else -> com.xeno.mupa.core.designsystem.theme.mupaTr("Unduh", "Download", "下载")
                    }
                    ContextQuickTile(
                        icon = if (isDownloaded || isAlreadyInLocal) {
                            Icons.Rounded.DownloadDone
                        } else {
                            Icons.Rounded.DownloadForOffline
                        },
                        label = quickDlLabel,
                        active = isDownloaded || isAlreadyInLocal,
                        onClick = {
                            if (downloadProgress == null) {
                                onToggleDownload()
                                onDismiss()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Daftar Aksi Lengkap dalam satu blok tonal borderless Apple-Clean
            if (actionEntries.isNotEmpty()) {
                MupaAppleTonalSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        actionEntries.forEachIndexed { idx, (icon, label, tintAndAction) ->
                            val (itemTint, action) = tintAndAction
                            ContextActionItem(
                                icon = icon,
                                label = label,
                                tint = itemTint,
                                onClick = action,
                            )
                            if (idx < actionEntries.lastIndex) {
                                MupaHairlineDivider(startIndent = 46.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextQuickTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .mupaTactilePress(interaction, pressedScale = 0.955f)
            .clip(RoundedCornerShape(16.dp))
            .background(mupaAppleTonalFill(strong = active))
            .then(
                if (active) {
                    Modifier.background(accent.copy(alpha = 0.14f))
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            ),
            color = if (active) accent else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ContextActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .mupaTactilePress(interaction, pressedScale = 0.985f)
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp),
        )
    }
}
