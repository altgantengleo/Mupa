package com.xeno.mupa.ui

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.xeno.mupa.core.designsystem.component.mupaAllowsLiquidMotion
import com.xeno.mupa.core.model.MupaAppLanguage
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Kapsul pemilih bahasa sempat sampai di tempat barunya sebelum tulisannya berganti. */
internal const val LANGUAGE_PILL_MS = 240L
private const val FADE_MS = 340

/**
 * Ganti bahasa tanpa kedip: layar lama difoto sekali, semua tulisan berganti di baliknya, lalu foto itu melebur.
 * Lebar tulisan yang ikut berubah jadi tidak terlihat melompat.
 */
@Stable
internal class LanguageFade(initial: MupaAppLanguage) {
    var shown by mutableStateOf(initial)
        private set
    private var before by mutableStateOf<ImageBitmap?>(null)
    private val alpha = Animatable(0f)
    private var origin = Offset.Zero

    val modifier = Modifier
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithContent {
            drawContent()
            before?.let { drawImage(it, topLeft = -origin, alpha = alpha.value) }
        }

    suspend fun switchTo(target: MupaAppLanguage, animate: Boolean, capture: suspend () -> ImageBitmap?) {
        if (target == shown) return
        if (animate) delay(LANGUAGE_PILL_MS)
        val picture = if (animate) withTimeoutOrNull(300) { capture() } else null
        if (picture == null) {
            shown = target
            return
        }
        try {
            alpha.snapTo(1f)
            before = picture
            shown = target
            // Menyusun ulang semua tulisan butuh satu bingkai panjang; peleburan baru dimulai sesudahnya.
            repeat(2) { withFrameNanos { } }
            alpha.animateTo(0f, tween(FADE_MS, easing = FastOutSlowInEasing))
        } finally {
            before = null
        }
    }
}

@Composable
internal fun rememberLanguageFade(target: MupaAppLanguage, isReady: Boolean): LanguageFade {
    // Bahasa tersimpan datang bersama tanda siap: langsung dipakai, tanpa peleburan saat aplikasi dibuka.
    val fade = remember(isReady) { LanguageFade(target) }
    val activity = LocalActivity.current
    val animate = mupaAllowsLiquidMotion()
    LaunchedEffect(fade, target) { fade.switchTo(target, animate) { activity?.pictureOfWindow() } }
    return fade
}

private suspend fun Activity.pictureOfWindow(): ImageBitmap? {
    val root = window?.decorView ?: return null
    if (root.width <= 0 || root.height <= 0) return null
    return suspendCancellableCoroutine { waiting ->
        runCatching {
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, bitmap, { result ->
                if (waiting.isActive) waiting.resume(bitmap.takeIf { result == PixelCopy.SUCCESS }?.asImageBitmap())
            }, Handler(Looper.getMainLooper()))
        }.onFailure { if (waiting.isActive) waiting.resume(null) }
    }
}
