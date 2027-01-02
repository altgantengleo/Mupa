package com.xeno.mupa.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xeno.mupa.R
import com.xeno.mupa.core.designsystem.component.MupaSwitch
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.haptic.rememberMupaHaptics
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaHapticEnabled
import com.xeno.mupa.core.designsystem.theme.LocalMupaLookSpec
import com.xeno.mupa.core.designsystem.theme.LocalMupaMascotEnabled
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.mupaTr
import kotlinx.coroutines.launch

enum class MiyuPose(@DrawableRes val drawableRes: Int, val label: String) {
    CHIBI_SMUG(R.drawable.miyu_chibi_smug, "Miyu :3"),
    CHIBI_BOX(R.drawable.miyu_chibi_box, "Miyu Box"),
    HERO_PHONE(R.drawable.miyu_hero_phone, "Miyu Hero"),
    HERO_VINYL(R.drawable.miyu_hero_vinyl, "Miyu Vinyl"),
}

private fun localizedMiyuQuips(): List<String> = listOf(
    com.xeno.mupa.core.designsystem.theme.mupaText("Ketuk untuk ganti gaya · :3", "Tap to switch pose · :3", "点按切换造型 · :3"),
    com.xeno.mupa.core.designsystem.theme.mupaText("120 Hz mulus tanpa patah!", "Silky smooth 120 Hz!", "120 Hz 丝滑流畅！"),
    com.xeno.mupa.core.designsystem.theme.mupaText("Lagi muter lagu favoritmu~", "Spinning your favorites~", "正在播放你喜欢的歌~"),
    com.xeno.mupa.core.designsystem.theme.mupaText("Offline & unduhan aman!", "Offline & downloads ready!", "离线下载随时听！"),
    com.xeno.mupa.core.designsystem.theme.mupaText("Mupa by KOVA · Miyu siap!", "Mupa by KOVA · Miyu ready!", "Mupa by KOVA · Miyu 待命！"),
)

/**
 * Maskot anime asli Mupa ("Miyu") — bebas overlap, 100% animasi draw-phase (`graphicsLayer`):
 * - Cocok untuk Empty State (tanpa bubble mengambang yang menimpa teks/tombol).
 * - Bernapas lembut otomatis (nonaktif saat Performance/Thermal Saver).
 */
@Composable
fun MupaPoppingMascot(
    pose: MiyuPose,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    interactive: Boolean = true,
    quips: List<String> = localizedMiyuQuips(),
    ignoreGlobalToggle: Boolean = false,
    onTapQuip: ((String) -> Unit)? = null,
) {
    val mascotEnabled = LocalMupaMascotEnabled.current
    if (!ignoreGlobalToggle && !mascotEnabled) return

    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val hapticEnabled = LocalMupaHapticEnabled.current
    val haptics = rememberMupaHaptics(
        enabled = hapticEnabled,
        intensity = com.xeno.mupa.core.model.HapticIntensity.MID,
    )
    val scope = rememberCoroutineScope()
    val effectiveQuips = if (quips.isEmpty()) localizedMiyuQuips() else quips

    val allowIdleMotion = !appearance.isPerformanceMode && !isThermalSaver
    val entranceScale = remember { Animatable(0.90f) }
    val tapBounce = remember { Animatable(1f) }
    var quipIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        entranceScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    val idleBreath = if (allowIdleMotion) {
        val infinite = rememberInfiniteTransition(label = "miyuBreath")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "miyuBreathVal",
        )
    } else {
        null
    }

    Image(
        painter = painterResource(id = pose.drawableRes),
        contentDescription = pose.label,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                val b = idleBreath?.value ?: 0f
                val s = entranceScale.value * tapBounce.value * (1f + b * 0.015f)
                scaleX = s
                scaleY = s
                rotationZ = (b - 0.5f) * 1.1f
                transformOrigin = TransformOrigin(0.5f, 1.0f)
            }
            .then(
                if (interactive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        haptics.tick()
                        quipIndex = (quipIndex + 1) % effectiveQuips.size
                        onTapQuip?.invoke(effectiveQuips[quipIndex])
                        scope.launch {
                            tapBounce.snapTo(0.92f)
                            tapBounce.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.52f,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                            )
                        }
                    }
                } else {
                    Modifier
                },
            ),
    )
}

/**
 * Kartu banner maskot bergaya `ModuleStoreCard` Mochy:
 * - Tinggi lega (`108.dp`), Miyu duduk rata tepat di tepi bawah kartu (`Alignment.Bottom`, padding bawah `0.dp`)
 *   sehingga tepi bawah kartu memotong jaketnya dengan rapi tanpa kesan stiker melayang atau menimpa teks.
 */
@Composable
fun MiyuBannerCard(
    pose: MiyuPose,
    eyebrow: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 108.dp,
    ignoreGlobalToggle: Boolean = false,
) {
    val mascotEnabled = LocalMupaMascotEnabled.current
    if (!ignoreGlobalToggle && !mascotEnabled) return

    val lookSpec = LocalMupaLookSpec.current
    val shape = RoundedCornerShape(lookSpec.cardCornerDp)
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val allowIdleMotion = !appearance.isPerformanceMode && !isThermalSaver

    val idleBreath = if (allowIdleMotion) {
        val infinite = rememberInfiniteTransition(label = "miyuCardBreath")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "miyuCardBreathVal",
        )
    } else {
        null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.colorScheme.surfaceContainer,
                    ),
                ),
            )
            .border(
                width = if (lookSpec.outlineWidth > 0.dp) lookSpec.outlineWidth else 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.34f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Duduk rata di tepi bawah kartu (ala ModuleStoreCard Mochy — nol celah bawah, nol overlap)
        Image(
            painter = painterResource(id = pose.drawableRes),
            contentDescription = pose.label,
            contentScale = ContentScale.Fit,
            alignment = Alignment.BottomCenter,
            modifier = Modifier
                .align(Alignment.Bottom)
                .padding(top = 8.dp)
                .fillMaxHeight()
                .width(92.dp)
                .graphicsLayer {
                    val b = idleBreath?.value ?: 0f
                    val s = 1f + b * 0.014f
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 1.0f)
                },
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = eyebrow.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Sakelar maskot. Selama menyala, mengetuk Miyu mengganti posenya. */
@Composable
fun MiyuShowcaseBanner(isOn: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalMupaLookSpec.current
    val haptics = LocalMupaHaptics.current
    val shape = RoundedCornerShape(look.cardCornerDp)
    var pose by remember { mutableIntStateOf(0) }
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.surfaceContainer)))
            .border(look.outlineWidth.coerceAtLeast(1.dp), MaterialTheme.colorScheme.primary.copy(alpha = 0.36f), shape)
            .toggleable(isOn, role = Role.Switch) {
                haptics.click()
                onChange(it)
            }
            .animateContentSize(MupaMotion.spatialDefaultSpring())
            .height(if (isOn) 114.dp else 68.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (isOn) {
            Image(
                painterResource(MiyuPose.entries[pose].drawableRes),
                contentDescription = MiyuPose.entries[pose].label,
                modifier = Modifier
                    .align(Alignment.Bottom)
                    .padding(top = 8.dp)
                    .fillMaxHeight()
                    .width(88.dp)
                    .clickable(interactionSource = null, indication = null, onClickLabel = mupaTr(id = "Ganti pose", en = "Change pose", zh = "切换造型")) {
                        haptics.tick()
                        pose = (pose + 1) % MiyuPose.entries.size
                    },
                alignment = Alignment.BottomCenter,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                mupaTr(id = "Maskot Miyu :3", en = "Miyu Mascot :3", zh = "Miyu 吉祥物 :3"),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                if (isOn) {
                    mupaTr(id = "Menemani di halaman yang masih kosong. Ketuk Miyu!", en = "Keeps you company on empty pages. Tap Miyu!", zh = "在空白页面陪伴你。点点 Miyu！")
                } else {
                    mupaTr(id = "Sedang disembunyikan", en = "Hidden for now", zh = "已隐藏")
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MupaSwitch(isOn)
    }
}
