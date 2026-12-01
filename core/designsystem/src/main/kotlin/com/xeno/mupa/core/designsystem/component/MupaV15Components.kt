package com.xeno.mupa.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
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
                    contentDescription = "Opsi lainnya",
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
 * Bottom Sheet aksi lagu seragam lintas Pustaka, Cari, dan Beranda (v1.5).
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
    removeLabel: String = "Hapus dari pustaka lokal",
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MupaArtworkBox(
                    artworkUrl = artworkUrl,
                    contentDescription = title,
                    size = 50.dp,
                    shape = MupaRadii.ArtworkSmall,
                    iconSize = 20.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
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
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(4.dp))

            if (onAddToPlaylist != null) {
                ContextActionItem(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Tambahkan ke Playlist",
                    onClick = {
                        onAddToPlaylist()
                        onDismiss()
                    },
                )
            }
            if (onToggleDownload != null) {
                val dlLabel = when {
                    downloadProgress != null -> "Mengunduh ${(downloadProgress * 100).toInt().coerceIn(1, 99)}%..."
                    isDownloaded -> "Tersimpan Offline (Hapus Unduhan)"
                    isAlreadyInLocal -> "Sudah Ada di Perangkat (Impor Lokal)"
                    else -> "Simpan Offline (Unduh)"
                }
                val dlIcon = if (isDownloaded || isAlreadyInLocal) {
                    Icons.Rounded.DownloadDone
                } else {
                    Icons.Rounded.DownloadForOffline
                }
                val dlTint = when {
                    isDownloaded -> MaterialTheme.colorScheme.primary
                    isAlreadyInLocal -> MupaPalette.WarmAmber
                    else -> MaterialTheme.colorScheme.onSurface
                }
                ContextActionItem(
                    icon = dlIcon,
                    label = dlLabel,
                    tint = dlTint,
                    onClick = {
                        if (downloadProgress == null) {
                            onToggleDownload()
                            onDismiss()
                        }
                    },
                )
            }
            if (onPlayNext != null) {
                ContextActionItem(
                    icon = Icons.Rounded.QueuePlayNext,
                    label = "Putar berikutnya",
                    onClick = {
                        onPlayNext()
                        onDismiss()
                    },
                )
            }
            if (onAddToQueue != null) {
                ContextActionItem(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Tambahkan ke antrean",
                    onClick = {
                        onAddToQueue()
                        onDismiss()
                    },
                )
            }
            ContextActionItem(
                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                label = if (isFavorite) "Hapus dari Favorit" else "Simpan ke Favorit",
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                onClick = {
                    onToggleFavorite()
                    onDismiss()
                },
            )
            if (onOpenArtist != null) {
                ContextActionItem(
                    icon = Icons.Rounded.Person,
                    label = "Lihat profil artis",
                    onClick = {
                        onOpenArtist()
                        onDismiss()
                    },
                )
            }
            if (onRemoveLocal != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                ContextActionItem(
                    icon = Icons.Rounded.DeleteOutline,
                    label = removeLabel,
                    tint = MaterialTheme.colorScheme.primary,
                    onClick = {
                        onRemoveLocal()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun ContextActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(MupaRadii.ArtworkSmall)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
