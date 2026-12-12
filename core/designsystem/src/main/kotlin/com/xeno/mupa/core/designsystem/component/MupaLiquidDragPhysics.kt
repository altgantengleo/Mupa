package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Fisika gel-squish & velocity squash-and-stretch 120 Hz untuk Mupa Optical Liquid Glass v2:
 * - Dioperasikan murni pada fase draw / `graphicsLayer {}` (0 rekomposisi saat drag).
 * - Menghasilkan elastisitas kaca cair saat tombol/pill/tab ditekan atau digeser cepat.
 */
@Stable
class MupaLiquidDragPhysics(
    private val scope: CoroutineScope,
    initialValue: Float = 0f,
    private val valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    private val pressedScale: Float = 1.14f,
) {
    private val valueAnim = Animatable(initialValue.coerceIn(valueRange))
    private val pressAnim = Animatable(0f)
    private val scaleXAnim = Animatable(1f)
    private val scaleYAnim = Animatable(1f)
    private val velocityAnim = Animatable(0f)
    private val velocityTracker = VelocityTracker()

    // Critically-damped silky springs (selaras MupaMotion: 0 overshoot, halus & seimbang di 120 Hz)
    private val valueSpec = spring<Float>(dampingRatio = 1.0f, stiffness = 540f, visibilityThreshold = 0.001f)
    private val pressSpec = spring<Float>(dampingRatio = 1.0f, stiffness = 560f, visibilityThreshold = 0.001f)
    private val scaleXSpec = spring<Float>(dampingRatio = 0.96f, stiffness = 420f, visibilityThreshold = 0.001f)
    private val scaleYSpec = spring<Float>(dampingRatio = 0.98f, stiffness = 440f, visibilityThreshold = 0.001f)
    private val velocitySpec = spring<Float>(dampingRatio = 0.96f, stiffness = 380f, visibilityThreshold = 0.01f)

    val value: Float get() = valueAnim.value
    val targetValue: Float get() = valueAnim.targetValue
    val pressProgress: Float get() = pressAnim.value
    val velocity: Float get() = velocityAnim.value

    /** Skala horizontal dengan efek memanjang halus (gel-stretch) saat digeser cepat. */
    fun squishedScaleX(maxStretch: Float = 0.10f): Float {
        val v = (velocity / 56f).coerceIn(-maxStretch, maxStretch)
        return scaleXAnim.value / (1f - kotlin.math.abs(v) * 0.45f)
    }

    /** Skala vertikal dengan efek menyusut halus (konservasi volume gel) saat digeser cepat. */
    fun squishedScaleY(maxSquish: Float = 0.08f): Float {
        val v = (velocity / 56f).coerceIn(-maxSquish, maxSquish)
        return scaleYAnim.value * (1f - kotlin.math.abs(v) * 0.22f)
    }

    fun onPressStart() {
        velocityTracker.resetTracking()
        scope.launch {
            launch { pressAnim.animateTo(1f, pressSpec) }
            launch { scaleXAnim.animateTo(pressedScale, scaleXSpec) }
            launch { scaleYAnim.animateTo(pressedScale, scaleYSpec) }
        }
    }

    fun onDragTo(newValue: Float, uptimeMillis: Long) {
        val clamped = newValue.coerceIn(valueRange)
        val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
        velocityTracker.addPosition(uptimeMillis, Offset(clamped, 0f))
        val normVel = (velocityTracker.calculateVelocity().x / span).coerceIn(-60f, 60f)
        scope.launch {
            launch { valueAnim.snapTo(clamped) }
            launch { velocityAnim.animateTo(normVel, velocitySpec) }
        }
    }

    fun onRelease(target: Float) {
        val clamped = target.coerceIn(valueRange)
        scope.launch {
            launch { valueAnim.animateTo(clamped, valueSpec) }
            launch { velocityAnim.animateTo(0f, velocitySpec) }
            launch { pressAnim.animateTo(0f, pressSpec) }
            launch { scaleXAnim.animateTo(1f, scaleXSpec) }
            launch { scaleYAnim.animateTo(1f, scaleYSpec) }
        }
    }

    fun animateTo(target: Float, withPulse: Boolean = false) {
        val clamped = target.coerceIn(valueRange)
        scope.launch {
            if (withPulse) {
                launch { pressAnim.animateTo(0.85f, pressSpec) }
                launch { scaleXAnim.animateTo(1f + (pressedScale - 1f) * 0.65f, scaleXSpec) }
                launch { scaleYAnim.animateTo(1f + (pressedScale - 1f) * 0.45f, scaleYSpec) }
            }
            valueAnim.animateTo(clamped, valueSpec)
            if (withPulse) {
                launch { pressAnim.animateTo(0f, pressSpec) }
                launch { scaleXAnim.animateTo(1f, scaleXSpec) }
                launch { scaleYAnim.animateTo(1f, scaleYSpec) }
            }
            if (velocityAnim.value != 0f) {
                launch { velocityAnim.animateTo(0f, velocitySpec) }
            }
        }
    }
}

@Composable
fun rememberMupaLiquidDragPhysics(
    initialValue: Float = 0f,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    pressedScale: Float = 1.14f,
): MupaLiquidDragPhysics {
    val scope = rememberCoroutineScope()
    return remember(scope, valueRange, pressedScale) {
        MupaLiquidDragPhysics(
            scope = scope,
            initialValue = initialValue,
            valueRange = valueRange,
            pressedScale = pressedScale,
        )
    }
}
