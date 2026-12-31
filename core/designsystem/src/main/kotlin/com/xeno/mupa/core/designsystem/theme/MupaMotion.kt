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
 * Spesifikasi gerak Mupa v8.3 — **Silky Liquid Spring** (iOS 26 + Material 3 Expressive):
 * - **Spatial Springs** (posisi, skala, ukuran, kapsul): lentur elegan (`dampingRatio 0.74–0.84`) & 100% interruptible.
 * - **Effects Springs** (opacity, warna, glow): redaman penuh (`dampingRatio 1.0f`) tanpa kedip/overshoot.
 * - Helper tween lama tetap dipertahankan untuk kompatibilitas backward & mode hemat daya.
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

    /** Redaman kritis (nol overshoot) khusus Effects / alpha / warna. */
    const val NoBounceDampingRatio: Float = Spring.DampingRatioNoBouncy

    // --- 2-Domain Silky Liquid Springs (Material 3 Expressive + iOS 26) ---

    /** Spatial cepat untuk chip, tombol, sliding pill, & micro-pop (damping 0.74, stiffness 620). */
    fun <T> spatialFastSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.74f, stiffness = 620f)

    /** Spatial standar untuk perpindahan layar, kartu, sheet, & detail (damping 0.80, stiffness 380). */
    fun <T> spatialDefaultSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.80f, stiffness = 380f)

    /** Spatial lambat-halus untuk transisi skala penuh / buka-tutup Player (damping 0.84, stiffness 280). */
    fun <T> spatialSlowSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.84f, stiffness = 280f)

    /**
     * Kapsul cair (redaman kritis seperti KovaGlass, tanpa pantulan): tepi depan melaju, tepi belakang menyusul,
     * sehingga kapsul memanjang searah gerak lalu merapat.
     */
    fun liquidEdgeSpring(leading: Boolean, visibilityThreshold: Float = 0.5f): FiniteAnimationSpec<Float> =
        spring(dampingRatio = NoBounceDampingRatio, stiffness = if (leading) 900f else 300f, visibilityThreshold = visibilityThreshold)

    /** Effects cepat (tanpa overshoot) untuk warna & alpha elemen kecil. */
    fun <T> effectsFastSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = NoBounceDampingRatio, stiffness = 2200f)

    /** Effects standar (tanpa overshoot) untuk crossfade layar & scrim. */
    fun <T> effectsDefaultSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = NoBounceDampingRatio, stiffness = 1200f)

    fun <T> emphasizedTween(durationMillis: Int = DurationSheetMs): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, easing = EmphasizedDecelerate)

    fun <T> standardTween(durationMillis: Int = DurationShortMs, delayMillis: Int = 0): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMillis, delayMillis = delayMillis, easing = StandardDecelerate)

    fun <T> criticallyDampedSpring(stiffness: Float = 380f): FiniteAnimationSpec<T> =
        spring(dampingRatio = NoBounceDampingRatio, stiffness = stiffness)

    /** Transisi tab utama dengan kedalaman kaca halus (Spatial Spring + Effects Fade). */
    fun tabDepthEnterTransition(direction: Int): EnterTransition =
        slideInHorizontally(
            animationSpec = spatialDefaultSpring(),
            initialOffsetX = { fullWidth -> (fullWidth / 14) * direction },
        ) + fadeIn(
            animationSpec = effectsDefaultSpring(),
        ) + scaleIn(
            initialScale = 0.982f,
            animationSpec = spatialDefaultSpring(),
        )

    fun tabDepthExitTransition(direction: Int): ExitTransition =
        slideOutHorizontally(
            animationSpec = spatialDefaultSpring(),
            targetOffsetX = { fullWidth -> (fullWidth / 16) * direction },
        ) + fadeOut(
            animationSpec = effectsFastSpring(),
        ) + scaleOut(
            targetScale = 0.986f,
            animationSpec = spatialDefaultSpring(),
        )

    /** Transisi hierarkis seragam (Push/Pop) berbasis Silky Spatial Spring untuk NavHost, Detail, Pengaturan, & Audio Lab. */
    fun pushEnterTransition(): EnterTransition =
        slideInHorizontally(
            animationSpec = spatialDefaultSpring(),
            initialOffsetX = { fullWidth -> (fullWidth * 0.24f).toInt() },
        ) + fadeIn(
            animationSpec = effectsDefaultSpring(),
        ) + scaleIn(
            initialScale = 0.972f,
            animationSpec = spatialDefaultSpring(),
        )

    fun pushExitTransition(): ExitTransition =
        slideOutHorizontally(
            animationSpec = spatialDefaultSpring(),
            targetOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() },
        ) + fadeOut(
            animationSpec = effectsFastSpring(),
        ) + scaleOut(
            targetScale = 0.968f,
            animationSpec = spatialDefaultSpring(),
        )

    fun popEnterTransition(): EnterTransition =
        slideInHorizontally(
            animationSpec = spatialDefaultSpring(),
            initialOffsetX = { fullWidth -> -(fullWidth * 0.10f).toInt() },
        ) + fadeIn(
            animationSpec = effectsDefaultSpring(),
        ) + scaleIn(
            initialScale = 0.968f,
            animationSpec = spatialDefaultSpring(),
        )

    fun popExitTransition(): ExitTransition =
        slideOutHorizontally(
            animationSpec = spatialDefaultSpring(),
            targetOffsetX = { fullWidth -> (fullWidth * 0.22f).toInt() },
        ) + fadeOut(
            animationSpec = effectsFastSpring(),
        ) + scaleOut(
            targetScale = 0.960f,
            animationSpec = spatialDefaultSpring(),
        )

    fun hierarchicalContentTransform(forward: Boolean): ContentTransform =
        if (forward) {
            pushEnterTransition() togetherWith pushExitTransition()
        } else {
            popEnterTransition() togetherWith popExitTransition()
        }
}
