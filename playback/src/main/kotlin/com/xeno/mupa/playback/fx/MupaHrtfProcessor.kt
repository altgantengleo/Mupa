package com.xeno.mupa.playback.fx

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure Kotlin Stereo-to-Binaural HRTF Processor (Overlap-Save FFT Convolution, 0-GC di audio thread).
 *
 * - Mensimulasikan 2 virtual speaker mono (`L` di `+azimuth`, `R` di `-azimuth`, elevasi `[-30°..+45°]`).
 * - Linearitas IFFT: hanya **2 forward FFT + 2 inverse FFT** per blok steady-state (bukan 6 FFT!).
 * - **Smart Fast-Path:** saat arah diam, hanya 1× set filter aktif (**hemat 50% CPU** dibanding `mrdimas/hrtf`).
 *   Saat sudut/elevasi berubah, kedua set filter dievaluasi lalu di-crossfade linear bebas klik/pop.
 */
internal class MupaHrtfProcessor {
    private var sphere: MupaHrtfSphere? = null
    private var sampleRate = 48_000
    private var hrirLen = 128
    private var blockLen = 256
    private var fftSize = 512
    private var fft = MupaRadix2Fft(512)

    // Delay-line / overlap buffers
    private var inputRingL = FloatArray(0)
    private var inputRingR = FloatArray(0)
    private var ringFill = 0

    private var outQueueL = FloatArray(0)
    private var outQueueR = FloatArray(0)
    private var outReadPos = 0

    // Pre-allocated FFT scratch buffers (0-GC)
    private var sigReL = FloatArray(0)
    private var sigImL = FloatArray(0)
    private var sigReR = FloatArray(0)
    private var sigImR = FloatArray(0)
    private var accReL = FloatArray(0)
    private var accImL = FloatArray(0)
    private var accReR = FloatArray(0)
    private var accImR = FloatArray(0)

    // Spectra for 2 virtual speakers (L speaker -> L/R ear, R speaker -> L/R ear)
    private var curHllRe = FloatArray(0); private var curHllIm = FloatArray(0)
    private var curHlrRe = FloatArray(0); private var curHlrIm = FloatArray(0)
    private var curHrlRe = FloatArray(0); private var curHrlIm = FloatArray(0)
    private var curHrrRe = FloatArray(0); private var curHrrIm = FloatArray(0)

    private var prevHllRe = FloatArray(0); private var prevHllIm = FloatArray(0)
    private var prevHlrRe = FloatArray(0); private var prevHlrIm = FloatArray(0)
    private var prevHrlRe = FloatArray(0); private var prevHrlIm = FloatArray(0)
    private var prevHrrRe = FloatArray(0); private var prevHrrIm = FloatArray(0)

    private var tmpHrirL = FloatArray(0)
    private var tmpHrirR = FloatArray(0)
    private var prevOutL = FloatArray(0)
    private var prevOutR = FloatArray(0)

    private var lastAngleDeg = Float.NaN
    private var lastElevDeg = Float.NaN
    private var filtersReady = false

    val isReady: Boolean get() = sphere != null && inputRingL.isNotEmpty() && fftSize >= 64
    val latencySamples: Int get() = blockLen

    fun configure(sampleRateHz: Int, baseSphere: MupaHrtfSphere?) {
        sampleRate = sampleRateHz.coerceIn(8_000, 192_000)
        val nextSphere = baseSphere?.resampleTo(sampleRate)
        if (nextSphere == null) {
            sphere = null
            return
        }
        val newHrirLen = nextSphere.hrirLength
        val newBlockLen = 256
        var n = 64
        while (n < newBlockLen + newHrirLen - 1) n = n shl 1
        hrirLen = newHrirLen
        blockLen = newBlockLen
        fftSize = n
        fft = MupaRadix2Fft(fftSize)

        inputRingL = FloatArray(fftSize)
        inputRingR = FloatArray(fftSize)
        outQueueL = FloatArray(blockLen)
        outQueueR = FloatArray(blockLen)
        outReadPos = blockLen // force fill after first blocklen samples
        ringFill = 0

        sigReL = FloatArray(fftSize); sigImL = FloatArray(fftSize)
        sigReR = FloatArray(fftSize); sigImR = FloatArray(fftSize)
        accReL = FloatArray(fftSize); accImL = FloatArray(fftSize)
        accReR = FloatArray(fftSize); accImR = FloatArray(fftSize)

        curHllRe = FloatArray(fftSize); curHllIm = FloatArray(fftSize)
        curHlrRe = FloatArray(fftSize); curHlrIm = FloatArray(fftSize)
        curHrlRe = FloatArray(fftSize); curHrlIm = FloatArray(fftSize)
        curHrrRe = FloatArray(fftSize); curHrrIm = FloatArray(fftSize)

        prevHllRe = FloatArray(fftSize); prevHllIm = FloatArray(fftSize)
        prevHlrRe = FloatArray(fftSize); prevHlrIm = FloatArray(fftSize)
        prevHrlRe = FloatArray(fftSize); prevHrlIm = FloatArray(fftSize)
        prevHrrRe = FloatArray(fftSize); prevHrrIm = FloatArray(fftSize)

        tmpHrirL = FloatArray(hrirLen)
        tmpHrirR = FloatArray(hrirLen)
        prevOutL = FloatArray(blockLen)
        prevOutR = FloatArray(blockLen)

        reset()
        // Publish sphere TERAKHIR setelah seluruh array siap
        sphere = nextSphere
    }

    fun reset() {
        inputRingL.fill(0f)
        inputRingR.fill(0f)
        outQueueL.fill(0f)
        outQueueR.fill(0f)
        outReadPos = blockLen
        ringFill = 0
        lastAngleDeg = Float.NaN
        lastElevDeg = Float.NaN
        filtersReady = false
    }

    /**
     * Memproses 1 pasang sampel stereo (inL, inR) melalui overlap-save HRTF, menulis hasil ke `outPair` (`[L, R]`).
     * Menggunakan antrian internal `blockLen` (`256` sampel ≈ `5.3 ms` @ `48 kHz`).
     */
    fun processSample(
        inL: Float,
        inR: Float,
        angleDeg: Float,
        elevationDeg: Float,
        outPair: FloatArray,
    ) {
        val activeSphere = sphere
        if (activeSphere == null) {
            outPair[0] = inL
            outPair[1] = inR
            return
        }

        val overlap = hrirLen - 1
        inputRingL[overlap + ringFill] = inL
        inputRingR[overlap + ringFill] = inR
        ringFill++

        // v8.1.1: keluarkan 0f saat pengisian blok pertama (hindari double-play stutter 5.3 ms!)
        val outL = if (outReadPos < blockLen) outQueueL[outReadPos] else 0f
        val outR = if (outReadPos < blockLen) outQueueR[outReadPos] else 0f
        outReadPos++

        if (ringFill >= blockLen) {
            processBlock(activeSphere, angleDeg, elevationDeg)
            // Shift overlap tail ke awal buffer untuk blok berikutnya
            inputRingL.copyInto(inputRingL, 0, blockLen, blockLen + overlap)
            inputRingR.copyInto(inputRingR, 0, blockLen, blockLen + overlap)
            ringFill = 0
            outReadPos = 0
        }

        outPair[0] = if (outL.isFinite()) outL else 0f
        outPair[1] = if (outR.isFinite()) outR else 0f
    }

    private fun processBlock(activeSphere: MupaHrtfSphere, angleDeg: Float, elevationDeg: Float) {
        val safeAngle = (if (angleDeg.isFinite()) angleDeg else 30f).coerceIn(10f, 75f)
        val safeElev = (if (elevationDeg.isFinite()) elevationDeg else 0f).coerceIn(-30f, 45f)
        val angleChanged = !filtersReady || abs(safeAngle - lastAngleDeg) > 0.25f || abs(safeElev - lastElevDeg) > 0.25f

        val doCrossfade = filtersReady && angleChanged
        if (angleChanged) {
            if (doCrossfade) {
                curHllRe.copyInto(prevHllRe); curHllIm.copyInto(prevHllIm)
                curHlrRe.copyInto(prevHlrRe); curHlrIm.copyInto(prevHlrIm)
                curHrlRe.copyInto(prevHrlRe); curHrlIm.copyInto(prevHrlIm)
                curHrrRe.copyInto(prevHrrRe); curHrrIm.copyInto(prevHrrIm)
            }
            updateSpeakerSpectra(activeSphere, safeAngle, safeElev)
            lastAngleDeg = safeAngle
            lastElevDeg = safeElev
            filtersReady = true
        }

        val overlap = hrirLen - 1
        val copyLen = blockLen + overlap
        for (i in 0 until copyLen) {
            sigReL[i] = inputRingL[i]
            sigImL[i] = 0f
            sigReR[i] = inputRingR[i]
            sigImR[i] = 0f
        }
        for (i in copyLen until fftSize) {
            sigReL[i] = 0f
            sigImL[i] = 0f
            sigReR[i] = 0f
            sigImR[i] = 0f
        }

        // 2 forward FFT saja untuk kedua kanal stereo
        fft.forward(sigReL, sigImL)
        fft.forward(sigReR, sigImR)

        val norm = activeSphere.referenceFrontGain
        convolveCombine(
            curHllRe, curHllIm, curHlrRe, curHlrIm,
            curHrlRe, curHrlIm, curHrrRe, curHrrIm,
            overlap, norm, outQueueL, outQueueR,
        )

        if (doCrossfade) {
            convolveCombine(
                prevHllRe, prevHllIm, prevHlrRe, prevHlrIm,
                prevHrlRe, prevHrlIm, prevHrrRe, prevHrrIm,
                overlap, norm, prevOutL, prevOutR,
            )
            val invSpan = 1f / (blockLen - 1).coerceAtLeast(1).toFloat()
            for (i in 0 until blockLen) {
                val t = i * invSpan
                val it = 1f - t
                outQueueL[i] = prevOutL[i] * it + outQueueL[i] * t
                outQueueR[i] = prevOutR[i] * it + outQueueR[i] * t
            }
        }
    }

    private fun convolveCombine(
        hllRe: FloatArray, hllIm: FloatArray,
        hlrRe: FloatArray, hlrIm: FloatArray,
        hrlRe: FloatArray, hrlIm: FloatArray,
        hrrRe: FloatArray, hrrIm: FloatArray,
        overlap: Int,
        gain: Float,
        destL: FloatArray,
        destR: FloatArray,
    ) {
        // outL = L*H_LL + R*H_RL ; outR = L*H_LR + R*H_RR (linearitas IFFT -> hanya 2 IFFT!)
        for (i in 0 until fftSize) {
            val lr = sigReL[i]; val li = sigImL[i]
            val rr = sigReR[i]; val ri = sigImR[i]

            accReL[i] = (lr * hllRe[i] - li * hllIm[i]) + (rr * hrlRe[i] - ri * hrlIm[i])
            accImL[i] = (lr * hllIm[i] + li * hllRe[i]) + (rr * hrlIm[i] + ri * hrlRe[i])

            accReR[i] = (lr * hlrRe[i] - li * hlrIm[i]) + (rr * hrrRe[i] - ri * hrrIm[i])
            accImR[i] = (lr * hlrIm[i] + li * hlrRe[i]) + (rr * hrrIm[i] + ri * hrrRe[i])
        }
        fft.inverse(accReL, accImL)
        fft.inverse(accReR, accImR)

        for (i in 0 until blockLen) {
            destL[i] = accReL[overlap + i] * gain
            destR[i] = accReR[overlap + i] * gain
        }
    }

    private fun updateSpeakerSpectra(activeSphere: MupaHrtfSphere, angleDeg: Float, elevationDeg: Float) {
        val az = angleDeg * (PI / 180.0)
        val el = elevationDeg * (PI / 180.0)
        val cosEl = cos(el).toFloat()
        val sinEl = sin(el).toFloat()
        val sinAz = sin(az).toFloat()
        val cosAz = cos(az).toFloat()

        // Left virtual speaker (+X kiri, -Z depan)
        activeSphere.sampleTimeDomain(+sinAz * cosEl, sinEl, -cosAz * cosEl, tmpHrirL, tmpHrirR)
        buildSpectrum(tmpHrirL, curHllRe, curHllIm)
        buildSpectrum(tmpHrirR, curHlrRe, curHlrIm)

        // Right virtual speaker (-X kanan, -Z depan)
        activeSphere.sampleTimeDomain(-sinAz * cosEl, sinEl, -cosAz * cosEl, tmpHrirL, tmpHrirR)
        buildSpectrum(tmpHrirL, curHrlRe, curHrlIm)
        buildSpectrum(tmpHrirR, curHrrRe, curHrrIm)
    }

    private fun buildSpectrum(hrir: FloatArray, outRe: FloatArray, outIm: FloatArray) {
        val n = minOf(hrirLen, hrir.size)
        for (i in 0 until n) {
            outRe[i] = hrir[i]
            outIm[i] = 0f
        }
        for (i in n until fftSize) {
            outRe[i] = 0f
            outIm[i] = 0f
        }
        fft.forward(outRe, outIm)
    }
}
