package com.xeno.mupa.data.lyrics

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class OfflineLyricsMetaEntry(
    val trackId: String,
    val fileName: String,
    val providerId: String,
    val providerLabel: String,
    val isSynced: Boolean,
    val hasWordSync: Boolean = false,
    val savedAtMs: Long = 0L,
)

/**
 * Penyimpanan lirik offline permanen (Mupa v5.0.0):
 * - Menyimpan berkas Enhanced LRC (mempertahankan Word-Sync per kata & Line-Sync) di `mupa_offline_lyrics/`.
 * - Bebas batas TTL 30 hari & batas 500 entri Room cache -> selalu tersedia instan (< 5 ms) di Mode Pesawat.
 * - Berdiri terpisah dari [OfflineDownloadRepository] agar arsitektur Hilt bebas circular dependency.
 */
@Singleton
class OfflineLyricsStore internal constructor(
    private val lyricsDir: File,
    private val metaIndexFile: File,
) {
    @Inject
    constructor(@ApplicationContext appContext: Context) : this(
        lyricsDir = File(appContext.filesDir, "mupa_offline_lyrics").apply { mkdirs() },
        metaIndexFile = File(appContext.filesDir, "mupa_offline_lyrics_meta.json"),
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val lock = Any()
    private val entriesByTrackId = LinkedHashMap<String, OfflineLyricsMetaEntry>()

    private val _offlineLyricsTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val offlineLyricsTrackIds: StateFlow<Set<String>> = _offlineLyricsTrackIds.asStateFlow()

    init {
        lyricsDir.mkdirs()
        loadMetaFromDisk()
    }

    fun hasLyrics(trackId: String): Boolean = synchronized(lock) {
        val meta = entriesByTrackId[trackId] ?: return@synchronized false
        val f = File(lyricsDir, meta.fileName)
        f.exists() && f.length() > 4L
    }

    fun save(trackId: String, doc: LyricsDocument) {
        if (trackId.isBlank() || doc.lines.isEmpty()) return
        val canonical = EnhancedLrcCodec.encode(doc.lines, doc.isSynced).ifBlank { doc.rawText }
        if (canonical.isBlank()) return
        val fileName = "${sha1Hex(trackId)}.lrc"
        val target = File(lyricsDir, fileName)
        runCatching {
            lyricsDir.mkdirs()
            val tmp = File(lyricsDir, "$fileName.tmp")
            tmp.writeText(canonical, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(canonical, Charsets.UTF_8)
                tmp.delete()
            }
        }.onFailure { return }

        val entry = OfflineLyricsMetaEntry(
            trackId = trackId,
            fileName = fileName,
            providerId = doc.providerId,
            providerLabel = doc.providerLabel,
            isSynced = doc.isSynced,
            hasWordSync = doc.syncQuality() == LyricsSyncQuality.WORD_SYNCED,
            savedAtMs = System.currentTimeMillis(),
        )
        synchronized(lock) {
            entriesByTrackId[trackId] = entry
            publishAndPersistLocked()
        }
    }

    fun read(trackId: String): LyricsDocument? {
        val meta = synchronized(lock) { entriesByTrackId[trackId] } ?: return null
        val file = File(lyricsDir, meta.fileName)
        if (!file.exists() || file.length() <= 4L) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        if (raw.isBlank()) return null
        val parsed = LrcParser.parseDetailed(raw)
        if (parsed.lines.isEmpty()) return null
        val displayLabel = if (meta.providerLabel.startsWith("Offline")) {
            meta.providerLabel
        } else {
            "Offline · ${meta.providerLabel}"
        }
        return LyricsDocument(
            lines = parsed.lines,
            rawText = raw,
            isSynced = meta.isSynced && parsed.isSynced,
            providerId = meta.providerId,
            providerLabel = displayLabel,
        )
    }

    fun delete(trackId: String) {
        synchronized(lock) {
            val removed = entriesByTrackId.remove(trackId) ?: return
            runCatching { File(lyricsDir, removed.fileName).delete() }
            publishAndPersistLocked()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            entriesByTrackId.values.forEach { entry ->
                runCatching { File(lyricsDir, entry.fileName).delete() }
            }
            entriesByTrackId.clear()
            publishAndPersistLocked()
        }
    }

    private fun loadMetaFromDisk() {
        runCatching {
            if (!metaIndexFile.exists()) return
            val parsed = json.decodeFromString<List<OfflineLyricsMetaEntry>>(metaIndexFile.readText(Charsets.UTF_8))
            synchronized(lock) {
                entriesByTrackId.clear()
                parsed.forEach { entry ->
                    val f = File(lyricsDir, entry.fileName)
                    if (f.exists() && f.length() > 4L) {
                        entriesByTrackId[entry.trackId] = entry
                    }
                }
                _offlineLyricsTrackIds.value = entriesByTrackId.keys.toSet()
            }
        }
    }

    private fun publishAndPersistLocked() {
        _offlineLyricsTrackIds.value = entriesByTrackId.keys.toSet()
        val snapshot = entriesByTrackId.values.toList()
        runCatching {
            metaIndexFile.parentFile?.mkdirs()
            val tmp = File(metaIndexFile.parentFile, "${metaIndexFile.name}.tmp")
            tmp.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
            if (!tmp.renameTo(metaIndexFile)) {
                metaIndexFile.writeText(json.encodeToString(snapshot), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
