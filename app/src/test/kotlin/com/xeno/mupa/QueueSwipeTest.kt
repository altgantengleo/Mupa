package com.xeno.mupa

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.player.MupaQueueOverlay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w360dp-h780dp-xxhdpi")
class QueueSwipeTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun swipedSong_isRemovedOnce_andUndoBringsItBack() {
        val songs = ('a'..'f').map { Track(id = "t$it", title = "Lagu $it", artistName = "Artis", durationMs = 200_000L) }
        var queue by mutableStateOf(songs)
        val removed = mutableListOf<Int>()
        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance(glassStyle = GlassStyle.SOLID)) {
                MupaQueueOverlay(
                    queue = queue,
                    currentIndex = 0,
                    onSelectIndex = {},
                    onMoveItem = { _, _ -> },
                    onRemoveItem = { index ->
                        removed += index
                        queue = queue.toMutableList().apply { removeAt(index) }
                    },
                    onClose = {},
                )
            }
        }

        // Dari tengah baris; ujung kanannya adalah pegangan untuk mengatur urutan.
        composeRule.onNodeWithText("Lagu c").performTouchInput {
            swipe(Offset(width * 0.6f, centerY), Offset(width * 0.05f, centerY), durationMillis = 150)
        }
        composeRule.waitForIdle()
        assertEquals(listOf(2), removed)
        composeRule.onNodeWithText("Lagu c").assertDoesNotExist()

        composeRule.runOnIdle { queue = songs }
        composeRule.onNodeWithText("Lagu c").assertIsDisplayed()
        val neighbour = composeRule.onNodeWithText("Lagu b").getUnclippedBoundsInRoot()
        assertEquals(neighbour.left, composeRule.onNodeWithText("Lagu c").getUnclippedBoundsInRoot().left)
        assertEquals("tidak terhapus lagi setelah diurungkan", listOf(2), removed)
    }
}
