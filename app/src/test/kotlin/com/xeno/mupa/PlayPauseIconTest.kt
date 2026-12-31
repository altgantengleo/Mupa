package com.xeno.mupa

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaPlayPauseIcon
import com.xeno.mupa.core.designsystem.component.rememberPlayPauseSwap
import com.xeno.mupa.playback.MupaStreamIssue
import com.xeno.mupa.ui.player.MupaPlayerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayPauseIconTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun onlyOneIconShowsAtEachEnd_andBothFadeInBetween() {
        val steps = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        composeRule.setContent {
            Row(Modifier.background(Color.Black).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                steps.forEach { step ->
                    MupaPlayPauseIcon(remember { mutableFloatStateOf(step) }, Color.White, null, Modifier.size(60.dp))
                }
            }
        }
        val sheet = screen()
        File("build/poster").apply { mkdirs() }.resolve("play_pause.png").outputStream()
            .use { Bitmap.createBitmap(sheet, 0, 0, sheet.width, 228).compress(Bitmap.CompressFormat.PNG, 100, it) }

        // Titik di kanvas 24x24: tengah hanya terisi saat putar, batang kanan hanya saat jeda.
        val cell = 180f
        fun light(index: Int, x: Float, y: Float): Int =
            sheet.getPixel((24 + index * (cell + 24) + x / 24 * cell).toInt(), (24 + y / 24 * cell).toInt()) and 0xFF
        assertTrue("putar", light(0, 12f, 12f) > 200 && light(0, 16f, 6f) < 40)
        assertTrue("jeda", light(4, 12f, 12f) < 40 && light(4, 16f, 6f) > 200)
        assertTrue("tengah lebih redup", light(2, 12f, 12f) < 200)
    }

    @Test
    fun fastTaps_turnBackFromWhereItIs_withoutJumping() {
        var showsPause by mutableStateOf(false)
        lateinit var swap: State<Float>
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { swap = rememberPlayPauseSwap(showsPause) }
        composeRule.mainClock.advanceTimeByFrame()

        val seen = mutableListOf(swap.value)
        fun frames(count: Int) = repeat(count) {
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.runOnIdle { seen += swap.value }
        }
        repeat(10) {
            showsPause = !showsPause
            frames(5)
        }
        frames(60)
        val biggestStep = seen.zipWithNext { a, b -> abs(a - b) }.max()
        assertTrue("bergerak ${seen.max()}", seen.max() > 0.2f)
        assertTrue("lompatan $biggestStep", biggestStep < 0.25f)
        assertTrue("pantulan ${seen.min()}..${seen.max()}", seen.min() > -0.05f && seen.max() < 1.05f)
        assertEquals(0f, seen.last(), 0.001f)
    }

    @Test
    fun icon_followsTheTap_notTheSound() {
        assertTrue("ditekan putar, masih memuat", MupaPlayerUiState(transportIntent = true).showsPause)
        assertTrue("memuat lagu baru", MupaPlayerUiState(isBuffering = true).showsPause)
        assertTrue("ditekan jeda, suara masih memudar", !MupaPlayerUiState(isPlaying = true, transportIntent = false).showsPause)
        assertTrue("dijeda saat memuat", !MupaPlayerUiState(isBuffering = true, transportIntent = false).showsPause)
        assertTrue("gagal", !MupaPlayerUiState(transportIntent = true, streamIssue = MupaStreamIssue.FAILED_SOURCE).showsPause)
    }

    /** Potret lewat jalur GPU seperti di HP, supaya efek kaburnya ikut. Sama dengan MixKitaPageTest. */
    private fun screen(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val reader = android.media.ImageReader.newInstance(view.width, view.height, android.graphics.PixelFormat.RGBA_8888, 1)
        val node = android.graphics.RenderNode("layar").apply { setPosition(0, 0, view.width, view.height) }
        composeRule.runOnUiThread {
            view.draw(node.beginRecording())
            node.endRecording()
        }
        val renderer = android.graphics.HardwareRenderer()
        renderer.setSurface(reader.surface)
        renderer.setContentRoot(node)
        renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val image = reader.acquireNextImage()
        val plane = image.planes[0]
        val wide = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, view.height, Bitmap.Config.ARGB_8888)
        wide.copyPixelsFromBuffer(plane.buffer)
        image.close()
        reader.close()
        renderer.destroy()
        return Bitmap.createBitmap(wide, 0, 0, view.width, view.height)
    }
}
