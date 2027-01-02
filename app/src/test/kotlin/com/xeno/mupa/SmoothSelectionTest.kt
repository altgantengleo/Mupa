package com.xeno.mupa

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaLiquidSlidingPillBar
import com.xeno.mupa.core.designsystem.component.MupaLiquidSpan
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.core.model.MupaAppLanguage
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.lyrics.LyricsProviderAttempt
import com.xeno.mupa.playback.eq.EqPreset
import com.xeno.mupa.ui.LANGUAGE_PILL_MS
import com.xeno.mupa.ui.LanguageFade
import com.xeno.mupa.ui.player.MupaInlineLyricsPanel
import com.xeno.mupa.ui.player.MupaLyricsCardSheet
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.rememberLanguageFade
import com.xeno.mupa.ui.screens.settings.LabSlider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Kapsul cair di EQ, ganti bahasa yang melebur, dan pemilihan lirik. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SmoothSelectionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    init {
        // Lihat DailyMixPageTest: robolectric#12044.
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        pixel.copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(pixel.byteCount))
    }

    private fun frames(count: Int) = repeat(count) {
        // Perubahan state dari tes baru terlihat Compose setelah waitForIdle.
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
    }

    private fun shows(text: String) = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun liquidSpan_stretchesTowardsTheTarget_thenLandsExactly() {
        composeRule.mainClock.autoAdvance = false
        val span = MupaLiquidSpan(0f, 100f)
        var target by mutableStateOf(0f)
        composeRule.setContent { LaunchedEffect(target) { span.moveTo(target, target + 100f, animate = true) } }
        fun travel(to: Float): Float {
            target = to
            var longest = 0f
            repeat(70) {
                frames(1)
                assertTrue("tidak pernah melewati tujuan", span.start in -0.5f..300.5f && span.end in 99.5f..400.5f)
                longest = maxOf(longest, span.length)
            }
            assertEquals(to, span.start, 0.01f)
            assertEquals(to + 100f, span.end, 0.01f)
            return longest
        }
        assertTrue("memanjang ke kanan", travel(300f) > 140f)
        assertTrue("memanjang ke kiri", travel(0f) > 140f)
    }

    /** Lembar gambar: satu perpindahan preset, dari atas ke bawah tiap 3 frame. */
    @Test
    fun equalizerPicture() {
        composeRule.mainClock.autoAdvance = false
        var preset by mutableStateOf(EqPreset.FLAT)
        var boost by mutableStateOf(0)
        composeRule.setContent {
            MupaTheme {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MupaLiquidSlidingPillBar(
                        items = EqPreset.entries.filter { it != EqPreset.CUSTOM },
                        selectedItem = preset,
                        labelOf = { it.label },
                        onSelect = {},
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MupaSegments(listOf("100%", "125%", "150%", "175%", "200%"), boost, {})
                    LabSlider("Penguat volume", "${100 + boost * 25}%", boost.toFloat(), 0f..4f, {})
                }
            }
        }
        frames(20)
        preset = EqPreset.WARM
        boost = 4
        val strips = List(8) {
            frames(2)
            val picture = screen()
            Bitmap.createBitmap(picture, 0, 0, picture.width, (190 * 3))
        }
        val sheet = Bitmap.createBitmap(strips[0].width * 2, strips[0].height * 4, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(sheet)
        strips.forEachIndexed { i, strip -> canvas.drawBitmap(strip, (i / 4 * strip.width).toFloat(), (i % 4 * strip.height).toFloat(), null) }
        File("build/poster").apply { mkdirs() }.resolve("eq_cair.png").outputStream().use {
            Bitmap.createScaledBitmap(sheet, sheet.width / 2, sheet.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun language_waitsForThePill_thenDissolvesTheOldScreen() {
        composeRule.mainClock.autoAdvance = false
        val fade = LanguageFade(MupaAppLanguage.ID)
        var target by mutableStateOf(MupaAppLanguage.ID)
        composeRule.setContent {
            LaunchedEffect(target) {
                fade.switchTo(target, animate = true) {
                    val view = composeRule.activity.window.decorView
                    Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }.asImageBitmap()
                }
            }
            Box(Modifier.fillMaxSize().then(fade.modifier).background(Color.Blue)) { Text(fade.shown.name) }
        }
        fun red() = android.graphics.Color.red(screen().let { it.getPixel(it.width / 2, it.height / 2) })
        frames(3)
        target = MupaAppLanguage.EN
        frames((LANGUAGE_PILL_MS / 16).toInt() - 3)
        assertEquals("kapsul bergerak dulu", MupaAppLanguage.ID, fade.shown)
        assertEquals(0, red())
        frames(6)
        assertEquals(MupaAppLanguage.EN, fade.shown)
        val reds = List(6) {
            red().also { frames(5) }
        }
        assertTrue("layar lama menutupi dulu: $reds", reds.first() > 200)
        assertEquals("lalu hanya memudar: $reds", reds.sortedDescending(), reds)
        assertTrue("melebur, tidak terputus: $reds", reds.any { it in 20..230 })
        frames(10)
        assertEquals("foto dibuang", 0, red())
    }

    @Test
    fun language_savedOneIsUsedAtOnce_andAFailedPictureStillSwitches() {
        composeRule.mainClock.autoAdvance = false
        var ready by mutableStateOf(false)
        var saved by mutableStateOf(MupaAppLanguage.ID)
        lateinit var fade: LanguageFade
        composeRule.setContent {
            fade = rememberLanguageFade(saved, ready)
            Text(fade.shown.name)
        }
        frames(2)
        ready = true
        saved = MupaAppLanguage.ZH_CN
        frames(1)
        assertEquals("tanpa peleburan saat aplikasi dibuka", MupaAppLanguage.ZH_CN, fade.shown)

        val broken = LanguageFade(MupaAppLanguage.ID)
        composeRule.runOnUiThread { kotlinx.coroutines.runBlocking { broken.switchTo(MupaAppLanguage.EN, animate = false) { error("tidak dipanggil") } } }
        assertEquals(MupaAppLanguage.EN, broken.shown)
    }

    private val track = Track("t", "Lagu", "Artis", durationMs = 200_000L, artworkUrl = null, sourceType = AudioSourceType.STREAMING)

    private fun lyrics(name: String) = List(4) { LyricsLine(timestampMs = it * 5_000L, text = "$name baris $it") }

    @Test
    fun switchingTheLyricSource_dissolves_andLeavesOnlyTheNewOne() {
        composeRule.mainClock.autoAdvance = false
        var state by mutableStateOf(MupaPlayerUiState(currentTrack = track, lyrics = lyrics("Lama"), lyricsProviderId = "a"))
        composeRule.setContent {
            MupaTheme {
                MupaInlineLyricsPanel(
                    playerState = state,
                    positionProvider = { 5_500L },
                    onSeekTo = {},
                    onAdjustOffset = {},
                    onResetOffset = {},
                    onRetry = {},
                )
            }
        }
        frames(40)
        assertTrue(shows("Lama baris 1"))
        state = state.copy(lyrics = lyrics("Baru"), lyricsProviderId = "b")
        frames(5)
        assertTrue("yang lama masih memudar", shows("Lama baris 1"))
        assertTrue("yang baru sudah masuk", shows("Baru baris 1"))
        frames(40)
        assertTrue(!shows("Lama baris 1") && shows("Baru baris 1"))

        // Perbaikan dari sumber yang sama mengganti isinya di tempat.
        state = state.copy(lyrics = lyrics("Rapi"))
        frames(2)
        assertTrue(!shows("Baru baris 1") && shows("Rapi baris 1"))
    }

    @Test
    fun choosingASource_picksItOnce_andClosesTheSheetAfterTheGlow() {
        var state by mutableStateOf(
            MupaPlayerUiState(
                currentTrack = track,
                lyrics = lyrics("Lama"),
                lyricsProviderId = "a",
                lyricsProviderAttempts = listOf("a" to "Sumber A", "b" to "Sumber B").map { (id, label) ->
                    LyricsProviderAttempt(id, label, isFound = true)
                },
            ),
        )
        val chosen = mutableListOf<String>()
        var open by mutableStateOf(true)
        composeRule.setContent {
            MupaTheme {
                MupaInlineLyricsPanel(
                    playerState = state,
                    positionProvider = { 0L },
                    onSeekTo = {},
                    onAdjustOffset = {},
                    onResetOffset = {},
                    onRetry = {},
                    onSelectProvider = {
                        chosen += it
                        state = state.copy(lyricsProviderId = it)
                    },
                    showSourcesSheet = open,
                    onDismissSourcesSheet = { open = false },
                )
            }
        }
        composeRule.waitForIdle()
        fun top(text: String) = composeRule.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y
        assertTrue(top("Sumber A") < top("Sumber B"))
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithText("Sumber B").performClick()
        frames(10)
        assertEquals(listOf("b"), chosen)
        assertTrue("lembar menunggu sorotan", open)
        assertTrue("urutan tidak meloncat", top("Sumber A") < top("Sumber B"))
        composeRule.mainClock.autoAdvance = true
        composeRule.waitUntil(5_000) { !open }
        assertEquals(listOf("b"), chosen)
    }

    @Test
    fun lyricCard_linesAndThemesStaySelectable() {
        composeRule.setContent {
            MupaTheme { MupaLyricsCardSheet(track = track, lines = lyrics("Kartu"), initialSelectedIndex = 0, onDismiss = {}) }
        }
        composeRule.waitForIdle()
        fun row(i: Int) = composeRule.onNode(hasText("Kartu baris $i") and isSelectable())
        row(0).assertIsSelected()
        row(1).assertIsNotSelected().performClick()
        row(1).assertIsSelected()
        row(0).assertIsSelected()
        val theme = composeRule.onNode(hasText(com.xeno.mupa.ui.player.LyricsCardTheme.entries[1].label) and isSelectable())
        theme.performClick()
        theme.assertIsSelected()
    }

    /** Potret lewat jalur GPU seperti di HP. Sama dengan MixKitaPageTest. */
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
}
