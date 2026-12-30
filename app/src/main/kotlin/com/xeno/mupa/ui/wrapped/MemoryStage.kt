package com.xeno.mupa.ui.wrapped

import android.provider.Settings
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.PlusJakartaSansFontFamily
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.MupaLiveSpectrum
import java.util.Locale

internal val MemoryInk = Color(0xFFF6F4EF)
internal val MemoryMuted = Color(0xFFCBC6C3)

internal val MemoryTitle = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontSize = 38.sp,
    lineHeight = 41.sp,
    fontWeight = FontWeight.ExtraBold,
    letterSpacing = (-1.3).sp,
    color = MemoryInk,
    textAlign = TextAlign.Center,
)
internal val MemoryBody = TextStyle(
    fontFamily = PlusJakartaSansFontFamily,
    fontSize = 17.sp,
    lineHeight = 24.sp,
    fontWeight = FontWeight.SemiBold,
    color = MemoryInk,
    textAlign = TextAlign.Center,
)

@Composable
internal fun memoryLocale(): Locale = Locale.forLanguageTag(LocalMupaLanguage.current.bcp47Tag)

@Composable
internal fun rememberMemoryCoverField(): MemoryCoverField {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    return remember(density) {
        val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        MemoryCoverField(density, animate = scale > 0f)
    }
}

/** Layar penuh berisi sampul bergerak, dengan [content] di atasnya. */
@Composable
internal fun MemoryStage(
    field: MemoryCoverField,
    tag: String,
    onDismiss: () -> Unit,
    onTap: (forward: Boolean) -> Unit,
    onHold: (Boolean) -> Unit = {},
    onFrame: (seconds: Float) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val hostWindow = LocalActivity.current?.window
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { dialogWindow?.followRefreshRateOf(hostWindow) }
        val currentTap by rememberUpdatedState(onTap)
        val currentHold by rememberUpdatedState(onHold)
        val currentFrame by rememberUpdatedState(onFrame)
        var frame by remember { mutableLongStateOf(0L) }
        LaunchedEffect(field) {
            var last = 0L
            val meter = PulseMeter()
            while (true) {
                withFrameNanos { now ->
                    val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceIn(0f, 0.05f)
                    last = now
                    currentFrame(seconds)
                    // Denyut = seberapa jauh suara melampaui keras rata-rata lagu itu sendiri.
                    MupaLiveSpectrum.update()
                    val level = MupaLiveSpectrum.level
                    field.setPulse(meter.next(level, seconds), seconds)
                    field.update(seconds)
                    frame = now
                }
            }
        }
        // Geser membatalkan sentuhan lebih dulu; keduanya dilacak supaya cerita tetap jeda selama digeser.
        var isPressed by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(tag)
                .background(Color(0xFF0C0B0E))
                .onSizeChanged { field.resize(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(field) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            field.startDrag()
                            isDragging = true
                            currentHold(true)
                        },
                        onDragEnd = {
                            field.endDrag()
                            isDragging = false
                            currentHold(isPressed)
                        },
                        onDragCancel = {
                            field.endDrag()
                            isDragging = false
                            currentHold(isPressed)
                        },
                        onHorizontalDrag = { _, dx -> field.drag(dx) },
                    )
                }
                .pointerInput(field) {
                    detectTapGestures(
                        onPress = {
                            isPressed = true
                            currentHold(true)
                            tryAwaitRelease()
                            isPressed = false
                            currentHold(isDragging)
                        },
                        onLongPress = {},
                        onTap = { currentTap(it.x >= size.width * 0.3f) },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // Dibaca di fase gambar saja: tiap frame hanya menggambar ulang, tanpa rekomposisi.
                if (frame >= 0L) drawIntoCanvas { field.draw(it.nativeCanvas) }
            }
            content()
        }
    }
}

/** Jendela dialog tidak mewarisi pilihan 120 Hz dari Activity, jadi disalin. */
private fun Window.followRefreshRateOf(host: Window?) {
    val source = host?.attributes ?: return
    val own = attributes
    if (own.preferredDisplayModeId == source.preferredDisplayModeId && own.preferredRefreshRate == source.preferredRefreshRate) return
    own.preferredDisplayModeId = source.preferredDisplayModeId
    own.preferredRefreshRate = source.preferredRefreshRate
    attributes = own
}

/** Judul yang muncul kata demi kata. Hanya lapisan gambar yang bergerak, tata letaknya diam. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RisingTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = MemoryTitle) {
    val shown = if (text.length > 60) text.take(58).trimEnd() + "\u2026" else text
    val rise = remember(shown) { Animatable(0f) }
    LaunchedEffect(shown) { rise.animateTo(1f, tween(900, easing = LinearEasing)) }
    FlowRow(
        modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(shown) },
        horizontalArrangement = Arrangement.Center,
    ) {
        val words = shown.split(' ')
        words.forEachIndexed { i, word ->
            Text(
                text = if (i < words.lastIndex) "$word " else word,
                style = style,
                modifier = Modifier.graphicsLayer {
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val start = i * 0.5f / words.size
                    val k = 1f - ((rise.value - start) / 0.5f).coerceIn(0f, 1f)
                    val rest = k * k * k
                    alpha = 1f - rest
                    translationY = rest * 34.dp.toPx()
                    rotationZ = rest * 5f
                },
            )
        }
    }
}

@Composable
internal fun MemoryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MupaRadii.Pill)
            .background(if (primary) MupaPalette.LogoCoral else Color(0xF22A282E))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            style = TextStyle(fontFamily = PlusJakartaSansFontFamily, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            color = if (primary) MupaPalette.LogoCharcoal else MemoryInk,
            maxLines = 1,
        )
    }
}

@Composable
internal fun MemoryCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(48.dp).clip(MupaRadii.Pill).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, contentDescription = mupaTr("Tutup", "Close", "关闭"), tint = MemoryInk, modifier = Modifier.size(22.dp))
    }
}
