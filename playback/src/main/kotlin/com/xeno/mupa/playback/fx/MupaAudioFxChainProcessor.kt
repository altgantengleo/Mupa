package com.xeno.mupa.playback.fx

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt

/**
 * MupaAudioFxChainProcessor (v7.3.0 — 100% Pure Kotlin, 32-bit Float internal):
 * - Dual-format native: `PCM_FLOAT` & `PCM_16BIT` (Android 14–16 float output tetap aktif penuh).
 * - Single-pass fused `FloatArray` working buffer: 1× decode -> Spatial -> Freeverb+ -> 8D/Seat -> Loudness -> Lookahead Limiter -> 1× encode (+ TPDF dither 16-bit).
 * - Zero-copy pass-through bypass (`0%` CPU) saat seluruh efek nonaktif dan ekor reverb/limiter sudah hening.
 * - Crossfade-safe dual-deck clone: setiap dek memiliki state DSP terisolasi namun berbagi `@Volatile` config snapshot.
 * - Guard `tailDrained` 1× per `onQueueEndOfStream()` untuk mencegah bug loop drain limiter tanpa henti.
 */
@OptIn(UnstableApi::class)
class MupaAudioFxChainProcessor : BaseAudioProcessor() {

    @Volatile
    private var config: MupaAudioFxConfig = MupaAudioFxConfig()

    @Volatile
    private var sharedHrtfSphere: MupaHrtfSphere? = null

    @Volatile
    private var hrtfSphereLoader: (() -> MupaHrtfSphere?)? = null

    private val hrtfLoadInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile
    private var lastHrtfLoadFailureMs: Long = 0L
    private var isSyncedClone: Boolean = false

    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var inputEncoding: Int = C.ENCODING_PCM_16BIT

    private val reverbStage = MupaReverbStage()
    private val spatialAndPanStage = MupaSpatialAndPanStage()
    private val dynamicsStage = MupaDynamicsStage()

    private var workBuffer = FloatArray(0)
    private var tailDrained = false
    private var configured = false

    /** Sisa hening awal limiter yang dibuang setelah ekornya sudah dikeluarkan saat rantai dikuras. */
    private var framesToSkip = 0

    private val syncedClones = CopyOnWriteArrayList<MupaAudioFxChainProcessor>()

    fun setHrtfSphereLoader(loader: () -> MupaHrtfSphere?) {
        hrtfSphereLoader = loader
    }

    fun attachHrtfSphere(sphere: MupaHrtfSphere?) {
        sharedHrtfSphere = sphere
        spatialAndPanStage.setHrtfSphere(sphere)
        syncedClones.forEach { it.attachHrtfSphere(sphere) }
    }

    private fun ensureHrtfSphereLoadedIfNeeded(newConfig: MupaAudioFxConfig) {
        if (isSyncedClone) return
        if (!newConfig.spatial.enabled || newConfig.spatial.mode != MupaSpatialMode.HRTF) return
        if (sharedHrtfSphere != null) return
        val loader = hrtfSphereLoader ?: return
        val nowMs = System.currentTimeMillis()
        if (lastHrtfLoadFailureMs > 0L && nowMs - lastHrtfLoadFailureMs < 30_000L) return
        if (!hrtfLoadInFlight.compareAndSet(false, true)) return
        Thread({
            try {
                val loaded = runCatching { loader() }.getOrNull()
                if (loaded != null) {
                    lastHrtfLoadFailureMs = 0L
                    attachHrtfSphere(loaded)
                } else {
                    lastHrtfLoadFailureMs = System.currentTimeMillis()
                }
            } finally {
                hrtfLoadInFlight.set(false)
            }
        }, "mupa-hrtf-loader").apply {
            isDaemon = true
            start()
        }
    }

    fun currentConfig(): MupaAudioFxConfig = config

    fun updateConfig(newConfig: MupaAudioFxConfig) {
        config = newConfig
        ensureHrtfSphereLoadedIfNeeded(newConfig)
        syncedClones.forEach { it.updateConfig(newConfig) }
    }

    fun createSyncedClone(): MupaAudioFxChainProcessor {
        val clone = MupaAudioFxChainProcessor()
        clone.isSyncedClone = true
        clone.hrtfSphereLoader = hrtfSphereLoader
        sharedHrtfSphere?.let { clone.attachHrtfSphere(it) }
        clone.updateConfig(config)
        syncedClones.add(clone)
        return clone
    }

    fun removeSyncedClone(clone: MupaAudioFxChainProcessor) {
        syncedClones.remove(clone)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount !in 1..2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        inputEncoding = inputAudioFormat.encoding
        // Media3 memanggil ini di tiap pergantian lagu; format yang sama tidak boleh memotong gema lagu sebelumnya.
        if (configured && sampleRateHz == inputAudioFormat.sampleRate && channelCount == inputAudioFormat.channelCount) {
            return inputAudioFormat
        }
        configured = true
        sampleRateHz = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        reverbStage.configure(sampleRateHz, channelCount)
        spatialAndPanStage.setHrtfSphere(sharedHrtfSphere)
        spatialAndPanStage.configure(sampleRateHz, channelCount)
        dynamicsStage.configure(sampleRateHz, channelCount)
        tailDrained = false
        framesToSkip = 0
        return inputAudioFormat
    }

    /**
     * Rantai yang sudah dikuras berarti suaranya berlanjut (kecepatan berubah atau lagu berikutnya menyambung),
     * jadi gema, putaran 8D, dan kompresor dibiarkan hidup. Tanpa dikuras berarti pengguna pindah posisi.
     */
    override fun onFlush() {
        if (!tailDrained) {
            reverbStage.reset()
            spatialAndPanStage.reset()
            dynamicsStage.reset()
            framesToSkip = 0
        }
        tailDrained = false
    }

    override fun onReset() {
        reverbStage.reset()
        spatialAndPanStage.reset()
        dynamicsStage.reset()
        workBuffer = FloatArray(0)
        tailDrained = false
        framesToSkip = 0
    }

    override fun onQueueEndOfStream() {
        val cfg = config
        if (tailDrained || !cfg.hasAnyEffectEnabled && dynamicsStage.isLimiterResting) {
            tailDrained = true
            return
        }
        // Keluarkan hanya buffer tail sekali agar transisi lagu berikutnya tidak pernah terkunci
        tailDrained = true
        if (!dynamicsStage.delaysOutput(cfg.loudness)) return
        val tailFrames = dynamicsStage.latencyFrames
        val totalSamples = tailFrames * channelCount
        ensureWorkBuffer(totalSamples)
        dynamicsStage.copyTail(workBuffer)
        writeOutput(0, totalSamples)
        framesToSkip = tailFrames
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val cfg = config
        val isFloat = inputEncoding == C.ENCODING_PCM_FLOAT
        val allIdle = !cfg.hasAnyEffectEnabled &&
            reverbStage.isIdle(cfg.reverb) &&
            spatialAndPanStage.isIdle(cfg.spatial, cfg.eightD, cfg.seatPan) &&
            dynamicsStage.isIdle(cfg.loudness)

        if (allIdle) {
            framesToSkip = 0
            // 0% overhead DSP: salin langsung tanpa konversi float atau alokasi
            MupaSignalPathTelemetry.recordIdle(sampleRateHz, channelCount, isFloat)
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val bytesPerSample = if (isFloat) 4 else 2
        val sampleCount = remaining / bytesPerSample
        val frames = sampleCount / channelCount
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        val validSamples = frames * channelCount
        ensureWorkBuffer(validSamples)

        inputBuffer.order(ByteOrder.nativeOrder())
        if (isFloat) {
            val fb = inputBuffer.asFloatBuffer()
            fb.get(workBuffer, 0, validSamples)
            inputBuffer.position(inputBuffer.position() + validSamples * 4)
        } else {
            val sb = inputBuffer.asShortBuffer()
            for (i in 0 until validSamples) {
                workBuffer[i] = sb.get(i) * INV_SHORT_MAX
            }
            inputBuffer.position(inputBuffer.position() + validSamples * 2)
        }

        processStagesAndWriteOutput(frames, validSamples, cfg)
    }

    private fun processStagesAndWriteOutput(frames: Int, validSamples: Int, cfg: MupaAudioFxConfig) {
        if (!dynamicsStage.delaysOutput(cfg.loudness)) framesToSkip = 0
        // Rantai fused single-pass in-place (32-bit Float headroom penuh)
        spatialAndPanStage.processInPlace(workBuffer, frames, cfg.spatial, cfg.eightD, cfg.seatPan)
        reverbStage.processInPlace(workBuffer, frames, cfg.reverb)
        val metrics = dynamicsStage.processInPlace(workBuffer, frames, cfg.loudness)

        val skipped = minOf(framesToSkip, frames)
        framesToSkip -= skipped
        writeOutput(skipped * channelCount, validSamples)

        MupaSignalPathTelemetry.recordActiveBlock(
            sampleRate = sampleRateHz,
            channels = channelCount,
            floatInput = inputEncoding == C.ENCODING_PCM_FLOAT,
            blockPeakLinear = metrics.peakLinear,
            gainReductionLinear = metrics.minGainApplied,
            clippedSamples = metrics.clippedSamples,
            stages = cfg.activeStageLabels(),
            nowMs = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L),
        )
    }

    private fun writeOutput(from: Int, until: Int) {
        val isFloat = inputEncoding == C.ENCODING_PCM_FLOAT
        val outBytes = (until - from) * (if (isFloat) 4 else 2)
        val out = replaceOutputBuffer(outBytes).order(ByteOrder.nativeOrder())

        if (isFloat) {
            for (i in from until until) {
                val s = workBuffer[i]
                out.putFloat(if (s.isFinite()) s.coerceIn(-1f, 1f) else 0f)
            }
        } else {
            for (i in from until until) {
                val s = workBuffer[i]
                val safe = if (s.isFinite()) s + dynamicsStage.nextTpdfDitherOffset() else 0f
                val pcm = (safe.coerceIn(-1f, 1f) * SHORT_MAX).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                out.putShort(pcm.toShort())
            }
        }
        out.flip()
    }

    private fun ensureWorkBuffer(requiredSamples: Int) {
        if (workBuffer.size < requiredSamples) {
            workBuffer = FloatArray(requiredSamples)
        }
    }

    private companion object {
        const val SHORT_MAX = 32_767f
        const val INV_SHORT_MAX = 1f / 32_768f
    }
}
