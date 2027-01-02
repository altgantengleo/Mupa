package com.xeno.mupa.data.lyrics

import android.content.Context
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.quietly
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
    val linesHash: String = "",
    val hasTranslationId: Boolean = false,
    val hasRomaji: Boolean = false,
)

@Serializable
private data class OfflineLyricsExtrasPayload(
    val linesHash: String,
    val values: List<String>,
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
    private val trackIdByLinesHash = LinkedHashMap<String, String>()

    private val _offlineLyricsTrackIds = MutableStateFlow<Set<String>>(emptySet())
    val offlineLyricsTrackIds: StateFlow<Set<String>> = _offlineLyricsTrackIds.asStateFlow()

    init {
        lyricsDir.mkdirs()
        loadMetaFromDisk()
        activeInstance = this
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

        val linesHash = computeLinesHash(doc.lines)
        val existingMeta = synchronized(lock) { entriesByTrackId[trackId] }
        val entry = OfflineLyricsMetaEntry(
            trackId = trackId,
            fileName = fileName,
            providerId = doc.providerId,
            providerLabel = doc.providerLabel,
            isSynced = doc.isSynced,
            hasWordSync = doc.syncQuality() == LyricsSyncQuality.WORD_SYNCED,
            savedAtMs = System.currentTimeMillis(),
            linesHash = linesHash,
            hasTranslationId = existingMeta?.takeIf { it.linesHash == linesHash }?.hasTranslationId ?: false,
            hasRomaji = existingMeta?.takeIf { it.linesHash == linesHash }?.hasRomaji ?: false,
        )
        synchronized(lock) {
            entriesByTrackId[trackId] = entry
            if (linesHash.isNotBlank()) trackIdByLinesHash[linesHash] = trackId
            publishAndPersistLocked()
        }
    }

    /** Simpan terjemahan lirik offline permanen (mis. Bahasa Indonesia `"id"`), 1:1 per baris. */
    fun saveTranslation(trackId: String, lines: List<LyricsLine>, targetLang: String, translated: List<String>) {
        if (trackId.isBlank() || lines.isEmpty() || translated.size != lines.size) return
        val linesHash = computeLinesHash(lines)
        val fileName = "${sha1Hex(trackId)}.tr_${targetLang.lowercase()}.json"
        val payload = OfflineLyricsExtrasPayload(linesHash = linesHash, values = translated)
        if (!writeJsonAtomic(File(lyricsDir, fileName), payload)) return
        synchronized(lock) {
            val cur = entriesByTrackId[trackId]
            if (cur != null) {
                entriesByTrackId[trackId] = cur.copy(
                    linesHash = linesHash,
                    hasTranslationId = if (targetLang.equals("id", ignoreCase = true)) true else cur.hasTranslationId,
                )
                trackIdByLinesHash[linesHash] = trackId
                publishAndPersistLocked()
            } else {
                trackIdByLinesHash[linesHash] = trackId
            }
        }
    }

    /** Simpan terjemahan hanya bila lirik ini memang tersimpan offline. */
    fun saveTranslationByLines(lines: List<LyricsLine>, targetLang: String, translated: List<String>) {
        if (lines.isEmpty() || translated.none { it.isNotBlank() }) return
        val hash = computeLinesHash(lines)
        val trackId = synchronized(lock) { trackIdByLinesHash[hash] }?.takeIf(::hasLyrics) ?: return
        saveTranslation(trackId, lines, targetLang, translated)
    }

    /** Simpan romaji/transliterasi lirik offline permanen (Jepang/Korea/Mandarin), 1:1 per baris. */
    fun saveRomaji(trackId: String, lines: List<LyricsLine>, romaji: List<String?>) {
        if (trackId.isBlank() || lines.isEmpty() || romaji.size != lines.size) return
        val linesHash = computeLinesHash(lines)
        val fileName = "${sha1Hex(trackId)}.rm.json"
        val payload = OfflineLyricsExtrasPayload(linesHash = linesHash, values = romaji.map { it.orEmpty() })
        if (!writeJsonAtomic(File(lyricsDir, fileName), payload)) return
        synchronized(lock) {
            val cur = entriesByTrackId[trackId]
            if (cur != null) {
                entriesByTrackId[trackId] = cur.copy(linesHash = linesHash, hasRomaji = true)
                trackIdByLinesHash[linesHash] = trackId
                publishAndPersistLocked()
            } else {
                trackIdByLinesHash[linesHash] = trackId
            }
        }
    }

    fun hasTranslation(trackId: String, targetLang: String = "id"): Boolean {
        val f = File(lyricsDir, "${sha1Hex(trackId)}.tr_${targetLang.lowercase()}.json")
        return f.exists() && f.length() > 4L
    }

    fun hasRomaji(trackId: String): Boolean {
        val f = File(lyricsDir, "${sha1Hex(trackId)}.rm.json")
        return f.exists() && f.length() > 4L
    }

    fun readTranslation(
        trackId: String,
        expectedLineCount: Int,
        targetLang: String = "id",
        expectedLinesHash: String? = null,
    ): List<String>? {
        val f = File(lyricsDir, "${sha1Hex(trackId)}.tr_${targetLang.lowercase()}.json")
        if (!f.exists() || f.length() <= 4L) return null
        val payload = runCatching {
            json.decodeFromString<OfflineLyricsExtrasPayload>(f.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        val metaHash = synchronized(lock) { entriesByTrackId[trackId]?.linesHash.orEmpty() }
        val requiredHash = expectedLinesHash?.takeIf { it.isNotBlank() } ?: metaHash.takeIf { it.isNotBlank() }
        if (requiredHash != null && payload.linesHash.isNotBlank() && payload.linesHash != requiredHash) {
            return null
        }
        return payload.values.takeIf { it.size == expectedLineCount }
    }

    fun readRomaji(
        trackId: String,
        expectedLineCount: Int,
        expectedLinesHash: String? = null,
    ): List<String?>? {
        val f = File(lyricsDir, "${sha1Hex(trackId)}.rm.json")
        if (!f.exists() || f.length() <= 4L) return null
        val payload = runCatching {
            json.decodeFromString<OfflineLyricsExtrasPayload>(f.readText(Charsets.UTF_8))
        }.getOrNull() ?: return null
        val metaHash = synchronized(lock) { entriesByTrackId[trackId]?.linesHash.orEmpty() }
        val requiredHash = expectedLinesHash?.takeIf { it.isNotBlank() } ?: metaHash.takeIf { it.isNotBlank() }
        if (requiredHash != null && payload.linesHash.isNotBlank() && payload.linesHash != requiredHash) {
            return null
        }
        if (payload.values.size != expectedLineCount) return null
        return payload.values.map { it.ifBlank { null } }
    }

    fun readTranslationByLines(lines: List<LyricsLine>, targetLang: String = "id"): List<String>? {
        if (lines.isEmpty()) return null
        val hash = computeLinesHash(lines)
        val trackId = synchronized(lock) { trackIdByLinesHash[hash] } ?: return null
        return readTranslation(trackId, lines.size, targetLang, expectedLinesHash = hash)
    }

    fun readRomajiByLines(lines: List<LyricsLine>): List<String?>? {
        if (lines.isEmpty()) return null
        val hash = computeLinesHash(lines)
        val trackId = synchronized(lock) { trackIdByLinesHash[hash] } ?: return null
        return readRomaji(trackId, lines.size, expectedLinesHash = hash)
    }

    private fun writeJsonAtomic(target: File, payload: OfflineLyricsExtrasPayload): Boolean {
        return runCatching {
            lyricsDir.mkdirs()
            val encoded = json.encodeToString(payload)
            val tmp = File(lyricsDir, "${target.name}.tmp")
            tmp.writeText(encoded, Charsets.UTF_8)
            if (!tmp.renameTo(target)) {
                target.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
            true
        }.getOrDefault(false)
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
            if (removed.linesHash.isNotBlank()) trackIdByLinesHash.remove(removed.linesHash)
            val base = sha1Hex(trackId)
            quietly { File(lyricsDir, removed.fileName).delete() }
            quietly { deleteExtraFilesLocked(base) }
            publishAndPersistLocked()
        }
    }

    fun clearAll() {
        synchronized(lock) {
            entriesByTrackId.values.forEach { entry ->
                val base = sha1Hex(entry.trackId)
                quietly { File(lyricsDir, entry.fileName).delete() }
                quietly { deleteExtraFilesLocked(base) }
            }
            entriesByTrackId.clear()
            trackIdByLinesHash.clear()
            publishAndPersistLocked()
        }
    }

    private fun deleteExtraFilesLocked(baseHash: String) {
        lyricsDir.listFiles { _, name ->
            name.startsWith("$baseHash.tr_") && name.endsWith(".json") || name == "$baseHash.rm.json"
        }?.forEach { quietly { it.delete() } }
    }

    private fun loadMetaFromDisk() {
        quietly {
            if (!metaIndexFile.exists()) return
            val parsed = json.decodeFromString<List<OfflineLyricsMetaEntry>>(metaIndexFile.readText(Charsets.UTF_8))
            synchronized(lock) {
                entriesByTrackId.clear()
                trackIdByLinesHash.clear()
                parsed.forEach { entry ->
                    val f = File(lyricsDir, entry.fileName)
                    if (f.exists() && f.length() > 4L) {
                        entriesByTrackId[entry.trackId] = entry
                        if (entry.linesHash.isNotBlank()) {
                            trackIdByLinesHash[entry.linesHash] = entry.trackId
                        }
                    }
                }
                _offlineLyricsTrackIds.value = entriesByTrackId.keys.toSet()
            }
        }
    }

    private fun publishAndPersistLocked() {
        _offlineLyricsTrackIds.value = entriesByTrackId.keys.toSet()
        val snapshot = entriesByTrackId.values.toList()
        synchronized(lock) {
            metaIndexFile.parentFile?.mkdirs()
            val tmp = File(metaIndexFile.parentFile, "${metaIndexFile.name}.${System.nanoTime()}.tmp")
            quietly {
                val encoded = json.encodeToString(snapshot)
                try {
                    java.io.FileOutputStream(tmp).use { fos ->
                        fos.write(encoded.toByteArray(Charsets.UTF_8))
                        fos.flush()
                        quietly { fos.fd.sync() }
                    }
                    tmp.renameTo(metaIndexFile)
                } finally {
                    if (tmp.exists()) quietly { tmp.delete() }
                }
            }
        }
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        @Volatile
        internal var activeInstance: OfflineLyricsStore? = null

        fun computeLinesHash(lines: List<LyricsLine>): String {
            if (lines.isEmpty()) return ""
            return "${lines.size}_${lines.joinToString("\u0001") { it.text.trim() }.hashCode()}"
        }
    }
}
