package com.xeno.mupa.data.lyrics

import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Mupa v3.8.0 — Penerjemah Lirik Otomatis Gratis (0 API Key, terinspirasi Mochy v10 GoogleTranslateEngine):
 * - Mengelompokkan baris dalam batch <= 1.400 karakter dipisah delimiter aman `\n@@@\n` agar jumlah baris 1:1.
 * - Fallback otomatis paralel 4-jalur per baris bila batch berubah jumlah barisnya.
 * - Cache memori instan per kombinasi lirik + bahasa target.
 */
object MupaLyricsTranslator {
    private const val DELIMITER = "\n@@@\n"
    private const val MAX_BATCH_CHARS = 1_350
    private const val MAX_CACHE_ENTRIES = 64
    private val cache = ConcurrentHashMap<String, List<String>>()

    @Volatile
    private var sharedClient: OkHttpClient? = null

    fun attachHttpClient(baseClient: OkHttpClient) {
        sharedClient = baseClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    suspend fun translateLines(
        lines: List<LyricsLine>,
        targetLang: String,
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext Result.success(emptyList())
        val cacheKey = "$targetLang|${lines.size}|${lines.joinToString("\u0001") { it.text }.hashCode()}"
        cache[cacheKey]?.let { return@withContext Result.success(it) }
        // v5.8.0: Cek terjemahan offline permanen (0 ms, jalan penuh di Mode Pesawat!)
        OfflineLyricsStore.activeInstance?.readTranslationByLines(lines, targetLang)?.let { offlineHit ->
            cache[cacheKey] = offlineHit
            return@withContext Result.success(offlineHit)
        }

        runSuspendCatching {
            val out = MutableList(lines.size) { "" }
            val nonBlankIndices = lines.indices.filter { lines[it].text.isNotBlank() }
            if (nonBlankIndices.isEmpty()) {
                cache[cacheKey] = out
                return@runSuspendCatching out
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
            var hadAnyNetworkFailure = false
            for (batch in batches) {
                val joined = batch.joinToString(DELIMITER) { lines[it].text.trim() }
                val batchTranslated = runSuspendCatching { translateRawText(joined, targetLang) }.getOrNull()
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
                                    val trRes = runSuspendCatching { translateRawText(orig, targetLang) }
                                    if (trRes.isFailure) {
                                        hadAnyNetworkFailure = true
                                    }
                                    val tr = trRes.getOrNull()?.trim().orEmpty()
                                    origIdx to if (tr.equals(orig, ignoreCase = true)) "" else tr
                                }
                            }
                        }.awaitAll().forEach { (origIdx, tr) ->
                            out[origIdx] = tr
                        }
                    }
                }
            }
            // Jangan racuni cache memori dengan hasil kosong/gagal saat offline atau HTTP 429
            if (!hadAnyNetworkFailure) {
                if (cache.size >= MAX_CACHE_ENTRIES) cache.clear()
                cache[cacheKey] = out
                // Lagu yang liriknya tersimpan offline ikut menyimpan bahasa ini.
                OfflineLyricsStore.activeInstance?.saveTranslationByLines(lines, targetLang, out)
            }
            out
        }
    }

    private suspend fun translateRawText(text: String, targetLang: String): String {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val endpoint = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&q=$encoded"
        val raw = sharedClient?.let { client ->
            val req = Request.Builder()
                .url(endpoint)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                .get()
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (resp.code !in 200..299) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        } ?: run {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        val root = JSONArray(raw)
        val segments = root.optJSONArray(0) ?: return ""
        return buildString {
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0)
                if (piece.isNotEmpty() && piece != "null") append(piece)
            }
        }
    }
}
