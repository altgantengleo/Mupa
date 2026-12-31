package com.xeno.mupa

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.mix.DailyMix
import com.xeno.mupa.ui.screens.HomeScreen
import com.xeno.mupa.ui.screens.HomeUiState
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
class DailyMixPageTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    init {
        // Robolectric mematikan JVM bila beberapa gambar pertama didekode bersamaan (robolectric#12044).
        // Satu salinan piksel dari satu thread menyiapkan pustakanya lebih dulu.
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        pixel.copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(pixel.byteCount))
    }

    private fun art(n: Int): String {
        val file = File(System.getProperty("java.io.tmpdir"), "mupa_mix_art_$n.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(n * 30f, 0.7f, 0.9f)))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private val mixes = (1..3).map { n ->
        DailyMix("mix_$n", "Daily Mix $n", List(28) { Track("m$n-$it", "Lagu $n.$it", "Artis ${it % 9}", artworkUrl = art(it % 12)) }, reasonArtist = "Tulus", hasFresh = true)
    }
    private val played = ArrayList<Pair<List<Track>, Int>>()
    private val opened = ArrayList<String>()
    private var closes = 0
    private var saved = 0

    private fun show(offline: Set<String> = emptySet(), isOffline: Boolean = false) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme {
                Box(Modifier.background(MaterialTheme.colorScheme.background)) { HomeScreen(
                    uiState = HomeUiState(
                        activeSource = AudioSourceType.STREAMING,
                        isLoading = false,
                        isOffline = isOffline,
                        mixHero = Playlist("hero", "Mix Mupa", tracks = mixes[0].tracks.take(2)),
                        dailyMixes = mixes,
                        offlineTrackIds = offline,
                    ),
                    stripArtistName = false,
                    contentPadding = PaddingValues(top = 32.dp, bottom = 120.dp),
                    onPlayTrack = { tracks, at -> played += tracks to at },
                    onReshuffleMix = {},
                    onRetry = {},
                    onMixOpened = { opened += it },
                    onMixClosed = { closes++ },
                    onSaveMix = { _, tracks -> saved = tracks.size },
                ) }
            }
        }
        advance(600)
        composeRule.onAllNodes(hasScrollToKeyAction()).onFirst().performScrollToKey("home_mupa_daily_mixes")
        advance(800)
        // Gambar dimuat di thread lain dengan waktu sungguhan.
        repeat(20) {
            Thread.sleep(25)
            advance(20)
        }
    }

    private fun advance(ms: Long) {
        // Tata letak hanya diperbarui saat idle, jadi waktu dimajukan sedikit demi sedikit seperti di HP.
        repeat((ms / 20).toInt()) {
            composeRule.mainClock.advanceTimeBy(20)
            composeRule.waitForIdle()
        }
    }

    /**
     * Potret lewat jalur GPU seperti di HP. Menggambar View langsung ke Bitmap memotong lapisan setengah transparan
     * yang digeser, sehingga sampul terbang tampak hilang.
     */
    private fun screen(): Bitmap {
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

    private fun shot(name: String) {
        val out = File("build/poster").apply { mkdirs() }
        screen().compress(Bitmap.CompressFormat.PNG, 90, File(out, "$name.png").outputStream())
    }

    /** Berapa warna sampul contoh yang benar-benar tergambar di layar. */
    private fun flyingColours(brightness: Float = 0.8f): Int {
        val screen = screen()
        val pixels = IntArray(screen.width * screen.height)
        screen.getPixels(pixels, 0, screen.width, 0, 0, screen.width, screen.height)
        val seen = IntArray(12)
        val hsv = FloatArray(3)
        for (p in pixels.indices step 7) {
            android.graphics.Color.colorToHSV(pixels[p], hsv)
            if (hsv[1] in 0.6f..0.8f && hsv[2] > brightness) seen[(hsv[0] / 30f + 0.5f).toInt() % 12]++
        }
        return seen.count { it > 60 }
    }

    @Test
    fun tappingACard_opensItsSongs_andBackReturns() {
        show()
        shot("mix_0_kartu")
        composeRule.onNodeWithTag("daily_mix_card_0").performClick()
        listOf(60L to "mix_1", 180L to "mix_2", 240L to "mix_3", 260L to "mix_4").forEach { (ms, name) ->
            advance(ms)
            shot(name)
            if (name == "mix_2") assertTrue("sampul terbang: ${flyingColours()}", flyingColours() >= 9)
        }
        advance(2_000)
        shot("mix_5_terbuka")
        composeRule.onNodeWithText("Karena kamu sering memutar Tulus").assertIsDisplayed()
        composeRule.onNodeWithText("Lagu 1.0").assertIsDisplayed()
        assertEquals(listOf("mix_1"), opened)
        composeRule.onNodeWithText("Lagu 1.1").performClick()
        assertEquals(28 to 1, played.single().let { it.first.size to it.second })

        composeRule.onNodeWithTag("daily_mix_list").performScrollToIndex(20)
        advance(300)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        advance(120)
        shot("mix_6_menutup")
        assertTrue("sampul pulang: ${flyingColours(0.5f)}", flyingColours(0.5f) >= 4)
        advance(2_000)
        composeRule.onAllNodesWithTag("daily_mix_list").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        composeRule.onNodeWithTag("daily_mix_card_0").assertIsDisplayed()
        assertTrue(closes > 0)
    }

    @Test
    fun draggingWhileCoversFly_scrollsTheList_andItStillSettles() {
        show()
        composeRule.onNodeWithTag("daily_mix_card_0").performClick()
        advance(460)
        composeRule.onNodeWithTag("daily_mix_list").performTouchInput {
            down(center)
            repeat(16) { moveBy(androidx.compose.ui.geometry.Offset(0f, -60f), delayMillis = 16) }
        }
        advance(40)
        shot("mix_8_digeser")
        composeRule.onNodeWithTag("daily_mix_list").performTouchInput { up() }
        advance(2_500)
        shot("mix_9_selesai_digeser")
        composeRule.onNodeWithText("Lagu 1.0").assertDoesNotExist()
        composeRule.onNodeWithText("Lagu 1.10").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_mix_list").performScrollToIndex(28)
        advance(200)
        composeRule.onNodeWithText("Lagu 1.27").assertIsDisplayed()
    }

    @Test
    fun playButtonOnTheCard_playsWithoutOpening() {
        show()
        composeRule.onNodeWithContentDescription("Putar Daily Mix 1").performClick()
        advance(200)
        assertEquals(28, played.single().first.size)
        assertTrue(opened.isEmpty())
    }

    @Test
    fun tappingAnotherCardWhileClosing_opensThatOne() {
        show()
        composeRule.onNodeWithTag("daily_mix_card_0").performClick()
        advance(2_500)
        composeRule.onNodeWithContentDescription("Kembali").performClick()
        advance(260)
        composeRule.onNodeWithTag("daily_mix_card_1").performClick()
        advance(2_500)
        composeRule.onNodeWithText("Lagu 2.0").assertIsDisplayed()
        composeRule.onNodeWithText("Simpan").performClick()
        advance(200)
        composeRule.onNodeWithText("Tersimpan").assertIsDisplayed()
        assertEquals(28, saved)
    }

    @Test
    fun withoutInternet_onlySongsOnThePhonePlay() {
        show(offline = setOf("m1-3", "m1-5"), isOffline = true)
        composeRule.onNodeWithTag("daily_mix_card_0").performClick()
        advance(2_500)
        composeRule.onNodeWithText("Tanpa internet, 2 dari 28 lagu ada di HP").assertIsDisplayed()
        shot("mix_7_offline")
        composeRule.onNodeWithText("Putar").performClick()
        assertEquals(listOf("m1-3", "m1-5"), played.single().first.map { it.id })
    }
}
