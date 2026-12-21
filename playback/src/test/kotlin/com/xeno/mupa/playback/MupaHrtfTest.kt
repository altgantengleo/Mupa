package com.xeno.mupa.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.xeno.mupa.playback.fx.MupaAudioFxChainProcessor
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaHrtfProcessor
import com.xeno.mupa.playback.fx.MupaHrtfSphere
import com.xeno.mupa.playback.fx.MupaRadix2Fft
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class MupaHrtfTest {

    private fun loadBundledSphere(): MupaHrtfSphere {
        val candidates = listOf(
            File("../app/src/main/assets/hrtf/mupa_hrtf_128.mhrir"),
            File("app/src/main/assets/hrtf/mupa_hrtf_128.mhrir"),
            File("D:/MUPA/app/src/main/assets/hrtf/mupa_hrtf_128.mhrir"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate mupa_hrtf_128.mhrir from ${File(".").absolutePath}")
        return MupaHrtfSphere.fromBytes(file.readBytes())
    }

    @Test
    fun radix2FftRoundTripIsAccurate() {
        val n = 512
        val fft = MupaRadix2Fft(n)
        val re = FloatArray(n) { i -> sin(2.0 * PI * 7 * i / n).toFloat() * 0.6f + sin(2.0 * PI * 31 * i / n).toFloat() * 0.3f }
        val im = FloatArray(n)
        val orig = re.copyOf()

        fft.forward(re, im)
        fft.inverse(re, im)

        var maxErr = 0f
        for (i in 0 until n) {
            maxErr = maxOf(maxErr, abs(re[i] - orig[i]))
        }
        assertTrue("Expected FFT round-trip maxErr < 1e-4, got $maxErr", maxErr < 1e-4f)
    }

    @Test
    fun bundledMhrirParsesResamplesAndInterpolatesAllDirections() {
        val sphere44 = loadBundledSphere()
        assertEquals(44_100, sphere44.sourceSampleRate)
        assertEquals(128, sphere44.hrirLength)
        assertEquals(187, sphere44.vertexCount)

        val sphere48 = sphere44.resampleTo(48_000)
        assertEquals(48_000, sphere48.sourceSampleRate)
        assertTrue("Expected resampled HRIR length > 128, got ${sphere48.hrirLength}", sphere48.hrirLength in 135..142)

        val lBuf = FloatArray(sphere48.hrirLength)
        val rBuf = FloatArray(sphere48.hrirLength)
        val dirs = listOf(
            floatArrayOf(0f, 0f, -1f),  // front
            floatArrayOf(0f, 0f, 1f),   // back
            floatArrayOf(1f, 0f, 0f),   // left (+X)
            floatArrayOf(-1f, 0f, 0f),  // right (-X)
            floatArrayOf(0f, 1f, 0f),   // up
            floatArrayOf(0f, -1f, -1f), // down-front
        )
        for (d in dirs) {
            sphere48.sampleTimeDomain(d[0], d[1], d[2], lBuf, rBuf)
            assertTrue("Expected finite L HRIR", lBuf.all { it.isFinite() })
            assertTrue("Expected finite R HRIR", rBuf.all { it.isFinite() })
        }

        // Pastikan orientasi kiri (+X) memang lebih keras di telinga kiri!
        sphere48.sampleTimeDomain(1f, 0f, 0f, lBuf, rBuf)
        val leftEnergy = lBuf.sumOf { (it * it).toDouble() }
        val rightEnergy = rBuf.sumOf { (it * it).toDouble() }
        assertTrue("Left ear energy ($leftEnergy) must dominate right ear ($rightEnergy) for +X", leftEnergy > rightEnergy * 5.0)
    }

    @Test
    fun hrtfProcessorSeparatesStereoProducesFiniteOutputAndCrossfadesSmoothly() {
        val sphere = loadBundledSphere()
        val proc = MupaHrtfProcessor()
        proc.configure(48_000, sphere)
        assertTrue(proc.isReady)

        val out = FloatArray(2)
        val totalFrames = 4096
        var eL = 0.0
        var eR = 0.0
        var maxStep = 0f
        var prevL = 0f
        var prevR = 0f
        var angleChangeJump = 0f

        for (i in 0 until totalFrames) {
            val s = sin(2.0 * PI * 440.0 * i / 48_000.0).toFloat() * 0.5f
            val angle = if (i < 2048) 30f else 60f
            // Input murni kanal KIRI saja
            proc.processSample(s, 0f, angle, 0f, out)
            assertTrue("Non-finite output at frame $i", out[0].isFinite() && out[1].isFinite())
            if (i >= 1024 && i < 2048) {
                eL += out[0] * out[0]
                eR += out[1] * out[1]
            }
            if (i in 2048..2560) {
                val jump = maxOf(abs(out[0] - prevL), abs(out[1] - prevR))
                angleChangeJump = maxOf(angleChangeJump, jump)
            }
            if (i > 512) {
                maxStep = maxOf(maxStep, abs(out[0] - prevL), abs(out[1] - prevR))
            }
            prevL = out[0]
            prevR = out[1]
        }

        val rmsL = sqrt(eL / 1024.0)
        val rmsR = sqrt(eR / 1024.0)
        assertTrue("Expected audible left ear RMS > 0.08, got $rmsL", rmsL > 0.08)
        // Di 440 Hz (gelombang 78 cm > diameter kepala), ILD alami di ±30° ≈ +2.7 dB (1.37×)
        assertTrue("Expected left ear ($rmsL) louder than right ($rmsR) for left-only 440Hz source", rmsL > rmsR * 1.25)
        assertTrue("Expected click-free angle transition jump < 0.25, got $angleChangeJump", angleChangeJump < 0.25f)
        assertTrue("Expected smooth steady-state maxStep < 0.25, got $maxStep", maxStep < 0.25f)

        // Di 3000 Hz (head shadow kuat!), ILD harus jauh lebih besar daripada di 440 Hz
        proc.reset()
        var hiL = 0.0
        var hiR = 0.0
        for (i in 0 until 2048) {
            val s = sin(2.0 * PI * 3000.0 * i / 48_000.0).toFloat() * 0.5f
            proc.processSample(s, 0f, 45f, 0f, out)
            if (i >= 1024) {
                hiL += out[0] * out[0]
                hiR += out[1] * out[1]
            }
        }
        val hiRatio = sqrt(hiL / 1024.0) / sqrt(hiR / 1024.0).coerceAtLeast(1e-9)
        assertTrue("Expected strong high-frequency head shadow at 3kHz/45deg (ratio > 1.8), got $hiRatio", hiRatio > 1.8)
    }

    @OptIn(UnstableApi::class)
    @Test
    fun fxChainProcessesHrtfModeAndSharesSphereWithClones() {
        val sphere = loadBundledSphere()
        val master = MupaAudioFxChainProcessor()
        master.attachHrtfSphere(sphere)
        master.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))
        val clone = master.createSyncedClone()
        clone.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT))

        val cfg = MupaAudioFxConfig(
            spatial = MupaSpatialConfig(
                enabled = true,
                mode = MupaSpatialMode.HRTF,
                amount = 1.0f,
                speakerAngleDeg = 45f,
                hrtfElevationDeg = 10f,
            ),
            activeSceneId = "custom",
        )
        master.updateConfig(cfg)
        master.flush()
        clone.flush()

        val frames = 1024
        val inBuf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = sin(2.0 * PI * 330.0 * i / 48_000.0).toFloat() * 0.45f
            inBuf.putFloat(s)
            inBuf.putFloat(-s * 0.2f)
        }
        inBuf.flip()
        master.queueInput(inBuf)
        val out = master.output
        assertTrue("Expected non-empty HRTF output buffer", out.remaining() == frames * 2 * 4)
        var nonZero = 0
        while (out.hasRemaining()) {
            val v = out.float
            assertTrue("Expected finite sample", v.isFinite())
            if (abs(v) > 1e-4f) nonZero++
        }
        assertTrue("Expected audible non-zero output samples", nonZero > frames)
        master.removeSyncedClone(clone)
    }
}
