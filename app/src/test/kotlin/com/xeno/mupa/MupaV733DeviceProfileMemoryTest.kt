package com.xeno.mupa

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.data.audio.MupaAudioFxStore
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaReverbConfig
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.ui.player.MupaAudioDeviceProfileHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class MupaV733DeviceProfileMemoryTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun twoDifferentTwsKeepIsolatedAudioLabAndNoBoostOrSpeedLeak() {
        val tws1 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "OPPO Enco Buds3 Pro", null)
        val tws2 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "Soundcore R50i", null)
        assertNotEquals(tws1.profileKey, tws2.profileKey)
        assertFalse(tws1.isGenericTransientName)
        assertFalse(tws2.isGenericTransientName)

        // Simulasikan key legacy global volume_boost_percent dari versi lama
        context.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)
            .edit()
            .putInt("volume_boost_percent", 160)
            .commit()

        MupaAudioDeviceProfileHelper.saveProfile(
            context = context,
            profileKey = tws1.profileKey,
            displayLabel = tws1.displayLabel,
            kind = tws1.kind,
            preset = EqPreset.BASS,
            gainsDb = listOf(6f, 4f, 0f, 1f, 2f),
            subBassDb = 5f,
            volumeBoostPercent = 140,
            playbackSpeed = 0.85f,
            playbackPitch = 0.94f,
            activeAutoEqName = "OPPO Enco Buds3 Pro",
        )
        MupaAudioFxStore.save(
            context,
            tws1.profileKey,
            MupaAudioFxConfig(reverb = MupaReverbConfig().withPreset(MupaReverbPreset.BATHROOM)),
        )

        // TWS 2 baru harus 100% bersih/default tanpa kebocoran Boost/Speed/FX TWS 1
        val loadedTws2 = MupaAudioDeviceProfileHelper.loadProfile(context, tws2.profileKey)
        val fxTws2 = MupaAudioFxStore.load(context, tws2.profileKey)
        assertFalse(loadedTws2.hasSavedData)
        assertEquals(EqPreset.FLAT, loadedTws2.preset)
        assertEquals(0f, loadedTws2.subBassDb, 0.001f)
        assertEquals(100, loadedTws2.volumeBoostPercent)
        assertEquals(1.0f, loadedTws2.playbackSpeed, 0.001f)
        assertEquals(1.0f, loadedTws2.playbackPitch, 0.001f)
        assertNull(loadedTws2.activeAutoEqName)
        assertFalse(fxTws2.hasAnyEffectEnabled)

        // TWS 1 tetap utuh
        val loadedTws1 = MupaAudioDeviceProfileHelper.loadProfile(context, tws1.profileKey)
        val fxTws1 = MupaAudioFxStore.load(context, tws1.profileKey)
        assertTrue(loadedTws1.hasSavedData)
        assertEquals(EqPreset.BASS, loadedTws1.preset)
        assertEquals(140, loadedTws1.volumeBoostPercent)
        assertEquals(0.85f, loadedTws1.playbackSpeed, 0.001f)
        assertEquals(0.94f, loadedTws1.playbackPitch, 0.001f)
        assertEquals("OPPO Enco Buds3 Pro", loadedTws1.activeAutoEqName)
        assertTrue(fxTws1.reverb.enabled)
        assertEquals(MupaReverbPreset.BATHROOM.id, fxTws1.reverb.presetId)
    }

    @Test
    fun sameModelNameWithDifferentMacAddressesDisambiguatesKeys() {
        val unitA = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(
            context,
            "AirPods Pro",
            "AA:BB:CC:DD:EE:01",
        )
        val unitB = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(
            context,
            "AirPods Pro",
            "AA:BB:CC:DD:EE:02",
        )
        assertNotEquals(unitA.profileKey, unitB.profileKey)
    }

    @Test
    fun legacyBluetoothMigratesOnceToFirstTwsAndLeavesSecondClean() {
        val prefs = context.getSharedPreferences("mupa_audio_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("eq_bluetooth_preset", EqPreset.VOCAL.name)
            .putFloat("eq_bluetooth_subbass", 3.5f)
            .putInt("eq_bluetooth_boost", 125)
            .putString("fx_bluetooth_json", MupaAudioFxStore.encode(MupaAudioFxConfig(reverb = MupaReverbConfig().withPreset(MupaReverbPreset.HALL))).toString())
            .commit()

        val tws1 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "Sony WF-1000XM5", null)
        val migrated1 = MupaAudioDeviceProfileHelper.migrateLegacyBluetoothIfNeeded(context, tws1)
        assertTrue(migrated1)
        assertEquals(EqPreset.VOCAL, MupaAudioDeviceProfileHelper.loadProfile(context, tws1.profileKey).preset)
        assertEquals(125, MupaAudioDeviceProfileHelper.loadProfile(context, tws1.profileKey).volumeBoostPercent)
        assertTrue(MupaAudioFxStore.load(context, tws1.profileKey).reverb.enabled)

        val tws2 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "Redmi Buds 6", null)
        val migrated2 = MupaAudioDeviceProfileHelper.migrateLegacyBluetoothIfNeeded(context, tws2)
        assertFalse(migrated2)
        assertFalse(MupaAudioDeviceProfileHelper.loadProfile(context, tws2.profileKey).hasSavedData)
        assertEquals(EqPreset.FLAT, MupaAudioDeviceProfileHelper.loadProfile(context, tws2.profileKey).preset)
    }

    @Test
    fun copyAndDeleteProfileManageRegistryCleanly() {
        val tws1 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "TWS Satu", null)
        val tws2 = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "TWS Dua", null)
        MupaAudioDeviceProfileHelper.saveProfile(
            context,
            tws1.profileKey,
            tws1.displayLabel,
            tws1.kind,
            EqPreset.WARM,
            listOf(2f, 2f, 1f, -1f, -2f),
            2f,
            115,
            0.9f,
            1.0f,
        )
        assertTrue(MupaAudioDeviceProfileHelper.copyProfile(context, tws1.profileKey, tws2.profileKey, tws2.displayLabel, tws2.kind))
        assertEquals(2, MupaAudioDeviceProfileHelper.listSavedProfiles(context).size)
        assertEquals(EqPreset.WARM, MupaAudioDeviceProfileHelper.loadProfile(context, tws2.profileKey).preset)

        MupaAudioDeviceProfileHelper.deleteProfile(context, tws2.profileKey)
        assertFalse(MupaAudioDeviceProfileHelper.hasSavedProfile(context, tws2.profileKey))
        assertEquals(1, MupaAudioDeviceProfileHelper.listSavedProfiles(context).size)
    }

    @Test
    fun genericTransientBluetoothNameIsFlagged() {
        val dev = MupaAudioDeviceProfileHelper.resolveBluetoothDeviceKey(context, "Bluetooth", null)
        assertTrue(dev.isGenericTransientName)
        assertEquals("bt_generic", dev.profileKey)
    }
}
