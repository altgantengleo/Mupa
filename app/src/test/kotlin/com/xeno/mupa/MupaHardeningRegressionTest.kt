package com.xeno.mupa

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.data.audio.AutoEqHeadphoneEntry
import com.xeno.mupa.data.audio.AutoEqRepository
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.update.MupaGitHubUpdater
import com.xeno.mupa.ui.wrapped.MupaWrappedStoryDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MupaHardeningRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun hangingOkHttpClient(
        requestStarted: CountDownLatch,
        callCancelled: AtomicBoolean,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(
            Interceptor { chain ->
                requestStarted.countDown()
                val call = chain.call()
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
                while (!call.isCanceled() && System.nanoTime() < deadline) {
                    Thread.sleep(10L)
                }
                if (call.isCanceled()) {
                    callCancelled.set(true)
                }
                throw IOException("Simulated cancelled request")
            },
        )
        .build()

    @Test
    fun autoEqRepositorySearchAndFetchPropagateCancellationAndCancelOkHttpCall() = runBlocking {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val started = CountDownLatch(1)
        val cancelled = AtomicBoolean(false)
        val repo = AutoEqRepository(ctx, hangingOkHttpClient(started, cancelled))

        // Delete any cached INDEX.md so search hits network
        java.io.File(ctx.cacheDir, "mupa_autoeq").deleteRecursively()

        val searchJob = async(Dispatchers.IO) {
            repo.search("Sony WH-1000XM5")
        }
        assertTrue("Expected AutoEQ network call to start", started.await(3, TimeUnit.SECONDS))
        searchJob.cancel()

        var searchCancelled = false
        try {
            searchJob.await()
        } catch (_: CancellationException) {
            searchCancelled = true
        }
        assertTrue("AutoEqRepository.search must rethrow CancellationException instead of swallowing it", searchCancelled)
        // Wait briefly for interceptor loop to observe call.isCanceled()
        delay(80L)
        assertTrue("Cancelling AutoEqRepository.search must cancel underlying OkHttp Call", cancelled.get())

        val started2 = CountDownLatch(1)
        val cancelled2 = AtomicBoolean(false)
        val repo2 = AutoEqRepository(ctx, hangingOkHttpClient(started2, cancelled2))
        val entry = AutoEqHeadphoneEntry(
            name = "Test IEM",
            source = "oratory1990",
            relativePath = "oratory1990/in-ear/Test IEM",
        )
        val curveJob = async(Dispatchers.IO) {
            repo2.fetchAndMapCurve(entry)
        }
        assertTrue("Expected AutoEQ curve fetch to start", started2.await(3, TimeUnit.SECONDS))
        curveJob.cancel()

        var curveCancelled = false
        try {
            curveJob.await()
        } catch (_: CancellationException) {
            curveCancelled = true
        }
        assertTrue("AutoEqRepository.fetchAndMapCurve must rethrow CancellationException", curveCancelled)
        delay(80L)
        assertTrue("Cancelling fetchAndMapCurve must cancel underlying OkHttp Call", cancelled2.get())
    }

    @Test
    fun githubUpdaterCheckLatestReleasePropagatesCancellation() = runBlocking {
        val started = CountDownLatch(1)
        val cancelled = AtomicBoolean(false)
        MupaGitHubUpdater.attachHttpClient(hangingOkHttpClient(started, cancelled))
        MupaGitHubUpdater.invalidateCache()
        try {
            val checkJob = async(Dispatchers.IO) {
                MupaGitHubUpdater.checkLatestRelease(currentVersion = "8.1.1", forceNetwork = true)
            }
            assertTrue("Expected updater HTTP request to start", started.await(3, TimeUnit.SECONDS))
            checkJob.cancel()

            var updaterCancelled = false
            try {
                checkJob.await()
            } catch (_: CancellationException) {
                updaterCancelled = true
            }
            assertTrue(
                "MupaGitHubUpdater.checkLatestRelease must propagate CancellationException instead of returning Error",
                updaterCancelled,
            )
            delay(80L)
            assertTrue("Cancelling checkLatestRelease must cancel underlying OkHttp Call", cancelled.get())
        } finally {
            MupaGitHubUpdater.attachHttpClient(OkHttpClient())
            MupaGitHubUpdater.invalidateCache()
        }
    }

    @Test
    fun wrappedStoryDialogPauseFreezesProgressAndResumeContinuesWithoutJump() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance()) {
                MupaWrappedStoryDialog(
                    stats = ListeningStatsSnapshot(),
                    year = 2026,
                    displayName = "KOVA",
                    avatarFile = null,
                    initials = "KV",
                    onPlayTrack = {},
                    onDismiss = {},
                )
            }
        }

        fun currentBeat0Progress(): Float {
            val node = composeRule.onNodeWithTag("wrapped_beat_progress_0").fetchSemanticsNode()
            return node.config[SemanticsProperties.ProgressBarRangeInfo].current
        }

        // Advance initial composition and let beat 0 progress move forward
        composeRule.mainClock.advanceTimeBy(800L)
        composeRule.waitForIdle()
        val beforePause = currentBeat0Progress()
        assertTrue("Beat 0 progress should advance while unpaused, got $beforePause", beforePause > 0.05f && beforePause < 0.5f)

        // Press and hold center to pause story
        composeRule.onNodeWithTag("wrapped_story_root").performTouchInput {
            down(center)
        }
        composeRule.mainClock.advanceTimeBy(100L)
        composeRule.waitForIdle()
        val atPauseStart = currentBeat0Progress()

        // While paused for 2.4 seconds, progress must stay completely frozen
        composeRule.mainClock.advanceTimeBy(2_400L)
        composeRule.waitForIdle()
        val whilePaused = currentBeat0Progress()
        assertEquals(
            "Beat 0 progress must not advance while paused",
            atPauseStart,
            whilePaused,
            0.0001f,
        )

        // Release to resume and verify progress advances smoothly without jumping by paused duration
        composeRule.onNodeWithTag("wrapped_story_root").performTouchInput {
            up()
        }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        val afterResume = currentBeat0Progress()
        assertTrue("Progress must resume advancing after release: $afterResume > $whilePaused", afterResume > whilePaused + 0.04f)
        assertTrue("Progress must not jump by paused duration: $afterResume < ${whilePaused + 0.25f}", afterResume < whilePaused + 0.25f)
    }
}
