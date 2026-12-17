package com.xeno.mupa.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.eq.EqPreset

/**
 * Menu Titik Tiga (⋮) Full Player yang dirender di atas morphing cover (v6.3.0 modular).
 */
@Composable
internal fun BoxScope.MupaPlayerMoreMenuOverlay(
    visible: Boolean,
    isLandscapeLayout: Boolean,
    track: Track,
    playerState: MupaPlayerUiState,
    activeFullPlayerStyle: FullPlayerStyle,
    showInlineLyrics: Boolean,
    showSongDnaSheet: Boolean,
    onDismiss: () -> Unit,
    onOpenStyleSelector: () -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onToggleDownloadCurrent: () -> Unit,
    onOpenLyricsSourcesSheet: () -> Unit,
    onOpenSongDnaSheet: () -> Unit,
    onOpenCinema: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = MupaMotion.standardTween(150)),
        exit = fadeOut(animationSpec = MupaMotion.standardTween(120)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            initialScale = 0.86f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = MupaMotion.emphasizedTween(210),
        ) + fadeIn(animationSpec = MupaMotion.standardTween(150)),
        exit = scaleOut(
            targetScale = 0.90f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = MupaMotion.standardTween(130),
        ) + fadeOut(animationSpec = MupaMotion.standardTween(110)),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(top = if (isLandscapeLayout) 46.dp else 56.dp, end = 16.dp),
    ) {
        val menuShape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .widthIn(min = 204.dp, max = 234.dp)
                .mupaThemeCardSurface(shape = menuShape)
                .background(Color(0xFF0E111A).copy(alpha = 0.78f))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            FullPlayerMenuActionRow(
                icon = Icons.Rounded.Layers,
                title = "Gaya",
                badgeText = activeFullPlayerStyle.displayName,
                active = activeFullPlayerStyle != FullPlayerStyle.MUPA_AURA,
                onClick = {
                    onDismiss()
                    onOpenStyleSelector()
                },
            )

            val sleepBadge = when {
                playerState.sleepTimerEndOfTrack -> "Akhir Lagu"
                playerState.sleepTimerRemainingSeconds != null -> {
                    val rem = playerState.sleepTimerRemainingSeconds
                    val base = if (rem >= 60) "${(rem + 59) / 60}m" else "0:${rem.toString().padStart(2, '0')}"
                    if (playerState.sleepTimerPaused) "$base · Jeda" else base
                }
                playerState.sleepTimerMinutes != null -> "${playerState.sleepTimerMinutes}m"
                else -> "Mati"
            }
            FullPlayerMenuActionRow(
                icon = Icons.Rounded.Timer,
                title = "Timer tidur Pro",
                badgeText = sleepBadge,
                active = playerState.sleepTimerMinutes != null || playerState.sleepTimerEndOfTrack,
                onClick = {
                    onDismiss()
                    onOpenSleepTimerSheet()
                },
            )

            val studioBadge = formatStudioSpeedPitchBadge(
                speed = playerState.playbackSpeed,
                pitch = playerState.playbackPitch,
            )
            FullPlayerMenuActionRow(
                icon = Icons.Rounded.Speed,
                title = "Kecepatan & Nada",
                badgeText = studioBadge ?: "1.0×",
                active = studioBadge != null,
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
            )

            if (track.sourceType == AudioSourceType.STREAMING) {
                val prog = playerState.currentTrackDownloadProgress
                val dlTitle = when {
                    prog != null -> "Unduh ${(prog * 100).toInt().coerceIn(1, 99)}%"
                    playerState.isCurrentTrackDownloaded -> "Hapus Offline"
                    playerState.isCurrentTrackInLocalImports -> "Di Perangkat"
                    else -> "Simpan Offline"
                }
                val dlBadge = when {
                    prog != null -> null
                    playerState.isCurrentTrackDownloaded -> "Aktif"
                    playerState.isCurrentTrackInLocalImports -> "Lokal"
                    else -> null
                }
                FullPlayerMenuActionRow(
                    icon = if (playerState.isCurrentTrackDownloaded || playerState.isCurrentTrackInLocalImports) {
                        Icons.Rounded.DownloadDone
                    } else {
                        Icons.Rounded.DownloadForOffline
                    },
                    title = dlTitle,
                    badgeText = dlBadge,
                    active = playerState.isCurrentTrackDownloaded || playerState.isCurrentTrackInLocalImports,
                    onClick = {
                        onDismiss()
                        if (prog == null) onToggleDownloadCurrent()
                    },
                )
            }

            if (showInlineLyrics) {
                FullPlayerMenuActionRow(
                    icon = Icons.Rounded.Lyrics,
                    title = "Sumber Lirik",
                    badgeText = if (playerState.lyricsOffsetMs != 0L) "${playerState.lyricsOffsetMs}ms" else null,
                    active = playerState.lyricsOffsetMs != 0L,
                    onClick = {
                        onDismiss()
                        onOpenLyricsSourcesSheet()
                    },
                )
            }

            FullPlayerMenuActionRow(
                icon = Icons.Rounded.GraphicEq,
                title = "Equalizer",
                badgeText = playerState.eqPreset.takeIf { it != EqPreset.FLAT }?.label,
                active = playerState.eqPreset != EqPreset.FLAT,
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
            )

            FullPlayerMenuActionRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "DNA Lagu",
                badgeText = null,
                active = showSongDnaSheet,
                onClick = {
                    onDismiss()
                    onOpenSongDnaSheet()
                },
            )

            FullPlayerMenuActionRow(
                icon = Icons.Rounded.Movie,
                title = "Cinema",
                badgeText = null,
                active = playerState.isCinemaMode,
                onClick = {
                    onDismiss()
                    onOpenCinema()
                },
            )
        }
    }
}
