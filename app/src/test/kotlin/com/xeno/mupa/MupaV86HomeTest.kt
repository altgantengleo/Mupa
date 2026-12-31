package com.xeno.mupa

import android.app.Application
import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Playlist
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.offline.DownloadStatus
import com.xeno.mupa.data.stats.DayMemory
import com.xeno.mupa.data.stats.ListeningDay
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.MemoryAge
import com.xeno.mupa.data.stats.TrackListeningStat
import com.xeno.mupa.data.stats.findDayMemory
import com.xeno.mupa.playback.MupaStreamIssue
import com.xeno.mupa.ui.mix.TravelState
import com.xeno.mupa.ui.mix.travelState
import com.xeno.mupa.ui.player.KeepScreenOnForLyrics
import com.xeno.mupa.ui.player.MupaPlayerUiState
import com.xeno.mupa.ui.player.MupaStreamIssueRow
import com.xeno.mupa.ui.player.continueWantedPlayback
import com.xeno.mupa.ui.screens.HomeScreen
import com.xeno.mupa.ui.screens.HomeUiState
import com.xeno.mupa.ui.wrapped.MusicJournalDialog
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** v8.6: Siap Jalan, Hari Ini Dulu, teks hero, pesan musik dari HP, dan menu ikon aplikasi. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class MupaV86HomeTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 3, 31)

    private fun song(id: String, minutes: Int = 4) = Track(id, "Lagu $id", "Artis", durationMs = minutes * 60_000L)

    private fun day(date: LocalDate, vararg ids: String) =
        ListeningDay(date.toEpochDay().toInt(), ids.size, 180L, ids.map { TrackListeningStat(song(it), 1) })

    @Test
    fun memory_prefersTheOldestDate_andSkipsEmptyDays() {
        val week = day(today.minusDays(7), "w")
        val month = day(LocalDate.of(2026, 2, 28), "m", "n")
        val year = day(today.minusYears(1), "y")
        assertEquals("y", findDayMemory(listOf(year, month, week), today)!!.track.id)
        assertEquals(MemoryAge.MONTH to "m", findDayMemory(listOf(month, week), today)!!.let { it.age to it.track.id })
        assertEquals(MemoryAge.WEEK, findDayMemory(listOf(day(today.minusYears(1)), week), today)!!.age)
        assertNull(findDayMemory(listOf(day(today.minusDays(6), "x")), today))
    }

    @Test
    fun travel_followsTheDownloadQueue() {
        val songs = listOf(song("a"), song("b"))
        assertEquals(TravelState.Ready, travelState(emptyList(), emptyMap()))
        assertEquals(TravelState.Missing(7), travelState(songs, emptyMap()))
        assertEquals(TravelState.Missing(3), travelState(songs, mapOf("a" to DownloadStatus.DOWNLOADING)))
        assertEquals(TravelState.WaitingForWifi, travelState(songs, songs.associate { it.id to DownloadStatus.WAITING_WIFI }))
        assertEquals(TravelState.Downloading, travelState(songs, mapOf("a" to DownloadStatus.DOWNLOADING, "b" to DownloadStatus.WAITING_WIFI)))
    }

    @Test
    fun home_showsWhatIsPlaying_andTheMemoryCard() {
        val track = song("a")
        var isPlaying by mutableStateOf(true)
        var pauses = 0
        var opened: DayMemory? = null
        var hides = 0
        val memory = DayMemory(MemoryAge.MONTH, today.minusMonths(1), song("lama"))
        composeRule.setContent {
            MupaTheme {
                HomeScreen(
                    uiState = HomeUiState(
                        activeSource = AudioSourceType.STREAMING,
                        isLoading = false,
                        mixHero = Playlist("hero", "Mix Mupa", tracks = listOf(track)),
                    ),
                    stripArtistName = false,
                    contentPadding = PaddingValues(),
                    onPlayTrack = { _, _ -> },
                    onReshuffleMix = {},
                    onRetry = {},
                    continueTrack = track,
                    continueQueue = listOf(track),
                    isPlayingNow = isPlaying,
                    onPause = { pauses++; isPlaying = false },
                    dayMemory = memory,
                    onOpenDayMemory = { opened = it },
                    onHideDayMemory = { hides++ },
                )
            }
        }
        composeRule.onNodeWithText("SEDANG DIPUTAR").assertExists()
        composeRule.onNodeWithText("Jeda").performClick()
        assertEquals(1, pauses)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TERAKHIR DIPUTAR").assertExists()
        composeRule.onNodeWithText("Putar").assertExists()

        composeRule.onAllNodes(hasScrollToKeyAction()).onFirst().performScrollToKey("home_day_memory")
        composeRule.onNodeWithText("Sebulan lalu kamu memutar ini").performClick()
        assertEquals(memory, opened)
        composeRule.onNodeWithContentDescription("Tutup kenangan").performClick()
        assertEquals(1, hides)
    }

    @Test
    fun heroPlay_continuesTheSong_insteadOfReloadingTheQueue() {
        val track = song("a")
        var current by mutableStateOf<Track?>(track)
        var resumes = 0
        var reloads = 0
        composeRule.setContent {
            MupaTheme {
                HomeScreen(
                    uiState = HomeUiState(
                        activeSource = AudioSourceType.STREAMING,
                        isLoading = false,
                        mixHero = Playlist("hero", "Mix Mupa", tracks = listOf(track)),
                    ),
                    stripArtistName = false,
                    contentPadding = PaddingValues(),
                    onPlayTrack = { _, _ -> reloads++ },
                    onReshuffleMix = {},
                    onRetry = {},
                    continueTrack = current,
                    continueQueue = listOfNotNull(current),
                    onResume = { resumes++ },
                )
            }
        }
        composeRule.onNodeWithText("Putar").performClick()
        assertEquals(1 to 0, resumes to reloads)

        current = null
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Putar").performClick()
        assertEquals(1 to 1, resumes to reloads)
    }

    @Test
    fun resume_neverPausesOrRestartsASongThatIsStillLoading() {
        val calls = mutableListOf<String>()
        fun player(wanted: Boolean, state: Int) = java.lang.reflect.Proxy.newProxyInstance(
            Player::class.java.classLoader,
            arrayOf(Player::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "getPlayWhenReady" -> wanted
                "getPlaybackState" -> state
                "getMediaItemCount" -> 3
                "getCurrentMediaItemIndex" -> 1
                else -> null.also { calls += method.name }
            }
        } as Player

        fun resume(wanted: Boolean, state: Int, isRetryPending: Boolean = false): Pair<Boolean, List<String>> {
            calls.clear()
            return player(wanted, state).continueWantedPlayback(isRetryPending) to calls.toList()
        }
        assertEquals(false to emptyList<String>(), resume(wanted = false, state = Player.STATE_READY))
        assertEquals(true to listOf("play"), resume(wanted = true, state = Player.STATE_BUFFERING))
        assertEquals(true to listOf("prepare", "play"), resume(wanted = true, state = Player.STATE_IDLE))
        assertEquals(true to listOf("play"), resume(wanted = true, state = Player.STATE_IDLE, isRetryPending = true))
        assertEquals(true to listOf("seekToDefaultPosition", "play"), resume(wanted = true, state = Player.STATE_ENDED))
    }

    @Test
    fun journal_opensOnTheAskedDay() {
        composeRule.mainClock.autoAdvance = false
        val date = LocalDate.now().minusMonths(1)
        val played = mutableListOf<String>()
        composeRule.setContent {
            MupaTheme {
                MusicJournalDialog(
                    stats = ListeningStatsSnapshot(totalPlays = 2, days = listOf(day(date, "x", "y"))),
                    onPlay = { played += it.map(Track::id) },
                    onDismiss = {},
                    openAt = date,
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Putar hari ini lagi").performClick()
        assertEquals(listOf("x", "y"), played)
    }

    @Test
    fun playingFromPhone_isExplained_andCanBeCancelled() {
        var declines = 0
        composeRule.setContent {
            MupaTheme {
                MupaStreamIssueRow(
                    MupaPlayerUiState(streamIssue = MupaStreamIssue.PLAYING_FROM_PHONE),
                    onRetry = {},
                    maxLines = 2,
                    onDeclineBackup = { declines++ },
                )
            }
        }
        composeRule.onNodeWithText("Internet putus. Memutar lagu dari HP").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()
        assertEquals(1, declines)
        assertFalse(MupaPlayerUiState(streamIssue = MupaStreamIssue.PLAYING_FROM_PHONE).showsBuffering)
    }

    @Test
    fun screenStaysOn_onlyWhileReadingLyrics() {
        var isReading by mutableStateOf(true)
        lateinit var view: android.view.View
        composeRule.setContent {
            view = androidx.compose.ui.platform.LocalView.current
            KeepScreenOnForLyrics(isReading)
        }
        composeRule.waitForIdle()
        assertTrue(view.keepScreenOn)
        isReading = false
        composeRule.waitForIdle()
        assertFalse(view.keepScreenOn)
    }

    @Test
    fun appIconMenu_hasFourShortcuts_andEachOpensOnce() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        MupaShortcuts.publish(context)
        val shortcuts = ShortcutManagerCompat.getDynamicShortcuts(context).sortedBy { it.rank }
        assertEquals(listOf("Lanjut putar", "Cari", "Mix hari ini", "Unduhan"), shortcuts.map { it.shortLabel.toString() })
        val intent = Intent(shortcuts[2].intent)
        assertEquals(MupaShortcut.MIX, MupaShortcuts.consume(intent))
        assertNull(MupaShortcuts.consume(intent))
    }
}
