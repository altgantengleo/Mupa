package com.xeno.mupa.ui.player

import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.xeno.mupa.core.designsystem.theme.MupaMotion

/**
 * Pemutar Apple Music Animated Artwork berbasis Media3 ExoPlayer + TextureView (v5.1.0):
 * - 100% muted & audio track dinonaktifkan (`C.TRACK_TYPE_AUDIO` disabled) agar tidak pernah mengambil AudioFocus.
 * - Menggunakan `TextureView` (bukan SurfaceView) sehingga sudut membulat Aura, animasi morph,
 *   dan mask gradasi Full Bleed (`BlendMode.DstOut`) bekerja mulus tanpa lubang hitam.
 * - Crossfade mulus di atas cover statis setelah frame pertama dirender (`onRenderedFirstFrame`),
 *   dan langsung berhenti/release saat tidak terlihat, dijeda, background, atau Thermal Saver aktif.
 */
@OptIn(UnstableApi::class)
@Composable
fun MupaAnimatedArtworkOverlay(
    hlsUrl: String?,
    shouldPlay: Boolean,
    modifier: Modifier = Modifier,
) {
    if (hlsUrl.isNullOrBlank()) return
    val context = LocalContext.current
    var firstFrameReady by remember(hlsUrl) { mutableStateOf(false) }

    val exoPlayer = remember(context) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_200, 3_200, 500, 900)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    // v5.2.1: Batasi 480x480 & <= 850 kbps (tajam di kartu sampul, 5x lebih hemat bandwidth & RAM!)
                    .setMaxVideoSize(480, 480)
                    .setMaxVideoBitrate(850_000)
                    .build()
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameReady = true
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                firstFrameReady = false
                exoPlayer.stop()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(hlsUrl, exoPlayer) {
        firstFrameReady = false
        exoPlayer.setMediaItem(MediaItem.fromUri(hlsUrl))
        exoPlayer.prepare()
    }

    LaunchedEffect(shouldPlay, exoPlayer) {
        exoPlayer.playWhenReady = shouldPlay
    }

    val revealAlpha by animateFloatAsState(
        targetValue = if (firstFrameReady && shouldPlay) 1f else 0f,
        animationSpec = MupaMotion.standardTween(380),
        label = "animArtworkAlpha",
    )

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).also { tv ->
                tv.tag = exoPlayer
                exoPlayer.setVideoTextureView(tv)
            }
        },
        update = { tv ->
            if (tv.tag !== exoPlayer) {
                tv.tag = exoPlayer
                exoPlayer.setVideoTextureView(tv)
            }
        },
        modifier = modifier.graphicsLayer { alpha = revealAlpha },
    )
}
