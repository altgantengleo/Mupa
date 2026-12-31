package com.xeno.mupa

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.kita.KitaSong
import com.xeno.mupa.data.kita.MixKita
import com.xeno.mupa.data.kita.QrCode
import com.xeno.mupa.data.kita.SongOwner
import com.xeno.mupa.ui.kita.KitaProblem
import com.xeno.mupa.ui.kita.KitaStep
import com.xeno.mupa.ui.kita.MixKitaActions
import com.xeno.mupa.ui.kita.MixKitaMotion
import com.xeno.mupa.ui.kita.MixKitaMotion.Phase
import com.xeno.mupa.ui.kita.MixKitaPage
import com.xeno.mupa.ui.kita.MixKitaUiState
import com.xeno.mupa.ui.kita.codePicture
import com.xeno.mupa.ui.kita.kitaCovers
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
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = android.app.Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class MixKitaPageTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    init {
        // Lihat DailyMixPageTest: robolectric#12044.
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        pixel.copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(pixel.byteCount))
    }

    private fun art(n: Int): String {
        val file = File(System.getProperty("java.io.tmpdir"), "mupa_kita_art_$n.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(n * 26f % 360, 0.65f, 0.9f)))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return file.absolutePath
    }

    private fun mix(shared: Int = 3) = MixKita(
        friend = "Raka",
        percent = 78,
        sharedArtists = listOf("Tulus", "Hindia"),
        songs = List(28) { i ->
            val owner = if (i < shared) SongOwner.BOTH else if (i % 2 == 0) SongOwner.MINE else SongOwner.THEIRS
            KitaSong(Track("k$i", "Lagu $i", "Artis $i", artworkUrl = art(i)), owner)
        },
    )

    private var state by mutableStateOf(MixKitaUiState(isOpen = true, isCodeReady = true, code = "MUPA1:" + "AB12".repeat(170)))
    private val played = ArrayList<Pair<Int, Int>>()

    private fun show() {
        composeRule.mainClock.autoAdvance = false
        val actions = MixKitaActions({}, {}, {}, {}, {}, {}, {}, {}, { tracks, at -> played += tracks.size to at }, { _, _ -> }, {}, {})
        composeRule.setContent {
            MupaTheme {
                androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                    MixKitaPage(state, null, PaddingValues(top = 32.dp, bottom = 120.dp), { false }, actions)
                }
            }
        }
        advance(400)
    }

    private fun advance(ms: Long) = repeat((ms / 20).toInt()) {
        composeRule.mainClock.advanceTimeBy(20)
        composeRule.waitForIdle()
    }

    private fun loadCovers() = repeat(20) {
        Thread.sleep(25)
        advance(20)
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

    @Test
    fun codeStep_showsTheCode_andExplainsProblems() {
        state = state.copy(saved = listOf(mix()))
        show()
        shot("kita_1_kode")
        composeRule.onNodeWithTag("mix_kita_code").assertIsDisplayed()
        composeRule.onNodeWithText("Raka · 78%").performScrollTo().assertIsDisplayed()
        state = state.copy(problem = KitaProblem.OWN_CODE)
        advance(100)
        composeRule.onNodeWithText("Itu kodemu sendiri. Pindai kode di HP temanmu.").performScrollTo().assertIsDisplayed()
        state = state.copy(code = null, problem = null)
        advance(100)
        composeRule.onNodeWithText("Putar minimal 5 lagu dulu, lalu kodemu muncul di sini.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun draggingTogether_countsUp_andLandsInTheList() {
        state = state.copy(step = KitaStep.MIX, mix = mix(), isNew = true)
        show()
        loadCovers()
        advance(900)
        shot("kita_2_terpisah")
        composeRule.onNodeWithTag("mix_kita_stage").performTouchInput {
            down(Offset(width * .37f, height * .3f))
            repeat(6) { moveBy(Offset(6f, 30f), 16) }
        }
        advance(200)
        shot("kita_3_digeser")
        composeRule.onNodeWithTag("mix_kita_stage").performTouchInput {
            repeat(14) { moveBy(Offset(6f, 30f), 16) }
            up()
        }
        advance(900)
        shot("kita_4_menyatu")
        // Angkanya benar-benar tergambar di tengah lingkaran sampul.
        val screen = screen()
        val centre = (screen.height - 240) * 6 / 10
        val white = (centre - 60..centre + 60 step 2).sumOf { y -> (200..520 step 2).count { x -> android.graphics.Color.luminance(screen.getPixel(x, y)) > .7f } }
        assertTrue("piksel angka: $white", white > 400)
        advance(1_600)
        shot("kita_5_mendarat")
        advance(2_500)
        shot("kita_6_daftar")
        composeRule.onNodeWithText("Kamu & Raka").assertIsDisplayed()
        composeRule.onNodeWithText("78% cocok, 3 lagu sama-sama kalian suka").assertIsDisplayed()
        composeRule.onNodeWithText("Lagu 1").performClick()
        advance(100)
        assertEquals(listOf(28 to 1), played)
        composeRule.onNodeWithText("Satukan lagi").performClick()
        advance(1_500)
        composeRule.onNodeWithTag("mix_kita_stage").assertIsDisplayed()
        composeRule.onNodeWithTag("mix_kita_stage").performTouchInput {
            down(Offset(width * .4f, height * .3f))
            up()
        }
        advance(6_000)
        composeRule.onNodeWithText("Kamu & Raka").assertIsDisplayed()
    }

    @Test
    fun savedMix_opensAsAList_withoutTheMotion() {
        state = state.copy(step = KitaStep.MIX, mix = mix(), isNew = false)
        show()
        composeRule.onNodeWithText("Kamu & Raka").assertIsDisplayed()
        composeRule.onNodeWithText("Lagu 2").assertIsDisplayed()
    }

    @Test
    fun sharedCodePicture_canBeReadBack() {
        assertEquals(state.code, QrCode.read(codePicture(state.code!!)))
    }

    private fun motion(shared: Int = 3) = MixKitaMotion(2f).apply {
        resize(720f, 1300f)
        rowX = 100f
        for (r in 0 until 9) rowY[r] = 400f + r * 124f
        start(kitaCovers(mix(shared).songs), 78, Phase.APART)
    }

    private fun MixKitaMotion.run(seconds: Float) = repeat((seconds * 120).toInt()) { step(1 / 120f) }

    @Test
    fun motion_shortDragSpringsBack_longDragMerges() {
        val m = motion()
        m.run(1f)
        m.hold(m.mine.x, m.mine.y)
        m.drag(20f, 60f)
        m.letGo()
        assertEquals(Phase.APART, m.phase)
        assertEquals(0f, m.closeness(), .001f)
        m.hold(m.theirs.x, m.theirs.y)
        repeat(30) { m.drag(-8f, -20f) }
        assertEquals(Phase.TOGETHER, m.phase)
        m.letGo()
        m.run(1.6f)
        assertEquals(78f, m.percent, .5f)
        // Dua sampul lagu yang sama sudah bertumpuk, dan hanya satu yang terlihat.
        m.covers.filter { it.isShared && !it.isTheirs }.forEach { a ->
            val b = m.covers.single { it.isShared && it.isTheirs && it.track == a.track }
            assertTrue(hypot(a.x - b.x, a.y - b.y) < 6f)
            assertTrue(b.alpha < .05f)
        }
        m.run(5f)
        assertEquals(Phase.LIST, m.phase)
        assertTrue(!m.step(1 / 120f))
        m.covers.filter { !(it.isShared && it.isTheirs) && it.slot < 9 }.forEach { assertEquals(m.rowY[it.slot], it.y, 1f) }
    }

    @Test
    fun motion_neverJumps_andWorksWithoutSharedSongs() {
        for (shared in listOf(0, 1, 3)) {
            val m = motion(shared)
            repeat(900) { i ->
                if (i == 120) m.go(Phase.TOGETHER)
                val before = m.covers.map { it.x to it.y }
                m.step(1 / 120f)
                m.covers.forEachIndexed { n, c ->
                    assertTrue(c.x.isFinite() && c.y.isFinite())
                    assertTrue("lompat di $i", abs(c.x - before[n].first) + abs(c.y - before[n].second) < 90f)
                }
            }
            assertEquals(Phase.LIST, m.phase)
        }
    }
}
