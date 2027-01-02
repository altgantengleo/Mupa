package com.xeno.mupa

import android.app.Application
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.navigation.MupaNavGraph
import com.xeno.mupa.navigation.MupaRoutes
import com.xeno.mupa.navigation.MupaTopLevelDestination
import com.xeno.mupa.navigation.PulledPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Gerakan kembali yang ditahan, antar layar. */
@RunWith(RobolectricTestRunner::class)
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
                    composable(home) { Box(Modifier.fillMaxSize().testTag("beranda")) }
                    composable(MupaRoutes.SETTINGS) { PulledPage { Box(Modifier.fillMaxSize().testTag("pengaturan")) } }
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
        hold(0.5f)
        val box = rule.onNodeWithTag("pengaturan").getBoundsInRoot()
        val center = (box.left + box.right).value / 2
        assertTrue("tengahnya di $center dari layar selebar 400", center > 250f)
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
