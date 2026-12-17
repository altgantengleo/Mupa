package com.xeno.mupa

import com.xeno.mupa.core.model.MupaLiveAudioTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MupaV63LivingGlassTelemetryTest {

    @Before
    fun setUp() {
        MupaLiveAudioTelemetry.reset()
    }

    @Test
    fun publishAndReadClampsValuesAndHoldsWithinWindow() {
        val t0 = 1_000_000_000L
        MupaLiveAudioTelemetry.publish(
            subBassEnergy = 1.4f,
            midVocalEnergy = 0.62f,
            trebleAirEnergy = -0.3f,
            beatEnergy = 0.85f,
            nowNanos = t0,
        )

        val tHold = t0 + 180_000_000L // 180ms (< 240ms hold)
        assertEquals(1.0f, MupaLiveAudioTelemetry.currentSubBass(tHold), 0.001f)
        assertEquals(0.62f, MupaLiveAudioTelemetry.currentMidVocal(tHold), 0.001f)
        assertEquals(0.0f, MupaLiveAudioTelemetry.currentTrebleAir(tHold), 0.001f)
        assertEquals(0.85f, MupaLiveAudioTelemetry.currentBeatTransient(tHold), 0.001f)
    }

    @Test
    fun staleTelemetryDecaysSmoothlyToZeroWhenPaused() {
        val t0 = 2_000_000_000L
        MupaLiveAudioTelemetry.publish(0.8f, 0.5f, 0.4f, 1.0f, nowNanos = t0)

        val tMidDecay = t0 + 380_000_000L // tengah fase decay (240..520ms)
        val decayedBass = MupaLiveAudioTelemetry.currentSubBass(tMidDecay)
        assertTrue("Expected partial decay between 0 and 0.8, got $decayedBass", decayedBass in 0.1f..0.7f)

        val tExpired = t0 + 600_000_000L // > 520ms -> 0f
        assertEquals(0f, MupaLiveAudioTelemetry.currentSubBass(tExpired), 0.0001f)
        assertEquals(0f, MupaLiveAudioTelemetry.currentMidVocal(tExpired), 0.0001f)
        assertEquals(0f, MupaLiveAudioTelemetry.currentBeatTransient(tExpired), 0.0001f)
    }

    @Test
    fun resetImmediatelyZerosAllBands() {
        val t0 = 3_000_000_000L
        MupaLiveAudioTelemetry.publish(0.9f, 0.7f, 0.5f, 0.95f, nowNanos = t0)
        MupaLiveAudioTelemetry.reset()
        assertEquals(0f, MupaLiveAudioTelemetry.currentSubBass(t0), 0.0001f)
        assertEquals(0f, MupaLiveAudioTelemetry.currentMidVocal(t0), 0.0001f)
        assertEquals(0f, MupaLiveAudioTelemetry.currentTrebleAir(t0), 0.0001f)
        assertEquals(0f, MupaLiveAudioTelemetry.currentBeatTransient(t0), 0.0001f)
    }
}
