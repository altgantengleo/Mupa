package com.xeno.mupa.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.xeno.mupa.data.pulse.MupaAdminBridge
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.xeno.mupa.BuildConfig
import java.io.File
import com.xeno.mupa.core.designsystem.component.MupaArtworkBox
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.MupaHairlineDivider
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.component.mupaSmoothScrollToTop
import com.xeno.mupa.core.designsystem.component.MupaBrandMark
import com.xeno.mupa.core.designsystem.component.MupaFilterChip
import com.xeno.mupa.core.designsystem.component.MupaFilterSheet
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaRankedTrackRow
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaSectionHeader
import com.xeno.mupa.core.designsystem.component.MupaSegmentedTabs
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaStatTile
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.MupaWeeklyBarChart
import com.xeno.mupa.core.designsystem.component.mupaPress3D
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

/** Kotak kategori Pengaturan ringkas — Soft Glass borderless (dipertahankan untuk kompatibilitas). */
@Composable
internal fun SettingsCategoryBox(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val accent = MaterialTheme.colorScheme.primary
    val tonalFill = mupaAppleTonalFill()
    Column(
        modifier = modifier
            .heightIn(min = 112.dp)
            .clip(cardShape)
            .background(tonalFill)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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

