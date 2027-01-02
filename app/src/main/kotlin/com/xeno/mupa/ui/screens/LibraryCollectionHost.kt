package com.xeno.mupa.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaTextField
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.QueueSource
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.playlists.MupaSavedCollection
import com.xeno.mupa.data.playlists.MupaUserPlaylist
import com.xeno.mupa.data.playlists.SmartPlaylist
import com.xeno.mupa.data.playlists.isAutoOfflinePlaylistId
import com.xeno.mupa.data.playlists.isSmartPlaylistId
import com.xeno.mupa.ui.collection.CollectionActions
import com.xeno.mupa.ui.collection.CollectionContent
import com.xeno.mupa.ui.collection.CollectionMenuItem
import com.xeno.mupa.ui.collection.CollectionPage
import com.xeno.mupa.ui.collection.CollectionPageState
import com.xeno.mupa.ui.collection.LocalCollectionPage

/** Album yang disusun dari lagu tersimpan. Ia tidak punya id sendiri, jadi dikenali dari judul dan artisnya. */
internal fun songAlbumId(title: String, artist: String): String = "album:${title.trim().lowercase()}|${artist.trim().lowercase()}"

private fun Track.songAlbumId(): String? = albumTitle?.takeIf { it.isNotBlank() }?.let { songAlbumId(it, artistName) }

/** Playlist milik sendiri: boleh diisi, diurutkan, dan diganti namanya. Yang pintar dan yang otomatis terisi sendiri. */
internal fun MupaUserPlaylist.isOwn(): Boolean = !isSmartPlaylistId(id) && !isAutoOfflinePlaylistId(id)

/**
 * Halaman playlist dan album di atas Pustaka. Terpisah dari [LibraryScreen] supaya membuka sebuah halaman tidak ikut menyusun
 * ulang seluruh Pustaka tepat saat sampulnya mulai terbang.
 */
@Composable
internal fun LibraryCollectionHost(
    page: CollectionPageState,
    playlists: List<MupaUserPlaylist>,
    uiState: LibraryUiState,
    stripArtistName: Boolean,
    playingTrackId: String?,
    contentPadding: PaddingValues,
    onPlay: (List<Track>, Int) -> Unit,
    onShuffle: ((List<Track>, QueueSource) -> Unit)?,
    onDownload: (List<Track>) -> Unit,
    onTrackMore: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddSongs: (String) -> Unit,
    onEditRules: (SmartPlaylist) -> Unit,
    onMoveTrack: (String, Int, Int) -> Unit,
    onTogglePinPlaylist: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onPickCover: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onTogglePinSaved: (String) -> Unit,
    onCopySaved: (MupaSavedCollection) -> Unit,
    onRemoveSaved: (String) -> Unit,
) {
    val id = page.shownId
    val playlist = remember(id, playlists) { playlists.firstOrNull { it.id == id } }
    val saved = remember(id, uiState.savedCollections) { uiState.savedCollections.firstOrNull { it.id == id } }
    val albumTracks = remember(id, uiState.tracks) { if (id?.startsWith("album:") == true) uiState.tracks.filter { it.songAlbumId() == id } else emptyList() }
    val downloads = remember(uiState.activeDownloads) { uiState.activeDownloads.associate { it.track.id to it.status } }
    var isReordering by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<MupaUserPlaylist?>(null) }
    LaunchedEffect(page.isOpen) { if (!page.isOpen) isReordering = false }

    val shuffled: (List<Track>) -> Unit = { tracks ->
        val name = playlist?.name ?: saved?.title ?: albumTracks.firstOrNull()?.albumTitle
        if (onShuffle != null) onShuffle(tracks, QueueSource.PlaylistOrAlbum(id.orEmpty(), name.orEmpty())) else onPlay(tracks.shuffled(), 0)
    }
    fun actions(
        addSongs: (() -> Unit)? = null,
        editRules: (() -> Unit)? = null,
        move: ((Int, Int) -> Unit)? = null,
        menu: List<CollectionMenuItem> = emptyList(),
    ) = CollectionActions(onPlay, shuffled, onDownload, onTrackMore, onPlayNext, onAddToQueue, addSongs, editRules, move, menu)

    val shown: Pair<CollectionContent, CollectionActions>? = when {
        playlist != null -> {
            val isOwn = playlist.isOwn()
            val rules = uiState.customSmartPlaylists.firstOrNull { it.id == playlist.id }
            CollectionContent(
                id = playlist.id,
                title = playlist.name,
                about = when {
                    isSmartPlaylistId(playlist.id) -> smartSummary(playlist.id, uiState.customSmartPlaylists)
                    !isOwn -> mupaTr("Terisi sendiri dari unduhanmu", "Fills itself from your downloads", "根据你的下载自动生成")
                    else -> ""
                },
                kind = if (isSmartPlaylistId(playlist.id)) mupaTr("Playlist Pintar", "Smart Playlist", "智能歌单") else "",
                ownCover = playlist.customCoverPath,
                tracks = playlist.tracks,
                emptyText = if (isOwn) {
                    mupaTr("Tambahkan dari sini, atau dari menu lagu mana saja", "Add some here, or from any song's menu", "在此添加，或从任意歌曲的菜单中添加")
                } else {
                    mupaTr("Terisi sendiri begitu ada lagu yang memenuhi syaratnya", "Fills itself as soon as a song matches its rules", "有符合条件的歌曲后会自动加入")
                },
            ) to actions(
                addSongs = { onAddSongs(playlist.id) }.takeIf { isOwn },
                editRules = rules?.let { { onEditRules(it) } },
                move = { from: Int, to: Int -> onMoveTrack(playlist.id, from, to) }.takeIf { isOwn },
                menu = if (!isOwn) emptyList() else buildList {
                    add(pinItem(playlist.isPinned) { onTogglePinPlaylist(playlist.id) })
                    add(CollectionMenuItem(Icons.Rounded.Edit, mupaText("Ubah nama", "Rename", "重命名")) { renaming = playlist })
                    add(CollectionMenuItem(Icons.Rounded.Image, mupaText("Ganti sampul", "Change cover", "更换封面")) { onPickCover(playlist.id) })
                    if (playlist.tracks.size > 1) {
                        add(CollectionMenuItem(Icons.Rounded.SwapVert, mupaText("Atur urutan lagu", "Reorder songs", "调整歌曲顺序")) { isReordering = true })
                    }
                    add(
                        CollectionMenuItem(Icons.Rounded.DeleteOutline, mupaText("Hapus playlist", "Delete playlist", "删除歌单"), isDanger = true) {
                            page.close(canFly = false)
                            onDeletePlaylist(playlist.id)
                        },
                    )
                },
            )
        }
        saved != null -> CollectionContent(
            id = saved.id,
            title = saved.title,
            about = listOfNotNull(saved.subtitle.ifBlank { null }, saved.releaseYear?.takeIf { it.isNotBlank() && it !in saved.subtitle }).joinToString(", "),
            ownCover = saved.artworkUrl,
            tracks = saved.tracks,
        ) to actions(
            menu = buildList {
                add(pinItem(saved.isPinned) { onTogglePinSaved(saved.id) })
                if (saved.isPublicPlaylist) {
                    add(CollectionMenuItem(Icons.Rounded.ContentCopy, mupaText("Salin ke playlist sendiri", "Copy to my playlists", "复制到我的歌单")) { onCopySaved(saved) })
                }
                add(
                    CollectionMenuItem(Icons.Rounded.DeleteOutline, mupaText("Hapus dari Pustaka", "Remove from Library", "从曲库移除"), isDanger = true) {
                        page.close(canFly = false)
                        onRemoveSaved(saved.id)
                    },
                )
            },
        )
        albumTracks.isNotEmpty() -> CollectionContent(
            id = id.orEmpty(),
            title = albumTracks.first().albumTitle.orEmpty().trim(),
            about = albumTracks.first().artistName.trim(),
            ownCover = albumTracks.firstNotNullOfOrNull { it.artworkUrl },
            tracks = albumTracks,
        ) to actions()
        else -> null
    }

    CollectionPage(
        page = page,
        content = shown?.first,
        actions = shown?.second,
        offlineTrackIds = uiState.offlineTrackIds,
        downloads = downloads,
        playingTrackId = playingTrackId,
        stripArtistName = stripArtistName,
        contentPadding = contentPadding,
        isReordering = isReordering,
        onReorderingChange = { isReordering = it },
    )

    renaming?.let { target ->
        LibraryNameDialog(
            title = mupaTr("Ubah nama", "Rename", "重命名"),
            name = target.name,
            onSave = { onRename(target.id, it) },
            onDismiss = { renaming = null },
        )
    }
}

private fun pinItem(isPinned: Boolean, onClick: () -> Unit) = CollectionMenuItem(
    Icons.Rounded.PushPin,
    if (isPinned) mupaText("Lepas dari atas", "Unpin", "取消置顶") else mupaText("Sematkan di atas", "Pin to top", "置顶"),
    onClick = onClick,
)

/** Pustaka di belakang halaman yang terbuka: mundur sedikit, dan tidak digambar atau dibaca TalkBack selama tertutup penuh. */
@Composable
internal fun LibraryBehindPage(page: CollectionPageState, modifier: Modifier, front: @Composable () -> Unit, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCollectionPage provides page) {
        Box(modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(page) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press) page.lastTouch = event.changes.first().position
                            }
                        }
                    }
                    .then(if (page.isOpen) Modifier.clearAndSetSemantics {} else Modifier)
                    .graphicsLayer {
                        scaleX = page.behindScale
                        scaleY = page.behindScale
                    }
                    .drawWithContent { if (page.isMoving || !page.isOpen) drawContent() },
            ) { content() }
            front()
        }
    }
}

@Composable
internal fun LibraryNameDialog(title: String, name: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf(name) }
    fun save() {
        if (typed.isBlank()) return
        onSave(typed.trim())
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            MupaTextField(
                value = typed,
                onValueChange = { typed = it },
                placeholder = mupaTr("Nama playlist", "Playlist name", "歌单名称"),
                onSubmit = ::save,
            )
        },
        confirmButton = { MupaPrimaryButton(text = mupaTr("Simpan", "Save", "保存"), onClick = ::save, enabled = typed.isNotBlank()) },
        dismissButton = { MupaTextButton(text = mupaTr("Batal", "Cancel", "取消"), onClick = onDismiss) },
    )
}
