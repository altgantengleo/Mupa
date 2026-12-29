package com.xeno.mupa.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.playback.eq.EqPreset

/**
 * Menu Titik Tiga (⋮) Full Player Soft Glass Apple-Clean (v8.3.0).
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
    val isOled = LocalMupaAppearance.current.isOledMode

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(animationSpec = MupaMotion.effectsFastSpring()),
        exit = fadeOut(animationSpec = MupaMotion.effectsFastSpring()),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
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
            initialScale = 0.88f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = MupaMotion.spatialFastSpring(),
        ) + fadeIn(animationSpec = MupaMotion.effectsFastSpring()),
        exit = scaleOut(
            targetScale = 0.90f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = MupaMotion.effectsFastSpring(),
        ) + fadeOut(animationSpec = MupaMotion.effectsFastSpring()),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(top = if (isLandscapeLayout) 46.dp else 56.dp, end = 16.dp),
    ) {
        val menuShape = RoundedCornerShape(22.dp)
        val glassFill = if (isOled) {
            Color(0xFF0C0E14).copy(alpha = 0.95f)
        } else {
            Color(0xFF141824).copy(alpha = 0.92f)
        }
        val topHighlightAlpha = if (isOled) 0.10f else 0.13f
        val dividerColor = Color.White.copy(alpha = 0.08f)

        Column(
            modifier = Modifier
                .widthIn(min = 216.dp, max = 250.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = menuShape,
                    ambientColor = Color.Black.copy(alpha = 0.42f),
                    spotColor = Color.Black.copy(alpha = 0.56f),
                )
                .clip(menuShape)
                .background(glassFill)
                .drawWithContent {
                    drawContent()
                    // Ultra-subtle 0.5dp top specular highlight (no boxy full outline)
                    val cornerPx = 22.dp.toPx()
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = topHighlightAlpha),
                            0.26f to Color.White.copy(alpha = 0.03f),
                            0.52f to Color.Transparent,
                            1.0f to Color.Transparent,
                        ),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = 0.5.dp.toPx()),
                    )
                }
                .padding(7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.Layers,
                title = mupaTr(id = "Gaya", en = "Style", zh = "样式"),
                badgeText = activeFullPlayerStyle.displayName,
                active = activeFullPlayerStyle != FullPlayerStyle.MUPA_AURA,
                onClick = {
                    onDismiss()
                    onOpenStyleSelector()
                },
            )

            val sleepBadge = when {
                playerState.sleepTimerEndOfTrack -> mupaTr(id = "Akhir Lagu", en = "End of Track", zh = "本曲结束")
                playerState.sleepTimerRemainingSeconds != null -> {
                    val rem = playerState.sleepTimerRemainingSeconds
                    val base = if (rem >= 60) "${(rem + 59) / 60}m" else "0:${rem.toString().padStart(2, '0')}"
                    if (playerState.sleepTimerPaused) {
                        mupaTr(id = "$base · Jeda", en = "$base · Paused", zh = "$base · 已暂停")
                    } else {
                        base
                    }
                }
                playerState.sleepTimerMinutes != null -> "${playerState.sleepTimerMinutes}m"
                else -> mupaTr(id = "Mati", en = "Off", zh = "关闭")
            }
            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.Timer,
                title = mupaTr(id = "Timer tidur Pro", en = "Sleep timer Pro", zh = "睡眠定时 Pro"),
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
            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.Speed,
                title = mupaTr(id = "Kecepatan & Nada", en = "Speed & Pitch", zh = "倍速与音调"),
                badgeText = studioBadge ?: "1.0×",
                active = studioBadge != null,
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
            )

            MupaHairlineDivider(
                startIndent = 38.dp,
                endIndent = 8.dp,
                color = dividerColor,
                modifier = Modifier.padding(vertical = 2.dp),
            )

            if (track.sourceType == AudioSourceType.STREAMING) {
                val prog = playerState.currentTrackDownloadProgress
                val dlTitle = when {
                    prog != null -> {
                        val pct = (prog * 100).toInt().coerceIn(1, 99)
                        mupaTr(id = "Unduh $pct%", en = "Downloading $pct%", zh = "下载中 $pct%")
                    }
                    playerState.isCurrentTrackDownloaded -> mupaTr(id = "Hapus Offline", en = "Remove Offline", zh = "移除离线")
                    playerState.isCurrentTrackInLocalImports -> mupaTr(id = "Di Perangkat", en = "On Device", zh = "已在本地")
                    else -> mupaTr(id = "Simpan Offline", en = "Save Offline", zh = "离线缓存")
                }
                val dlBadge = when {
                    prog != null -> null
                    playerState.isCurrentTrackDownloaded -> mupaTr(id = "Aktif", en = "Saved", zh = "已保存")
                    playerState.isCurrentTrackInLocalImports -> mupaTr(id = "Lokal", en = "Local", zh = "本地")
                    else -> null
                }
                SoftGlassPlayerMenuRow(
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
                SoftGlassPlayerMenuRow(
                    icon = Icons.Rounded.Lyrics,
                    title = mupaTr(id = "Sumber Lirik", en = "Lyrics Sources", zh = "歌词来源"),
                    badgeText = if (playerState.lyricsOffsetMs != 0L) "${playerState.lyricsOffsetMs}ms" else null,
                    active = playerState.lyricsOffsetMs != 0L,
                    onClick = {
                        onDismiss()
                        onOpenLyricsSourcesSheet()
                    },
                )
            }

            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.GraphicEq,
                title = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
                badgeText = playerState.eqPreset.takeIf { it != EqPreset.FLAT }?.let {
                    if (it == EqPreset.CUSTOM) mupaTr(id = it.label, en = "Custom", zh = "自定义") else it.label
                },
                active = playerState.eqPreset != EqPreset.FLAT,
                onClick = {
                    onDismiss()
                    onOpenEqualizer()
                },
            )

            MupaHairlineDivider(
                startIndent = 38.dp,
                endIndent = 8.dp,
                color = dividerColor,
                modifier = Modifier.padding(vertical = 2.dp),
            )

            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.AutoAwesome,
                title = mupaTr(id = "DNA Lagu", en = "Song DNA", zh = "歌曲 DNA"),
                badgeText = null,
                active = showSongDnaSheet,
                onClick = {
                    onDismiss()
                    onOpenSongDnaSheet()
                },
            )

            SoftGlassPlayerMenuRow(
                icon = Icons.Rounded.Movie,
                title = mupaTr(id = "Cinema", en = "Cinema", zh = "影院"),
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

@Composable
private fun SoftGlassPlayerMenuRow(
    icon: ImageVector,
    title: String,
    badgeText: String?,
    active: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 41.dp)
            .mupaTactilePress(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) Color.White.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (active) accent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.90f),
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = MupaPalette.LogoCream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) accent else MupaPalette.LogoCream.copy(alpha = 0.70f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(if (active) accent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
                    .padding(horizontal = 8.dp, vertical = 2.5.dp),
            )
        }
    }
}
