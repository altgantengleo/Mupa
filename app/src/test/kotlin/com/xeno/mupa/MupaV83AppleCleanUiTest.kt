package com.xeno.mupa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaAppleActionButton
import com.xeno.mupa.core.designsystem.component.MupaAppleLargeTitle
import com.xeno.mupa.core.designsystem.component.MupaAppleSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaAppleTonalPill
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaVerticalHairline
import com.xeno.mupa.core.designsystem.theme.MupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaTheme
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.MupaAppLanguage
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import com.xeno.mupa.streaming.innertube.InnerTubeParser
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryUiState
import com.xeno.mupa.ui.screens.localizeArtistMetricText
import com.xeno.mupa.ui.screens.settings.SpatialStageVisual
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MupaV83AppleCleanUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pureAppleMusicLibraryShowsVerticalCategoriesAndNavigatesToSubPage() {
        var filterState by mutableStateOf(LibraryFilterChip.ALL)
        val demoTrack = Track(
            id = "v83_t1",
            title = "Espresso",
            artistName = "Sabrina Carpenter",
            albumTitle = "Short n' Sweet",
            durationMs = 175_000L,
            sourceType = AudioSourceType.STREAMING,
        )

        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance()) {
                LibraryScreen(
                    uiState = LibraryUiState(
                        activeSource = AudioSourceType.STREAMING,
                        activeFilter = filterState,
                        streamingFavorites = listOf(demoTrack),
                        recentlyPlayedTracks = listOf(demoTrack),
                        isLoading = false,
                    ),
                    stripArtistName = false,
                    currentPlayingTrackId = null,
                    contentPadding = PaddingValues(0.dp),
                    onSwitchSource = {},
                    onOpenCategory = {},
                    onCloseCategory = {},
                    onSelectSort = {},
                    onSetFavoritesOnly = {},
                    onImportLocalFiles = {},
                    onImportLocalFolder = {},
                    onRescanFolders = {},
                    onRemoveLocalTrack = {},
                    onToggleFavoriteTrack = {},
                    onCreatePlaylist = {},
                    onPlayTrack = { _, _ -> },
                    onRetry = {},
                    onSelectFilterChip = { filterState = it },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Pustaka").assertIsDisplayed()
        composeRule.onNodeWithText("Playlist").assertIsDisplayed()
        composeRule.onNodeWithText("Favorit").assertIsDisplayed()
        composeRule.onNodeWithText("Unduhan").assertIsDisplayed()
        composeRule.onNodeWithText("Artis").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Album").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Lagu").performScrollTo().assertIsDisplayed()

        // Tap horizontal hybrid chip Unduhan -> Semua round-trip (regression guard anti-freeze)
        composeRule.onNodeWithText("Unduhan").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(LibraryFilterChip.DOWNLOADS, filterState)

        composeRule.onAllNodesWithText("Semua").onFirst().performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(LibraryFilterChip.ALL, filterState)

        // Tap horizontal hybrid chip Playlist -> switches directly to PLAYLISTS tab
        composeRule.onAllNodesWithText("Playlist").onFirst().performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(LibraryFilterChip.PLAYLISTS, filterState)
        composeRule.onAllNodesWithText("Pustaka").onFirst().assertIsDisplayed()
    }

    @Test
    fun innerTubeParserExtractsMonthlyListenersSubscribersBioAndBanner() {
        val sampleJson = """
            {
              "header": {
                "musicImmersiveHeaderRenderer": {
                  "title": { "runs": [ { "text": "Tulus" } ] },
                  "monthlyListenerCount": { "runs": [ { "text": "14,2 jt pendengar bulanan" } ] },
                  "description": { "runs": [ { "text": "Penyanyi dan penulis lagu Indonesia." } ] },
                  "subscriptionButton": {
                    "subscribeButtonRenderer": {
                      "longSubscriberCountText": { "runs": [ { "text": "3,9 jt subscriber" } ] }
                    }
                  },
                  "thumbnail": {
                    "musicThumbnailRenderer": {
                      "thumbnail": {
                        "thumbnails": [
                          { "url": "https://lh3.googleusercontent.com/demo=w544-h544-l90-rj" }
                        ]
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val parsed = InnerTubeParser.parseArtistBrowseOverview(sampleJson)
        assertEquals("14,2 jt pendengar bulanan", parsed?.monthlyListenersText)
        assertEquals("3,9 jt subscriber", parsed?.subscriberCountText)
        assertEquals("Penyanyi dan penulis lagu Indonesia.", parsed?.biography)
        assertEquals("https://lh3.googleusercontent.com/demo=w1200-h675-p-l90-rj", parsed?.bannerUrl)
    }

    @Test
    fun innerTubeParserExtractsFallbackMetricsFromSubtitleAndStrapline() {
        val sampleJson = """
            {
              "header": {
                "musicVisualHeaderRenderer": {
                  "title": { "runs": [ { "text": "Nadin Amizah" } ] },
                  "subtitle": { "runs": [ { "text": "Artist" }, { "text": " • " }, { "text": "1.2M monthly listeners" } ] },
                  "straplineTextOne": { "runs": [ { "text": "43.9K subscribers" } ] }
                }
              }
            }
        """.trimIndent()
        val parsed = InnerTubeParser.parseArtistBrowseOverview(sampleJson)
        assertEquals("1.2M monthly listeners", parsed?.monthlyListenersText)
        assertEquals("43.9K subscribers", parsed?.subscriberCountText)

        val compoundSubtitleJson = """
            {
              "header": {
                "musicImmersiveHeaderRenderer": {
                  "title": { "runs": [ { "text": "Hindia" } ] },
                  "subtitle": { "runs": [ { "text": "3.4M monthly listeners · 820K subscribers" } ] }
                }
              }
            }
        """.trimIndent()
        val parsedCompound = InnerTubeParser.parseArtistBrowseOverview(compoundSubtitleJson)
        assertEquals("3.4M monthly listeners", parsedCompound?.monthlyListenersText)
        assertEquals("820K subscribers", parsedCompound?.subscriberCountText)
    }

    @Test
    fun localizeArtistMetricTextFormatsRawEnglishAndPreservesLocalizedAcrossLanguages() {
        // Raw English subscribers -> ID / EN / ZH
        assertEquals("43,9 rb subscriber", localizeArtistMetricText("43.9K subscribers", MupaAppLanguage.ID))
        assertEquals("43.9K subscribers", localizeArtistMetricText("43.9K subscribers", MupaAppLanguage.EN))
        assertEquals("4.39万 订阅者", localizeArtistMetricText("43.9K subscribers", MupaAppLanguage.ZH_CN))

        // Raw English monthly listeners -> ID / EN / ZH
        assertEquals("14,2 jt pendengar bulanan", localizeArtistMetricText("14.2M monthly listeners", MupaAppLanguage.ID))
        assertEquals("14.2M monthly listeners", localizeArtistMetricText("14.2M monthly listeners", MupaAppLanguage.EN))
        assertEquals("1420万 月听众", localizeArtistMetricText("14.2M monthly listeners", MupaAppLanguage.ZH_CN))

        // Already-localized Indonesian string preserved safely in ID & converted cleanly to EN
        assertEquals("14,2 jt pendengar bulanan", localizeArtistMetricText("14,2 jt pendengar bulanan", MupaAppLanguage.ID))
        assertEquals("14.2M monthly listeners", localizeArtistMetricText("14,2 jt pendengar bulanan", MupaAppLanguage.EN))

        // Small integer count without unit suffix & unknown strings remain intact
        assertEquals("850 subscriber", localizeArtistMetricText("850 subscribers", MupaAppLanguage.ID))
        assertEquals("Official Artist", localizeArtistMetricText("Official Artist", MupaAppLanguage.ID))
    }

    @Test
    fun appleCleanPrimitivesAndDummyHeadHrtfVisualRenderCleanlyAcrossModes() {
        var spatialConfig by mutableStateOf(
            MupaSpatialConfig(
                enabled = true,
                mode = MupaSpatialMode.HRTF,
                speakerAngleDeg = 42f,
                hrtfElevationDeg = 22f,
            ),
        )
        var selectedChip by mutableStateOf(false)
        var actionClicks = 0

        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance()) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    MupaAppleLargeTitle(text = "Audio Lab")
                    MupaAppleSectionHeader(title = "HRTF 3D Studio", showChevron = true)
                    MupaHairlineDivider()
                    Row {
                        MupaAppleTonalPill(
                            label = "HRTF 3D",
                            selected = selectedChip,
                            onClick = { selectedChip = !selectedChip },
                        )
                        MupaVerticalHairline()
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MupaAppleActionButton(
                            text = "Putar",
                            icon = Icons.Rounded.PlayArrow,
                            filledPrimary = true,
                            onClick = { actionClicks++ },
                            modifier = Modifier.weight(1f),
                        )
                        MupaAppleActionButton(
                            text = "Acak",
                            icon = Icons.Rounded.Shuffle,
                            filledPrimary = false,
                            onClick = { actionClicks++ },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SpatialStageVisual(
                        config = spatialConfig,
                        onSpeakerAngleChange = { deg ->
                            spatialConfig = spatialConfig.copy(speakerAngleDeg = deg)
                        },
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Audio Lab").assertIsDisplayed()
        composeRule.onNodeWithText("HRTF 3D Studio").assertIsDisplayed()
        composeRule.onNodeWithText("Putar").performClick()
        composeRule.onNodeWithText("Acak").performClick()
        assertEquals(2, actionClicks)

        // Verify zero crashes across all Spatial/HRTF modes and negative elevation
        spatialConfig = spatialConfig.copy(mode = MupaSpatialMode.HRTF, hrtfElevationDeg = -25f, speakerAngleDeg = 70f)
        composeRule.waitForIdle()
        spatialConfig = spatialConfig.copy(mode = MupaSpatialMode.VIRTUAL_SPEAKERS)
        composeRule.waitForIdle()
        spatialConfig = spatialConfig.copy(mode = MupaSpatialMode.CROSSFEED)
        composeRule.waitForIdle()
        spatialConfig = spatialConfig.copy(mode = MupaSpatialMode.MONO)
        composeRule.waitForIdle()
        spatialConfig = spatialConfig.copy(enabled = false)
        composeRule.waitForIdle()
    }

    @Test
    fun rapidLibraryChipCyclingAcrossAllTabsPreservesHeaderWithoutTeardown() {
        var filterState by mutableStateOf(LibraryFilterChip.ALL)
        val tracks = (1..8).map { idx ->
            Track(
                id = "chip_t_$idx",
                title = "Track $idx",
                artistName = "Artist $idx",
                albumTitle = "Album $idx",
                durationMs = 180_000L,
                sourceType = AudioSourceType.STREAMING,
                isFavorite = idx % 2 == 0,
            )
        }

        composeRule.setContent {
            MupaTheme(appearance = MupaAppearance()) {
                LibraryScreen(
                    uiState = LibraryUiState(
                        activeSource = AudioSourceType.STREAMING,
                        activeFilter = filterState,
                        tracks = tracks,
                        offlineTracks = tracks.take(3),
                        offlineTrackIds = tracks.take(3).mapTo(HashSet()) { it.id },
                        streamingFavorites = tracks.filter { it.isFavorite },
                        recentlyPlayedTracks = tracks.take(4),
                        isLoading = false,
                    ),
                    stripArtistName = false,
                    currentPlayingTrackId = tracks.first().id,
                    contentPadding = PaddingValues(0.dp),
                    onSwitchSource = {},
                    onOpenCategory = {},
                    onCloseCategory = {},
                    onSelectSort = {},
                    onSetFavoritesOnly = {},
                    onImportLocalFiles = {},
                    onImportLocalFolder = {},
                    onRescanFolders = {},
                    onRemoveLocalTrack = {},
                    onToggleFavoriteTrack = {},
                    onCreatePlaylist = {},
                    onPlayTrack = { _, _ -> },
                    onRetry = {},
                    onSelectFilterChip = { filterState = it },
                )
            }
        }

        composeRule.waitForIdle()
        val sequence = listOf(
            LibraryFilterChip.DOWNLOADS,
            LibraryFilterChip.PLAYLISTS,
            LibraryFilterChip.ARTISTS,
            LibraryFilterChip.ALBUMS,
            LibraryFilterChip.SONGS,
            LibraryFilterChip.ALL,
            LibraryFilterChip.DOWNLOADS,
            LibraryFilterChip.ALL,
        )
        for (chip in sequence) {
            filterState = chip
            composeRule.mainClock.advanceTimeBy(48L) // Mid-spring frame check: header & chips stay mounted!
            composeRule.onAllNodesWithText("Pustaka").onFirst().assertIsDisplayed()
            composeRule.waitForIdle()
            assertEquals(chip, filterState)
        }
    }
}
