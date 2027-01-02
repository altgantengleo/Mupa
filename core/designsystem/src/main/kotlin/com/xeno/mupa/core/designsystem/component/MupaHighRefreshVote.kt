package com.xeno.mupa.core.designsystem.component

import android.os.Build
import android.view.View
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.core.model.quietly

/**
 * Mupa v3.8.0 — True 120Hz Refresh-Rate Voter untuk Android 15+ (terinspirasi Mochy v10 HighRefreshVote):
 * Di Android 15/16, animasi tanpa sentuhan (seperti lirik berjalan & visualizer) otomatis diturunkan sistem ke 60Hz.
 * View 1×1 transparan ini meminta refresh rate puncak layar sebenarnya (mis. 120Hz di Xiaomi 15T) selama `active == true`
 * dan layar berada di foreground, lalu otomatis berhenti saat keluar/pause agar hemat baterai.
 */
@Composable
fun MupaHighRefreshWhile(active: Boolean) {
    if (Build.VERSION.SDK_INT < 35) return
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isStarted = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldVote = active && isStarted
    AndroidView(
        modifier = Modifier.size(1.dp),
        factory = { ctx ->
            object : View(ctx) {
                override fun onAttachedToWindow() {
                    super.onAttachedToWindow()
                    applyVote(shouldVote)
                }

                fun applyVote(enable: Boolean) {
                    if (Build.VERSION.SDK_INT < 35) return
                    val maxHz = runCatching {
                        display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 120f
                    }.getOrDefault(120f)
                    quietly {
                        val method = View::class.java.getMethod("setRequestedFrameRate", Float::class.javaPrimitiveType)
                        method.invoke(this, if (enable) maxHz else 0f)
                    }
                }
            }
        },
        update = { view ->
            quietly {
                val m = view.javaClass.getMethod("applyVote", Boolean::class.javaPrimitiveType)
                m.invoke(view, shouldVote)
            }
        },
    )
}
