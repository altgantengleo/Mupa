package com.xeno.mupa.navigation

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import kotlinx.coroutines.launch

/**
 * Halaman bertingkat di dalam satu layar. Halaman baru didorong masuk, gerakan kembali mengikuti jari sejak awal usapan, dan
 * halaman di belakangnya muncul di posisi gulir terakhirnya.
 *
 * @param parent halaman di belakang [page]; sama dengan [page] bila sudah paling luar.
 * @param key pembeda tiap halaman, juga kunci ingatannya.
 */
@Composable
internal fun <T> MupaPages(
    page: T,
    parent: T,
    depth: (T) -> Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    key: (T) -> String = { it.toString() },
    content: @Composable (T) -> Unit,
) {
    val shown = remember { SeekableTransitionState(page) }
    val transition = rememberTransition(shown, label = "pages")
    val memory = rememberSaveableStateHolder()
    val newest by rememberUpdatedState(page)
    // Sejauh apa jari menarik halaman ini ke belakang; null bila tidak sedang ditarik.
    var pull by remember { mutableStateOf<Float?>(null) }

    val isPlayerOpen = LocalIsPlayerOpen.current
    PredictiveBackHandler(enabled = page != parent && !isPlayerOpen()) { events ->
        try {
            events.collect { pull = it.progress * HELD_BACK }
            onBack()
        } finally {
            pull = null
        }
    }
    val pulled = pull
    if (pulled != null && page != parent) {
        LaunchedEffect(pulled) { shown.seekTo(pulled, parent) }
    } else {
        LaunchedEffect(page) {
            if (shown.currentState != page) {
                shown.animateTo(page)
            } else if (shown.fraction > 0f) {
                // Batal kembali: halaman ini pulang ke tempatnya.
                animate(shown.fraction, 0f, animationSpec = tween((shown.fraction * BACK_MS).toInt())) { value, _ ->
                    launch { if (value > 0f) shown.seekTo(value) else shown.snapTo(page) }
                }
            }
        }
    }

    transition.AnimatedContent(
        modifier = modifier,
        transitionSpec = {
            val transform = if (pull != null) pulledEnter() togetherWith pulledExit() else MupaMotion.hierarchicalContentTransform(depth(targetState) >= depth(initialState))
            transform.apply { targetContentZIndex = depth(targetState).toFloat() }
        },
        contentKey = key,
    ) { one ->
        val isPulled = remember(this.transition.targetState) { pull != null && this.transition.targetState == EnterExitState.PostExit }
        PulledPage(isPulled) { memory.SaveableStateProvider(key(one)) { content(one) } }
        DisposableEffect(Unit) {
            // Halaman yang sudah ditinggalkan dibuka lagi dari atas; yang di belakangnya tetap diingat.
            onDispose { if (depth(one) > depth(newest)) memory.removeState(key(one)) }
        }
    }
}
