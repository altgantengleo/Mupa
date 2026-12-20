package com.xeno.mupa.core.designsystem.theme

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/**
 * Spesifikasi gerak Mupa Calm — DILARANG memakai spring overshoot/bounce (dampingRatio < 1f).
 * Tween 200ms (kecil), 340ms (sheet), 350ms (auto-scroll lirik); easing Emphasized Decelerate.
 */
object MupaMotion {
    const val DurationShortMs = 220
    const val DurationMediumMs = 280
    const val DurationSheetMs = 340
    const val DurationLongMs = 360
    const val DurationLyricsScrollMs = 360
    const val DurationColorCrossfadeMs = 460

    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.16f, 0.84f, 0.24f, 1.0f)
    val StandardDecelerate: Easing = CubicBezierEasing(0.08f, 0.72f, 0.20f, 1.0f)
    val StandardAccelerate: Easing = CubicBezierEasing(0.32f, 0.0f, 0.85f, 0.20f)

    /** Wajib >= 1.0f (nol overshoot). */
    const val NoBounceDampingRatio: Float = Spring.DampingRatioNoBouncy

    fun <T> emphasizedTween(durationMillis: Int = DurationSheetMs): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedDecelerate)

    fun <T> standardTween(durationMillis: Int = DurationShortMs): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = StandardDecelerate)

    fun <T> criticallyDampedSpring(stiffness: Float = 380f): FiniteAnimationSpec<T> =
        spring(dampingRatio = NoBounceDampingRatio, stiffness = stiffness)

    /** Transisi hierarkis seragam (Push/Pop) untuk NavHost, Pengaturan, Audio Lab, dan sub-halaman. */
    fun pushEnterTransition(): EnterTransition =
        slideInHorizontally(
            animationSpec = emphasizedTween(DurationSheetMs),
            initialOffsetX = { fullWidth -> (fullWidth * 0.28f).toInt() },
        ) + fadeIn(
            animationSpec = standardTween(DurationShortMs),
        ) + scaleIn(
            initialScale = 0.97f,
            animationSpec = emphasizedTween(DurationSheetMs),
        )

    fun pushExitTransition(): ExitTransition =
        slideOutHorizontally(
            animationSpec = emphasizedTween(DurationSheetMs),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
        ) + fadeOut(
            animationSpec = standardTween(200),
        ) + scaleOut(
            targetScale = 0.96f,
            animationSpec = emphasizedTween(DurationSheetMs),
        )

    fun popEnterTransition(): EnterTransition =
        slideInHorizontally(
            animationSpec = emphasizedTween(320),
            initialOffsetX = { fullWidth -> -(fullWidth * 0.12f).toInt() },
        ) + fadeIn(
            animationSpec = standardTween(DurationShortMs),
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec = emphasizedTween(320),
        )

    fun popExitTransition(): ExitTransition =
        slideOutHorizontally(
            animationSpec = emphasizedTween(DurationMediumMs),
            targetOffsetX = { fullWidth -> (fullWidth * 0.24f).toInt() },
        ) + fadeOut(
            animationSpec = standardTween(180),
        ) + scaleOut(
            targetScale = 0.94f,
            animationSpec = emphasizedTween(DurationMediumMs),
        )

    fun hierarchicalContentTransform(forward: Boolean): ContentTransform =
        if (forward) {
            pushEnterTransition() togetherWith pushExitTransition()
        } else {
            popEnterTransition() togetherWith popExitTransition()
        }
}
