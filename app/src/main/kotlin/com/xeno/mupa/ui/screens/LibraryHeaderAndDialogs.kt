package com.xeno.mupa.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalSurface
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaGlassIconButton
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSourceSwitch
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTrackRow
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.TrackDisplayRules
import com.xeno.mupa.data.local.LocalImportProgress
import com.xeno.mupa.data.offline.OfflineArtistGrouping
import com.xeno.mupa.data.playlists.MupaSavedCollection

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

/**
 * Kapsul pencarian tonal lembut borderless iOS 26 (dipakai di Header Pustaka, Sub-halaman, Favorit & Unduhan).
 */
@Composable
internal fun LibraryAppleTonalSearchCapsule(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClose: (() -> Unit)? = null,
) {
    val fieldMod = if (focusRequester != null) {
        modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
    } else {
        modifier.fillMaxWidth()
    }
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        modifier = fieldMod,
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { }),
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(CircleShape)
                    .background(mupaAppleTonalFill(strong = true))
                    .padding(
                        start = if (onClose != null) 4.dp else 14.dp,
                        end = if (query.isNotEmpty()) 4.dp else 14.dp,
                    ),
            ) {
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = mupaTr(id = "Tutup pencarian", en = "Close search", zh = "关闭搜索"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = mupaTr(id = "Hapus kata kunci", en = "Clear query", zh = "清除关键词"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
    )
}

/**
 * Header Pustaka bergaya **Hybrid Cepat Apple-Clean** (di dalam LazyColumn agar ikut scroll alami, BUKAN sticky overlay):
 * - Baris atas: `MupaSourceSwitch` (Awan/Ponsel) + tombol kaca bulat (Cari inline, Spotify bila streaming, Urutkan, `+` Buat Playlist).
 * - Baris judul: `MupaAppleLargeTitle` ("Pustaka") + toggle Grid/List kaca bulat.
 * - Kapsul pencarian inline borderless (saat dibuka).
 * - Baris chip filter horizontal 1-ketuk (`Semua · Unduhan · Playlist · Artis · Album · Lagu` + `Folder` saat Lokal)
 *   menggunakan `MupaAppleTonalPill` borderless + trailing fade mask `28.dp` (`BlendMode.DstIn`).
 */
@Composable
internal fun LibraryHeaderSection(
    uiState: LibraryUiState,
    isInlineSearchOpen: Boolean,
    inlineSearchQuery: String,
    searchFocusRequester: FocusRequester,
    showSpotifyHeaderBtn: Boolean,
    showLibraryContent: Boolean,
    visibleChips: List<LibraryFilterChip>,
    effectiveActiveFilter: LibraryFilterChip,
    isGridView: Boolean,
    initialChipScrollPx: Int,
    onChipScrollOffsetChange: (Int) -> Unit,
    onToggleInlineSearch: () -> Unit,
    onInlineSearchQueryChange: (String) -> Unit,
    onCloseInlineSearch: () -> Unit,
    onOpenSpotifyImport: () -> Unit,
    onOpenFilterSheet: () -> Unit,
    onToggleGridView: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onSwitchSource: (AudioSourceType) -> Unit,
    onSelectFilterChip: (LibraryFilterChip) -> Unit,
) {
    val supportsSort = showLibraryContent && effectiveActiveFilter != LibraryFilterChip.FOLDERS

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MupaSourceSwitch(
                activeSource = uiState.activeSource,
                onSwitch = onSwitchSource,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                MupaGlassIconButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = if (isInlineSearchOpen) {
                        mupaTr(id = "Tutup pencarian pustaka", en = "Close library search", zh = "关闭曲库搜索")
                    } else {
                        mupaTr(id = "Cari di pustaka", en = "Search library", zh = "搜索曲库")
                    },
                    active = isInlineSearchOpen,
                    onClick = onToggleInlineSearch,
                )
                if (supportsSort) {
                    MupaGlassIconButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = mupaTr(id = "Urutkan & Filter", en = "Sort & Filter", zh = "排序与筛选"),
                        active = uiState.favoritesOnlyInList,
                        onClick = onOpenFilterSheet,
                    )
                }
                if (uiState.activeSource == AudioSourceType.STREAMING && showSpotifyHeaderBtn) {
                    MupaGlassIconButton(
                        icon = Icons.Rounded.CloudSync,
                        contentDescription = mupaTr(id = "Impor dari Spotify", en = "Import from Spotify", zh = "从 Spotify 导入"),
                        tint = Color(0xFF34D399),
                        onClick = onOpenSpotifyImport,
                    )
                }
                MupaGlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = mupaTr(id = "Buat playlist baru", en = "Create new playlist", zh = "创建新歌单"),
                    onClick = onCreatePlaylistClick,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MupaAppleLargeTitle(
                text = LocalMupaStrings.current.libraryTitle,
                modifier = Modifier.weight(1f),
            )
            if (showLibraryContent) {
                MupaGlassIconButton(
                    icon = if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                    contentDescription = if (isGridView) {
                        mupaTr(id = "Tampilan daftar", en = "List view", zh = "列表视图")
                    } else {
                        mupaTr(id = "Tampilan grid", en = "Grid view", zh = "网格视图")
                    },
                    active = isGridView,
                    onClick = onToggleGridView,
                )
            }
        }

        AnimatedVisibility(
            visible = isInlineSearchOpen,
            enter = expandVertically(
                animationSpec = MupaMotion.emphasizedTween(240),
                expandFrom = Alignment.Top,
            ) + fadeIn(animationSpec = MupaMotion.standardTween(160)),
            exit = shrinkVertically(
                animationSpec = MupaMotion.emphasizedTween(200),
                shrinkTowards = Alignment.Top,
            ) + fadeOut(animationSpec = MupaMotion.standardTween(140)),
        ) {
            LibraryAppleTonalSearchCapsule(
                query = inlineSearchQuery,
                onQueryChange = onInlineSearchQueryChange,
                placeholder = LocalMupaStrings.current.libraryInlineSearchPlaceholder,
                focusRequester = searchFocusRequester,
                onClose = onCloseInlineSearch,
            )
        }

        if (showLibraryContent) {
            val chipScrollState = remember(effectiveActiveFilter) { ScrollState(initial = initialChipScrollPx) }
            LaunchedEffect(chipScrollState) {
                snapshotFlow { chipScrollState.value }.collect { px ->
                    onChipScrollOffsetChange(px)
                }
            }
            val folderCount = uiState.connectedFolders.size +
                if (uiState.localTracksByFolder[OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY]?.isNotEmpty() == true) 1 else 0

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        val fadePx = 28.dp.toPx().coerceAtMost(size.width * 0.25f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startX = size.width - fadePx,
                                endX = size.width,
                            ),
                            topLeft = Offset(size.width - fadePx, 0f),
                            size = Size(fadePx, size.height),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .horizontalScroll(chipScrollState),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleChips.forEach { chip ->
                    val label = when (chip) {
                        LibraryFilterChip.DOWNLOADS -> when {
                            uiState.activeDownloads.isNotEmpty() -> mupaTr(
                                id = "Unduhan · ↓${uiState.activeDownloads.size}",
                                en = "Downloads · ↓${uiState.activeDownloads.size}",
                                zh = "下载 · ↓${uiState.activeDownloads.size}",
                            )
                            uiState.offlineTracks.isNotEmpty() -> mupaTr(
                                id = "Unduhan (${uiState.offlineTracks.size})",
                                en = "Downloads (${uiState.offlineTracks.size})",
                                zh = "下载 (${uiState.offlineTracks.size})",
                            )
                            else -> chip.localizedLabel()
                        }
                        LibraryFilterChip.FOLDERS -> if (folderCount > 0) {
                            mupaTr(id = "Folder ($folderCount)", en = "Folders ($folderCount)", zh = "文件夹 ($folderCount)")
                        } else {
                            chip.localizedLabel()
                        }
                        else -> chip.localizedLabel()
                    }
                    MupaAppleTonalPill(
                        label = label,
                        selected = chip == effectiveActiveFilter,
                        onClick = { onSelectFilterChip(chip) },
                    )
                }
                Spacer(modifier = Modifier.width(20.dp))
            }
        }
    }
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
                mupaTr(id = "Impor Playlist dari Link", en = "Import Playlist from Link", zh = "通过链接导入歌单"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = mupaTr(
                        id = "Tempel link playlist/album publik dari Spotify, Deezer, Apple Music, YouTube Music, atau SoundCloud (tanpa login).",
                        en = "Paste a public playlist or album link from Spotify, Deezer, Apple Music, YouTube Music, or SoundCloud (no login required).",
                        zh = "粘贴 Spotify、Deezer、Apple Music、YouTube Music 或 SoundCloud 的公开歌单/专辑链接（无需登录）。",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = linkImportInput,
                    onValueChange = onLinkInputChange,
                    placeholder = { Text("https://open.spotify.com/playlist/...") },
                    singleLine = false,
                    maxLines = 3,
                    enabled = !uiState.isImportingPlaylistLink,
                    modifier = Modifier.fillMaxWidth(),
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
            MupaTextButton(
                text = mupaTr(id = "Tutup", en = "Close", zh = "关闭"),
                onClick = onDismiss,
            )
        },
    )
}

@Composable
internal fun LibraryNewPlaylistDialog(
    activeSource: AudioSourceType,
    newPlaylistName: String,
    onNameChange: (String) -> Unit,
    onOpenLinkImport: () -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = {
            Text(
                mupaTr(id = "Playlist Baru", en = "New Playlist", zh = "新建歌单"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = onNameChange,
                    placeholder = {
                        Text(mupaTr(id = "Nama playlist...", en = "Playlist name...", zh = "歌单名称..."))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (activeSource == AudioSourceType.STREAMING) {
                    MupaAppleTonalSurface(
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLinkImport),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mupaTr(
                                        id = "Impor dari Link Publik",
                                        en = "Import from Public Link",
                                        zh = "从公开链接导入",
                                    ),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Spotify, Apple Music, Deezer, YTM, SoundCloud",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            MupaPrimaryButton(
                text = mupaTr(id = "Buat", en = "Create", zh = "创建"),
                onClick = onCreate,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibrarySavedCollectionSheet(
    saved: MupaSavedCollection,
    stripArtistName: Boolean,
    currentPlayingTrackId: String?,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit,
    onPlayTrack: (List<Track>, Int) -> Unit,
    onDownloadTracks: (List<Track>) -> Unit,
    onClone: () -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MupaArtworkBox(
                    artworkUrl = saved.artworkUrl,
                    contentDescription = saved.title,
                    size = 72.dp,
                    shape = RoundedCornerShape(14.dp),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = mupaTr(
                            id = "${saved.collectionType.uppercase()} · ${saved.tracks.size} LAGU",
                            en = "${localizeCollectionType(saved.collectionType).uppercase()} · ${saved.tracks.size} SONGS",
                            zh = "${localizeCollectionType(saved.collectionType)} · ${saved.tracks.size} 首歌曲",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = saved.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (saved.subtitle.isNotBlank()) {
                        Text(
                            text = saved.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MupaGlassIconButton(
                        icon = Icons.Rounded.PushPin,
                        contentDescription = if (saved.isPinned) {
                            mupaTr(id = "Lepas pin", en = "Unpin", zh = "取消置顶")
                        } else {
                            mupaTr(id = "Sematkan ke puncak", en = "Pin to top", zh = "置顶")
                        },
                        active = saved.isPinned,
                        onClick = onTogglePin,
                    )
                    MupaGlassIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        contentDescription = mupaTr(id = "Hapus dari simpanan", en = "Remove from saved", zh = "取消保存"),
                        tint = MaterialTheme.colorScheme.error,
                        onClick = {
                            onRemove()
                            onDismiss()
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MupaAppleActionButton(
                    text = mupaTr(id = "Putar", en = "Play", zh = "播放"),
                    icon = Icons.Rounded.PlayArrow,
                    filledPrimary = true,
                    onClick = {
                        if (saved.tracks.isNotEmpty()) onPlayTrack(saved.tracks, 0)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                MupaAppleActionButton(
                    text = mupaTr(id = "Acak", en = "Shuffle", zh = "随机"),
                    icon = Icons.Rounded.Shuffle,
                    filledPrimary = false,
                    onClick = {
                        if (saved.tracks.isNotEmpty()) onPlayTrack(saved.tracks.shuffled(), 0)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                )
                MupaGlassIconButton(
                    icon = Icons.Rounded.DownloadForOffline,
                    contentDescription = mupaTr(id = "Unduh semua", en = "Download all", zh = "全部下载"),
                    tint = MaterialTheme.colorScheme.primary,
                    size = 44.dp,
                    onClick = { onDownloadTracks(saved.tracks) },
                )
                if (saved.isPublicPlaylist) {
                    MupaGlassIconButton(
                        icon = Icons.Rounded.ContentCopy,
                        contentDescription = mupaTr(
                            id = "Salin ke Playlist Saya",
                            en = "Copy to My Playlists",
                            zh = "复制到我的歌单",
                        ),
                        size = 44.dp,
                        onClick = {
                            onClone()
                            onDismiss()
                        },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(
                    items = saved.tracks,
                    key = { idx, tr -> "saved_col_trk_${idx}_${tr.id}" },
                ) { idx, tr ->
                    val disp = TrackDisplayRules.formatTrack(tr, stripArtistName)
                    MupaTrackRow(
                        title = disp.title,
                        subtitle = disp.subtitle,
                        durationText = disp.durationText,
                        artworkUrl = tr.artworkUrl ?: saved.artworkUrl,
                        isPlaying = tr.id == currentPlayingTrackId,
                        showHairlineDivider = idx < saved.tracks.lastIndex,
                        onClick = {
                            onPlayTrack(saved.tracks, idx)
                            onDismiss()
                        },
                        onMoreClick = { onTrackMore(tr) },
                        onSwipePlayNext = { onPlayNext(tr) },
                        onSwipeAddToQueue = { onAddToQueue(tr) },
                    )
                }
            }
        }
    }
}
