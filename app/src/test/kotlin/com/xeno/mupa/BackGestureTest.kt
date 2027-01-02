package com.xeno.mupa

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.navigation.MupaNavGraph
import com.xeno.mupa.navigation.MupaRoutes
import com.xeno.mupa.navigation.MupaTopLevelDestination
import com.xeno.mupa.navigation.screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Gerakan kembali yang ditahan, antar layar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h800dp-xhdpi")
class BackGestureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController
    private val dispatcher get() = rule.activity.onBackPressedDispatcher
    private val home = MupaTopLevelDestination.HOME.route

    private fun openSettings() {
        rule.setContent {
            MupaTheme {
                nav = rememberNavController()
                MupaNavGraph(nav) {
                    screen(home) { Box(Modifier.fillMaxSize().background(Color.Blue).testTag("beranda")) }
                    screen(MupaRoutes.SETTINGS) { Box(Modifier.fillMaxSize().background(Color.Red).testTag("pengaturan")) }
                }
            }
        }
        rule.runOnUiThread { nav.navigate(MupaRoutes.SETTINGS) }
        rule.waitForIdle()
    }

    private fun event(progress: Float) = BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT)

    private fun hold(progress: Float) {
        rule.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
        for (step in 1..4) {
            rule.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(progress * step / 4)) }
            rule.waitForIdle()
        }
    }

    @Test
    fun `layar yang ditahan bergeser ke samping, bukan mengecil ke tengah`() {
        openSettings()
        hold(1f)
        val box = rule.onNodeWithTag("pengaturan").getBoundsInRoot()
        val center = (box.left + box.right).value / 2
        assertTrue("tengahnya di $center dari layar selebar 400", center > 250f)
    }

    /** HyperOS melaporkan tarikan penuh padahal jarinya belum jauh. */
    @Test
    fun `ditahan sejauh apa pun, halaman depan masih utuh sampai dilepas`() {
        openSettings()
        hold(1f)
        rule.mainClock.advanceTimeBy(2_000)
        val picture = rule.onRoot().captureToImage().toPixelMap()
        assertEquals(Color.Red, picture[picture.width * 7 / 10, picture.height / 2])
        assertEquals(Color.Blue, picture[picture.width / 20, picture.height / 2])
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        assertEquals(Color.Blue, rule.onRoot().captureToImage().toPixelMap().let { it[it.width * 7 / 10, it.height / 2] })
    }

    @Test
    fun `tombol kembali biasa dan layar kedua`() {
        openSettings()
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("pengaturan").assertDoesNotExist()
        rule.runOnUiThread { nav.navigate(MupaRoutes.SETTINGS) }
        rule.waitForIdle()
        hold(1f)
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("pengaturan").assertDoesNotExist()
        rule.onNodeWithTag("beranda").assertExists()
    }

    @Test
    fun `dilepas berarti keluar, dibatalkan berarti utuh lagi`() {
        openSettings()
        hold(0.6f)
        rule.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        rule.waitForIdle()
        val box = rule.onNodeWithTag("pengaturan").getBoundsInRoot()
        assertEquals(0f, box.left.value, 0.5f)
        assertEquals(400f, box.right.value, 0.5f)
        hold(0.6f)
        rule.runOnUiThread { dispatcher.onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag("pengaturan").assertDoesNotExist()
        assertEquals(0f, rule.onNodeWithTag("beranda").getBoundsInRoot().left.value, 0.5f)
    }
}
