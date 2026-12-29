package com.xeno.mupa

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.MupaStreamIssue
import com.xeno.mupa.ui.player.MiniPlayerBar
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.MupaStreamIssueRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v8.4.0: pemutar selalu menjelaskan kegagalan stream dan menawarkan "Coba lagi". */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class MupaV84StreamIssueUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun miniPlayerExplainsTheFailureAndRetries() {
        var issue by mutableStateOf(MupaStreamIssue.NONE)
        var retries = 0
        composeRule.setContent {
            MupaTheme {
                MiniPlayerBar(
                    track = Track(id = "1", title = "blue", artistName = "yung kai"),
                    isPlaying = false,
                    progressFraction = 0f,
                    onExpand = {},
                    onTogglePlayPause = { retries++ },
                    onSkipNext = {},
                    streamIssue = issue,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
        }
        composeRule.onNodeWithText("yung kai").assertIsDisplayed()

        issue = MupaStreamIssue.WAITING_FOR_NETWORK
        composeRule.onNodeWithText("Menunggu jaringan", substring = true).assertIsDisplayed()

        issue = MupaStreamIssue.FAILED_NETWORK
        composeRule.onNodeWithText("Jaringan bermasalah").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Coba lagi").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun fullPlayerShowsRetryOnlyAfterGivingUp() {
        var issue by mutableStateOf(MupaStreamIssue.WAITING_FOR_NETWORK)
        var retries = 0
        composeRule.setContent {
            MupaTheme {
                MupaStreamIssueRow(MupaPlayerUiState(streamIssue = issue), onRetry = { retries++ }, maxLines = 2)
            }
        }
        composeRule.onNodeWithText("Coba lagi").assertDoesNotExist()

        issue = MupaStreamIssue.FAILED_SOURCE
        composeRule.onNodeWithText("Lagu ini gagal dimuat").assertIsDisplayed()
        composeRule.onNodeWithText("Coba lagi").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun spinnerStaysWhileRecoveryIsPending() {
        assertTrue(MupaPlayerUiState(streamIssue = MupaStreamIssue.RETRYING).showsBuffering)
        assertTrue(MupaPlayerUiState(streamIssue = MupaStreamIssue.WAITING_FOR_NETWORK).showsBuffering)
        assertFalse(MupaPlayerUiState(streamIssue = MupaStreamIssue.FAILED_NETWORK).showsBuffering)
    }
}
