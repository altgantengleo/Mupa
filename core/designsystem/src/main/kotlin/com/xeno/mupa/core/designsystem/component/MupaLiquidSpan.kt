package com.xeno.mupa.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Penanda pilihan yang mengalir: tepi depan melaju, tepi belakang menyusul, jadi ia memanjang searah gerak lalu merapat. */
@Stable
class MupaLiquidSpan(start: Float, end: Float) {
    private val startEdge = Animatable(start)
    private val endEdge = Animatable(end)

    val start: Float get() = startEdge.value
    val end: Float get() = endEdge.value
    val length: Float get() = endEdge.value - startEdge.value

    suspend fun moveTo(start: Float, end: Float, animate: Boolean, visibilityThreshold: Float = 0.5f) {
        if (!animate) {
            startEdge.snapTo(start)
            endEdge.snapTo(end)
            return
        }
        val forward = start > startEdge.value
        coroutineScope {
            launch { startEdge.animateTo(start, MupaMotion.liquidEdgeSpring(!forward, visibilityThreshold)) }
            launch { endEdge.animateTo(end, MupaMotion.liquidEdgeSpring(forward, visibilityThreshold)) }
        }
    }
}

/** Gerak cair dimatikan di Mode Performa dan saat ponsel panas. */
@Composable
fun mupaAllowsLiquidMotion(): Boolean = !LocalMupaAppearance.current.isPerformanceMode && !LocalMupaThermalSaver.current
