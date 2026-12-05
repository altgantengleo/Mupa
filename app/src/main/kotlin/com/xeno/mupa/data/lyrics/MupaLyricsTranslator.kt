package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Mupa v3.8.0 — Penerjemah Lirik Otomatis Gratis (0 API Key, terinspirasi Mochy v10 GoogleTranslateEngine):
 * - Mengelompokkan baris dalam batch <= 1.400 karakter dipisah delimiter aman `\n@@@\n` agar jumlah baris 1:1.
 * - Fallback otomatis paralel 4-jalur per baris bila batch berubah jumlah barisnya.
 * - Cache memori instan per kombinasi lirik + bahasa target.
 */
object MupaLyricsTranslator {
    private const val DELIMITER = "\n@@@\n"
    private const val MAX_BATCH_CHARS = 1_350
    private val cache = ConcurrentHashMap<String, List<String>>()

    suspend fun translateLines(
        lines: List<LyricsLine>,
        targetLang: String = "id",
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext Result.success(emptyList())
        val cacheKey = "$targetLang|${lines.size}|${lines.joinToString("\u0001") { it.text }.hashCode()}"
        cache[cacheKey]?.let { return@withContext Result.success(it) }

        runCatching {
            val out = MutableList(lines.size) { "" }
            val nonBlankIndices = lines.indices.filter { lines[it].text.isNotBlank() }
            if (nonBlankIndices.isEmpty()) {
                cache[cacheKey] = out
                return@runCatching out
            }

            // Kelompokkan indeks non-kosong ke dalam batch <= MAX_BATCH_CHARS
            val batches = ArrayList<List<Int>>()
            var current = ArrayList<Int>()
            var currentLen = 0
            for (idx in nonBlankIndices) {
                val len = lines[idx].text.length + DELIMITER.length
                if (current.isNotEmpty() && currentLen + len > MAX_BATCH_CHARS) {
                    batches += current
                    current = ArrayList()
                    currentLen = 0
                }
                current += idx
                currentLen += len
            }
            if (current.isNotEmpty()) batches += current

            val sem = Semaphore(4)
            for (batch in batches) {
                val joined = batch.joinToString(DELIMITER) { lines[it].text.trim() }
                val batchTranslated = runCatching { translateRawText(joined, targetLang) }.getOrNull()
                val split = batchTranslated
                    ?.split(Regex("""\s*@@@\s*"""))
                    ?.map { it.trim() }

                if (split != null && split.size == batch.size) {
                    batch.forEachIndexed { pos, origIdx ->
                        val orig = lines[origIdx].text.trim()
                        val tr = split[pos]
                        out[origIdx] = if (tr.equals(orig, ignoreCase = true)) "" else tr
                    }
                } else {
                    // Fallback paralel 4-jalur per baris agar pemetaan timestamp tetap 1:1 presisi
                    coroutineScope {
                        batch.map { origIdx ->
                            async {
                                sem.withPermit {
                                    val orig = lines[origIdx].text.trim()
                                    val tr = runCatching { translateRawText(orig, targetLang) }.getOrNull()?.trim().orEmpty()
                                    origIdx to if (tr.equals(orig, ignoreCase = true)) "" else tr
                                }
                            }
                        }.awaitAll().forEach { (origIdx, tr) ->
                            out[origIdx] = tr
                        }
                    }
                }
            }
            cache[cacheKey] = out
            out
        }
    }

    private fun translateRawText(text: String, targetLang: String): String {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val endpoint = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 8_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
        }
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val raw = reader.readText()
            val root = JSONArray(raw)
            val segments = root.optJSONArray(0) ?: return@use ""
            buildString {
                for (i in 0 until segments.length()) {
                    val seg = segments.optJSONArray(i) ?: continue
                    val piece = seg.optString(0)
                    if (piece.isNotEmpty() && piece != "null") append(piece)
                }
            }
        }
    }
}
