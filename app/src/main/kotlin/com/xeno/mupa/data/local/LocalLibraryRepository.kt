package com.xeno.mupa.data.local

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.local.db.LocalFolderDao
import com.xeno.mupa.data.local.db.LocalFolderEntity
import com.xeno.mupa.data.local.db.LocalTrackDao
import com.xeno.mupa.data.local.db.LocalTrackEntity
import com.xeno.mupa.data.local.db.PlaylistTrackCrossRef
import com.xeno.mupa.data.local.db.UserPlaylistDao
import com.xeno.mupa.data.local.db.UserPlaylistEntity
import com.xeno.mupa.streaming.api.runSuspendCatching
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class LocalImportSummary(
    val importedCount: Int = 0,
    val skippedDuplicateCount: Int = 0,
    val failedCount: Int = 0,
    val removedMissingCount: Int = 0,
)

data class LocalImportProgress(
    val isRunning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0,
    val lastSummary: LocalImportSummary? = null,
    val message: String? = null,
)

/**
 * Repository khusus Mode Lokal (Ponsel) berbasis SAF + Room (perbaikan B12).
 * - ZERO auto-scan MediaStore liar; lagu lokal hanya masuk melalui aksi Import Lagu / Import Folder.
 * - Menggunakan takePersistableUriPermission agar izin URI bertahan setelah restart aplikasi.
 * - Menghapus dari pustaka TIDAK pernah menghapus file asli di perangkat pengguna.
 */
@Singleton
class LocalLibraryRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val trackDao: LocalTrackDao,
    private val folderDao: LocalFolderDao,
    private val playlistDao: UserPlaylistDao,
) {
    private val extractor = LocalAudioMetadataExtractor(appContext)
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _importProgress = MutableStateFlow(LocalImportProgress())
    val importProgress: StateFlow<LocalImportProgress> = _importProgress.asStateFlow()

    init {
        // Mupa v3.6.0: Upgrade otomatis cover art lokal lama (300-512px) ke True HD (1200px / passthrough) di background
        backgroundScope.launch {
            upgradeLegacyLowResArtworkAsync()
        }
    }

    val localTracksFlow: Flow<List<Track>> = trackDao.observeAvailableTracks()
        .map { entities -> entities.map { it.toDomainTrack() } }

    /** Pemetaan folderTreeUri -> daftar lagu lokal di dalam folder tsb (Mupa v5.0.0 — zero migrasi DB!). */
    val localTracksByFolderFlow: Flow<Map<String, List<Track>>> = trackDao.observeAvailableTracks()
        .map { entities ->
            val grouped = LinkedHashMap<String, MutableList<Track>>()
            entities.forEach { entity ->
                val key = entity.folderTreeUri?.takeIf { it.isNotBlank() }
                    ?: com.xeno.mupa.data.offline.OfflineArtistGrouping.SINGLE_IMPORTS_FOLDER_KEY
                grouped.getOrPut(key) { mutableListOf() }.add(entity.toDomainTrack())
            }
            grouped
        }

    val localFoldersFlow: Flow<List<LocalFolderEntity>> = folderDao.observeFolders()

    fun observePlaylists(source: AudioSourceType): Flow<List<UserPlaylistEntity>> =
        playlistDao.observePlaylists(source.name)

    suspend fun getAllLocalTracks(): List<Track> = withContext(Dispatchers.IO) {
        trackDao.getAllAvailableTracks().map { it.toDomainTrack() }
    }

    suspend fun searchLocalTracks(query: String): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        val entities = if (trimmed.isEmpty()) {
            trackDao.getAllAvailableTracks()
        } else {
            trackDao.searchTracks(trimmed)
        }
        entities.map { it.toDomainTrack() }
    }

    /**
     * Import multi-file audio via OpenDocument + takePersistableUriPermission.
     */
    suspend fun importAudioFiles(uris: List<Uri>): LocalImportSummary = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext LocalImportSummary()
        _importProgress.value = LocalImportProgress(isRunning = true, processed = 0, total = uris.size)

        val existing = trackDao.getAllTracksIncludingMissing()
        val existingUris = existing.map { it.uriString }.toMutableSet()
        val existingFps = existing.map {
            LocalImportRules.fingerprintKey(it.title, it.durationMs, it.fileSizeBytes)
        }.toMutableSet()

        var imported = 0
        var skipped = 0
        var failed = 0
        val toInsert = mutableListOf<LocalTrackEntity>()

        uris.forEachIndexed { idx, uri ->
            takePersistableReadPermissionSafe(uri)
            val uriStr = uri.toString()
            if (uriStr in existingUris) {
                skipped++
            } else {
                extractor.extract(uri = uri).fold(
                    onSuccess = { entity ->
                        if (LocalImportRules.isDuplicate(
                                candidateUri = entity.uriString,
                                candidateTitle = entity.title,
                                candidateDurationMs = entity.durationMs,
                                candidateFileSize = entity.fileSizeBytes,
                                existingUris = existingUris,
                                existingFingerprints = existingFps,
                            )
                        ) {
                            skipped++
                        } else {
                            toInsert.add(entity)
                            existingUris.add(entity.uriString)
                            existingFps.add(
                                LocalImportRules.fingerprintKey(entity.title, entity.durationMs, entity.fileSizeBytes),
                            )
                            imported++
                        }
                    },
                    onFailure = { failed++ },
                )
            }
            _importProgress.value = LocalImportProgress(
                isRunning = true,
                processed = idx + 1,
                total = uris.size,
            )
        }

        if (toInsert.isNotEmpty()) {
            trackDao.upsertAll(toInsert)
        }

        val summary = LocalImportSummary(
            importedCount = imported,
            skippedDuplicateCount = skipped,
            failedCount = failed,
        )
        _importProgress.value = LocalImportProgress(
            isRunning = false,
            processed = uris.size,
            total = uris.size,
            lastSummary = summary,
            message = buildSummaryMessage(summary),
        )
        summary
    }

    /**
     * Import seluruh file audio di dalam folder terpilih (OpenDocumentTree) + simpan izin persisten.
     */
    suspend fun importAudioFolder(treeUri: Uri): LocalImportSummary = withContext(Dispatchers.IO) {
        takePersistableReadPermissionSafe(treeUri)
        val rootDoc = DocumentFile.fromTreeUri(appContext, treeUri)
            ?: return@withContext LocalImportSummary(failedCount = 1)

        val folderName = rootDoc.name ?: "Folder Musik"
        val audioDocs = mutableListOf<Pair<DocumentFile, ByteArray?>>()
        collectAudioDocumentsWithCover(rootDoc, audioDocs, maxDepth = 4)

        _importProgress.value = LocalImportProgress(isRunning = true, processed = 0, total = audioDocs.size)

        val existing = trackDao.getAllTracksIncludingMissing()
        val existingUris = existing.map { it.uriString }.toMutableSet()
        val existingFps = existing.map {
            LocalImportRules.fingerprintKey(it.title, it.durationMs, it.fileSizeBytes)
        }.toMutableSet()

        var imported = 0
        var skipped = 0
        var failed = 0
        val toInsert = mutableListOf<LocalTrackEntity>()

        audioDocs.forEachIndexed { idx, (doc, folderCoverBytes) ->
            val docUri = doc.uri
            val uriStr = docUri.toString()
            if (uriStr in existingUris) {
                skipped++
            } else {
                extractor.extract(
                    uri = docUri,
                    folderTreeUri = treeUri.toString(),
                    knownFileName = doc.name,
                    knownFileSize = doc.length(),
                    fallbackCoverBytes = folderCoverBytes,
                ).fold(
                    onSuccess = { entity ->
                        if (LocalImportRules.isDuplicate(
                                candidateUri = entity.uriString,
                                candidateTitle = entity.title,
                                candidateDurationMs = entity.durationMs,
                                candidateFileSize = entity.fileSizeBytes,
                                existingUris = existingUris,
                                existingFingerprints = existingFps,
                            )
                        ) {
                            skipped++
                        } else {
                            toInsert.add(entity)
                            existingUris.add(entity.uriString)
                            existingFps.add(
                                LocalImportRules.fingerprintKey(entity.title, entity.durationMs, entity.fileSizeBytes),
                            )
                            imported++
                        }
                    },
                    onFailure = { failed++ },
                )
            }
            _importProgress.value = LocalImportProgress(
                isRunning = true,
                processed = idx + 1,
                total = audioDocs.size,
            )
        }

        if (toInsert.isNotEmpty()) {
            trackDao.upsertAll(toInsert)
        }

        val now = System.currentTimeMillis()
        folderDao.upsert(
            LocalFolderEntity(
                treeUriString = treeUri.toString(),
                displayName = folderName,
                addedAtEpochMs = now,
                lastScannedEpochMs = now,
                trackCount = audioDocs.size,
            ),
        )

        val summary = LocalImportSummary(
            importedCount = imported,
            skippedDuplicateCount = skipped,
            failedCount = failed,
        )
        _importProgress.value = LocalImportProgress(
            isRunning = false,
            processed = audioDocs.size,
            total = audioDocs.size,
            lastSummary = summary,
            message = buildSummaryMessage(summary),
        )
        summary
    }

    /**
     * Pindai ulang semua folder terhubung untuk mendeteksi file baru & membersihkan URI yang hilang/dicabut.
     */
    suspend fun rescanFolders(): LocalImportSummary = withContext(Dispatchers.IO) {
        val folders = folderDao.getAllFolders()
        var totalImported = 0
        var totalSkipped = 0
        var totalFailed = 0

        for (folder in folders) {
            val res = importAudioFolder(Uri.parse(folder.treeUriString))
            totalImported += res.importedCount
            totalSkipped += res.skippedDuplicateCount
            totalFailed += res.failedCount
        }

        // Validasi aksesibilitas semua track tersimpan (deteksi file terhapus / izin dicabut)
        var removedMissing = 0
        val allTracks = trackDao.getAllAvailableTracks()
        for (entity in allTracks) {
            if (!isUriReadable(Uri.parse(entity.uriString))) {
                trackDao.markMissing(entity.uriString, missing = true)
                removedMissing++
            }
        }
        if (removedMissing > 0) {
            trackDao.purgeMissing()
        }

        // Jalankan ulang detektor cover art HD 4-tier untuk lagu yang masih belum terdeteksi covernya
        upgradeLegacyLowResArtworkAsync()

        val summary = LocalImportSummary(
            importedCount = totalImported,
            skippedDuplicateCount = totalSkipped,
            failedCount = totalFailed,
            removedMissingCount = removedMissing,
        )
        _importProgress.value = LocalImportProgress(
            isRunning = false,
            lastSummary = summary,
            message = buildSummaryMessage(summary),
        )
        summary
    }

    /**
     * Mupa v3.6.1: Menghapus 1 folder SAF dari daftar terhubung + AUTO-RESET seluruh lagu & cache cover
     * yang berasal dari folder tersebut (TIDAK pernah menghapus file audio asli di penyimpanan perangkat).
     */
    suspend fun removeLocalFolder(treeUriString: String): Int = withContext(Dispatchers.IO) {
        val folderTracks = trackDao.getTracksByFolder(treeUriString)
        folderTracks.forEach { entity ->
            entity.artworkCachePath?.takeIf { it.isNotBlank() }?.let { p ->
                quietly { File(p).delete() }
            }
        }
        trackDao.deleteByFolder(treeUriString)
        folderDao.deleteByUri(treeUriString)
        quietly {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(treeUriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        _importProgress.value = LocalImportProgress(
            isRunning = false,
            message = "Folder dihapus & ${folderTracks.size} lagu otomatis direset dari pustaka.",
        )
        folderTracks.size
    }

    /**
     * Mupa v3.6.1: Reset total pustaka lokal (hapus seluruh folder SAF, daftar lagu lokal di Room,
     * dan bersihkan cache cover lokal agar bisa mulai bersih; file asli di HP 100% aman).
     */
    suspend fun resetAllLocalLibrary(): Int = withContext(Dispatchers.IO) {
        val allTracks = trackDao.getAllTracksIncludingMissing()
        val allFolders = folderDao.getAllFolders()
        trackDao.deleteAll()
        folderDao.deleteAll()
        quietly {
            val artDir = File(appContext.filesDir, "local_artwork")
            if (artDir.exists()) artDir.listFiles()?.forEach { it.delete() }
        }
        allFolders.forEach { folder ->
            quietly {
                appContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(folder.treeUriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        _importProgress.value = LocalImportProgress(
            isRunning = false,
            message = "Pustaka lokal direset bersih (${allFolders.size} folder · ${allTracks.size} lagu dilepas).",
        )
        allTracks.size
    }

    /**
     * Menghapus lagu dari pustaka Room & melepas persistable URI bila aman.
     * TIDAK pernah menghapus file asli di penyimpanan pengguna.
     */
    suspend fun removeTrackFromLibrary(uriString: String) = withContext(Dispatchers.IO) {
        val entity = trackDao.getByUri(uriString)
        trackDao.deleteByUri(uriString)
        if (entity != null && entity.folderTreeUri == null) {
            quietly {
                appContext.contentResolver.releasePersistableUriPermission(
                    Uri.parse(uriString),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
    }

    /** Termasuk file yang sedang tidak terbaca, misalnya karena kartu SD dilepas. */
    suspend fun getFavoriteTracks(): List<Track> = withContext(Dispatchers.IO) {
        trackDao.getFavoriteTracks().map { it.toDomainTrack() }
    }

    suspend fun setFavorite(uriStrings: Collection<String>, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        uriStrings.chunked(MAX_QUERY_ITEMS).forEach { trackDao.setFavorite(it, isFavorite) }
    }

    suspend fun recordPlay(uriString: String) = withContext(Dispatchers.IO) {
        trackDao.recordPlay(uriString, System.currentTimeMillis())
    }

    suspend fun createPlaylist(name: String, source: AudioSourceType): UserPlaylistEntity =
        withContext(Dispatchers.IO) {
            val entity = UserPlaylistEntity(
                id = "pl_${UUID.randomUUID().toString().take(8)}",
                name = name.trim().ifEmpty { "Playlist Baru" },
                sourceType = source.name,
                createdAtEpochMs = System.currentTimeMillis(),
            )
            playlistDao.upsertPlaylist(entity)
            entity
        }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String) = withContext(Dispatchers.IO) {
        val current = playlistDao.getTrackIdsForPlaylist(playlistId)
        if (trackId !in current) {
            playlistDao.addTrackToPlaylist(
                PlaylistTrackCrossRef(
                    playlistId = playlistId,
                    trackId = trackId,
                    position = current.size,
                ),
            )
        }
    }

    /**
     * Mencari file .lrc pendamping di folder yang sama (untuk R4 Lirik lokal offline).
     */
    suspend fun readSidecarLrc(trackUriString: String): String? = withContext(Dispatchers.IO) {
        val entity = trackDao.getByUri(trackUriString) ?: return@withContext null
        val treeUriStr = entity.folderTreeUri ?: return@withContext null
        val baseName = entity.originalFileName.substringBeforeLast('.').trim()
        if (baseName.isEmpty()) return@withContext null

        runCatching {
            val root = DocumentFile.fromTreeUri(appContext, Uri.parse(treeUriStr)) ?: return@withContext null
            val sidecarDoc = findFileByName(root, "$baseName.ttml", maxDepth = 4)
                ?: findFileByName(root, "$baseName.lrc", maxDepth = 4)
                ?: return@withContext null
            appContext.contentResolver.openInputStream(sidecarDoc.uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
    }

    fun isUriReadable(uri: Uri): Boolean = runCatching {
        appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
    }.getOrDefault(false)

    fun clearImportMessage() {
        _importProgress.value = _importProgress.value.copy(message = null)
    }

    private fun takePersistableReadPermissionSafe(uri: Uri) {
        quietly {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private suspend fun upgradeLegacyLowResArtworkAsync() {
        runSuspendCatching {
            val all = trackDao.getAllAvailableTracks()
            val folderCoverCache = HashMap<String, ByteArray?>()
            for (entity in all) {
                val oldPath = entity.artworkCachePath
                // Lewati jika sudah memakai cache True HD v3.6 (`art_hd_`) dan filenya masih ada
                if (!oldPath.isNullOrBlank() && oldPath.contains("art_hd_") && File(oldPath).exists()) {
                    continue
                }
                val fallbackCover = entity.folderTreeUri?.let { treeStr ->
                    folderCoverCache.getOrPut(treeStr) {
                        runCatching {
                            val root = DocumentFile.fromTreeUri(appContext, Uri.parse(treeStr))
                                ?: return@runCatching null
                            findFolderCoverBytes(root)
                        }.getOrNull()
                    }
                }
                val newPath = extractor.extractHdArtworkOnly(
                    uri = Uri.parse(entity.uriString),
                    knownFileName = entity.originalFileName,
                    knownFileSize = entity.fileSizeBytes,
                    fallbackCoverBytes = fallbackCover,
                )
                if (!newPath.isNullOrBlank() && newPath != oldPath) {
                    trackDao.updateArtworkPath(entity.uriString, newPath)
                    if (!oldPath.isNullOrBlank() && !oldPath.contains("art_hd_")) {
                        quietly { File(oldPath).delete() }
                    }
                }
            }
        }
    }

    private fun findFolderCoverBytes(dir: DocumentFile): ByteArray? {
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        val coverDoc = children.firstOrNull { child ->
            child.isFile && child.name?.lowercase() in FOLDER_COVER_NAMES
        } ?: children.firstOrNull { child ->
            val n = child.name?.lowercase().orEmpty()
            child.isFile && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))
        } ?: return null
        return runCatching {
            appContext.contentResolver.openInputStream(coverDoc.uri)?.use { stream ->
                val raw = stream.readBytes()
                if (raw.size in 256..4_000_000) raw else null
            }
        }.getOrNull()
    }

    private fun collectAudioDocumentsWithCover(
        dir: DocumentFile,
        out: MutableList<Pair<DocumentFile, ByteArray?>>,
        maxDepth: Int,
        depth: Int = 0,
    ) {
        if (depth > maxDepth) return
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        val folderCoverBytes = findFolderCoverBytes(dir)
        for (child in children) {
            if (child.isDirectory) {
                collectAudioDocumentsWithCover(child, out, maxDepth, depth + 1)
            } else if (child.isFile && LocalImportRules.isSupportedAudioFileName(child.name)) {
                out.add(child to folderCoverBytes)
            }
        }
    }

    companion object {
        /** SQLite di Android lama menolak lebih dari 999 nilai dalam satu perintah. */
        private const val MAX_QUERY_ITEMS = 500

        private val FOLDER_COVER_NAMES = setOf(
            "cover.jpg", "cover.jpeg", "cover.png",
            "folder.jpg", "folder.jpeg", "folder.png",
            "front.jpg", "front.jpeg", "front.png",
            "album.jpg", "album.jpeg", "album.png",
        )
    }

    private fun findFileByName(
        dir: DocumentFile,
        targetName: String,
        maxDepth: Int,
        depth: Int = 0,
    ): DocumentFile? {
        if (depth > maxDepth) return null
        val children = runCatching { dir.listFiles() }.getOrDefault(emptyArray())
        for (child in children) {
            if (child.isFile && child.name.equals(targetName, ignoreCase = true)) {
                return child
            }
            if (child.isDirectory) {
                findFileByName(child, targetName, maxDepth, depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun buildSummaryMessage(summary: LocalImportSummary): String {
        val parts = mutableListOf<String>()
        if (summary.importedCount > 0) parts.add("${summary.importedCount} lagu ditambahkan")
        if (summary.skippedDuplicateCount > 0) parts.add("${summary.skippedDuplicateCount} duplikat dilewati")
        if (summary.removedMissingCount > 0) parts.add("${summary.removedMissingCount} file hilang dibersihkan")
        if (summary.failedCount > 0) parts.add("${summary.failedCount} gagal dibaca")
        return if (parts.isEmpty()) "Tidak ada perubahan pada pustaka lokal." else parts.joinToString(" · ")
    }
}

fun LocalTrackEntity.toDomainTrack(): Track = Track(
    id = uriString,
    title = title,
    artistName = artist,
    albumTitle = album,
    durationMs = durationMs,
    artworkUrl = artworkCachePath,
    sourceType = AudioSourceType.LOCAL,
    originalFileName = originalFileName,
    isFavorite = isFavorite,
    playCount = playCount,
    dateAddedEpochMs = dateAddedEpochMs,
    lastPlayedEpochMs = lastPlayedEpochMs,
)
