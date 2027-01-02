package com.xeno.mupa

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.MupaEngineLevel
import com.xeno.mupa.core.model.MupaEngineStatus
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.ui.screens.settings.EngineActions
import com.xeno.mupa.ui.screens.settings.EngineWarmUp
import com.xeno.mupa.ui.screens.settings.engineItems
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Halaman MupaEngine hanya boleh menampilkan angka yang benar-benar dipakai pemutar. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h1400dp-xhdpi")
class EnginePageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val engine = MupaHyperEngineConfig

    @Before
    fun start() {
        reset()
        FlagshipHyperEngine.initialize(context)
        reset()
    }

    @After
    fun reset() {
        engine.isEnabled = false
        engine.isDataSaverEnabled = false
        engine.isOsDataSaverActive = false
        engine.isActiveNetworkMetered = false
        engine.isCurrentlyOnMeteredCellular = false
        engine.secretFlagshipUnlocked = false
        engine.secretFlagshipActive = false
        engine.unliModeUnlocked = false
        engine.unliModeActive = false
        engine.unliAudioCacheGb = 5
        engine.overdriveAudioPrefetch = true
        engine.overdriveZeroCrossfade = true
        engine.overdriveSearchBoost = true
    }

    private fun show(
        actions: EngineActions = EngineActions(),
        status: MupaEngineStatus = engine.status(),
    ) = rule.setContent {
        MupaTheme {
            LazyColumn(Modifier.testTag("list")) {
                engineItems(status, actions, onEmblemTap = {}, onHidden = {})
            }
        }
    }

    private fun value(tag: String, text: String) {
        // Barisnya dibaca TalkBack sebagai satu kalimat, jadi angkanya dicari sebelum digabung.
        rule.onNodeWithTag(tag, useUnmergedTree = true).assertTextEquals(text)
    }

    @Test
    fun `tingkat terkunci tidak ditawarkan`() {
        assertEquals(listOf(MupaEngineLevel.BASIC, MupaEngineLevel.FAST), engine.availableLevels)
        engine.unliModeUnlocked = true
        assertEquals(listOf(MupaEngineLevel.BASIC, MupaEngineLevel.FAST, MupaEngineLevel.UNLI), engine.availableLevels)
        show()
        rule.onNodeWithText("UNLI").assertIsDisplayed()
        rule.onNodeWithText("Overdrive").assertDoesNotExist()
    }

    @Test
    fun `memilih tingkat bertahan setelah Mupa dibuka lagi`() {
        engine.secretFlagshipUnlocked = true
        engine.unliModeUnlocked = true
        MupaEngineLevel.entries.forEach { level ->
            FlagshipHyperEngine.setLevel(context, level)
            assertEquals(level, engine.level)
            val stored = context.getSharedPreferences("mupa_hyper_engine_prefs", Context.MODE_PRIVATE)
            assertEquals(level != MupaEngineLevel.BASIC, stored.getBoolean("flagship_hyper_engine_enabled", false))
            assertEquals(level == MupaEngineLevel.OVERDRIVE, stored.getBoolean("mupa_engine_secret_active", false))
            assertEquals(level == MupaEngineLevel.UNLI, stored.getBoolean("mupa_engine_unli_active", false))
        }
    }

    @Test
    fun `tingkat yang belum dibuka kodenya tidak bisa dipilih`() {
        FlagshipHyperEngine.setLevel(context, MupaEngineLevel.UNLI)
        assertEquals(MupaEngineLevel.FAST, engine.level)
        assertFalse(engine.isUnliActive)
    }

    @Test
    fun `angka di halaman sama dengan yang dipakai pemutar`() {
        engine.isEnabled = true
        show()
        value("engine_value_songs", "2 lagu")
        value("engine_value_buffer", "1½ menit")
        value("engine_value_cover", "Hampir seketika")
        value("engine_value_search", "12 jalur")
        value("engine_space_limit", "terpakai dari 1,5 GB")
    }

    @Test
    fun `UNLI menampilkan batas tertinggi dan pilihan ruang`() {
        engine.isEnabled = true
        engine.unliModeUnlocked = true
        engine.unliModeActive = true
        engine.unliAudioCacheGb = 3
        show()
        value("engine_value_songs", "3 lagu")
        value("engine_value_buffer", "2 menit")
        value("engine_value_cover", "Seketika")
        value("engine_value_search", "20 jalur")
        value("engine_space_limit", "terpakai dari 3 GB")
        rule.onNodeWithText("5 GB").assertIsDisplayed()
    }

    @Test
    fun `hemat kuota menjelaskan kenapa angkanya kecil`() {
        engine.isEnabled = true
        engine.isDataSaverEnabled = true
        show()
        value("engine_value_songs", "Tidak ada")
        value("engine_value_buffer", "20 detik")
        rule.onNodeWithTag("engine_held").assertIsDisplayed()
    }

    @Test
    fun `hemat kuota tidak mengecilkan ruang lagu`() {
        engine.isEnabled = true
        engine.secretFlagshipUnlocked = true
        engine.secretFlagshipActive = true
        val usual = engine.audioDiskCacheBytes
        engine.isDataSaverEnabled = true
        assertEquals("lagu yang sudah tersimpan akan terbuang dan diunduh lagi", usual, engine.audioDiskCacheBytes)
    }

    @Test
    fun `kode membuka tingkatnya dan bisa dihapus lagi`() {
        assertNull(FlagshipHyperEngine.unlock(context, "SALAH"))
        assertEquals(MupaEngineLevel.BASIC, engine.level)
        assertEquals(MupaEngineLevel.OVERDRIVE, FlagshipHyperEngine.unlock(context, " flagshipmupa "))
        assertEquals(MupaEngineLevel.UNLI, FlagshipHyperEngine.unlock(context, "unli"))
        assertEquals(MupaEngineLevel.UNLI, engine.level)
        assertEquals(MupaEngineLevel.entries.toList(), engine.availableLevels)
        FlagshipHyperEngine.removeCodes(context)
        assertEquals(MupaEngineLevel.FAST, engine.level)
        assertEquals(2, engine.availableLevels.size)
    }

    @Test
    fun `mengetuk tingkat meneruskan pilihannya`() {
        engine.isEnabled = true
        var chosen: MupaEngineLevel? = null
        show(EngineActions(setLevel = { chosen = it }))
        rule.onNodeWithText("Biasa").performClick()
        assertEquals(MupaEngineLevel.BASIC, chosen)
    }

    @Test
    fun `tombol siapkan memberi tahu hasilnya lalu kembali seperti semula`() {
        val gate = CompletableDeferred<EngineWarmUp>()
        show(EngineActions(warmUp = { gate.await() }))
        rule.onNodeWithTag("list").performScrollToNode(hasTestTag("engine_warm_up"))
        rule.onNodeWithTag("engine_warm_up").performClick()
        rule.onNodeWithText("Menyiapkan…").assertIsDisplayed()
        gate.complete(EngineWarmUp.Ready(247))
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Siap dalam 247 milidetik").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(3_000)
        rule.onNodeWithText("Siapkan sambungan sekarang").assertIsDisplayed()
        assertTrue(gate.isCompleted)
    }
}
