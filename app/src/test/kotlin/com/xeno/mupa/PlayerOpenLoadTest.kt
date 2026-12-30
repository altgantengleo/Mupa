package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.player.MupaPlayerMorphMath
import com.xeno.mupa.ui.player.MupaPlayerOverlayHost
import com.xeno.mupa.ui.player.MupaPlayerSheetState
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.rememberMupaPlayerSheetState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class PlayerOpenLoadTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var sheet: MupaPlayerSheetState

    private fun showHost() {
        val track = Track(id = "t1", title = "Lagu", artistName = "Artis", durationMs = 200_000L)
        composeRule.setContent {
            sheet = rememberMupaPlayerSheetState()
            MupaTheme {
                MupaPlayerOverlayHost(
                    playerState = MupaPlayerUiState(currentTrack = track, queue = listOf(track), durationMs = 200_000L),
                    sheetState = sheet,
                    stripArtistName = true,
                    bottomBarClearance = 80.dp,
                    positionProvider = { 0L },
                    onTogglePlayPause = {},
                    onSeekTo = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onToggleFavorite = {},
                    onOpenOverlay = {},
                    onCloseOverlay = {},
                    onOpenCinema = {},
                    onCloseCinema = {},
                    onAdjustLyricsOffset = {},
                    onResetLyricsOffset = {},
                    onCycleSleepTimer = {},
                    onSelectEqPreset = {},
                    onEqBandChange = { _, _ -> },
                    onResetEq = {},
                    onSelectQueueIndex = {},
                    onMoveQueueItem = { _, _ -> },
                    onRemoveQueueItem = {},
                    onClearUpcomingQueue = {},
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun contentCount() = composeRule.onAllNodesWithTag("mupa_full_now_playing").fetchSemanticsNodes().size

    /** Isi pemutar harus sudah ada sebelum bagian mana pun darinya terlihat, dan tidak ikut frame pertama. */
    @Test
    fun opening_composesContentAfterFirstFrame_butBeforeItBecomesVisible() {
        showHost()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { sheet.expand() }
        var firstVisibleLayer: Float? = null
        var contentAt: Float? = null
        repeat(120) {
            composeRule.mainClock.advanceTimeByFrame()
            if (sheet.isVisible && firstVisibleLayer == null) {
                firstVisibleLayer = sheet.progress
                assertEquals("isi tidak boleh ikut frame pertama", 0, contentCount())
            }
            if (contentAt == null && contentCount() == 1) contentAt = sheet.progress
        }
        assertTrue("isi muncul di progres $contentAt", contentAt!! < 0.35f)
        assertEquals(0f, MupaPlayerMorphMath.staggeredElementProgress(contentAt!!, 0), 0f)
        assertTrue(sheet.isSettledExpanded)
        composeRule.onNodeWithTag("mupa_full_now_playing").assertIsDisplayed()

        composeRule.runOnUiThread { sheet.collapse() }
        repeat(120) { composeRule.mainClock.advanceTimeByFrame() }
        assertEquals(0, contentCount())
    }

    @Test
    fun screenBehind_isSkippedOnlyWhenBackdropIsFullyOpaque() {
        for (i in 0..1000) {
            val p = i / 1000f
            assertEquals(MupaPlayerMorphMath.udBackdropAlpha(p) == 1f, MupaPlayerMorphMath.hidesScreenBehind(p))
        }
        assertFalse(MupaPlayerMorphMath.hidesScreenBehind(0.69f))
        assertTrue(MupaPlayerMorphMath.hidesScreenBehind(0.71f))
    }

    /** Berkas pemutar yang dipecah nanti tidak boleh diam-diam keluar dari profil percepatan. */
    @Test
    fun baselineProfile_listsEveryLayerOfTheOpeningAnimation() {
        val profile = File("src/main/baseline-prof.txt").readText()
        listOf(
            "MupaPlayerContainerKt", "MupaMorphingCoverLayerKt", "MupaPortraitNowPlayingKt", "MupaPlayerControlsKt",
            "MupaMiniPlayerBarKt", "MupaPlayerModalOverlaysKt", "MupaPlayerSheetState", "MupaPlayerMorphMath",
        ).forEach { assertTrue("$it tidak ada di profil", "ui/player/$it;" in profile) }
    }
}
