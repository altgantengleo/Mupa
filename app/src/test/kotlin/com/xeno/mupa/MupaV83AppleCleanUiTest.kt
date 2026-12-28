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
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.fx.MupaSpatialConfig
import com.xeno.mupa.playback.fx.MupaSpatialMode
import com.xeno.mupa.ui.screens.LibraryFilterChip
import com.xeno.mupa.ui.screens.LibraryScreen
import com.xeno.mupa.ui.screens.LibraryUiState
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
        composeRule.onNodeWithText("Artis").assertIsDisplayed()
        composeRule.onNodeWithText("Album").assertIsDisplayed()
        composeRule.onNodeWithText("Lagu").assertIsDisplayed()

        // Tap vertical category Playlist -> navigates to PLAYLISTS sub-page with < Pustaka back pill
        composeRule.onNodeWithText("Playlist").performClick()
        composeRule.waitForIdle()
        assertEquals(LibraryFilterChip.PLAYLISTS, filterState)
        composeRule.onAllNodesWithText("Pustaka").onFirst().assertIsDisplayed()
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
}
