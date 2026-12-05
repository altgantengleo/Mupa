package com.xeno.mupa.data.audio

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class AutoEqHeadphoneEntry(
    val name: String,
    val source: String,
    val relativePath: String,
) {
    val searchKey: String = name.lowercase().replace(Regex("""[^a-z0-9]"""), "")
}

data class AutoEqMappedCurve(
    val headphoneName: String,
    val bandGainsDb: List<Float>,
    val subBassDb: Float,
)

/**
 * Mupa v3.8.0 — Integrasi Database AutoEQ 9.000+ Headphone/IEM/TWS (terinspirasi Mochy v10 AutoEqRepository):
 * - Mengunduh & men-cache INDEX.md selama 7 hari di cache internal.
 * - Pencarian fuzzy kompak ("wh1000" cocok "WH-1000XM5", "buds" cocok "Redmi Buds").
 * - Mengevaluasi filter ParametricEQ.txt pada frekuensi 5-Band (60, 250, 1k, 4k, 12k Hz) + Sub-Bass 45 Hz.
 */
@Singleton
class AutoEqRepository @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val cacheDir: File by lazy {
        File(appContext.cacheDir, "mupa_autoeq").apply { mkdirs() }
    }
    private val indexFile: File by lazy { File(cacheDir, "INDEX.md") }

    @Volatile
    private var memoryIndex: List<AutoEqHeadphoneEntry> = emptyList()

    suspend fun search(query: String, limit: Int = 25): Result<List<AutoEqHeadphoneEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val entries = loadIndex()
                val raw = query.trim().lowercase()
                if (raw.isBlank()) return@runCatching entries.take(limit)
                val compact = raw.replace(Regex("""[^a-z0-9]"""), "")
                val tokens = raw.split(Regex("""\s+""")).filter { it.isNotBlank() }

                entries.asSequence()
                    .mapNotNull { entry ->
                        val lower = entry.name.lowercase()
                        val score = when {
                            lower == raw -> 100
                            lower.startsWith(raw) -> 90
                            lower.contains(raw) -> 80
                            compact.length >= 3 && entry.searchKey.contains(compact) -> 72
                            tokens.all { t -> lower.contains(t) } -> 65
                            else -> 0
                        }
                        if (score > 0) score to entry else null
                    }
                    .sortedWith(compareByDescending<Pair<Int, AutoEqHeadphoneEntry>> { it.first }.thenBy { it.second.name.length })
                    .take(limit)
                    .map { it.second }
                    .toList()
            }
        }

    suspend fun fetchAndMapCurve(entry: AutoEqHeadphoneEntry): Result<AutoEqMappedCurve> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cacheKey = "${entry.relativePath.hashCode().toUInt().toString(16)}.txt"
                val file = File(cacheDir, cacheKey)
                val txt = if (file.exists() && file.length() > 30L) {
                    file.readText()
                } else {
                    val encodedPath = entry.relativePath.split("/").joinToString("/") { seg ->
                        URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
                    }
                    val url = "$RAW_BASE/$encodedPath/${URLEncoder.encode(entry.name, "UTF-8").replace("+", "%20")}%20ParametricEQ.txt"
                    val downloaded = downloadText(url)
                    file.writeText(downloaded)
                    downloaded
                }
                val filters = parseParametricEq(txt)
                if (filters.isEmpty()) error("Profil AutoEQ tidak memiliki filter yang valid.")

                val targetFreqs = doubleArrayOf(60.0, 250.0, 1000.0, 4000.0, 12000.0)
                val bands = targetFreqs.map { f ->
                    evaluateResponseDb(filters, f).toFloat().coerceIn(-12f, 12f)
                }
                val sub45 = evaluateResponseDb(filters, 45.0).toFloat().coerceIn(0f, 12f)
                AutoEqMappedCurve(
                    headphoneName = entry.name,
                    bandGainsDb = bands,
                    subBassDb = sub45,
                )
            }
        }

    private fun loadIndex(): List<AutoEqHeadphoneEntry> {
        if (memoryIndex.isNotEmpty()) return memoryIndex
        val stale = !indexFile.exists() || (System.currentTimeMillis() - indexFile.lastModified() > SEVEN_DAYS_MS)
        val content = if (!stale) {
            indexFile.readText()
        } else {
            val downloaded = downloadText("$RAW_BASE/INDEX.md")
            indexFile.writeText(downloaded)
            downloaded
        }
        val parsed = parseIndexMarkdown(content)
        memoryIndex = parsed
        return parsed
    }

    private fun parseIndexMarkdown(md: String): List<AutoEqHeadphoneEntry> {
        // Format baris INDEX.md AutoEQ: - [Headphone Name](./source/type/Headphone%20Name) by Author
        val rx = Regex("""-\s+\[([^\]]+)\]\(\./([^)]+)\)""")
        val out = ArrayList<AutoEqHeadphoneEntry>(8192)
        for (line in md.lineSequence()) {
            val m = rx.find(line) ?: continue
            val name = m.groupValues[1].trim()
            val relDecoded = runCatching {
                java.net.URLDecoder.decode(m.groupValues[2].trim(), "UTF-8")
            }.getOrDefault(m.groupValues[2].trim())
            val source = relDecoded.substringBefore("/").ifBlank { "AutoEQ" }
            out += AutoEqHeadphoneEntry(name = name, source = source, relativePath = relDecoded)
        }
        return out
    }

    private data class PeakingFilter(val fc: Double, val gainDb: Double, val q: Double)

    private fun parseParametricEq(txt: String): List<PeakingFilter> {
        val rx = Regex(
            """Filter\s+\d+:\s+ON\s+(?:PK|LSC|HSC)\s+Fc\s+([0-9.]+)\s+Hz\s+Gain\s+(-?[0-9.]+)\s+dB\s+Q\s+([0-9.]+)""",
            RegexOption.IGNORE_CASE,
        )
        return rx.findAll(txt).mapNotNull { m ->
            val fc = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
            val g = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val q = m.groupValues[3].toDoubleOrNull()?.coerceAtLeast(0.1) ?: 1.0
            PeakingFilter(fc, g, q)
        }.toList()
    }

    /** Evaluasi magnitudo biquad peaking filter gabungan (fs = 48 kHz) dalam dB pada frekuensi `freqHz`. */
    private fun evaluateResponseDb(filters: List<PeakingFilter>, freqHz: Double): Double {
        val fs = 48_000.0
        val w = 2.0 * PI * freqHz / fs
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)
        var totalDb = 0.0
        for (f in filters) {
            val a = 10.0.pow(f.gainDb / 40.0)
            val w0 = 2.0 * PI * f.fc / fs
            val alpha = sin(w0) / (2.0 * f.q)
            val b0 = 1.0 + alpha * a
            val b1 = -2.0 * cos(w0)
            val b2 = 1.0 - alpha * a
            val a0 = 1.0 + alpha / a
            val a1 = -2.0 * cos(w0)
            val a2 = 1.0 - alpha / a

            val numRe = b0 + b1 * cosW + b2 * cos2W
            val numIm = -(b1 * sinW + b2 * sin2W)
            val denRe = a0 + a1 * cosW + a2 * cos2W
            val denIm = -(a1 * sinW + a2 * sin2W)
            val mag = sqrt((numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12))
            totalDb += 20.0 * log10(mag.coerceAtLeast(1e-6))
        }
        return totalDb
    }

    private fun downloadText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mupa/3.8.0 (Android)")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Gagal mengunduh AutoEQ (HTTP ${resp.code})")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        private const val RAW_BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
