package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.LyricsWord
import com.xeno.mupa.core.model.LyricsLine
import com.xeno.mupa.ui.player.MupaSyncedLyricsList
import com.xeno.mupa.ui.player.resolveLyricLineBaseAlpha
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression test for Mupa lyrics rendering stability:
 * 1. Identical line-break layout (lineCount & per-line wrap boundaries) across
 *    UPCOMING (next), ACTIVE, and PAST states across widths and font scales.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class MupaLyricsLayoutStabilityTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private data class LineWrapSnapshot(
        val lineCount: Int,
        val visualLines: List<String>,
        val breakRanges: List<Pair<Int, Int>>,
    )

    private fun extractVisibleWrapSnapshot(text: String): List<LineWrapSnapshot> {
        val nodes: List<SemanticsNode> = composeRule
            .onAllNodesWithText(text, useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue("Expected at least 1 Text node for '$text'", nodes.isNotEmpty())
        return nodes.map { node ->
            val results = mutableListOf<TextLayoutResult>()
            val action = node.config[SemanticsActions.GetTextLayoutResult].action
            action?.invoke(results)
            assertTrue("Expected TextLayoutResult for '$text'", results.isNotEmpty())
            val layout = results.first()
            val visualLines = (0 until layout.lineCount).map { idx ->
                val start = layout.getLineStart(idx)
                val end = layout.getLineEnd(idx, visibleEnd = true)
                text.substring(start, end)
            }
            val ranges = (0 until layout.lineCount).map { idx ->
                layout.getLineStart(idx) to layout.getLineEnd(idx, visibleEnd = true)
            }
            LineWrapSnapshot(
                lineCount = layout.lineCount,
                visualLines = visualLines,
                breakRanges = ranges,
            )
        }
    }

    @Test
    fun espressoLineKeepsIdenticalWordWrapAcrossNextActiveAndPastStates() {
        val targetText = "Move it up, down, left, right, oh"
        val lines = listOf(
            LyricsLine(0L, 1_500L, "Switch it up like Nintendo"),
            LyricsLine(
                timestampMs = 1_500L,
                endTimestampMs = 3_740L,
                text = targetText,
                wordTimings = listOf(
                    LyricsWord(1_500L, 1_750L, "Move"),
                    LyricsWord(1_750L, 1_950L, "it"),
                    LyricsWord(1_950L, 2_250L, "up,"),
                    LyricsWord(2_250L, 2_550L, "down,"),
                    LyricsWord(2_550L, 2_900L, "left,"),
                    LyricsWord(2_900L, 3_300L, "right,"),
                    LyricsWord(3_300L, 3_740L, "oh"),
                ),
            ),
            LyricsLine(3_740L, 6_000L, "Say you can't sleep, baby, I know"),
        )

        val posState = mutableLongStateOf(500L)
        val widthDpState = mutableStateOf<Dp>(360.dp)
        val fontScaleState = mutableFloatStateOf(1.0f)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(
                    density = baseDensity.density,
                    fontScale = fontScaleState.floatValue,
                ),
            ) {
                MupaTheme(appearance = MupaAppearance(glassStyle = GlassStyle.SOLID)) {
                    Box(
                        Modifier
                            .width(widthDpState.value)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        MupaSyncedLyricsList(
                            lines = lines,
                            isPlain = false,
                            positionProvider = { posState.longValue },
                            offsetMs = 0L,
                            isCinemaScale = false,
                            onSeekTo = {},
                            isPlaying = true,
                            modifier = Modifier
                                .width(widthDpState.value)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }

        // Sweep widths & font scales (including realistic phone widths 320..400dp)
        val scenarios = listOf(
            320.dp to 1.0f,
            340.dp to 1.0f,
            356.dp to 1.0f,
            360.dp to 1.0f,
            375.dp to 1.0f,
            392.dp to 1.0f,
            360.dp to 1.15f,
            392.dp to 1.15f,
        )

        val mismatches = mutableListOf<String>()
        for ((w, fs) in scenarios) {
            widthDpState.value = w
            fontScaleState.floatValue = fs

            // 1. UPCOMING (line 0 active at 500ms, target line 1 is NEXT)
            posState.longValue = 500L
            composeRule.mainClock.advanceTimeBy(150L)
            composeRule.waitForIdle()
            val upcomingSnaps = extractVisibleWrapSnapshot(targetText)

            // 2. ACTIVE (target line 1 active at 2_200ms)
            posState.longValue = 2_200L
            composeRule.mainClock.advanceTimeBy(150L)
            composeRule.waitForIdle()
            val activeSnaps = extractVisibleWrapSnapshot(targetText)

            // 3. PAST (line 2 active at 4_500ms, target line 1 is PAST)
            posState.longValue = 4_500L
            composeRule.mainClock.advanceTimeBy(150L)
            composeRule.waitForIdle()
            val pastSnaps = extractVisibleWrapSnapshot(targetText)

            // Visible text layer is the last Text node in the Box (or all layers must agree)
            val upcomingVisible = upcomingSnaps.last()
            val activeVisible = activeSnaps.last()
            val pastVisible = pastSnaps.last()

            if (upcomingVisible != activeVisible || activeVisible != pastVisible ||
                upcomingSnaps.distinct().size > 1 || activeSnaps.distinct().size > 1 || pastSnaps.distinct().size > 1
            ) {
                mismatches += "width=$w fontScale=$fs | " +
                    "UPCOMING(nodes=${upcomingSnaps.size})=${upcomingSnaps.map { "lines=${it.lineCount}:${it.visualLines}" }} | " +
                    "ACTIVE(nodes=${activeSnaps.size})=${activeSnaps.map { "lines=${it.lineCount}:${it.visualLines}" }} | " +
                    "PAST(nodes=${pastSnaps.size})=${pastSnaps.map { "lines=${it.lineCount}:${it.visualLines}" }}"
            }
        }

        assertEquals(
            "Lyrics line wrapping changed between UPCOMING/ACTIVE/PAST states:\n${mismatches.joinToString("\n")}",
            emptyList<String>(),
            mismatches,
        )
    }

    @Test
    fun activeUnlitAlphaAlwaysExceedsNextLineAndPastAlphaAcrossModes() {
        val modes = listOf(
            Triple(false, false, false), // portrait normal
            Triple(true, false, false),  // landscape normal
            Triple(false, true, false),  // cinema normal
            Triple(false, false, true),  // portrait bg vocal
            Triple(true, false, true),   // landscape bg vocal
        )
        for ((landscape, cinema, bgVocal) in modes) {
            val activeUnlit = resolveLyricLineBaseAlpha(
                isPlain = false,
                isActive = true,
                isNext = false,
                isPast = false,
                lineDistance = 0,
                userScrolledAway = false,
                isLandscapeMode = landscape,
                isCinemaScale = cinema,
                isBackgroundVocal = bgVocal,
            )
            val nextAlpha = resolveLyricLineBaseAlpha(
                isPlain = false,
                isActive = false,
                isNext = true,
                isPast = false,
                lineDistance = 1,
                userScrolledAway = false,
                isLandscapeMode = landscape,
                isCinemaScale = cinema,
                isBackgroundVocal = bgVocal,
            )
            val pastAlpha = resolveLyricLineBaseAlpha(
                isPlain = false,
                isActive = false,
                isNext = false,
                isPast = true,
                lineDistance = 1,
                userScrolledAway = false,
                isLandscapeMode = landscape,
                isCinemaScale = cinema,
                isBackgroundVocal = bgVocal,
            )
            val scrolledInactive = resolveLyricLineBaseAlpha(
                isPlain = false,
                isActive = false,
                isNext = true,
                isPast = false,
                lineDistance = 1,
                userScrolledAway = true,
                isLandscapeMode = landscape,
                isCinemaScale = cinema,
                isBackgroundVocal = bgVocal,
            )
            assertTrue(
                "Mode(landscape=$landscape,cinema=$cinema,bg=$bgVocal): activeUnlit($activeUnlit) must be > next($nextAlpha)",
                activeUnlit > nextAlpha,
            )
            assertTrue(
                "Mode(landscape=$landscape,cinema=$cinema,bg=$bgVocal): next($nextAlpha) must be > past($pastAlpha)",
                nextAlpha > pastAlpha,
            )
            assertTrue(
                "Mode(landscape=$landscape,cinema=$cinema,bg=$bgVocal): activeUnlit($activeUnlit) must be > scrolledInactive($scrolledInactive)",
                activeUnlit > scrolledInactive,
            )
        }
    }

    @Test
    fun glowLayerFadesOutSmoothlyWhenActiveLineFinishes() {
        val lines = listOf(
            LyricsLine(0L, 1_500L, "Switch it up like Nintendo"),
            LyricsLine(1_500L, 3_740L, "Move it up, down, left, right, oh"),
            LyricsLine(3_740L, 6_000L, "Say you can't sleep, baby, I know"),
        )
        val posState = mutableLongStateOf(2_000L) // line 1 active

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance(glassStyle = GlassStyle.SOLID)) {
                Box(
                    Modifier
                        .width(360.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    MupaSyncedLyricsList(
                        lines = lines,
                        isPlain = false,
                        positionProvider = { posState.longValue },
                        offsetMs = 0L,
                        isCinemaScale = false,
                        onSeekTo = {},
                        isPlaying = true,
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight(),
                    )
                }
            }
        }

        // Let line 1 settle as active (glowAlpha -> 1f)
        composeRule.mainClock.advanceTimeBy(300L)
        val glowNodesWhileActive = composeRule
            .onAllNodesWithTag("mupa_lyrics_glow_layer", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals("Only active line should have glow layer initially", 1, glowNodesWhileActive.size)

        // Advance playback to line 2 (past line 1 end) and step 160ms (mid 420ms fade-out)
        posState.longValue = 4_200L
        composeRule.mainClock.advanceTimeBy(160L)
        val glowNodesMidFade = composeRule
            .onAllNodesWithTag("mupa_lyrics_glow_layer", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(
            "Both finishing line (fading out) and new active line (fading in) should have glow layer mid-transition",
            2,
            glowNodesMidFade.size,
        )

        // Advance another 500ms so previous line's 420ms glow fade-out completes cleanly
        composeRule.mainClock.advanceTimeBy(500L)
        val glowNodesAfterFade = composeRule
            .onAllNodesWithTag("mupa_lyrics_glow_layer", useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(
            "Only the new active line should keep glow layer once previous line finishes fading out",
            1,
            glowNodesAfterFade.size,
        )
    }
}
