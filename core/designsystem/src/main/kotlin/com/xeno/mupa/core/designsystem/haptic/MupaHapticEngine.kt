package com.xeno.mupa.core.designsystem.haptic

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.quietly
import kotlin.math.roundToInt

/**
 * Mesin haptik terpusat Mupa (100% Pure Kotlin, zero-allocation di hot path):
 * - Memakai `VibrationEffect.Composition` (API 30+) agar motor linear X-axis (mis. Xiaomi 15T)
 *   terasa tajam & presisi di tiap level Low / Mid / High.
 * - Fallback otomatis ke `VibrationEffect.createOneShot(durationMs, amplitude)` pada API 26–29
 *   atau perangkat tanpa primitive support.
 * - 100% senyap bila `enabled == false`.
 */
@Stable
interface MupaHaptics {
    val enabled: Boolean
    val intensity: HapticIntensity

    /** Detak ultra-halus: slider step (Crossfade/EQ 0dB), pindah tab lensa, ketuk lirik. */
    fun tick()

    /** Klik ringan: Play/Pause, Next/Prev, toggle switch, ganti preset. */
    fun click()

    /** Aksen tegas: long-press lensa, like/favorite, sleep timer aktif, pin item. */
    fun confirm()

    /** Getaran mantap: drag-reorder antrean, reset / aksi penting. */
    fun heavy()

    /** Preview instan di Pengaturan saat menggeser slider Low / Mid / High. */
    fun preview(targetIntensity: HapticIntensity)
}

object NoOpMupaHaptics : MupaHaptics {
    override val enabled: Boolean = false
    override val intensity: HapticIntensity = HapticIntensity.MID
    override fun tick() = Unit
    override fun click() = Unit
    override fun confirm() = Unit
    override fun heavy() = Unit
    override fun preview(targetIntensity: HapticIntensity) = Unit
}

val LocalMupaHaptics = staticCompositionLocalOf<MupaHaptics> { NoOpMupaHaptics }

@Composable
fun rememberMupaHaptics(
    enabled: Boolean,
    intensity: HapticIntensity,
): MupaHaptics {
    val context = LocalContext.current
    return remember(context, enabled, intensity) {
        AndroidMupaHaptics(
            context = context.applicationContext ?: context,
            enabled = enabled,
            intensity = intensity,
        )
    }
}

@Stable
private class AndroidMupaHaptics(
    context: Context,
    override val enabled: Boolean,
    override val intensity: HapticIntensity,
) : MupaHaptics {

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private val hasHardwareVibrator: Boolean = runCatching {
        vibrator?.hasVibrator() == true
    }.getOrDefault(false)

    private val hasAmplitudeControl: Boolean = runCatching {
        vibrator?.hasAmplitudeControl() == true
    }.getOrDefault(false)

    override fun tick() {
        if (!enabled) return
        dispatch(
            kind = PulseKind.TICK,
            targetIntensity = intensity,
        )
    }

    override fun click() {
        if (!enabled) return
        dispatch(
            kind = PulseKind.CLICK,
            targetIntensity = intensity,
        )
    }

    override fun confirm() {
        if (!enabled) return
        dispatch(
            kind = PulseKind.CONFIRM,
            targetIntensity = intensity,
        )
    }

    override fun heavy() {
        if (!enabled) return
        dispatch(
            kind = PulseKind.HEAVY,
            targetIntensity = intensity,
        )
    }

    override fun preview(targetIntensity: HapticIntensity) {
        dispatch(
            kind = PulseKind.CONFIRM,
            targetIntensity = targetIntensity,
        )
    }

    private enum class PulseKind {
        TICK,
        CLICK,
        CONFIRM,
        HEAVY,
    }

    private fun dispatch(kind: PulseKind, targetIntensity: HapticIntensity) {
        val v = vibrator ?: return
        if (!hasHardwareVibrator) return

        val scale = when (targetIntensity) {
            HapticIntensity.LOW -> 0.34f
            HapticIntensity.MID -> 0.68f
            HapticIntensity.HIGH -> 1.0f
        }

        quietly {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val primitive = when (kind) {
                    PulseKind.TICK -> VibrationEffect.Composition.PRIMITIVE_TICK
                    PulseKind.CLICK -> VibrationEffect.Composition.PRIMITIVE_CLICK
                    PulseKind.CONFIRM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    }
                    PulseKind.HEAVY -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        VibrationEffect.Composition.PRIMITIVE_THUD
                    } else {
                        VibrationEffect.Composition.PRIMITIVE_CLICK
                    }
                }
                val supported = v.areAllPrimitivesSupported(primitive)
                if (supported) {
                    val primitiveScale = when (kind) {
                        PulseKind.TICK -> (scale * 0.82f).coerceIn(0.18f, 1.0f)
                        PulseKind.CLICK -> (scale * 0.92f).coerceIn(0.24f, 1.0f)
                        PulseKind.CONFIRM -> scale.coerceIn(0.30f, 1.0f)
                        PulseKind.HEAVY -> (scale * 1.0f).coerceIn(0.38f, 1.0f)
                    }
                    val effect = VibrationEffect.startComposition()
                        .addPrimitive(primitive, primitiveScale)
                        .compose()
                    v.vibrate(effect)
                    return
                }
            }

            // Fallback API 26-29 atau perangkat tanpa primitive support
            val baseDurationMs = when (kind) {
                PulseKind.TICK -> 9L
                PulseKind.CLICK -> 14L
                PulseKind.CONFIRM -> 20L
                PulseKind.HEAVY -> 28L
            }
            val durationMs = when (targetIntensity) {
                HapticIntensity.LOW -> (baseDurationMs * 0.8f).roundToInt().coerceAtLeast(6).toLong()
                HapticIntensity.MID -> baseDurationMs
                HapticIntensity.HIGH -> (baseDurationMs * 1.25f).roundToInt().toLong()
            }
            val amplitude = if (hasAmplitudeControl) {
                val baseAmp = when (kind) {
                    PulseKind.TICK -> 190
                    PulseKind.CLICK -> 220
                    PulseKind.CONFIRM -> 240
                    PulseKind.HEAVY -> 255
                }
                (baseAmp * scale).roundToInt().coerceIn(32, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
        }
    }
}
