package com.xeno.mupa

import com.xeno.mupa.performance.MupaAppLifecycle
import com.xeno.mupa.playback.MupaMediaSessionBridge
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaAppLifecycleTest {
    @After fun tearDown() {
        while (!MupaAppLifecycle.onWindowHidden()) Unit
        MupaAppLifecycle.onWindowShown()
        MupaMediaSessionBridge.isAppForeground = true
    }

    @Test
    fun `jendela lama yang berhenti belakangan tidak mematikan blur`() {
        while (!MupaAppLifecycle.onWindowHidden()) Unit
        MupaAppLifecycle.onWindowShown()
        MupaAppLifecycle.onWindowShown()
        assertFalse(MupaAppLifecycle.onWindowHidden())
        assertTrue(MupaAppLifecycle.isForeground.value)
        assertTrue(MupaMediaSessionBridge.isAppForeground)
    }

    @Test
    fun `keluar dari satu-satunya jendela tetap dihitung latar belakang`() {
        while (!MupaAppLifecycle.onWindowHidden()) Unit
        MupaAppLifecycle.onWindowShown()
        assertTrue(MupaAppLifecycle.onWindowHidden())
        assertFalse(MupaAppLifecycle.isForeground.value)
        assertFalse(MupaMediaSessionBridge.isAppForeground)
        MupaAppLifecycle.onWindowShown()
        assertTrue(MupaAppLifecycle.isForeground.value)
    }
}
