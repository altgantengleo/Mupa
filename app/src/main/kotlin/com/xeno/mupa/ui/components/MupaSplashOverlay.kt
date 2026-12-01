package com.xeno.mupa.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.MupaLogoGlyph
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Loading / Splash Screen Mupa V2.0 (Ember Editorial — halus, modern, tanpa bounce/overshoot):
 * - Emblem lingkaran kaca gelap dengan cincin cahaya koral-amber berputar halus saat memuat.
 * - Indikator gelombang audio 3-batang halus & status muat ringkas di bagian bawah.
 * - Menyatu mulus dari Theme.Mupa.Splash (#16161A) lalu meluruh bersih saat aplikasi siap.
 */
@Composable
fun MupaSplashOverlay(
    isAppReady: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val logoProgress = remember { Animatable(0f) }
    val textProgress = remember { Animatable(0f) }
    val glowProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val infinite = rememberInfiniteTransition(label = "splashAmbient")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "splashRingRot",
    )
    val bar1 by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "splashBar1",
    )
    val bar2 by infinite.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "splashBar2",
    )
    val bar3 by infinite.animateFloat(
        initialValue = 0.50f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
        label = "splashBar3",
    )

    LaunchedEffect(Unit) {
        launch {
            glowProgress.animateTo(
                targetValue = 1f,
                animationSpec = MupaMotion.emphasizedTween(640),
            )
        }
        launch {
            logoProgress.animateTo(
                targetValue = 1f,
                animationSpec = MupaMotion.emphasizedTween(440),
            )
        }
        delay(140L)
        textProgress.animateTo(
            targetValue = 1f,
            animationSpec = MupaMotion.emphasizedTween(380),
        )
    }

    LaunchedEffect(isAppReady) {
        if (!isAppReady) return@LaunchedEffect
        delay(620L)
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = MupaMotion.standardTween(300),
        )
        onFinished()
    }

    val exitVal = exitProgress.value
    val masterAlpha = (1f - exitVal).coerceIn(0f, 1f)
    val masterScale = 1f + 0.025f * exitVal

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = masterAlpha
                scaleX = masterScale
                scaleY = masterScale
            }
            .background(MupaPalette.Background)
            .drawBehind {
                val g = glowProgress.value
                if (g > 0.01f) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.44f
                    val maxR = size.minDimension * (0.50f + 0.24f * g)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MupaPalette.CoralPrimary.copy(alpha = 0.26f * g),
                                MupaPalette.WarmAmber.copy(alpha = 0.10f * g),
                                Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = maxR,
                        ),
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MupaPalette.WarmAmber.copy(alpha = 0.14f * g),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.80f, size.height * 0.64f),
                            radius = size.minDimension * 0.54f,
                        ),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val lp = logoProgress.value
            // Emblem lingkaran kaca + cincin cahaya berputar halus
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .graphicsLayer {
                        alpha = lp
                        val s = 0.86f + 0.14f * lp
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        rotate(ringRotation) {
                            drawCircle(
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        MupaPalette.CoralPrimary.copy(alpha = 0.78f),
                                        MupaPalette.WarmAmber.copy(alpha = 0.55f),
                                        Color.Transparent,
                                    ),
                                ),
                                radius = size.minDimension * 0.5f - 2.dp.toPx(),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1F1F26))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                MupaLogoGlyph(size = 64.dp)
            }

            Spacer(modifier = Modifier.height(18.dp))

            val tp = textProgress.value
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = tp
                    translationY = (1f - tp) * 14f
                },
            ) {
                Text(
                    text = "mupa",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                    ),
                    color = MupaPalette.LogoCream,
                )
                Text(
                    text = "Musik tenang, tanpa batas",
                    style = MaterialTheme.typography.bodySmall.copy(
                        letterSpacing = 0.45.sp,
                    ),
                    color = MupaPalette.LogoCream.copy(alpha = 0.64f),
                )
            }
        }

        // Indikator muat elegan di bawah layar (gelombang audio 3-batang + teks status)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 52.dp)
                .graphicsLayer { alpha = textProgress.value * 0.85f },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.height(14.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf(bar1, bar2, bar3).forEach { frac ->
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((14f * frac).dp)
                            .clip(CircleShape)
                            .background(MupaPalette.CoralPrimary),
                    )
                }
            }
            Text(
                text = if (isAppReady) "Siap memutar" else "Menyiapkan katalog & audio...",
                style = MaterialTheme.typography.labelMedium,
                color = MupaPalette.LogoCream.copy(alpha = 0.65f),
            )
        }
    }
}
