package com.xeno.mupa

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.ui.screens.ARTIST_ABOUT_KEY
import com.xeno.mupa.ui.screens.ArtistAboutCard
import com.xeno.mupa.ui.screens.ArtistAboutState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class ArtistAboutCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val state = ArtistAboutState()
    private val list = LazyListState()
    private val long = "Penyanyi dan penulis lagu dari Bandung yang dikenal lewat lirik sederhana dan aransemen hangat. ".repeat(8).trim()

    private fun show(biography: String = long) {
        composeRule.setContent {
            MupaTheme {
                LazyColumn(state = list) {
                    item { Box(Modifier.fillMaxWidth().height(220.dp)) }
                    item(key = ARTIST_ABOUT_KEY) {
                        ArtistAboutCard(Artist("1", "Tulus"), "9,1 jt pendengar bulanan", "2 jt subscriber", biography, state, list, 0.dp)
                    }
                    item { Box(Modifier.fillMaxWidth().height(1200.dp)) }
                }
            }
        }
    }

    private fun textHeight() = composeRule.onNodeWithTag("artist_about_text", useUnmergedTree = true).fetchSemanticsNode().size.height

    private fun shot(name: String) {
        val out = File("build/poster").apply { mkdirs() }
        composeRule.waitForIdle()
        composeRule.activity.window.decorView.drawToBitmap().compress(Bitmap.CompressFormat.PNG, 90, File(out, "$name.png").outputStream())
    }

    @Test
    fun tapping_opensSmoothly_withoutAJump_andClosesAgain() {
        show()
        val closed = textHeight()
        val full = closed + state.rangePx
        shot("artis_tutup")
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag("artist_about_card").performClick()
        var before = closed
        var biggest = 0
        repeat(60) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
            val now = textHeight()
            assertTrue("tidak boleh mundur: $before ke $now", now >= before)
            biggest = maxOf(biggest, now - before)
            before = now
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(full, textHeight().toFloat(), 1f)
        assertTrue("lompatan terbesar $biggest dari ${state.rangePx}", biggest < state.rangePx * 0.2f)
        shot("artis_buka")
        composeRule.onNodeWithText("Lebih sedikit").performClick()
        composeRule.waitForIdle()
        assertEquals(closed, textHeight())
    }

    @Test
    fun draggingTheHandle_followsTheFinger_andSettles() {
        show()
        val closed = textHeight()
        val slow = 16L
        composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, viewConfiguration.touchSlop + 1f), slow)
        }
        composeRule.waitForIdle()
        val grabbed = textHeight()
        repeat(6) {
            // Posisi sentuhan dihitung dari gagang yang ikut turun, jadi dipakai titik di layar.
            val top = composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).performTouchInput {
                val finger = currentPosition()!!
                moveTo(Offset(finger.x, finger.y + 20f), slow)
            }
            composeRule.waitForIdle()
            val moved = composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top - top
            assertTrue("gagang turun $moved", moved > 0f)
        }
        shot("artis_geser")
        assertTrue(textHeight() > grabbed + 60)
        assertTrue("belum penuh", state.open.value < 1f)
        composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).performTouchInput {
            advanceEventTime(400)
            up()
        }
        composeRule.waitForIdle()
        assertTrue(state.open.value == 0f || state.open.value == 1f)
        assertTrue(textHeight() >= closed)
    }

    @Test
    fun draggingTheText_stillScrollsThePage() {
        show()
        composeRule.onNodeWithTag("artist_about_text", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, -30f), 16) }
            up()
        }
        composeRule.waitForIdle()
        assertTrue(list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0)
        assertEquals(0f, state.open.value, 0f)
    }

    @Test
    fun closingALongText_keepsTheCardOnScreen() {
        show(long + " " + long)
        composeRule.onNodeWithTag("artist_about_card").performClick()
        composeRule.waitForIdle()
        composeRule.runOnIdle { runBlocking { list.scrollToItem(1, 500) } }
        composeRule.runOnIdle { state.toggle(kotlinx.coroutines.CoroutineScope(composeRule.activity.window.decorView.let { androidx.compose.ui.platform.AndroidUiDispatcher.Main }), list, 0f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("9,1 jt pendengar bulanan").assertIsDisplayed()
    }

    @Test
    fun shortBiography_hasNoHandle() {
        show("Band asal Jakarta.")
        composeRule.onNodeWithTag("artist_about_handle", useUnmergedTree = true).assertDoesNotExist()
    }
}
