package com.xeno.mupa.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Penjelajahan pustaka, pencarian suara, dan pemilihan lagu dari Android Auto serta pengendali media lain. */
@OptIn(UnstableApi::class)
internal open class MupaLibraryCallback(
    private val catalog: () -> MupaMediaCatalog,
    private val queueStore: () -> QueuePersistenceStore,
    private val scope: CoroutineScope,
) : MediaLibrarySession.Callback {

    /** Isi pustaka pengguna hanya untuk sistem, mobil, dan aplikasi ini sendiri. */
    protected open fun mayBrowse(session: MediaSession, controller: MediaSession.ControllerInfo): Boolean =
        controller.isTrusted ||
            session.isAutomotiveController(controller) ||
            session.isAutoCompanionController(controller)

    /** Jangan dimulai dari `super.onConnect()`: sejak Media3 1.11 isinya kosong, jadi semua tombol ditolak. */
    override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
        val full = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
        val commands = full.build().availableSessionCommands.buildUpon()
            .add(MupaPlaybackService.COMMAND_TOGGLE_FAVORITE)
            .add(MupaPlaybackService.COMMAND_TOGGLE_SHUFFLE)
            .build()
        return full.setAvailableSessionCommands(commands).build()
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        if (!mayBrowse(session, browser)) return denied()
        val extras = Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        }
        return Futures.immediateFuture(LibraryResult.ofItem(rootItem(), LibraryParams.Builder().setExtras(extras).build()))
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> {
        if (!mayBrowse(session, browser)) return denied()
        return future {
            val item = when (val id = MupaBrowseId.parse(mediaId)) {
                null -> null
                MupaBrowseId.Root -> rootItem()
                is MupaBrowseId.Folder -> catalog().sections().firstOrNull { it.id == id.folderId }?.let(::folderItem)
                is MupaBrowseId.Song -> tracksOf(id.folderId).firstOrNull { it.id == id.trackId }?.let { songItem(id.folderId, it) }
            }
            if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (!mayBrowse(session, browser)) return denied()
        return future {
            val children = when (val id = MupaBrowseId.parse(parentId)) {
                MupaBrowseId.Root -> catalog().sections().browsePage(page, pageSize).map(::folderItem)
                is MupaBrowseId.Folder -> catalog().contents(id.folderId)?.let { contents ->
                    // Sampul didaftarkan saat item dibuat, jadi hanya halaman yang diminta yang diubah.
                    (contents.folders + contents.tracks).browsePage(page, pageSize).map { entry ->
                        if (entry is Track) songItem(id.folderId, entry) else folderItem(entry as MupaMediaCatalog.Folder)
                    }
                }
                else -> null
            }
            if (children != null) {
                LibraryResult.ofItemList(ImmutableList.copyOf(children), params)
            } else {
                LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            }
        }
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> {
        if (!mayBrowse(session, browser)) return denied()
        scope.launch {
            val count = runSuspendCatching { catalog().search(query).size }.getOrDefault(0)
            session.notifySearchResultChanged(browser, query, count, params)
        }
        return Futures.immediateFuture(LibraryResult.ofVoid())
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        if (!mayBrowse(session, browser)) return denied()
        return future {
            val folderId = MupaBrowseId.SEARCH_FOLDER_PREFIX + query
            val items = catalog().search(query).browsePage(page, pageSize).map { songItem(folderId, it) }
            LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
        }
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> {
        // Layar Mupa sendiri selalu mengirim lagu lengkap dengan alamatnya.
        if (mediaItems.all { it.localConfiguration != null }) return Futures.immediateFuture(mediaItems)
        if (!mayBrowse(mediaSession, controller)) return Futures.immediateFailedFuture(SecurityException())
        return future {
            MupaMediaSessionBridge.markQueueEditedByService()
            mediaItems.flatMap { item ->
                if (item.localConfiguration != null) listOf(item) else resolve(item).justThePickedOne()
            }.toMutableList()
        }
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val only = mediaItems.singleOrNull()
        if (only == null || only.localConfiguration != null) {
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
        if (!mayBrowse(mediaSession, controller)) return Futures.immediateFailedFuture(SecurityException())
        return future {
            val picked = resolve(only)
            // Daftar kosong akan menghapus antrean yang sedang diputar.
            if (picked.tracks.isEmpty()) throw UnsupportedOperationException("Lagu tidak ditemukan")
            MupaMediaSessionBridge.markQueueEditedByService()
            MediaSession.MediaItemsWithStartPosition(picked.tracks.map { it.toQueueItem() }, picked.startIndex, startPositionMs)
        }
    }

    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = future {
        val saved = queueStore().load()?.takeIf { it.items.isNotEmpty() }
            ?: throw UnsupportedOperationException("Belum ada antrean tersimpan")
        catalog().prepareOfflineSongs()
        MupaMediaSessionBridge.markQueueEditedByService()
        MediaSession.MediaItemsWithStartPosition(
            saved.items.map { it.toQueueItem() },
            saved.currentIndex.coerceIn(0, saved.items.lastIndex),
            saved.positionMs,
        )
    }

    internal class Picked(val tracks: List<Track>, val startIndex: Int)

    private fun Picked.justThePickedOne(): List<MediaItem> = listOfNotNull(tracks.getOrNull(startIndex)?.toQueueItem())

    internal suspend fun resolve(item: MediaItem): Picked {
        val id = MupaBrowseId.parse(item.mediaId)
        if (id is MupaBrowseId.Song) {
            val tracks = tracksOf(id.folderId)
            val index = tracks.indexOfFirst { it.id == id.trackId }
            return if (index >= 0) Picked(tracks, index) else Picked(emptyList(), 0)
        }
        if (id is MupaBrowseId.Folder) return Picked(tracksOf(id.folderId), 0)
        val query = item.requestMetadata.searchQuery ?: return Picked(emptyList(), 0)
        return Picked(if (query.isBlank()) catalog().somethingToPlay() else catalog().search(query), 0)
    }

    private suspend fun tracksOf(folderId: String): List<Track> =
        if (folderId.startsWith(MupaBrowseId.SEARCH_FOLDER_PREFIX)) {
            catalog().search(folderId.removePrefix(MupaBrowseId.SEARCH_FOLDER_PREFIX))
        } else {
            catalog().contents(folderId)?.tracks.orEmpty()
        }

    private fun rootItem(): MediaItem = browsable(MupaBrowseId.Root, title = "Mupa")

    private fun folderItem(folder: MupaMediaCatalog.Folder): MediaItem =
        browsable(MupaBrowseId.Folder(folder.id), folder.title, folder.subtitle, folder.artworkUrl)

    private fun browsable(id: MupaBrowseId, title: String, subtitle: String? = null, artworkUrl: String? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.encode())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setArtworkUri(artworkUrl?.let { catalog().shareableArtwork(it) })
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build(),
            )
            .build()

    private fun songItem(folderId: String, track: Track): MediaItem = MediaItem.Builder()
        .setMediaId(MupaBrowseId.Song(folderId, track.id).encode())
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artistName)
                .setAlbumTitle(track.albumTitle)
                .setArtworkUri(track.artworkUrl?.let { catalog().shareableArtwork(it) })
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                .build(),
        )
        .build()

    private fun <T : Any> denied(): ListenableFuture<LibraryResult<T>> =
        Futures.immediateFuture(LibraryResult.ofError<T>(SessionError.ERROR_PERMISSION_DENIED))

    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        val job = scope.launch {
            try {
                result.set(block())
            } catch (error: Throwable) {
                result.setException(error)
                if (error is kotlinx.coroutines.CancellationException) throw error
            }
        }
        // Layanan yang ditutup membatalkan scope sebelum blok sempat berjalan; penunggu tetap harus dijawab.
        job.invokeOnCompletion { if (!result.isDone) result.cancel(false) }
        return result
    }
}

internal fun Track.toQueueItem(): MediaItem = MupaPlaybackService.buildMediaItem(
    trackId = id,
    title = title,
    artist = artistName,
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    durationMs = durationMs,
)

internal fun PersistedQueueItem.toQueueItem(): MediaItem = MupaPlaybackService.buildMediaItem(
    trackId = id,
    title = title,
    artist = artistName,
    albumTitle = albumTitle,
    artworkUrl = artworkUrl,
    localContentUri = mediaUri,
    durationMs = durationMs,
)

/** Lagu dari item antrean, untuk dipakai saat layar aplikasi tidak terbuka. */
internal fun MediaItem.toTrack(): Track = Track(
    id = mediaId,
    title = mediaMetadata.title?.toString().orEmpty(),
    artistName = mediaMetadata.artist?.toString().orEmpty(),
    albumTitle = mediaMetadata.albumTitle?.toString(),
    artworkUrl = mediaMetadata.artworkUri?.toString(),
    sourceType = if (mediaId.startsWith("content://")) AudioSourceType.LOCAL else AudioSourceType.STREAMING,
)
