package com.xeno.mupa.playback

import android.os.SystemClock

/**
 * Ring buffer lock-free super ringan (~3,8 KB RAM) untuk menangkap energi vokal PCM
 * dari `MupaMixDspProcessor` guna fitur `LyricsAutoSync` (v4.7.0).
 *
 * - Nol alokasi di audio thread.
 * - Aktif HANYA ketika `captureEnabled == true` (lagu punya lirik tersinkron & sedang diputar).
 */
object MupaAudioEnergyBridge {
    private const val CAPACITY = 320
    private const val MIN_HOP_INTERVAL_MS = 45L

    data class TrackEnergySample(
        val trackPositionMs: Long,
        val vocalRms: Float,
        val fullRms: Float,
    )

    @Volatile
    var captureEnabled: Boolean = false

    @Volatile
    private var segmentStartElapsedMs: Long = 0L

    @Volatile
    private var lastWriteElapsedMs: Long = 0L

    @Volatile
    private var writeCursor: Int = 0

    @Volatile
    private var filledCount: Int = 0

    private val elapsedBuf = LongArray(CAPACITY)
    private val vocalBuf = FloatArray(CAPACITY)
    private val fullBuf = FloatArray(CAPACITY)

    fun markPlaybackSegmentBoundary() {
        segmentStartElapsedMs = SystemClock.elapsedRealtime()
        writeCursor = 0
        filledCount = 0
        lastWriteElapsedMs = 0L
    }

    fun recordAudioBlock(vocalRms: Float, fullRms: Float) {
        if (!captureEnabled) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastWriteElapsedMs < MIN_HOP_INTERVAL_MS) return
        lastWriteElapsedMs = now
        val idx = writeCursor
        elapsedBuf[idx] = now
        vocalBuf[idx] = vocalRms.coerceIn(0f, 2f)
        fullBuf[idx] = fullRms.coerceIn(0f, 2f)
        writeCursor = (idx + 1) % CAPACITY
        if (filledCount < CAPACITY) filledCount += 1
    }

    fun snapshotRecentTrackSamples(
        currentTrackPositionMs: Long,
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
        maxWindowMs: Long = 14_000L,
        playbackSpeed: Float = 1.0f,
    ): List<TrackEnergySample> {
        val count = filledCount
        if (count == 0) return emptyList()
        val segStart = segmentStartElapsedMs
        val cursor = writeCursor
        val safeSpeed = playbackSpeed.coerceIn(0.50f, 2.0f)
        val result = ArrayList<TrackEnergySample>(count)
        for (i in 0 until count) {
            val idx = (cursor - count + i + CAPACITY) % CAPACITY
            val t = elapsedBuf[idx]
            if (t <= 0L || t < segStart) continue
            val age = nowElapsedMs - t
            if (age < 0L || age > maxWindowMs) continue
            // Skala selisih waktu wall-clock ke posisi lagu sesuai playbackSpeed (anti-drift saat Slowed/Nightcore)
            val trackPos = currentTrackPositionMs - (age * safeSpeed).toLong()
            if (trackPos < 0L) continue
            result.add(
                TrackEnergySample(
                    trackPositionMs = trackPos,
                    vocalRms = vocalBuf[idx],
                    fullRms = fullBuf[idx],
                ),
            )
        }
        return result
    }
}
