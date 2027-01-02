package com.xeno.mupa

import android.app.Application
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.decode.BitmapFactoryDecoder
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.screens.HomeScreen
import com.xeno.mupa.ui.screens.HomeUiState
import com.xeno.mupa.ui.screens.settings.LabSlider
import org.junit.After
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

/** Geser hero Beranda dan slider EQ, dicek frame demi frame: tidak boleh ada yang meloncat. */
@OptIn(DelicateCoilApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HomeHeroSwipeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    init {
        // Lihat DailyMixPageTest: robolectric#12044.
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        pixel.copyPixelsToBuffer(java.nio.ByteBuffer.allocateDirect(pixel.byteCount))
    }

    private fun art(hue: Float): String {
        val file = File(System.getProperty("java.io.tmpdir"), "mupa_hero_${hue.toInt()}.png")
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.7f, 0.95f)))
        for (x in 0 until 64 step 16) for (y in 0 until 64) bitmap.setPixel(x, y, android.graphics.Color.WHITE)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return "/" + file.absolutePath.replace('\\', '/').trimStart('/')
    }

    private val queue = listOf("a" to 10f, "b" to 220f, "c" to 120f).map { (id, hue) ->
        Track(id, "Lagu $id", "Artis $id", durationMs = 200_000L, artworkUrl = art(hue), sourceType = AudioSourceType.STREAMING)
    }
    private var index by mutableIntStateOf(0)
    private val skips = mutableListOf<Int>()
    private var playerObeys = true

    @After
    fun restoreImageLoader() = SingletonImageLoader.reset()

    private fun home(startAt: Int = 0) {
        // ImageDecoder tidak ada di Robolectric; tanpa ini sampulnya tidak pernah tampil.
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(composeRule.activity).components { add(BitmapFactoryDecoder.Factory()) }.build(),
        )
        index = startAt
        composeRule.mainClock.autoAdvance = false
        fun skip(by: Int) {
            skips += by
            if (playerObeys) index = (index + by).coerceIn(queue.indices)
        }
        composeRule.setContent {
            MupaTheme {
                HomeScreen(
                    uiState = HomeUiState(
                        activeSource = AudioSourceType.STREAMING,
                        isLoading = false,
                        mixHero = Playlist("hero", "Mix Mupa", tracks = queue),
                    ),
                    stripArtistName = false,
                    contentPadding = PaddingValues(),
                    onPlayTrack = { _, _ -> },
                    onReshuffleMix = {},
                    onRetry = {},
                    continueTrack = queue[index],
                    continueQueue = queue,
                    continueIndex = index,
                    isPlayingNow = true,
                    onSkipNext = { skip(1) },
                    onSkipPrevious = { skip(-1) },
                )
            }
        }
        repeat(12) {
            Thread.sleep(25)
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.waitForIdle()
        }
    }

    private val width get() = composeRule.activity.window.decorView.width.toFloat()

    private fun x(tag: String): Float? =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.x

    private fun cover(id: String) = x("mupa_hero_cover_$id")

    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) =
        composeRule.onNodeWithTag("mupa_home_hero").performTouchInput(block)

    /** Menarik sejauh [dx] dalam [frames] frame; mengembalikan posisi sampul [watch] tiap frame. */
    private fun drag(dx: Float, frames: Int, watch: String): List<Float> {
        touch { down(Offset(centerX - dx / 2, height * 0.3f)) }
        return List(frames) {
            touch { moveBy(Offset(dx / frames, 0f), delayMillis = 16) }
            composeRule.mainClock.advanceTimeByFrame()
            cover(watch)
        }.filterNotNull()
    }

    private fun release() = touch { up() }

    private fun frames(count: Int, watch: String): List<Float> = List(count) {
        composeRule.mainClock.advanceTimeByFrame()
        cover(watch)
    }.filterNotNull()

    private fun assertGlides(path: List<Float>, message: String) {
        path.zipWithNext().forEachIndexed { i, (from, to) ->
            assertTrue("$message: mundur di frame $i, $from ke $to", to <= from + 1f)
            assertTrue("$message: loncat di frame $i, $from ke $to", from - to < width * 0.22f)
        }
    }

    @Test
    fun release_continuesFromTheFinger_withoutAJump() {
        home()
        val held = drag(-width * 0.35f, 10, "b")
        val titleBefore = x("mupa_hero_title_a")!!
        release()
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue("judul lama tidak melompat balik", x("mupa_hero_title_a")!! <= titleBefore + 1f)
        val path = held + cover("b")!! + frames(60, "b")
        assertGlides(path, "sampul baru")
        assertEquals(0f, path.last(), 0.5f)
        assertEquals(listOf(1), skips)
        assertEquals(1, index)
    }

    @Test
    fun aSecondSwipe_takesOverMidway_andSkipsTwoSongs() {
        home()
        val path = mutableListOf<Float>()
        path += drag(-width * 0.3f, 6, "b")
        release()
        path += frames(3, "b")
        val midway = path.last()
        assertTrue("harus masih di tengah jalan: $midway", midway > 10f)
        touch { down(Offset(centerX + width * 0.2f, height * 0.3f)) }
        val caught = cover("b")!!
        assertTrue("jari menangkap posisi terakhir", abs(caught - midway) < width * 0.22f)
        repeat(6) {
            touch { moveBy(Offset(-width * 0.05f, 0f), delayMillis = 16) }
            composeRule.mainClock.advanceTimeByFrame()
        }
        release()
        val last = frames(80, "c")
        assertGlides(last, "sampul ketiga")
        assertEquals(0f, last.last(), 0.5f)
        assertEquals(listOf(1, 1), skips)
    }

    @Test
    fun aShortSlowDrag_returns_andAQuickFlickSkips() {
        home()
        drag(-90f, 9, "a")
        repeat(6) { touch { moveBy(Offset.Zero, delayMillis = 40) } }
        release()
        assertEquals(0f, frames(60, "a").last(), 0.5f)
        assertEquals(emptyList<Int>(), skips)

        // Lebih pendek dari jarak ganti lagu (56 dp), tetapi cepat.
        touch {
            down(Offset(centerX, height * 0.3f))
            repeat(5) { moveBy(Offset(-30f, 0f), delayMillis = 8) }
            up()
        }
        assertEquals(0f, frames(60, "b").last(), 0.5f)
        assertEquals(listOf(1), skips)
    }

    @Test
    fun swipingRight_goesToThePreviousSong_andHoldsAtTheFirst() {
        home(startAt = 1)
        drag(width * 0.4f, 8, "a")
        release()
        assertEquals(0f, frames(60, "a").last(), 0.5f)
        assertEquals(listOf(-1), skips)

        val held = drag(width * 0.4f, 8, "a").last()
        assertTrue("tertahan di lagu pertama: $held", held in 1f..width * 0.12f)
        release()
        assertEquals(0f, frames(60, "a").last(), 0.5f)
    }

    @Test
    fun aSongChangedElsewhere_slidesIn_andARefusedSkipSlidesBack() {
        home()
        index = 1
        assertGlides(frames(70, "b"), "lagu berganti dari luar")
        assertEquals(0f, cover("b")!!, 0.5f)

        playerObeys = false
        drag(-width * 0.4f, 8, "c")
        release()
        assertEquals(0f, frames(40, "c").last(), 0.5f)
        assertEquals("kembali ke lagu yang diputar", 0f, frames(120, "b").last(), 0.5f)
    }

    @Test
    fun midSwipePicture() {
        home()
        drag(-width * 0.45f, 8, "b")
        val out = File("build/poster").apply { mkdirs() }.resolve("hero_geser.png")
        val picture = screen()
        out.outputStream().use {
            Bitmap.createBitmap(picture, 0, 0, picture.width, picture.height / 2).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        release()
        frames(60, "b")
    }

    @Test
    fun eqSlider_glidesToAPreset_andLandsExactly() {
        var value by mutableFloatStateOf(0f)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme {
                LabSlider("Bass", "$value", value, -12f..12f, { value = it }, Modifier.width(300.dp).padding(8.dp), neutral = 0f)
            }
        }
        fun thumb() = composeRule.onNodeWithTag("lab_thumb", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        composeRule.mainClock.advanceTimeByFrame()
        val start = thumb()
        fun glide(to: Float): List<Float> {
            value = to
            return List(70) {
                composeRule.mainClock.advanceTimeByFrame()
                thumb()
            }
        }
        val up = glide(9f)
        val target = up.last()
        assertTrue("bergeser", target > start + 100f)
        assertTrue("meluncur, tidak langsung sampai: ${up.take(4)}", up[2] < start + (target - start) * 0.6f)
        assertTrue("loncatan", (listOf(start) + up).zipWithNext { a, b -> abs(b - a) }.max() < (target - start) * 0.3f)
        assertEquals("reset kembali tepat ke tengah", start, glide(0f).last(), 0.5f)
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
