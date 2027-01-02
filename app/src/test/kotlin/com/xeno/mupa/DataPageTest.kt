package com.xeno.mupa

import android.app.Application
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.MupaHyperEngineConfig
import com.xeno.mupa.data.preferences.DataStorePreferencesRepository
import com.xeno.mupa.data.stats.DataUsageRange
import com.xeno.mupa.data.stats.MupaDataUsageTracker
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.ui.screens.settings.barAt
import com.xeno.mupa.ui.screens.settings.dataItems
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** Halaman Data & Cadangan: tulisannya harus sama dengan yang benar-benar terjadi. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w393dp-h1400dp-xhdpi")
class DataPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val engine = MupaHyperEngineConfig
    private val cleared = mutableIntStateOf(0)

    @Before
    fun start() {
        reset()
        FlagshipHyperEngine.initialize(context)
        reset()
        FlagshipHyperEngine.refreshStatus()
    }

    @After
    fun reset() {
        engine.isDataSaverEnabled = false
        engine.isOsDataSaverActive = false
        engine.autoDataSaverOnCellular = false
        engine.isActiveNetworkMetered = false
        engine.isCurrentlyOnMeteredCellular = false
        engine.preferOfflineWhenStreaming = true
    }

    private fun show() = rule.setContent {
        MupaTheme {
            val status by FlagshipHyperEngine.status.collectAsStateWithLifecycle()
            LazyColumn(Modifier.testTag("list")) {
                dataItems(
                    engine = status,
                    message = null,
                    coverRepair = null,
                    onDataSaverChange = { FlagshipHyperEngine.setDataSaverEnabled(context, it) },
                    onExportBackup = {},
                    onImportBackup = {},
                    onClearSongs = { cleared.intValue++ },
                    onClearPictures = {},
                    onRepairCovers = {},
                    extraLyrics = {},
                )
            }
        }
    }

    private fun switchOf(title: String) = rule.onNode(isToggleable() and hasAnySibling(hasText(title)), useUnmergedTree = true)

    @Test
    fun `status Hemat Kuota menyebut penyebabnya`() {
        show()
        rule.onNodeWithTag("list").performScrollToNode(hasTestTag("data_saver_status"))
        rule.onNodeWithTag("data_saver_status").assertTextEquals("Mati. Lagu diputar kualitas penuh.")

        FlagshipHyperEngine.setDataSaverEnabled(context, true)
        rule.waitForIdle()
        rule.onNodeWithTag("data_saver_status").assertTextEquals("Nyala. Sekitar 0,4 MB per menit.")

        FlagshipHyperEngine.setDataSaverEnabled(context, false)
        FlagshipHyperEngine.setAutoDataSaverOnCellular(context, true)
        rule.waitForIdle()
        rule.onNodeWithTag("data_saver_status").assertTextEquals("Mati. Lagu diputar kualitas penuh.")
        engine.isActiveNetworkMetered = true
        FlagshipHyperEngine.refreshStatus()
        rule.waitForIdle()
        rule.onNodeWithTag("data_saver_status").assertTextEquals("Nyala karena kamu memakai data seluler. Sekitar 0,4 MB per menit.")

        FlagshipHyperEngine.setAutoDataSaverOnCellular(context, false)
        engine.isOsDataSaverActive = true
        FlagshipHyperEngine.refreshStatus()
        rule.waitForIdle()
        rule.onNodeWithTag("data_saver_status").assertTextEquals("Nyala mengikuti Penghemat Data di HP. Sekitar 0,4 MB per menit.")
    }

    @Test
    fun `saklar langsung sampai ke pemutar`() {
        show()
        rule.onNodeWithTag("list").performScrollToNode(hasText("Dahulukan lagu di HP"))
        switchOf("Dahulukan lagu di HP").assertIsOn()
        rule.onNodeWithText("Dahulukan lagu di HP").performClick()
        rule.waitForIdle()
        assertFalse(engine.preferOfflineWhenStreaming)
        switchOf("Dahulukan lagu di HP").assertIsOff()
    }

    @Test
    fun `ruang lagu hanya dibersihkan lewat tombolnya`() {
        File(context.cacheDir, "mupa_audio_cache").apply { mkdirs() }.resolve("lagu").writeBytes(ByteArray(3 * 1024 * 1024))
        show()
        rule.onNodeWithTag("list").performScrollToNode(hasText("Lagu yang pernah diputar"))
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("data_clear_songs")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("3 MB dari", substring = true).assertExists()
        rule.onNodeWithText("Lagu yang pernah diputar").performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(0, cleared.intValue)
        rule.onNodeWithTag("data_clear_songs").performClick()
        assertEquals(1, cleared.intValue)
        // Sampul kosong, jadi tidak ada yang perlu dibersihkan.
        rule.onNodeWithTag("data_clear_pictures").assertDoesNotExist()
    }

    @Test
    fun `batang yang disentuh sesuai posisi jari`() {
        assertEquals(0, barAt(-20f, 600, 6))
        assertEquals(0, barAt(99f, 600, 6))
        assertEquals(1, barAt(100f, 600, 6))
        assertEquals(5, barAt(600f, 600, 6))
        assertEquals(29, barAt(595f, 600, 30))
    }

    @Test
    fun `pemakaian memakai jam dan hari yang benar`() {
        val today = MupaDataUsageTracker.getSnapshot(context, DataUsageRange.TODAY).bars
        assertEquals(6, today.size)
        assertEquals(1, today.count { it.isCurrent })
        val hours = today.map { Calendar.getInstance().apply { timeInMillis = it.startMs }.get(Calendar.HOUR_OF_DAY) }
        assertEquals(listOf(0, 4, 8, 12, 16, 20), hours)
        assertTrue(MupaDataUsageTracker.getSnapshot(context, DataUsageRange.YESTERDAY).bars.none { it.isCurrent })

        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val week = MupaDataUsageTracker.getSnapshot(context, DataUsageRange.WEEK).bars
        assertEquals(7, week.map { day.format(it.startMs) }.distinct().size)
        assertEquals(day.format(System.currentTimeMillis()), day.format(week.last().startMs))
        assertEquals(30, MupaDataUsageTracker.getSnapshot(context, DataUsageRange.MONTH).bars.size)
    }

    /** Dulu memulihkan cadangan hanya menyalakan saklarnya; pemutar tetap memakai kualitas penuh. */
    @Test
    fun `Hemat Kuota dari cadangan dipakai pemutar`() {
        val job = Job()
        val file = File(context.filesDir, "uji/${System.nanoTime()}.preferences_pb")
        val repository = DataStorePreferencesRepository(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }, context)
        try {
            runBlocking {
                assertFalse(repository.userPreferences.first().dataSaverEnabled)
                repository.setDataSaverEnabled(true)
                assertTrue(engine.isDataSaverEnabled)
                assertTrue(repository.userPreferences.first().dataSaverEnabled)
            }
        } finally {
            job.cancel()
        }
    }
}
