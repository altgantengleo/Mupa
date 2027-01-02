package com.xeno.mupa.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset

/** Baris kategori Pengaturan iOS 26 / Soft Glass borderless (ikon bulat tonal lembut + judul + ringkasan + chevron). */
@Composable
internal fun SettingsCategoryRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .mupaTactilePress(interaction, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interaction,
                    indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f),
                modifier = Modifier.size(20.dp),
            )
        }
        if (showDivider) {
            MupaHairlineDivider(startIndent = 68.dp)
        }
    }
}

@Composable
internal fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val tonalFill = mupaAppleTonalFill()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(tonalFill)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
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
        trailing()
    }
}

/** Pratinjau visual Permukaan Melayang Mini Player & Bar Bawah (Solid / Frosted / iOS Liquid Glass). */
@Composable
internal fun SurfaceStylePreviewStrip(
    selectedStyle: GlassStyle,
    selectedTheme: MupaThemePreset,
    isOled: Boolean,
    crystalFrostIntensity: Float = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.DEFAULT_FROST,
    crystalTintIntensity: Float = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.DEFAULT_TINT,
    crystalGlareProtection: Float = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.DEFAULT_GLARE_PROTECTION,
) {
    val spec = selectedTheme.paletteSpec()
    val styleLabel = when (selectedStyle) {
        GlassStyle.SOLID -> "Solid"
        GlassStyle.CRYSTAL -> "Frosted"
        GlassStyle.LIQUID_PLUS -> "Liquid Glass"
    }
    val safeFrost = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.sanitize(crystalFrostIntensity)
    val safeTint = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.sanitize(crystalTintIntensity)
    val safeGlare = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.sanitize(crystalGlareProtection)
    val crystalPreviewBlurDp = (com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.blurRadiusDp(safeFrost) * 0.45f).dp
    val crystalBaseVeil = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.baseVeilAlpha(
        tintIntensity = safeTint,
        adaptiveLuminance = if (isOled) 0.28f else 0.62f,
    )
    val crystalProtectedWhiteLuma = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.simulateGlareProtectedLuma(
        backdropLuma = 1.0f,
        tintLuma = 0.02f,
        baseVeil = crystalBaseVeil,
        glareProtection = safeGlare,
        isOled = isOled,
    )
    // Semakin tinggi proteksi silau & tint -> semakin rendah silau putih yang tembus ke teks putih di dalam pil
    val crystalPreviewVeil = (1f - crystalProtectedWhiteLuma).coerceIn(0.20f, 0.94f)
    val crystalSheen = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.sheenMultiplier(safeFrost)

    val stripBackdropBrush = if (isOled) {
        Brush.horizontalGradient(
            if (selectedStyle == GlassStyle.CRYSTAL) {
                listOf(Color.Black, Color(0xFF282E3D), Color(0xFFDDE4F2).copy(alpha = 0.65f), Color(0xFF101010))
            } else {
                listOf(Color.Black, Color(0xFF101010))
            },
        )
    } else {
        Brush.horizontalGradient(
            if (selectedStyle == GlassStyle.CRYSTAL) {
                listOf(
                    spec.previewBgStart,
                    spec.primary.copy(alpha = 0.72f),
                    Color.White.copy(alpha = 0.92f),
                    spec.secondary.copy(alpha = 0.68f),
                    spec.previewBgEnd,
                )
            } else {
                listOf(
                    spec.previewBgStart,
                    spec.primary.copy(alpha = 0.55f),
                    spec.secondary.copy(alpha = 0.50f),
                    spec.previewBgEnd,
                )
            },
        )
    }

    val pillBrush = when {
        selectedStyle == GlassStyle.SOLID && isOled -> Brush.verticalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF0A0A0A)))
        selectedStyle == GlassStyle.SOLID -> Brush.verticalGradient(
            listOf(spec.solidGlassTop, spec.solidGlassBase),
        )
        selectedStyle == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            listOf(
                (if (isOled) Color(0xFF0E1118) else spec.crystalGlassTint).copy(alpha = (crystalPreviewVeil * 0.92f).coerceIn(0.18f, 0.90f)),
                (if (isOled) Color(0xFF080A0E) else spec.surface1).copy(alpha = (crystalPreviewVeil * 0.98f).coerceIn(0.24f, 0.94f)),
            ),
        )
        else -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color.White.copy(alpha = 0.36f),
                0.14f to Color.White.copy(alpha = 0.14f),
                0.52f to Color(0xFF141822).copy(alpha = 0.14f),
                0.86f to Color(0xFF10141D).copy(alpha = 0.12f),
                1.0f to Color.White.copy(alpha = 0.18f),
            ),
        )
    }
    val pillBorderBrush = when {
        selectedStyle == GlassStyle.LIQUID_PLUS -> Brush.linearGradient(
            listOf(
                Color.White.copy(alpha = 0.82f),
                Color.White.copy(alpha = 0.18f),
                Color(0xFFDDF4FF).copy(alpha = 0.32f),
                Color.White.copy(alpha = 0.58f),
            ),
        )
        selectedStyle == GlassStyle.CRYSTAL -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = (0.44f * crystalSheen).coerceIn(0.24f, 0.68f)),
                Color.White.copy(alpha = (0.12f * crystalSheen).coerceIn(0.06f, 0.24f)),
            ),
        )
        else -> Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.14f),
                Color.White.copy(alpha = 0.05f),
            ),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(stripBackdropBrush),
        contentAlignment = Alignment.Center,
    ) {
        if (selectedStyle == GlassStyle.CRYSTAL) {
            // Pola garis tajam di belakang kaca agar slider Intensitas Frost (blur 8–28dp) langsung terasa secara visual!
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .fillMaxHeight()
                        .background(spec.primary.copy(alpha = 0.65f)),
                )
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = if (isOled) 0.58f else 0.90f)),
                )
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .fillMaxHeight()
                        .background(spec.secondary.copy(alpha = 0.65f)),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .height(40.dp)
                .clip(MupaRadii.Pill)
                .border(if (selectedStyle == GlassStyle.LIQUID_PLUS) 1.35.dp else 1.dp, pillBorderBrush, MupaRadii.Pill),
            contentAlignment = Alignment.Center,
        ) {
            if (selectedStyle == GlassStyle.CRYSTAL && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Pratinjau blur frost nyata di dalam pil (API 31+)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .blur(crystalPreviewBlurDp)
                        .background(stripBackdropBrush),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .fillMaxHeight()
                                .background(spec.primary.copy(alpha = 0.72f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .fillMaxHeight()
                                .background(Color.White.copy(alpha = (crystalProtectedWhiteLuma * 1.15f).coerceIn(0.10f, 0.95f))),
                        )
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .fillMaxHeight()
                                .background(spec.secondary.copy(alpha = 0.72f)),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(pillBrush),
            )
            if (selectedStyle == GlassStyle.CRYSTAL) {
                // Satin sheen atas proporsional terhadap slider Frost
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = (0.20f * crystalSheen).coerceIn(0.08f, 0.30f)),
                                0.45f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = (0.12f + safeGlare * 0.10f).coerceAtMost(0.24f)),
                            ),
                        ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(spec.primary),
                    )
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr(
                            "Mini Player · $styleLabel",
                            "Mini Player · $styleLabel",
                            "迷你播放器 · $styleLabel",
                        ),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(spec.secondary.copy(alpha = 0.85f)),
                )
            }
        }
    }
}

