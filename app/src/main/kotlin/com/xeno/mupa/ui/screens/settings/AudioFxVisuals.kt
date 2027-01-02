package com.xeno.mupa.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.playback.MupaLiveSpectrum
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.max

internal val LeftChannelColor = Color(0xFF6BBAF2)
internal val RightChannelColor = Color(0xFFF28BA8)
internal val LimiterWarnColor = Color(0xFFFF7B7B)

/**
 * Status envelope audio lock-free untuk seluruh visual Efek & Reverb (0 GC alloc di draw loop).
 */
internal class FxStageClock {
    var timeSec: Float = 0f
    var dtSec: Float = 0f
    var beatPulse: Float = 0f
    var liveLevel: Float = 0f
    var isLive: Boolean = false
    private var lastFrameNs: Long = 0L

    fun advance(nowNs: Long) {
        if (lastFrameNs == 0L) {
            dtSec = 0f
            lastFrameNs = nowNs
            return
        }
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
        lastFrameNs = nowNs
        dtSec = dt
        timeSec += dt

        MupaLiveSpectrum.update()
        val sub = MupaLiveSpectrum.low
        val mid = MupaLiveSpectrum.mid
        val treble = MupaLiveSpectrum.high
        val beat = MupaLiveSpectrum.beat
        val rawLevel = (sub * 0.45f + mid * 0.40f + treble * 0.15f).coerceIn(0f, 1.2f)
        isLive = rawLevel > 0.015f || beat > 0.03f
        val decay = exp(-dt * 7.5f)
        liveLevel = max(rawLevel, liveLevel * decay)
        beatPulse = max(beat, beatPulse * exp(-dt * 9.0f))
    }

    fun pause() {
        lastFrameNs = 0L
        dtSec = 0f
    }
}

/**
 * Panggung visual studio gelap borderless (iOS 26 / Flagship Audio Lab):
 * Tanpa outline 1.dp kasar — diganti tonal gelap elegan, glow radial halus, & sudut 18.dp.
 */
@Composable
internal fun FxStageBox(
    modifier: Modifier = Modifier,
    height: Dp = 136.dp,
    hint: String? = null,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val isOled = LocalMupaAppearance.current.isOledMode
    val accent = MaterialTheme.colorScheme.primary
    val stageTop = if (isOled) Color(0xFF090A0F) else Color(0xFF0E1118)
    val stageBottom = if (isOled) Color(0xFF030406) else Color(0xFF07090E)
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                Brush.verticalGradient(colors = listOf(stageTop, stageBottom)),
            )
            .drawBehind {
                val glowRadius = max(size.width * 0.62f, size.height * 1.05f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isOled) 0.09f else 0.12f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.12f),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                )
                val r = 18.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.09f),
                            Color.Transparent,
                        ),
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = 0.5.dp.toPx()),
                )
            },
    ) {
        content()
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                fontSize = 10.sp,
                color = Color.White.copy(alpha = 0.58f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}

/** Jam gambar yang bisa dipakai beberapa kanvas sekaligus; hanya kanvas yang membacanya yang digambar ulang. */
@Stable
internal class FxStageTicker {
    private val clock = FxStageClock()
    private val frame = mutableFloatStateOf(0f)
    var isOnScreen by mutableStateOf(false)
        private set
    val onVisibility: (Boolean) -> Unit = { isOnScreen = it }

    /** Panggil dari dalam tahap menggambar. */
    fun read(): FxStageClock {
        frame.floatValue
        return clock
    }

    suspend fun run(pauseMs: Long) {
        try {
            while (true) {
                withFrameNanos { now ->
                    clock.advance(now)
                    frame.floatValue = clock.timeSec
                }
                if (pauseMs > 0L) delay(pauseMs)
            }
        } finally {
            clock.pause()
        }
    }
}

/**
 * Jam ini berhenti sendiri saat gambarnya tidak terlihat, di Mode Performa, saat HP panas, dan di Robolectric.
 * [pauseMs] memberi jeda antargambar untuk hiasan kecil yang tidak perlu laju penuh.
 */
@Composable
internal fun rememberFxStageTicker(animate: Boolean, pauseMs: Long = 0L): FxStageTicker {
    val ticker = remember { FxStageTicker() }
    val shouldRun = animate && ticker.isOnScreen && !LocalMupaAppearance.current.isPerformanceMode &&
        !LocalMupaThermalSaver.current && !isRobolectric
    LaunchedEffect(shouldRun) {
        if (shouldRun) ticker.run(pauseMs)
    }
    return ticker
}

private val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

internal fun Modifier.trackOnScreen(ticker: FxStageTicker): Modifier =
    onVisibilityChanged(minFractionVisible = 0f, callback = ticker.onVisibility)

@Composable
internal fun FxStageCanvas(
    animate: Boolean,
    modifier: Modifier = Modifier,
    onDraw: DrawScope.(clock: FxStageClock) -> Unit,
) {
    val ticker = rememberFxStageTicker(animate)
    Canvas(modifier.fillMaxSize().trackOnScreen(ticker)) { onDraw(ticker.read()) }
}
