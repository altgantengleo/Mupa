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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.xeno.mupa.core.designsystem.component.MupaLogoGlyph
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Golden Editorial Splash Screen Mupa (v5.6.1):
 * - Fase 1: Ikon Mupa muncul tenang di tengah dengan cincin cahaya ember berputar halus.
 * - Fase 2: Bila ada riwayat lagu terakhir, lingkaran ikon Mupa ber-morph & memekar mulus
 *   menjadi sampul album lagu terakhir lengkap dengan judul & progress bar terakhir,
 *   lalu meluruh bersih masuk ke Beranda (0 kedipan, tanpa bounce).
 */
@Composable
fun MupaSplashOverlay(
    isAppReady: Boolean,
    lastTrack: Track? = null,
    lastProgressFraction: Float = 0f,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val logoProgress = remember { Animatable(0f) }
    val morphToCover = remember { Animatable(0f) }
    val textProgress = remember { Animatable(0f) }
    val glowProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val hasLastCover = !lastTrack?.artworkUrl.isNullOrBlank()

    val infinite = rememberInfiniteTransition(label = "splashAmbient")
    val ringRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "splashRingRot",
    )

    LaunchedEffect(Unit) {
        launch {
            glowProgress.animateTo(1f, animationSpec = MupaMotion.emphasizedTween(460))
        }
        launch {
            logoProgress.animateTo(1f, animationSpec = MupaMotion.emphasizedTween(340))
        }
        delay(100L)
        textProgress.animateTo(1f, animationSpec = MupaMotion.emphasizedTween(300))
    }

    LaunchedEffect(isAppReady, hasLastCover) {
        if (!isAppReady) return@LaunchedEffect
        if (hasLastCover) {
            // Fase 2: Morph halus dari Ikon Mupa -> Sampul Album lagu terakhir
            delay(200L)
            morphToCover.animateTo(1f, animationSpec = MupaMotion.emphasizedTween(360))
            delay(260L)
        } else {
            delay(240L)
        }
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = MupaMotion.standardTween(260),
        )
        onFinished()
    }

    val exitVal = exitProgress.value
    val masterAlpha = (1f - exitVal).coerceIn(0f, 1f)
    val masterScale = 1f + 0.03f * exitVal
    val morph = morphToCover.value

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
                    val maxR = size.minDimension * (0.48f + 0.22f * g)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MupaPalette.CoralPrimary.copy(alpha = 0.24f * g),
                                MupaPalette.WarmAmber.copy(alpha = 0.10f * g),
                                Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = maxR,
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
            val cornerDp = (56f - 32f * morph).dp
            val containerShape = RoundedCornerShape(cornerDp)
            val boxSizeDp = (108f + 24f * morph).dp

            Box(
                modifier = Modifier
                    .size(boxSizeDp)
                    .graphicsLayer {
                        alpha = lp
                        val s = 0.88f + 0.12f * lp
                        scaleX = s
                        scaleY = s
                    }
                    .drawBehind {
                        val ringAlpha = (1f - morph * 0.75f).coerceIn(0f, 1f)
                        if (ringAlpha > 0.02f) {
                            rotate(ringRotation) {
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            MupaPalette.CoralPrimary.copy(alpha = 0.78f * ringAlpha),
                                            MupaPalette.WarmAmber.copy(alpha = 0.55f * ringAlpha),
                                            Color.Transparent,
                                        ),
                                    ),
                                    radius = size.minDimension * 0.5f - 2.dp.toPx(),
                                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        }
                    }
                    .padding(6.dp)
                    .clip(containerShape)
                    .background(Color(0xFF1F1F26))
                    .border(1.dp, Color.White.copy(alpha = 0.10f + 0.08f * morph), containerShape),
                contentAlignment = Alignment.Center,
            ) {
                // Layer 1: Ikon Mupa (meluruh saat morph -> cover)
                Box(
                    modifier = Modifier.graphicsLayer {
                        alpha = (1f - morph * 1.25f).coerceIn(0f, 1f)
                        val s = 1f - 0.16f * morph
                        scaleX = s
                        scaleY = s
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    MupaLogoGlyph(size = 60.dp)
                }

                // Layer 2: Sampul Album Lagu Terakhir (memekar masuk saat morph)
                if (hasLastCover) {
                    AsyncImage(
                        model = lastTrack?.artworkUrl,
                        contentDescription = lastTrack?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = morph
                                val s = 1.14f - 0.14f * morph
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val tp = textProgress.value
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .padding(horizontal = 32.dp)
                    .graphicsLayer {
                        alpha = tp
                        translationY = (1f - tp) * 12f
                    },
            ) {
                Text(
                    text = "mupa",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                    ),
                    color = MupaPalette.LogoCream,
                )

                if (hasLastCover && lastTrack != null && morph > 0.15f) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.graphicsLayer { alpha = morph },
                    ) {
                        Text(
                            text = "${lastTrack.title} · ${lastTrack.artistName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MupaPalette.LogoCream.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // Mini progress bar riwayat lagu terakhir
                        if (lastProgressFraction > 0.005f) {
                            Box(
                                modifier = Modifier
                                    .width(136.dp)
                                    .height(3.dp)
                                    .clip(MupaRadii.Pill)
                                    .background(Color.White.copy(alpha = 0.14f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(lastProgressFraction.coerceIn(0.02f, 1f))
                                        .height(3.dp)
                                        .clip(MupaRadii.Pill)
                                        .background(MupaPalette.CoralPrimary),
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Musik tenang, tanpa batas", "Calm music, without limits", "静谧音乐，无界随行"),
                        style = MaterialTheme.typography.bodySmall.copy(letterSpacing = 0.45.sp),
                        color = MupaPalette.LogoCream.copy(alpha = 0.62f),
                    )
                }
            }
        }
    }
}
