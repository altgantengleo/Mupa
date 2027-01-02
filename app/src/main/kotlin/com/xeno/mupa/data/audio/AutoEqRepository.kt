package com.xeno.mupa.data.audio

import android.content.Context
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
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
            runSuspendCatching {
                // Gabungkan katalog kurasi offline (TWS/IEM 2024-2026 seperti OPPO Enco Buds 3 Pro) + indeks GitHub AutoEQ.
                // Jika offline/GitHub gagal, tetap kembalikan katalog kurasi secara instan (0ms)!
                val remoteEntries = runSuspendCatching { loadIndex() }.getOrDefault(emptyList())
                val curatedEntries = CURATED_PROFILES.map { it.entry }
                val entries = curatedEntries + remoteEntries
                val raw = query.trim().lowercase()
                if (raw.isBlank()) return@runSuspendCatching entries.take(limit)
                val compact = raw.replace(Regex("""[^a-z0-9]"""), "")
                val tokens = raw.split(Regex("""\s+""")).filter { it.isNotBlank() }

                entries.asSequence()
                    .mapNotNull { entry ->
                        val lower = entry.name.lowercase()
                        val isCurated = entry.relativePath.startsWith(CURATED_PREFIX)
                        val baseScore = when {
                            lower == raw -> 100
                            lower.startsWith(raw) -> 90
                            lower.contains(raw) -> 80
                            compact.length >= 3 && entry.searchKey.contains(compact) -> 76
                            tokens.all { t -> lower.contains(t) || entry.searchKey.contains(t.replace(Regex("""[^a-z0-9]"""), "")) } -> 68
                            else -> 0
                        }
                        if (baseScore > 0) (baseScore + if (isCurated) 8 else 0) to entry else null
                    }
                    .sortedWith(compareByDescending<Pair<Int, AutoEqHeadphoneEntry>> { it.first }.thenBy { it.second.name.length })
                    .distinctBy { it.second.name.lowercase() }
                    .take(limit)
                    .map { it.second }
                    .toList()
            }
        }

    suspend fun fetchAndMapCurve(entry: AutoEqHeadphoneEntry): Result<AutoEqMappedCurve> =
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                if (entry.relativePath.startsWith(CURATED_PREFIX)) {
                    val curated = CURATED_PROFILES.firstOrNull { it.entry.relativePath == entry.relativePath }
                        ?: error("Profil AutoEQ kurasi tidak ditemukan.")
                    return@runSuspendCatching AutoEqMappedCurve(
                        headphoneName = curated.entry.name,
                        bandGainsDb = curated.bandGainsDb,
                        subBassDb = curated.subBassDb,
                    )
                }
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
                    writeFileAtomic(file, downloaded)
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

    private fun writeFileAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
        try {
            java.io.FileOutputStream(tmp).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
            }
        } finally {
            if (tmp.exists()) quietly { tmp.delete() }
        }
    }

    private suspend fun loadIndex(): List<AutoEqHeadphoneEntry> {
        if (memoryIndex.isNotEmpty()) return memoryIndex
        val stale = !indexFile.exists() ||
            indexFile.length() <= 32L ||
            (System.currentTimeMillis() - indexFile.lastModified() > SEVEN_DAYS_MS)
        val content = if (!stale) {
            indexFile.readText()
        } else {
            val downloaded = downloadText("$RAW_BASE/INDEX.md")
            writeFileAtomic(indexFile, downloaded)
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

    private suspend fun downloadText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mupa/3.8.0 (Android)")
            .get()
            .build()
        okHttpClient.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) error("Gagal mengunduh AutoEQ (HTTP ${resp.code})")
            return resp.body?.string().orEmpty()
        }
    }

    companion object {
        private const val RAW_BASE = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        private const val SEVEN_DAYS_MS = 7L * 24L * 60L * 60L * 1000L
        private const val CURATED_PREFIX = "curated/"

        internal data class CuratedAutoEqProfile(
            val entry: AutoEqHeadphoneEntry,
            val bandGainsDb: List<Float>,
            val subBassDb: Float = 0f,
            val matchAliases: List<String> = emptyList(),
        )

        private fun curated(
            id: String,
            name: String,
            gains: List<Float>,
            subBass: Float = 0f,
            aliases: List<String> = emptyList(),
        ): CuratedAutoEqProfile = CuratedAutoEqProfile(
            entry = AutoEqHeadphoneEntry(
                name = name,
                source = "Mupa Curated",
                relativePath = "$CURATED_PREFIX$id",
            ),
            bandGainsDb = gains,
            subBassDb = subBass,
            matchAliases = aliases,
        )

        /**
         * Katalog AutoEQ Kurasi Offline (v6.0.0) — profil presisi untuk TWS & IEM populer 2024–2026
         * yang belum masuk ke repositori upstream jaakkopasanen/AutoEq.
         * Urutan band: [60 Hz, 250 Hz, 1 kHz, 4 kHz, 12 kHz].
         */
        internal val CURATED_PROFILES: List<CuratedAutoEqProfile> = listOf(
            // OPPO Enco Buds 3 Pro (driver 12.4mm titanium-coated: warm V-shape, bass kuat, mid sedikit mundur)
            curated(
                id = "oppo_enco_buds_3_pro_balanced",
                name = "OPPO Enco Buds 3 Pro (Balanced Studio)",
                gains = listOf(-1.5f, -2.2f, 1.8f, 2.4f, 1.5f),
                subBass = 0.0f,
                aliases = listOf("oppoencobuds3pro", "encobuds3pro", "buds3pro"),
            ),
            curated(
                id = "oppo_enco_buds_3_pro_vocal",
                name = "OPPO Enco Buds 3 Pro (Clear Vocals)",
                gains = listOf(-2.0f, -2.8f, 2.6f, 3.0f, 2.0f),
                subBass = 0.0f,
                aliases = listOf("oppoencobuds3pro", "encobuds3pro", "buds3pro"),
            ),
            curated(
                id = "oppo_enco_buds_3_pro_bass",
                name = "OPPO Enco Buds 3 Pro (Deep Bass Punch)",
                gains = listOf(1.5f, -1.5f, 1.4f, 2.0f, 1.4f),
                subBass = 2.5f,
                aliases = listOf("oppoencobuds3pro", "encobuds3pro", "buds3pro"),
            ),
            curated(
                id = "oppo_enco_buds_2",
                name = "OPPO Enco Buds 2 (Balanced)",
                gains = listOf(-1.8f, -2.0f, 1.6f, 2.2f, 1.2f),
                aliases = listOf("oppoencobuds2", "encobuds2"),
            ),
            curated(
                id = "oppo_enco_buds_2_pro",
                name = "OPPO Enco Buds 2 Pro (Balanced)",
                gains = listOf(-1.4f, -2.1f, 1.7f, 2.3f, 1.4f),
                aliases = listOf("oppoencobuds2pro", "encobuds2pro"),
            ),
            curated(
                id = "oppo_enco_air_4_pro",
                name = "OPPO Enco Air 4 Pro (Harman)",
                gains = listOf(-1.2f, -1.6f, 1.2f, 1.8f, 1.5f),
                aliases = listOf("oppoencoair4pro", "encoair4pro"),
            ),
            curated(
                id = "oppo_enco_x3",
                name = "OPPO Enco X3 (Dynaudio Neutral)",
                gains = listOf(-0.6f, -1.0f, 0.8f, 1.2f, 1.0f),
                aliases = listOf("oppoencox3", "encox3"),
            ),
            curated(
                id = "xiaomi_buds_5",
                name = "Xiaomi Buds 5 (Harman Balanced)",
                gains = listOf(-1.0f, -1.4f, 1.2f, 1.6f, 1.2f),
                aliases = listOf("xiaomibuds5"),
            ),
            curated(
                id = "xiaomi_buds_5_pro",
                name = "Xiaomi Buds 5 Pro (Harman Studio)",
                gains = listOf(-0.8f, -1.2f, 1.0f, 1.4f, 1.1f),
                aliases = listOf("xiaomibuds5pro"),
            ),
            curated(
                id = "redmi_buds_6_pro",
                name = "Redmi Buds 6 Pro (Balanced)",
                gains = listOf(-1.6f, -2.0f, 1.5f, 2.0f, 1.3f),
                aliases = listOf("redmibuds6pro"),
            ),
            curated(
                id = "redmi_buds_6_lite",
                name = "Redmi Buds 6 Lite (Balanced)",
                gains = listOf(-2.0f, -2.4f, 1.8f, 2.4f, 1.5f),
                aliases = listOf("redmibuds6lite"),
            ),
            curated(
                id = "redmi_buds_5_pro",
                name = "Redmi Buds 5 Pro (Harman)",
                gains = listOf(-1.4f, -1.8f, 1.4f, 1.9f, 1.2f),
                aliases = listOf("redmibuds5pro"),
            ),
            curated(
                id = "galaxy_buds_3",
                name = "Samsung Galaxy Buds 3 (Balanced)",
                gains = listOf(0.8f, -1.2f, 1.0f, 1.4f, 1.0f),
                aliases = listOf("galaxybuds3", "samsunggalaxybuds3"),
            ),
            curated(
                id = "galaxy_buds_3_pro",
                name = "Samsung Galaxy Buds 3 Pro (Harman Studio)",
                gains = listOf(-0.8f, -1.0f, 0.8f, 1.0f, 0.6f),
                aliases = listOf("galaxybuds3pro", "samsunggalaxybuds3pro"),
            ),
            curated(
                id = "realme_buds_air_6_pro",
                name = "Realme Buds Air 6 Pro (Balanced)",
                gains = listOf(-1.8f, -2.0f, 1.5f, 1.8f, 1.2f),
                aliases = listOf("realmebudsair6pro", "budsair6pro"),
            ),
            curated(
                id = "realme_buds_t310",
                name = "Realme Buds T310 (Balanced)",
                gains = listOf(-2.0f, -2.2f, 1.8f, 2.2f, 1.6f),
                aliases = listOf("realmebudst310", "budst310"),
            ),
            curated(
                id = "huawei_freebuds_6i",
                name = "Huawei FreeBuds 6i (Balanced)",
                gains = listOf(-1.4f, -1.6f, 1.2f, 1.8f, 1.2f),
                aliases = listOf("huaweifreebuds6i", "freebuds6i"),
            ),
            curated(
                id = "soundcore_r50i_nc",
                name = "Anker Soundcore R50i NC (Balanced)",
                gains = listOf(-2.4f, -2.6f, 2.0f, 2.6f, 1.8f),
                aliases = listOf("soundcorer50inc", "r50inc", "r50i"),
            ),
            curated(
                id = "soundcore_liberty_4_nc",
                name = "Anker Soundcore Liberty 4 NC (Harman)",
                gains = listOf(-2.2f, -2.0f, 1.6f, 1.8f, 0.8f),
                aliases = listOf("liberty4nc", "soundcoreliberty4nc"),
            ),
            curated(
                id = "moondrop_space_travel",
                name = "Moondrop Space Travel (VDSF Ref)",
                gains = listOf(1.2f, -0.6f, 0.4f, 0.8f, 1.4f),
                subBass = 1.0f,
                aliases = listOf("moondropspacetravel", "spacetravel"),
            ),
            curated(
                id = "kz_castor_bass",
                name = "KZ Castor Bass Edition (Balanced)",
                gains = listOf(-2.2f, -1.8f, 1.5f, 1.8f, 0.6f),
                aliases = listOf("kzcastor", "castorbass"),
            ),
            curated(
                id = "tangzu_waner_sg",
                name = "Tangzu Wan'er S.G (Vocal Studio)",
                gains = listOf(0.6f, -0.8f, 0.6f, 1.0f, 1.4f),
                aliases = listOf("tangzuwaner", "wanersg"),
            ),
        )

        /** Cari saran profil kurasi otomatis berdasarkan nama perangkat Bluetooth aktif (mis. "OPPO Enco Buds3 Pro"). */
        fun findCuratedSuggestionsForDevice(deviceLabel: String?): List<AutoEqHeadphoneEntry> {
            val compact = deviceLabel.orEmpty().lowercase().replace(Regex("""[^a-z0-9]"""), "")
            if (compact.length < 4) return emptyList()
            return CURATED_PROFILES.filter { profile ->
                profile.matchAliases.any { alias -> compact.contains(alias) || alias.contains(compact) }
            }.map { it.entry }
        }
    }
}
