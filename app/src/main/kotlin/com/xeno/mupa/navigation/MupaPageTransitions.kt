package com.xeno.mupa.navigation

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.xeno.mupa.core.designsystem.theme.MupaMotion

internal const val BACK_MS = 300

private val TabOrder = MupaTopLevelDestination.entries.associate { it.route to it.ordinal }
private val SubRoutes = setOf(MupaRoutes.SETTINGS, MupaRoutes.ATTRIBUTION, MupaRoutes.EQUALIZER)

/** Halaman di belakang sudah menunggu. Lurus terhadap waktu supaya setia pada jari. */
internal fun pulledEnter(): EnterTransition =
    slideInHorizontally(tween(BACK_MS, easing = LinearEasing)) { -it / 12 } + scaleIn(tween(BACK_MS, easing = LinearEasing), 0.965f)

/** Halaman depan tetap utuh selama ditarik, baru melebur di ujung. */
internal fun pulledExit(): ExitTransition =
    slideOutHorizontally(tween(BACK_MS, easing = LinearEasing)) { it * 2 / 5 } +
        scaleOut(tween(BACK_MS, easing = LinearEasing), 0.86f) +
        fadeOut(tween(BACK_MS * 2 / 5, delayMillis = BACK_MS * 3 / 5, easing = LinearEasing))

// Tab tidak punya latar sendiri, jadi yang lama hilang dulu supaya isi keduanya tidak bertumpuk selama jari menahan.
private fun pulledTabEnter(): EnterTransition =
    fadeIn(tween(BACK_MS / 2, delayMillis = BACK_MS / 4, easing = LinearEasing)) + scaleIn(tween(BACK_MS, easing = LinearEasing), 0.97f)

private fun pulledTabExit(): ExitTransition =
    fadeOut(tween(BACK_MS / 3, easing = LinearEasing)) + slideOutHorizontally(tween(BACK_MS, easing = LinearEasing)) { it / 8 }

/** Halaman yang sedang ditinggalkan: berlatar utuh dan sudutnya membulat, jadi halaman di belakangnya tidak tembus. */
@Composable
internal fun AnimatedVisibilityScope.PulledPage(
    isLeaving: Boolean = transition.targetState == EnterExitState.PostExit,
    content: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.background
    val lifted by transition.animateFloat({ tween(BACK_MS, easing = LinearEasing) }, label = "lifted") { if (it == EnterExitState.Visible) 0f else 1f }
    Box(
        if (isLeaving) {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = RoundedCornerShape(36.dp * (lifted * 3f).coerceAtMost(1f))
                    clip = true
                }
                .drawBehind { drawRect(background) }
        } else {
            Modifier.fillMaxSize()
        },
    ) { content() }
}

/**
 * Perpindahan layar Mupa. Gerakan kembali diisi sendiri: bawaan Navigation 2.10 mengecilkan layar ke tengah dan tembus
 * pandang, tampak macet saat jari menahan.
 */
@Composable
internal fun MupaNavGraph(navController: NavHostController, modifier: Modifier = Modifier, builder: NavGraphBuilder.() -> Unit) {
    NavHost(
        navController = navController,
        startDestination = MupaTopLevelDestination.HOME.route,
        modifier = modifier,
        enterTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in SubRoutes) {
                MupaMotion.pushEnterTransition()
            } else {
                val from = TabOrder[initialState.destination.route] ?: 0
                val to = TabOrder[targetRoute] ?: 0
                val direction = if (to >= from) 1 else -1
                MupaMotion.tabDepthEnterTransition(direction)
            }
        },
        exitTransition = {
            val targetRoute = targetState.destination.route
            if (targetRoute in SubRoutes) {
                MupaMotion.pushExitTransition()
            } else {
                val from = TabOrder[initialState.destination.route] ?: 0
                val to = TabOrder[targetRoute] ?: 0
                val direction = if (to >= from) -1 else 1
                MupaMotion.tabDepthExitTransition(direction)
            }
        },
        popEnterTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in SubRoutes) {
                MupaMotion.popEnterTransition()
            } else {
                fadeIn(animationSpec = MupaMotion.effectsDefaultSpring()) +
                    scaleIn(initialScale = 0.985f, animationSpec = MupaMotion.spatialDefaultSpring())
            }
        },
        popExitTransition = {
            val initialRoute = initialState.destination.route
            if (initialRoute in SubRoutes) {
                MupaMotion.popExitTransition()
            } else {
                fadeOut(animationSpec = MupaMotion.effectsFastSpring())
            }
        },
        predictivePopEnterTransition = { if (initialState.destination.route in SubRoutes) pulledEnter() else pulledTabEnter() },
        predictivePopExitTransition = { if (initialState.destination.route in SubRoutes) pulledExit() else pulledTabExit() },
        builder = builder,
    )
}
