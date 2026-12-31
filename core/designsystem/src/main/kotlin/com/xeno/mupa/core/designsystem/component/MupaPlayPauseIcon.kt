package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt

/** Sekitar 0,2 detik tanpa pantulan yang terlihat; ditekan lagi di tengah jalan, gerakannya berbalik dari posisi terakhir. */
private val SwapSpring: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 520f, visibilityThreshold = 0.002f)

/** 0 = putar, 1 = jeda. Simpan di luar ikon bila ikonnya bisa hilang sebentar, misalnya diganti lingkaran memuat. */
@Composable
fun rememberPlayPauseSwap(showsPause: Boolean): State<Float> =
    animateFloatAsState(if (showsPause) 1f else 0f, SwapSpring, label = "playPauseSwap")

/**
 * Ikon lama mengecil dan mengabur, ikon baru muncul menggantikannya. Hanya digambar ulang, tidak menyusun ulang layar.
 * Di bawah Android 12 tidak ada kabur, hanya ukuran dan kepekatan. [isWaiting] membuat ikon berdenyut pelan.
 */
@Composable
fun MupaPlayPauseIcon(
    swap: State<Float>,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    isWaiting: Boolean = false,
) {
    val pulse = if (isWaiting) {
        rememberInfiniteTransition(label = "playPauseWaiting").animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 700), RepeatMode.Reverse),
            label = "playPausePulse",
        )
    } else {
        null
    }
    Box(
        if (contentDescription == null) {
            modifier
        } else {
            modifier.semantics {
                this.contentDescription = contentDescription
                role = Role.Image
            }
        },
    ) {
        Glyph(PlayShape, tint, pulse, Modifier.matchParentSize()) { 1f - swap.value }
        Glyph(PauseShape, tint, pulse, Modifier.matchParentSize()) { swap.value }
    }
}

/** [shown] 0 = hilang, 1 = tampil penuh. */
@Composable
private fun Glyph(shape: Path, tint: Color, pulse: State<Float>?, modifier: Modifier, shown: () -> Float) {
    val blurs = remember { arrayOfNulls<BlurEffect>(BLUR_STEPS + 1) }
    Spacer(
        modifier
            .graphicsLayer {
                val amount = shown()
                val visible = ((amount - 0.25f) / 0.75f).coerceIn(0f, 1f)
                val size = (HIDDEN_SCALE + (1f - HIDDEN_SCALE) * amount).coerceAtLeast(0f)
                scaleX = size
                scaleY = size
                alpha = visible * (pulse?.value ?: 1f)
                // Bertingkat supaya efek yang sama dipakai ulang, bukan dibuat baru tiap frame.
                val step = ((1f - visible) * BLUR_STEPS).roundToInt()
                renderEffect = if (step == 0 || visible == 0f) {
                    null
                } else {
                    blurs[step] ?: (this.size.minDimension / VIEWPORT * MAX_BLUR * step / BLUR_STEPS)
                        .let { BlurEffect(it, it, TileMode.Decal) }
                        .also { blurs[step] = it }
                }
            }
            .drawWithCache {
                val unit = size.minDimension / VIEWPORT
                onDrawBehind { scale(unit, pivot = Offset.Zero) { drawPath(shape, tint) } }
            },
    )
}

private const val VIEWPORT = 24f
private const val HIDDEN_SCALE = 0.45f
private const val MAX_BLUR = 2.4f
private const val BLUR_STEPS = 8

private val PlayShape = Path().apply {
    moveTo(7.2f, 6.7f)
    quadraticTo(7.2f, 4.2f, 9.35f, 5.47f)
    lineTo(18.41f, 10.66f)
    quadraticTo(20.6f, 12f, 18.41f, 13.34f)
    lineTo(9.35f, 18.53f)
    quadraticTo(7.2f, 19.8f, 7.2f, 17.3f)
    close()
}

private val PauseShape = Path().apply {
    val corner = CornerRadius(1.6f)
    addRoundRect(RoundRect(Rect(5.6f, 4.6f, 10.2f, 19.4f), corner))
    addRoundRect(RoundRect(Rect(13.8f, 4.6f, 18.4f, 19.4f), corner))
}
