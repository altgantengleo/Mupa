package com.xeno.mupa.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.data.local.LocalImportProgress

@Composable
internal fun LibrarySort.localizedLabel(): String = when (this) {
    LibrarySort.RECENT -> mupaTr(id = "Terbaru", en = "Recent", zh = "最近")
    LibrarySort.TITLE_ASC -> mupaTr(id = "A–Z", en = "A–Z", zh = "A–Z")
    LibrarySort.ARTIST -> mupaTr(id = "Artis", en = "Artist", zh = "艺人")
    LibrarySort.MOST_PLAYED -> mupaTr(id = "Sering diputar", en = "Most Played", zh = "最多播放")
}

@Composable
internal fun LibraryFilterChip.localizedLabel(): String = when (this) {
    LibraryFilterChip.ALL -> mupaTr(id = "Semua", en = "All", zh = "全部")
    LibraryFilterChip.DOWNLOADS -> mupaTr(id = "Unduhan", en = "Downloads", zh = "下载")
    LibraryFilterChip.FOLDERS -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
    LibraryFilterChip.PLAYLISTS -> mupaTr(id = "Playlist", en = "Playlists", zh = "歌单")
    LibraryFilterChip.ARTISTS -> mupaTr(id = "Artis", en = "Artists", zh = "艺人")
    LibraryFilterChip.ALBUMS -> mupaTr(id = "Album", en = "Albums", zh = "专辑")
    LibraryFilterChip.SONGS -> mupaTr(id = "Lagu", en = "Songs", zh = "歌曲")
}

@Composable
internal fun localizeOfflineSourceBadge(badge: String): String = when (badge) {
    "Unduhan · Folder" -> mupaTr(id = "Unduhan · Folder", en = "Downloads · Folders", zh = "下载 · 文件夹")
    "Unduhan" -> mupaTr(id = "Unduhan", en = "Downloads", zh = "已下载")
    "Folder" -> mupaTr(id = "Folder", en = "Folders", zh = "文件夹")
    else -> badge
}

@Composable
internal fun localizeCollectionType(type: String): String = when (type.lowercase()) {
    "album" -> mupaTr(id = type, en = "Album", zh = "专辑")
    "playlist" -> mupaTr(id = type, en = "Playlist", zh = "歌单")
    "single" -> mupaTr(id = type, en = "Single", zh = "单曲")
    else -> type
}

@Composable
internal fun LibraryImportStatusCard(importProgress: LocalImportProgress) {
    MupaAppleTonalSurface(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (importProgress.isRunning) {
                val total = importProgress.total.coerceAtLeast(1)
                Text(
                    text = mupaTr(
                        id = "Mengimpor lagu lokal (${importProgress.processed}/$total)...",
                        en = "Importing local songs (${importProgress.processed}/$total)...",
                        zh = "正在导入本地歌曲 (${importProgress.processed}/$total)...",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LinearProgressIndicator(
                    progress = { importProgress.processed.toFloat() / total.toFloat() },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = mupaAppleTonalFill(strong = true),
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                )
            } else if (!importProgress.message.isNullOrBlank()) {
                Text(
                    text = importProgress.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun LibraryLinkImportDialog(
    uiState: LibraryUiState,
    linkImportInput: String,
    onLinkInputChange: (String) -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                mupaTr(id = "Impor dari tautan", en = "Import from a link", zh = "从链接导入"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = mupaTr(
                        id = "Tempel tautan playlist atau album yang bisa dibuka umum. Tidak perlu masuk akun.",
                        en = "Paste a public playlist or album link. No sign-in needed.",
                        zh = "粘贴公开的歌单或专辑链接，无需登录。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MupaTextField(
                    value = linkImportInput,
                    onValueChange = onLinkInputChange,
                    placeholder = "https://open.spotify.com/…",
                    isSingleLine = false,
                    isEnabled = !uiState.isImportingPlaylistLink,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                )
                if (uiState.isImportingPlaylistLink) {
                    LinearProgressIndicator(
                        progress = { uiState.playlistImportProgress },
                        modifier = Modifier.fillMaxWidth().clip(MupaRadii.Pill),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                uiState.playlistImportStatus?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                uiState.playlistImportError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            MupaPrimaryButton(
                text = if (uiState.isImportingPlaylistLink) {
                    mupaTr(id = "Mengimpor...", en = "Importing...", zh = "导入中...")
                } else {
                    mupaTr(id = "Impor", en = "Import", zh = "导入")
                },
                enabled = !uiState.isImportingPlaylistLink && linkImportInput.isNotBlank(),
                onClick = onImport,
            )
        },
        dismissButton = {
            if (!uiState.isImportingPlaylistLink) MupaTextButton(text = mupaTr(id = "Tutup", en = "Close", zh = "关闭"), onClick = onDismiss)
        },
    )
}

@Composable
internal fun LibraryClearDownloadsDialog(
    offlineTracksCount: Int,
    offlineTotalBytes: Long,
    onConfirmClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                mupaTr(id = "Hapus Semua Unduhan?", en = "Delete All Downloads?", zh = "删除全部下载？"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            val mb = String.format(java.util.Locale.US, "%.1f MB", offlineTotalBytes / (1024.0 * 1024.0))
            Text(
                text = mupaTr(
                    id = "$offlineTracksCount lagu offline ($mb) akan dihapus dari penyimpanan perangkat.",
                    en = "$offlineTracksCount offline songs ($mb) will be removed from device storage.",
                    zh = "$offlineTracksCount 首离线歌曲（$mb）将从设备存储中删除。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            MupaPrimaryButton(
                text = mupaTr(id = "Hapus Semua", en = "Delete All", zh = "全部删除"),
                onClick = onConfirmClear,
            )
        },
        dismissButton = {
            MupaTextButton(
                text = mupaTr(id = "Batal", en = "Cancel", zh = "取消"),
                onClick = onDismiss,
            )
        },
    )
}
