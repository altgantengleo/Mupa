package com.xeno.mupa

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.ui.player.FullNowPlayingContent
import com.xeno.mupa.ui.player.LocalPlaybackProgressFlow
import com.xeno.mupa.ui.player.MupaCinemaOverlay
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.PlaybackProgressState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Detak waktu lagu datang empat kali sedetik, jadi yang ikut digambar ulang harus cuma bilah waktunya. */
@OptIn(InternalComposeTracingApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class PlayerTickTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val track = Track(id = "t1", title = "Lagu", artistName = "Artis", durationMs = 200_000L, sourceType = AudioSourceType.STREAMING)
    private val player = MupaPlayerUiState(currentTrack = track, queue = listOf(track), durationMs = 200_000L)

    @After
    fun stopTracing() = Composer.setTracer(null)

    @Test
    fun upright_onlyTheSeekbarFollowsATick() = assertOnlySeekbarFollowsATick { FullPlayer(360.dp, 780.dp) }

    @Test
    fun sideways_onlyTheSeekbarFollowsATick() = assertOnlySeekbarFollowsATick { FullPlayer(780.dp, 360.dp) }

    @Test
    fun cinema_onlyTheSeekbarFollowsATick() = assertOnlySeekbarFollowsATick {
        MupaCinemaOverlay(
            track = track,
            stripArtistName = true,
            playerState = player,
            positionProvider = { 0L },
            onTogglePlayPause = {},
            onSeekTo = {},
            onSkipNext = {},
            onSkipPrevious = {},
            onExitCinema = {},
        )
    }

    private fun assertOnlySeekbarFollowsATick(screen: @Composable () -> Unit) {
        val progress = MutableStateFlow(PlaybackProgressState(positionMs = 1_000L, durationMs = 200_000L))
        composeRule.setContent {
            CompositionLocalProvider(LocalPlaybackProgressFlow provides progress) { MupaTheme { screen() } }
        }
        composeRule.waitForIdle()
        val redrawn = sortedSetOf<String>()
        Composer.setTracer(
            object : CompositionTracer {
                override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                    if (info.startsWith("com.xeno.mupa.ui.player.")) redrawn += info.substringBefore(" (").substringAfterLast("player.")
                }

                override fun traceEventEnd() = Unit

                override fun isTraceInProgress() = true
            },
        )
        composeRule.runOnUiThread { progress.value = progress.value.copy(positionMs = 1_250L) }
        composeRule.waitForIdle()
        assertEquals(sortedSetOf("MupaCustomSeekbar", "MupaLiveSeekbar"), redrawn)
    }

    @Composable
    private fun FullPlayer(width: Dp, height: Dp) = FullNowPlayingContent(
        track = track,
        stripArtistName = true,
        playerState = player,
        progressProvider = { 1f },
        positionProvider = { 0L },
        maxWidthDp = width,
        maxHeightDp = height,
        onCollapse = {},
        onTogglePlayPause = {},
        onSeekTo = {},
        onSkipNext = {},
        onSkipPrevious = {},
        onToggleShuffle = {},
        onCycleRepeat = {},
        onToggleFavorite = {},
        onToggleLyrics = {},
        onOpenQueue = {},
        onOpenEqualizer = {},
        onOpenCinema = {},
        onAdjustLyricsOffset = {},
        onResetLyricsOffset = {},
    )
}
