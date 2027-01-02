package com.xeno.mupa.data.streaming

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.playback.MupaCrossfadeConfig
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.playback.TrackAudioFeatures
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Penganalisis BPM, Loudness, Energi, & Intro Silence nyata untuk Super Crossfade Mupa:
 * - Untuk lagu streaming: membaca BPM + ReplayGain (`gain` dB) dari Deezer API; bila Deezer
 *   mengembalikan `bpm = 0` (~60% katalog), otomatis mengunduh potongan kecil 140 KB (~8.5 dtk)
 *   audio pratinjau lalu mendekode PCM via MediaCodec hardware & menghitung BPM nyata (LPF 160 Hz).
 * - Untuk file lokal (`content://`): mendekode langsung dari penyimpanan perangkat (0 kuota).
 */
@Singleton
class TrackBpmResolver @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val analyzedIds = ConcurrentHashMap<String, Boolean>()
    private val decodeSemaphore = Semaphore(permits = 1)

    suspend fun resolveFeaturesForTrack(track: Track): TrackAudioFeatures? {
        MupaCrossfadeConfig.getTrackFeatures(track.id)?.takeIf { it.bpm != null }?.let { return it }
        if (analyzedIds.containsKey(track.id)) return MupaCrossfadeConfig.getTrackFeatures(track.id)

        return withContext(Dispatchers.IO) {
            if (track.sourceType == AudioSourceType.LOCAL && track.id.startsWith("content://")) {
                val localFeat = decodeSemaphore.withPermit {
                    runCatching { analyzeLocalUriPcm(Uri.parse(track.id)) }.getOrNull()
                }
                if (localFeat != null) {
                    analyzedIds[track.id] = true
                    MupaCrossfadeConfig.putTrackFeatures(track.id, localFeat)
                }
                return@withContext localFeat
            }

            // 1. Cek metadata Deezer (BPM resmi + gain dB + URL preview 30s)
            val meta = fetchDeezerMetadata(track)
            var bpm = meta?.bpm?.takeIf { it in 45f..220f }
            var loudnessDb = meta?.gainDb
            var energy = loudnessDb?.let { ((it + 16f) / 10f).coerceIn(0.15f, 0.98f) }
            var introSilenceMs = 0L

            // 2. Bila Deezer bpm == 0, ukur BPM nyata dari potongan 140KB preview MP3 via MediaCodec!
            if (bpm == null && !meta?.previewUrl.isNullOrBlank()) {
                val pcmFeat = decodeSemaphore.withPermit {
                    runSuspendCatching { analyzePreviewUrlPcm(meta.previewUrl) }.getOrNull()
                }
                if (pcmFeat != null) {
                    bpm = pcmFeat.bpm
                    if (loudnessDb == null) loudnessDb = pcmFeat.loudnessDb
                    if (energy == null) energy = pcmFeat.energy
                    introSilenceMs = pcmFeat.introSilenceMs
                }
            }

            val result = if (bpm != null || loudnessDb != null) {
                TrackAudioFeatures(
                    bpm = bpm,
                    loudnessDb = loudnessDb,
                    energy = energy,
                    introSilenceMs = introSilenceMs,
                )
            } else {
                null
            }

            analyzedIds[track.id] = true
            if (result != null) {
                MupaCrossfadeConfig.putTrackFeatures(track.id, result)
            }
            result
        }
    }

    /**
     * Analisis BPM berurutan (1 per 1, jeda 350ms) agar TIDAK pernah membanjiri jaringan/MediaCodec
     * saat lagu aktif sedang streaming atau buffering.
     */
    suspend fun resolveFeaturesBatch(
        tracks: List<Track>,
        maxTracks: Int = 4,
        shouldAbort: () -> Boolean = { false },
    ): Map<String, TrackAudioFeatures> {
        val out = LinkedHashMap<String, TrackAudioFeatures>()
        val targets = tracks.take(maxTracks)
        for ((idx, track) in targets.withIndex()) {
            if (shouldAbort()) break
            val feat = runSuspendCatching { resolveFeaturesForTrack(track) }.getOrNull()
            if (feat != null) out[track.id] = feat
            if (idx < targets.lastIndex) {
                delay(350L)
            }
        }
        return out
    }

    private data class DeezerMeta(
        val bpm: Float?,
        val gainDb: Float?,
        val previewUrl: String?,
    )

    private suspend fun fetchDeezerMetadata(track: Track): DeezerMeta? {
        val numericId = if (track.id.startsWith("dz_")) {
            track.id.removePrefix("dz_").takeIf { it.all(Char::isDigit) }
        } else {
            null
        }
        val resolvedId = numericId ?: run {
            val q = cleanQuery("${track.title} ${track.artistName}")
            if (q.isBlank()) null else lookupDeezerTrackId(q)
        } ?: return null

        return runSuspendCatching {
            val req = Request.Builder()
                .url("https://api.deezer.com/track/$resolvedId")
                .header("Accept", "application/json")
                .get()
                .build()
            okHttpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@runSuspendCatching null
                val body = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val bpm = obj["bpm"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.takeIf { it in 45f..220f }
                val gain = obj["gain"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.takeIf { it in -25f..3f }
                val preview = obj["preview"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }
                DeezerMeta(bpm = bpm, gainDb = gain, previewUrl = preview)
            }
        }.getOrNull()
    }

    private suspend fun lookupDeezerTrackId(query: String): String? = runSuspendCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://api.deezer.com/search/track?q=$encoded&limit=2")
            .header("Accept", "application/json")
            .get()
            .build()
        okHttpClient.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@runSuspendCatching null
            val body = resp.body?.string().orEmpty()
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return@runSuspendCatching null
            data.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
        }
    }.getOrNull()

    private suspend fun analyzePreviewUrlPcm(previewUrl: String): TrackAudioFeatures? {
        val tempFile = File.createTempFile("mupa_bpm_", ".mp3", appContext.cacheDir)
        return try {
            val req = Request.Builder()
                .url(previewUrl)
                .header("Range", "bytes=0-140000")
                .get()
                .build()
            val downloaded = okHttpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                if (bytes.size < 16_000) return null
                tempFile.writeBytes(bytes)
                true
            }
            if (!downloaded) return null
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(tempFile.absolutePath)
                analyzeExtractorPcm(extractor, maxDecodeMs = 8_000L, measureIntroSilence = false)
            } finally {
                quietly { extractor.release() }
            }
        } finally {
            quietly { tempFile.delete() }
        }
    }

    private fun analyzeLocalUriPcm(uri: Uri): TrackAudioFeatures? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(appContext, uri, null)
            analyzeExtractorPcm(extractor, maxDecodeMs = 9_000L, measureIntroSilence = true)
        } finally {
            quietly { extractor.release() }
        }
    }

    /**
     * Mendekode potongan pendek audio (~8 detik) via hardware MediaCodec lalu menghitung:
     * - BPM nyata berbasis LPF 160 Hz (kick/bass onset flux + comb-filter autokorelasi)
     * - Loudness dB & Energi 0..1
     * - Durasi hening awal (introSilenceMs) untuk file lokal
     */
    private fun analyzeExtractorPcm(
        extractor: MediaExtractor,
        maxDecodeMs: Long,
        measureIntroSilence: Boolean,
    ): TrackAudioFeatures? {
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = fmt
                break
            }
        }
        if (trackIndex < 0 || format == null) return null
        extractor.selectTrack(trackIndex)

        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        var sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44_100
        var channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        val totalDurationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L

        // Untuk file lokal panjang, ukur intro silence dulu atau lompat ke 25% lagu bila tidak butuh intro
        if (!measureIntroSilence && totalDurationUs > 25_000_000L) {
            extractor.seekTo(totalDurationUs / 4L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        }

        val codec = MediaCodec.createDecoderByType(mime)
        val fluxList = ArrayList<Float>(512)
        var overallEnergySum = 0.0
        var overallEnergyHops = 0
        var introSilenceHops = 0
        var foundSound = false

        try {
            codec.configure(format, null, null, 0)
            codec.start()

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var decodedFramesTotal = 0L
            val maxFrames = (sampleRate * maxDecodeMs) / 1_000L

            var hopSize = (sampleRate / HOP_HZ).coerceAtLeast(160)
            var effFs = (sampleRate / 4.0).coerceAtLeast(2_000.0)
            var bassAlpha = (1.0 / effFs) / ((1.0 / (2.0 * PI * 160.0)) + (1.0 / effFs))
            var bassLpf = 0.0
            var hopBassSq = 0.0
            var hopFullSq = 0.0
            var hopCount = 0
            var prevBassRms = 0f

            var safetyLoops = 0
            while (!outputDone && safetyLoops < 800) {
                safetyLoops++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 8)
                        }
                        hopSize = (sampleRate / HOP_HZ).coerceAtLeast(160)
                        effFs = (sampleRate / 4.0).coerceAtLeast(2_000.0)
                        bassAlpha = (1.0 / effFs) / ((1.0 / (2.0 * PI * 160.0)) + (1.0 / effFs))
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            val bytesPerFrame = 2 * channels
                            val frames = info.size / bytesPerFrame
                            var f = 0
                            while (f < frames) {
                                val pos = info.offset + f * bytesPerFrame
                                val s = outBuf.getShort(pos).toDouble() / 32768.0
                                bassLpf += bassAlpha * (s - bassLpf)
                                hopBassSq += bassLpf * bassLpf
                                hopFullSq += s * s
                                hopCount += 4
                                if (hopCount >= hopSize) {
                                    val n = (hopCount / 4.0).coerceAtLeast(1.0)
                                    val bassRms = sqrt(hopBassSq / n).toFloat()
                                    val fullRms = sqrt(hopFullSq / n).toFloat()
                                    if (!foundSound) {
                                        if (fullRms > 0.014f) {
                                            foundSound = true
                                        } else {
                                            introSilenceHops++
                                        }
                                    }
                                    if (foundSound) {
                                        val flux = (bassRms - prevBassRms).coerceAtLeast(0f)
                                        fluxList.add(flux)
                                        overallEnergySum += fullRms
                                        overallEnergyHops++
                                    }
                                    prevBassRms = bassRms
                                    hopBassSq = 0.0
                                    hopFullSq = 0.0
                                    hopCount = 0
                                }
                                f += 4
                            }
                            decodedFramesTotal += frames
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || decodedFramesTotal >= maxFrames) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            quietly { codec.stop() }
            quietly { codec.release() }
        }

        if (fluxList.size < 120) return null
        val bpm = computeCombBpm(fluxList)
        val meanRms = if (overallEnergyHops > 0) (overallEnergySum / overallEnergyHops).toFloat() else 0.1f
        val loudnessDb = (20.0 * log10(meanRms.coerceAtLeast(0.001f).toDouble())).toFloat().coerceIn(-24f, -2f)
        val energy = ((meanRms - 0.03f) / 0.28f).coerceIn(0.1f, 0.98f)
        val introMs = if (measureIntroSilence) (introSilenceHops * (1_000L / HOP_HZ)).coerceIn(0L, 2_200L) else 0L

        return TrackAudioFeatures(
            bpm = bpm,
            loudnessDb = loudnessDb,
            energy = energy,
            introSilenceMs = introMs,
        )
    }

    /**
     * Autokorelasi comb-filter pada onset bass 50Hz dengan penguatan harmonik 2x/0.5x
     * agar tempo 68..176 BPM akurat tanpa bingung sub-harmonik.
     */
    private fun computeCombBpm(flux: List<Float>): Float? {
        val n = flux.size
        var bestLag = -1
        var bestScore = 0f

        for (lag in MIN_LAG..MAX_LAG) {
            var corr = 0f
            val limit = n - lag
            if (limit <= 20) continue
            for (i in 0 until limit) {
                corr += flux[i] * flux[i + lag]
            }
            var score = corr / limit
            // Tambahkan sedikit kontribusi harmonik 2x lag (ketukan bar penuh) agar beat konsisten
            val dblLag = lag * 2
            if (dblLag < n - 20) {
                var corr2 = 0f
                val limit2 = n - dblLag
                for (i in 0 until limit2) {
                    corr2 += flux[i] * flux[i + dblLag]
                }
                score += (corr2 / limit2) * 0.45f
            }
            val candBpm = (60f * HOP_HZ) / lag.toFloat()
            val prior = if (candBpm in 82f..148f) 1.12f else 1.0f
            if (score * prior > bestScore) {
                bestScore = score * prior
                bestLag = lag
            }
        }
        if (bestLag <= 0 || bestScore <= 0f) return null
        return ((60f * HOP_HZ) / bestLag.toFloat()).coerceIn(68f, 176f)
    }

    private fun cleanQuery(raw: String): String =
        raw.replace(Regex("""\([^)]*\)|\[[^]]*]"""), " ")
            .replace(Regex("""\s*[-–—|/]+\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

    companion object {
        private const val HOP_HZ = 50
        private const val MIN_LAG = 17 // ~176 BPM
        private const val MAX_LAG = 44 // ~68 BPM
    }
}

/**
 * Pengurut antrean pintar berbasis alur BPM harmonik + energi musik untuk Super Crossfade.
 */
object SmartTempoQueueOrderer {
    fun reorderUpcomingByTempo(
        queue: List<Track>,
        currentIndex: Int,
        featuresMap: Map<String, TrackAudioFeatures>,
    ): List<Track> {
        if (queue.size <= currentIndex + 2 || currentIndex !in queue.indices) return queue

        val prefix = queue.take(currentIndex + 1)
        val upcoming = queue.drop(currentIndex + 1)
        val withBpm = upcoming.filter { featuresMap[it.id]?.bpm != null }.toMutableList()
        val withoutBpm = upcoming.filter { featuresMap[it.id]?.bpm == null }

        if (withBpm.size <= 1) return queue

        val ordered = ArrayList<Track>(upcoming.size)
        val startFeat = featuresMap[queue[currentIndex].id] ?: featuresMap[withBpm.first().id]
        var anchorBpm = startFeat?.bpm ?: 115f
        var anchorEnergy = startFeat?.energy ?: 0.5f

        while (withBpm.isNotEmpty()) {
            var bestIdx = 0
            var bestCost = Float.MAX_VALUE
            for (i in withBpm.indices) {
                val feat = featuresMap[withBpm[i].id] ?: continue
                val bpm = feat.bpm ?: continue
                val bpmDist = MupaCrossfadeConfig.harmonicBpmDistance(anchorBpm, bpm)
                val energyDist = abs(anchorEnergy - (feat.energy ?: anchorEnergy)) * 14f
                val totalCost = bpmDist + energyDist
                if (totalCost < bestCost) {
                    bestCost = totalCost
                    bestIdx = i
                }
            }
            val picked = withBpm.removeAt(bestIdx)
            ordered.add(picked)
            val pickedFeat = featuresMap[picked.id]
            anchorBpm = pickedFeat?.bpm ?: anchorBpm
            anchorEnergy = pickedFeat?.energy ?: anchorEnergy
        }
        ordered.addAll(withoutBpm)
        return prefix + ordered
    }
}
