package com.xeno.mupa.data.recognition

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class RecognizedSongMatch(
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val albumTitle: String? = null,
) {
    val searchQuery: String
        get() = "$title $artist".trim()
}

sealed interface SongRecognitionPhase {
    data object Idle : SongRecognitionPhase
    data class Listening(val amplitude: Float, val elapsedSec: Float, val status: String) : SongRecognitionPhase
    data class Matching(val status: String) : SongRecognitionPhase
    data class Matched(val match: RecognizedSongMatch) : SongRecognitionPhase
    data class Failed(val message: String) : SongRecognitionPhase
}

/**
 * Mupa v3.8.1 — Pengenal Lagu Akurasi Tinggi 100% Pure Kotlin (0 API Key):
 * 1. Memilih sumber audio RAW (`UNPROCESSED` -> `VOICE_RECOGNITION` -> `MIC`) agar spektrum musik
 *    tidak dirusak noise-cancellation telepon HyperOS/Android.
 * 2. DSP pra-FFT: buang transien ketukan 0.35 dtk awal + hapus DC-offset + auto-gain peak normalization
 *    agar musik dari speaker pelan atau ruangan ramai tetap terbaca tajam.
 * 3. Sliding 3-window progressive matching (3.8 dtk -> 6.8 dtk -> 10.0 dtk) untuk deteksi super cepat & akurat.
 * 4. Helper peluncur Google Song Search / Hum-to-Search bawaan Android untuk senandung tanpa lirik.
 */
object MupaSongRecognizer {
    @Volatile
    private var sharedHttpClient: OkHttpClient? = null

    fun attachHttpClient(client: OkHttpClient) {
        sharedHttpClient = client
    }
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FFT_SIZE = 2048
    private const val FFT_OUT = FFT_SIZE / 2 + 1
    private const val RING_SIZE = 256
    private const val MAX_PEAKS = 255
    private const val SKIP_INITIAL_SAMPLES = (TARGET_SAMPLE_RATE * 0.30).toInt()
    private const val WINDOW_1_SEC = 3.2
    private const val WINDOW_2_SEC = 5.6
    private const val WINDOW_3_SEC = 8.2
    private const val MAX_RECORD_SEC = 10.6

    private val HANNING = DoubleArray(FFT_SIZE) { i ->
        0.5 * (1.0 - cos(2.0 * PI * (i + 1).toDouble() / 2049.0))
    }

    private val USER_AGENTS = listOf(
        "Dalvik/2.1.0 (Linux; U; Android 14; Pixel 8 Pro Build/UQ1A.240205.004)",
        "Dalvik/2.1.0 (Linux; U; Android 14; SM-S928B Build/UP1A.231005.007)",
        "Dalvik/2.1.0 (Linux; U; Android 13; 2311DRK48G Build/TKQ1.221114.001)",
    )
    private val TIMEZONES = listOf("Asia/Jakarta", "Asia/Tokyo", "Asia/Singapore", "Europe/London")

    fun buildGoogleSongSearchIntent(context: Context): Intent? {
        val candidates = listOf(
            Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH").apply {
                setPackage("com.google.android.googlequicksearchbox")
            },
            Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH"),
        )
        val pm = context.packageManager
        for (intent in candidates) {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, 0)
            }
            if (resolved != null) return intent
        }
        return null
    }

    @SuppressLint("MissingPermission")
    suspend fun listenAndRecognize(
        onPhase: (SongRecognitionPhase) -> Unit,
    ): RecognizedSongMatch? = withContext(Dispatchers.IO) {
        val (recorder, sampleRate, minBuf) = openBestAudioRecorder() ?: run {
            onPhase(SongRecognitionPhase.Failed("Mikrofon tidak tersedia atau sedang dipakai aplikasi lain."))
            return@withContext null
        }

        val collected16k = ArrayList<Short>(TARGET_SAMPLE_RATE * 11)
        val readBuf = ShortArray((minBuf / 2).coerceAtLeast(1024))
        var triedWindow1 = false
        var triedWindow2 = false
        var triedWindow3 = false
        var maxPeakSeen = 0
        val startMs = System.currentTimeMillis()

        try {
            recorder.startRecording()
            onPhase(SongRecognitionPhase.Listening(0.14f, 0f, "Mendengarkan musik di sekitar..."))

            while (currentCoroutineContext().isActive) {
                val read = recorder.read(readBuf, 0, readBuf.size)
                if (read < 0) {
                    onPhase(SongRecognitionPhase.Failed("Mikrofon terputus atau dipakai aplikasi lain. Coba lagi."))
                    return@withContext null
                }
                if (read == 0) {
                    if ((System.currentTimeMillis() - startMs) >= MAX_RECORD_SEC * 1000L) break
                    kotlinx.coroutines.delay(15L)
                    continue
                }

                var sumSq = 0.0
                for (i in 0 until read) {
                    val v = readBuf[i].toInt()
                    val av = abs(v)
                    if (av > maxPeakSeen) maxPeakSeen = av
                    sumSq += v.toDouble() * v.toDouble()
                }
                val rms = sqrt(sumSq / read) / 32768.0
                val normAmp = (rms * 6.5).coerceIn(0.06, 1.0).toFloat()

                appendResampledTo16k(readBuf, read, sampleRate, collected16k)
                val elapsedSec = (System.currentTimeMillis() - startMs) / 1000f
                val statusMsg = when {
                    elapsedSec > 1.2f && normAmp < 0.13f -> "Suara agak pelan, dekatkan ke speaker..."
                    elapsedSec < 3.0f -> "Mendengarkan musik di sekitar..."
                    elapsedSec < 5.5f -> "Sinyal jernih · mencocokkan sidik jari audio..."
                    elapsedSec < 8.0f -> "Memindai puncak melodi & vokal..."
                    else -> "Analisis mendalam (coba lebih dekat ke speaker)..."
                }
                onPhase(SongRecognitionPhase.Listening(normAmp, elapsedSec, statusMsg))

                // Window 1 (~3.2 dtk): deteksi kilat untuk musik jernih
                if (!triedWindow1 && collected16k.size >= (TARGET_SAMPLE_RATE * WINDOW_1_SEC).toInt()) {
                    triedWindow1 = true
                    val slice = prepareCleanSlice(collected16k, fromIndex = SKIP_INITIAL_SAMPLES)
                    if (slice.size >= TARGET_SAMPLE_RATE * 2) {
                        val hit = runSuspendCatching { matchPcm16k(slice) }.getOrNull()
                        if (hit != null) {
                            onPhase(SongRecognitionPhase.Matched(hit))
                            return@withContext hit
                        }
                    }
                }

                // Window 2 (~5.6 dtk): 4.5 detik terbaru saat chorus/vokal masuk
                if (!triedWindow2 && collected16k.size >= (TARGET_SAMPLE_RATE * WINDOW_2_SEC).toInt()) {
                    triedWindow2 = true
                    val startIdx = (collected16k.size - (TARGET_SAMPLE_RATE * 4.5).toInt()).coerceAtLeast(SKIP_INITIAL_SAMPLES)
                    val slice = prepareCleanSlice(collected16k, fromIndex = startIdx)
                    val hit = runSuspendCatching { matchPcm16k(slice) }.getOrNull()
                    if (hit != null) {
                        onPhase(SongRecognitionPhase.Matched(hit))
                        return@withContext hit
                    }
                }

                // Window 3 (~8.2 dtk): 5 detik terbaru untuk lagu dengan intro panjang
                if (!triedWindow3 && collected16k.size >= (TARGET_SAMPLE_RATE * WINDOW_3_SEC).toInt()) {
                    triedWindow3 = true
                    val startIdx = (collected16k.size - TARGET_SAMPLE_RATE * 5).coerceAtLeast(SKIP_INITIAL_SAMPLES)
                    val slice = prepareCleanSlice(collected16k, fromIndex = startIdx)
                    val hit = runSuspendCatching { matchPcm16k(slice) }.getOrNull()
                    if (hit != null) {
                        onPhase(SongRecognitionPhase.Matched(hit))
                        return@withContext hit
                    }
                }

                if (elapsedSec >= MAX_RECORD_SEC) break
            }
        } finally {
            quietly { recorder.stop() }
            quietly { recorder.release() }
        }

        if (!currentCoroutineContext().isActive) return@withContext null
        if (collected16k.size < TARGET_SAMPLE_RATE * 2) {
            onPhase(SongRecognitionPhase.Failed("Rekaman terlalu singkat. Coba dekatkan ke sumber suara."))
            return@withContext null
        }
        if (maxPeakSeen < 180) {
            onPhase(SongRecognitionPhase.Failed("Suara terlalu pelan atau hening. Dekatkan ponsel ke speaker, atau gunakan tab Nyanyi/Lirik."))
            return@withContext null
        }

        onPhase(SongRecognitionPhase.Matching("Mencocokkan rekaman penuh..."))
        val fullClean = prepareCleanSlice(collected16k, fromIndex = SKIP_INITIAL_SAMPLES)
        val finalMatch = runSuspendCatching { matchPcm16k(fullClean) }.getOrElse { err ->
            onPhase(SongRecognitionPhase.Failed(err.message ?: "Gagal menghubungi layanan pengenal lagu."))
            return@withContext null
        }

        if (finalMatch != null) {
            onPhase(SongRecognitionPhase.Matched(finalMatch))
            finalMatch
        } else {
            onPhase(
                SongRecognitionPhase.Failed(
                    "Belum cocok dengan rekaman asli. Jika kamu bersenandung atau menyanyi sendiri, coba tab \"Nyanyi / Lirik\" atau Google Hum-to-Search di bawah!",
                ),
            )
            null
        }
    }

    @SuppressLint("MissingPermission")
    private fun openBestAudioRecorder(): Triple<AudioRecord, Int, Int>? {
        val sources = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                add(MediaRecorder.AudioSource.UNPROCESSED)
            }
            add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            add(MediaRecorder.AudioSource.MIC)
        }
        val rates = intArrayOf(44_100, 48_000, 16_000)
        for (src in sources) {
            for (rate in rates) {
                val minBuf = AudioRecord.getMinBufferSize(
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                if (minBuf <= 0) continue
                val rec = runCatching {
                    AudioRecord(
                        src,
                        rate,
                        AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        minBuf * 3,
                    )
                }.getOrNull()
                if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                    return Triple(rec, rate, minBuf)
                }
                quietly { rec?.release() }
            }
        }
        return null
    }

    /**
     * DSP pra-FFT v6.1.0:
     * 1. High-Pass Filter ~85 Hz (1-pole IIR) membuang gemuruh ruangan/AC/getaran tangan.
     * 2. DC-offset removal + Auto-Gain peak normalization (~-3 dBFS) + soft-clipping ringan
     *    agar spektrum 250 Hz–5 kHz tetap tajam meski sumber suara pelan/jauh.
     */
    private fun prepareCleanSlice(samples: ArrayList<Short>, fromIndex: Int): ShortArray {
        val start = fromIndex.coerceIn(0, samples.size)
        val len = samples.size - start
        if (len <= 0) return ShortArray(0)

        // 1-pole High-Pass Filter (~85 Hz @ 16 kHz, alpha = 0.967)
        val hp = DoubleArray(len)
        var prevIn = samples[start].toDouble()
        var prevOut = 0.0
        var sum = 0.0
        for (i in 0 until len) {
            val x = samples[start + i].toDouble()
            val y = 0.967 * (prevOut + x - prevIn)
            prevIn = x
            prevOut = y
            hp[i] = y
            sum += y
        }
        val mean = sum / len
        var peak = 1.0
        for (i in 0 until len) {
            val v = abs(hp[i] - mean)
            if (v > peak) peak = v
        }
        val targetPeak = 24_000.0
        val gain = if (peak in 90.0..targetPeak) (targetPeak / peak).coerceAtMost(9.5) else 1.0
        return ShortArray(len) { idx ->
            val centered = (hp[idx] - mean) * gain
            centered.toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /**
     * Resolusi potongan lirik / nyanyian suara ke Judul + Artis lewat LRCLIB publik (0 API key, shared OkHttpClient).
     * Mengembalikan null jika input lebih cocok dicari langsung sebagai judul/artis.
     */
    suspend fun resolveSpokenLyricsToSong(spokenText: String): RecognizedSongMatch? = withContext(Dispatchers.IO) {
        val cleaned = spokenText.trim().replace(Regex("\\s+"), " ")
        val words = cleaned.split(' ').filter { it.length >= 2 }
        if (words.size < 3) return@withContext null

        val encoded = java.net.URLEncoder.encode(cleaned, "UTF-8")
        val url = "https://lrclib.net/api/search?q=$encoded"
        val body = runSuspendCatching {
            val client = sharedHttpClient
            if (client != null) {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mupa/6.1.0 (Android)")
                    .get()
                    .build()
                client.newCall(req).awaitResponse().use { resp ->
                    if (!resp.isSuccessful) return@runSuspendCatching null
                    resp.body?.string()
                }
            } else {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_000
                    readTimeout = 3_000
                    setRequestProperty("User-Agent", "Mupa/6.1.0 (Android)")
                }
                try {
                    if (conn.responseCode !in 200..299) null else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }
        }.getOrNull() ?: return@withContext null

        val arr = runCatching { org.json.JSONArray(body) }.getOrNull() ?: return@withContext null
        if (arr.length() == 0) return@withContext null

        val queryTokens = words.map { it.lowercase() }.toSet()
        var bestObj: JSONObject? = null
        var bestScore = 0
        val scanLimit = minOf(arr.length(), 8)
        for (i in 0 until scanLimit) {
            val obj = arr.optJSONObject(i) ?: continue
            val trackName = obj.optString("trackName").trim()
            val artistName = obj.optString("artistName").trim()
            if (trackName.isBlank() || artistName.isBlank()) continue
            val plain = obj.optString("plainLyrics").lowercase()
            val titleLower = trackName.lowercase()
            var score = 0
            if (plain.contains(cleaned.lowercase())) score += 8
            if (titleLower.contains(cleaned.lowercase())) score += 6
            for (tok in queryTokens) {
                if (plain.contains(tok)) score += 2
                if (titleLower.contains(tok)) score += 2
            }
            if (score > bestScore) {
                bestScore = score
                bestObj = obj
            }
        }
        val winner = bestObj?.takeIf { bestScore >= 4 } ?: return@withContext null
        RecognizedSongMatch(
            title = winner.optString("trackName").trim(),
            artist = winner.optString("artistName").trim(),
            albumTitle = winner.optString("albumName").takeIf { it.isNotBlank() },
        )
    }

    private fun appendResampledTo16k(
        input: ShortArray,
        count: Int,
        inputRate: Int,
        out: ArrayList<Short>,
    ) {
        if (inputRate == TARGET_SAMPLE_RATE) {
            for (i in 0 until count) out.add(input[i])
            return
        }
        // Box-averaged decimation sederhana untuk anti-aliasing sebelum 16 kHz
        val ratio = inputRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
        val outCount = (count / ratio).toInt().coerceAtLeast(1)
        for (i in 0 until outCount) {
            val srcStart = (i * ratio).toInt().coerceIn(0, count - 1)
            val srcEnd = (((i + 1) * ratio).toInt()).coerceIn(srcStart + 1, count)
            var acc = 0L
            for (k in srcStart until srcEnd) acc += input[k].toLong()
            val avg = (acc / (srcEnd - srcStart).coerceAtLeast(1)).toInt().coerceIn(-32768, 32767)
            out.add(avg.toShort())
        }
    }

    internal fun generateSignatureFromPcm16k(pcm: ShortArray): String =
        SignatureState().process(pcm)

    private suspend fun matchPcm16k(pcm: ShortArray): RecognizedSongMatch? {
        val signatureUri = generateSignatureFromPcm16k(pcm)
        val sampleMs = ((pcm.size.toLong() * 1000L) / TARGET_SAMPLE_RATE).coerceAtLeast(1000L)
        val timestamp = System.currentTimeMillis() / 1000L
        val uuid1 = UUID.randomUUID().toString().uppercase()
        val uuid2 = UUID.randomUUID().toString()

        val payload = JSONObject().apply {
            put(
                "geolocation",
                JSONObject().apply {
                    put("altitude", Random.nextDouble() * 300.0 + 50.0)
                    put("latitude", -6.2 + Random.nextDouble() * 0.2)
                    put("longitude", 106.8 + Random.nextDouble() * 0.2)
                },
            )
            put(
                "signature",
                JSONObject().apply {
                    put("samplems", sampleMs)
                    put("timestamp", timestamp)
                    put("uri", signatureUri)
                },
            )
            put("timestamp", timestamp)
            put("timezone", TIMEZONES.random())
        }.toString()

        val endpoint = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/$uuid1/$uuid2" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
        val ua = USER_AGENTS.random()
        val client = sharedHttpClient
        val body: String = if (client != null) {
            val req = Request.Builder()
                .url(endpoint)
                .header("User-Agent", ua)
                .header("Content-Language", "en_US")
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(req).awaitResponse().use { resp ->
                if (resp.code == 429) error("Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi.")
                if (!resp.isSuccessful) return null
                resp.body?.string().orEmpty()
            }
        } else {
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 10_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Content-Language", "en_US")
            }
            try {
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                if (code == 429) error("Terlalu banyak permintaan. Tunggu sebentar lalu coba lagi.")
                if (code !in 200..299) return null
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        val root = JSONObject(body)
        val track = root.optJSONObject("track") ?: return null
        val title = track.optString("title").trim()
        val subtitle = track.optString("subtitle").trim()
        if (title.isBlank()) return null

        val images = track.optJSONObject("images")
        val art = images?.optString("coverarthq")?.takeIf { it.isNotBlank() }
            ?: images?.optString("coverart")?.takeIf { it.isNotBlank() }

        var album: String? = null
        val sections = track.optJSONArray("sections")
        if (sections != null) {
            for (i in 0 until sections.length()) {
                val meta = sections.optJSONObject(i)?.optJSONArray("metadata") ?: continue
                for (j in 0 until meta.length()) {
                    val m = meta.optJSONObject(j) ?: continue
                    if (m.optString("title").equals("Album", ignoreCase = true)) {
                        album = m.optString("text").takeIf { it.isNotBlank() }
                    }
                }
            }
        }
        return RecognizedSongMatch(title = title, artist = subtitle, artworkUrl = art, albumTitle = album)
    }

    private data class Peak(val fftPass: Int, val mag: Int, val bin: Int)

    private class SignatureState {
        private val ring = IntArray(FFT_SIZE)
        private var ringPos = 0
        private val fftOut = Array(RING_SIZE) { DoubleArray(FFT_OUT) }
        private var fftPos = 0
        private val spread = Array(RING_SIZE) { DoubleArray(FFT_OUT) }
        private var spreadPos = 0
        private var spreadWritten = 0
        private var numSamples = 0
        private val bandPeaks = Array(4) { ArrayList<Peak>() }
        private var totalPeaks = 0

        fun process(pcm: ShortArray): String {
            var offset = 0
            while (offset + 128 <= pcm.size) {
                if (numSamples.toDouble() / TARGET_SAMPLE_RATE >= 12.0 && totalPeaks >= MAX_PEAKS) break
                numSamples += 128
                for (k in offset until offset + 128) {
                    ring[ringPos] = pcm[k].toInt()
                    ringPos = (ringPos + 1) % FFT_SIZE
                }
                doFft()
                doSpread()
                if (spreadWritten >= 47) doPeaks()
                offset += 128
            }
            return encode()
        }

        private fun doFft() {
            val win = DoubleArray(FFT_SIZE) { i -> ring[(ringPos + i) % FFT_SIZE].toDouble() * HANNING[i] }
            computeRfft(win).copyInto(fftOut[fftPos])
            fftPos = (fftPos + 1) % RING_SIZE
        }

        private fun doSpread() {
            val lastIdx = (fftPos - 1 + RING_SIZE) % RING_SIZE
            val sp = fftOut[lastIdx].copyOf()
            for (p in 0 until FFT_OUT - 2) {
                sp[p] = maxOf(sp[p], sp[p + 1], sp[p + 2])
            }
            for (p in 0 until FFT_OUT) {
                var mv = sp[p]
                for (off in intArrayOf(-1, -3, -6)) {
                    val idx = ((spreadPos + off) % RING_SIZE + RING_SIZE) % RING_SIZE
                    val old = spread[idx][p]
                    if (old > mv) mv = old
                    spread[idx][p] = mv
                }
            }
            sp.copyInto(spread[spreadPos])
            spreadPos = (spreadPos + 1) % RING_SIZE
            spreadWritten++
        }

        private fun doPeaks() {
            val fftM46 = fftOut[(fftPos - 46 + RING_SIZE * 2) % RING_SIZE]
            val spM49 = spread[(spreadPos - 49 + RING_SIZE * 2) % RING_SIZE]
            val others = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)
            val neighbors = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)

            for (bin in 10 until FFT_OUT - 8) {
                val v = fftM46[bin]
                if (v < 1.0 / 64.0 || v < spM49[bin]) continue
                var maxN = 0.0
                for (nOff in neighbors) {
                    val nv = spM49[bin + nOff]
                    if (nv > maxN) maxN = nv
                }
                if (v <= maxN) continue
                for (oOff in others) {
                    val sIdx = ((spreadPos + oOff) % RING_SIZE + RING_SIZE) % RING_SIZE
                    val ov = spread[sIdx][bin - 1]
                    if (ov > maxN) maxN = ov
                }
                if (v <= maxN) continue

                val fftNum = spreadWritten - 46
                val pm = ln(max(1.0 / 64.0, v)) * 1477.3 + 6144.0
                val pBefore = ln(max(1.0 / 64.0, fftM46[bin - 1])) * 1477.3 + 6144.0
                val pAfter = ln(max(1.0 / 64.0, fftM46[bin + 1])) * 1477.3 + 6144.0
                val var1 = pm * 2.0 - pBefore - pAfter
                if (var1 == 0.0) continue
                val var2 = (pAfter - pBefore) * 32.0 / var1
                val corrBin = bin * 64.0 + var2
                val freqHz = corrBin * (16000.0 / 2.0 / 1024.0 / 64.0)
                val band = when {
                    freqHz < 250.0 -> continue
                    freqHz < 520.0 -> 0
                    freqHz < 1450.0 -> 1
                    freqHz < 3500.0 -> 2
                    freqHz <= 5500.0 -> 3
                    else -> continue
                }
                bandPeaks[band].add(Peak(fftNum, pm.toInt(), corrBin.toInt()))
                totalPeaks++
            }
        }

        private fun encode(): String {
            val content = ByteArrayOutputStream()
            for (bandId in 0..3) {
                val peaks = bandPeaks[bandId]
                if (peaks.isEmpty()) continue
                val pb = ByteArrayOutputStream()
                var prevPass = 0
                for (pk in peaks) {
                    val diff = pk.fftPass - prevPass
                    if (diff >= 255) {
                        pb.write(0xFF)
                        writeLe32(pb, pk.fftPass)
                        prevPass = pk.fftPass
                    }
                    pb.write(pk.fftPass - prevPass)
                    writeLe16(pb, pk.mag)
                    writeLe16(pb, pk.bin)
                    prevPass = pk.fftPass
                }
                val bytes = pb.toByteArray()
                writeLe32(content, 0x60030040 + bandId)
                writeLe32(content, bytes.size)
                content.write(bytes)
                repeat((4 - bytes.size % 4) % 4) { content.write(0) }
            }
            val cBytes = content.toByteArray()
            val header = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(0xcafe2580.toInt())
                putInt(0)
                putInt(cBytes.size + 8)
                putInt(0x94119c00.toInt())
                putInt(0); putInt(0); putInt(0)
                putInt(3 shl 27)
                putInt(0); putInt(0)
                putInt((numSamples + TARGET_SAMPLE_RATE * 0.24).toInt())
                putInt((15 shl 19) + 0x40000)
            }.array()

            val full = ByteArrayOutputStream(56 + cBytes.size)
            full.write(header)
            writeLe32(full, 0x40000000)
            writeLe32(full, cBytes.size + 8)
            full.write(cBytes)
            val fullBytes = full.toByteArray()

            val crc = CRC32().apply { update(fullBytes, 8, fullBytes.size - 8) }.value.toInt()
            fullBytes[4] = (crc and 0xFF).toByte()
            fullBytes[5] = ((crc ushr 8) and 0xFF).toByte()
            fullBytes[6] = ((crc ushr 16) and 0xFF).toByte()
            fullBytes[7] = ((crc ushr 24) and 0xFF).toByte()
            val b64 = Base64.encodeToString(fullBytes, Base64.NO_WRAP)
            return "data:audio/vnd.shazam.sig;base64,$b64"
        }
    }

    private fun writeLe32(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }

    private fun writeLe16(out: ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun computeRfft(windowed: DoubleArray): DoubleArray {
        val n = windowed.size
        val re = windowed.copyOf()
        val im = DoubleArray(n)
        var j = 0
        for (i in 1 until n) {
            var bit = n ushr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit ushr 1
            }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val half = len ushr 1
            val ang = -PI / half
            val wBaseRe = cos(ang)
            val wBaseIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (k in 0 until half) {
                    val u = i + k
                    val v = u + half
                    val eRe = re[u]; val eIm = im[u]
                    val oRe = re[v] * wRe - im[v] * wIm
                    val oIm = re[v] * wIm + im[v] * wRe
                    re[u] = eRe + oRe; im[u] = eIm + oIm
                    re[v] = eRe - oRe; im[v] = eIm - oIm
                    val nextRe = wRe * wBaseRe - wIm * wBaseIm
                    wIm = wRe * wBaseIm + wIm * wBaseRe
                    wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
        val scale = 1.0 / (1 shl 17)
        return DoubleArray(FFT_OUT) { idx ->
            val mag = (re[idx] * re[idx] + im[idx] * im[idx]) * scale
            if (mag < 1e-10) 1e-10 else mag
        }
    }
}
