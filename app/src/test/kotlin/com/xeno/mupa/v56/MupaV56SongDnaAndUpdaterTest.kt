package com.xeno.mupa.v56

import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.data.stats.TasteProfileSnapshot
import com.xeno.mupa.data.update.GitHubReleaseInfo
import com.xeno.mupa.data.update.MupaGitHubUpdater
import com.xeno.mupa.data.update.MupaUpdateChannel
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.TrackAudioFeatures
import com.xeno.mupa.ui.player.MupaSongDnaCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV56SongDnaAndUpdaterTest {

    @Test
    fun `Song DNA computes live BPM vibe taste match and studio telemetry`() {
        val track = Track(
            id = "yt_demo_1",
            title = "Night Drive",
            artistName = "YOASOBI",
            durationMs = 210_000L,
            sourceType = AudioSourceType.STREAMING,
        )
        val stats = ListeningStatsSnapshot(
            tasteProfile = TasteProfileSnapshot(
                recencyTopArtistNames = listOf("YOASOBI", "RADWIMPS"),
            ),
        )
        val dna = MupaSongDnaCalculator.compute(
            track = track,
            stats = stats,
            isDownloadedOffline = false,
            featuresOverride = TrackAudioFeatures(bpm = 130f, loudnessDb = -8.0f, energy = 0.82f),
            audioStatsOverride = MupaMediaSessionBridge.StreamAudioStats(
                mediaId = track.id,
                mimeType = "audio/opus",
                bitrateBps = 256_000,
                sampleRateHz = 48_000,
            ),
            replayGainLabelOverride = "-4.2 dB · Album",
            transportLabelOverride = "Cronet HTTP/3 QUIC",
        )

        assertEquals(130, dna.bpm)
        assertFalse(dna.isBpmEstimated)
        assertEquals(82, dna.energyPercent)
        assertEquals("High Energy", dna.vibeLabel)
        assertTrue("Expected boosted taste match >= 80, got ${dna.tasteMatchPercent}", dna.tasteMatchPercent >= 80)
        assertEquals("Opus", dna.codecLabel)
        assertEquals("256 kbps", dna.bitrateLabel)
        assertEquals("48.0 kHz", dna.sampleRateLabel)
        assertEquals("-4.2 dB · Album", dna.replayGainLabel)
        assertEquals("Cronet HTTP/3 QUIC", dna.transportLabel)
    }

    @Test
    fun `GitHub updater prefers newer GitHub release v3_2_0 over stale update_json v2_6_0`() {
        val staleManifest = MupaGitHubUpdater.ManifestFetchOutcome.Ready(
            GitHubReleaseInfo(
                tagName = "v2.6.0",
                title = "Mupa v2.6.0",
                body = "",
                htmlUrl = MupaGitHubUpdater.RELEASES_WEB_URL,
                publishedAt = "",
                apkDownloadUrl = "https://example.com/v2.6.0.apk",
                apkFileName = "Mupa-arm64-v2.6.0.apk",
                apkSizeBytes = 3_900_000L,
                isPrerelease = false,
            ),
        )
        val newerGitHub = GitHubReleaseInfo(
            tagName = "v3.2.0",
            title = "Mupa v3.2.0",
            body = "",
            htmlUrl = "https://github.com/altgantengleo/Mupa/releases/tag/v3.2.0",
            publishedAt = "",
            apkDownloadUrl = "https://example.com/v3.2.0.apk",
            apkFileName = "Mupa-arm64-v3.2.0.apk",
            apkSizeBytes = 4_016_463L,
            isPrerelease = false,
        )

        val picked = MupaGitHubUpdater.pickBestCandidate(
            manifest = staleManifest,
            github = newerGitHub,
            channel = MupaUpdateChannel.RELEASE,
        )
        assertEquals("v3.2.0", picked?.tagName)

        // Ensure late-update disable flag in update.json is still honored
        val disabledPicked = MupaGitHubUpdater.pickBestCandidate(
            manifest = MupaGitHubUpdater.ManifestFetchOutcome.Disabled,
            github = newerGitHub,
            channel = MupaUpdateChannel.RELEASE,
        )
        assertNull(disabledPicked)
    }
}
