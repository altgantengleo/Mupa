package com.xeno.mupa.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.AutoFixHigh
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
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.lookSpec
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.Artist
import com.xeno.mupa.core.model.AudioSourceType
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.HapticIntensity
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.SearchRegion
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.Track
import com.xeno.mupa.core.model.UserPreferences
import com.xeno.mupa.data.stats.ListeningStatsSnapshot
import com.xeno.mupa.performance.FlagshipHardwareProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * Layar Pengaturan terpisah (Fase 2S — D & N7):
 * 5 grup: Tampilan, Pemutaran, Pustaka, Data, Tentang.
 * Setiap baris: judul 16sp, deskripsi maks 2 baris, kontrol kanan. Hanya kontrol yang benar-benar bekerja.
 */
import androidx.compose.foundation.lazy.LazyListScope

internal fun LazyListScope.settingsAppearanceItems(
    preferences: UserPreferences,
    themePrimary: Color,
    themePrimaryTint: Color,
    onGlassStyleChange: (GlassStyle) -> Unit,
    onCrystalGlassTuningChange: (Float, Float, Float, Boolean) -> Unit = { _, _, _, _ -> },
    onThemePresetChange: (MupaThemePreset) -> Unit,
    onMascotEnabledChange: (Boolean) -> Unit,
    onAppIconStyleChange: (com.xeno.mupa.core.model.MupaAppIconStyle) -> Unit,
    onFullPlayerStyleChange: (FullPlayerStyle) -> Unit,
    onTopSheetStyleChange: (TopSheetStyle) -> Unit,
    onAppLanguageChange: (com.xeno.mupa.core.model.MupaAppLanguage) -> Unit,
    onOledModeChange: (Boolean) -> Unit,
    onUltraDynamicChange: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onSplashScreenEnabledChange: (Boolean) -> Unit,
) {
    item(key = "group_app_language") {
            val mupaStrings = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
            SettingsGroupCard(title = mupaStrings.languageTitle) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = mupaStrings.languageSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.xeno.mupa.core.model.MupaAppLanguage.entries.forEach { lang ->
                            val selected = preferences.appLanguage == lang
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MupaRadii.Pill)
                                    .background(
                                        if (selected) themePrimary.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) themePrimary.copy(alpha = 0.60f)
                                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                        shape = MupaRadii.Pill,
                                    )
                                    .clickable { onAppLanguageChange(lang) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = lang.nativeLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    color = if (selected) themePrimary else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        item(key = "group_themes") {
            SettingsGroupCard(title = mupaTr("Themes", "Themes", "主题")) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mupaTr("Tema Warna", "Color Theme", "色彩主题"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val presetDesc = when (preferences.themePreset) {
                            MupaThemePreset.AMBER -> mupaTr("Warna utama Mupa — koral hangat & arang obsidian", "Mupa signature — warm coral & obsidian charcoal", "Mupa 经典配色 — 暖珊瑚与黑曜炭")
                            MupaThemePreset.LIQUID -> mupaTr("Estetika iOS obsidian & kilau kristal jernih", "iOS obsidian aesthetic & crystal-clear sheen", "iOS 黑曜美学与清透晶亮光泽")
                            MupaThemePreset.FROSTED -> mupaTr("Nuansa salju sejuk, slate & kaca buram", "Cool snow tones, slate & frosted glass", "冷调霜雪、石板灰与磨砂玻璃")
                            MupaThemePreset.TERMINAL_CRT -> mupaTr("Terminal fosfor hijau, sudut tajam, font monospace & lirik TTY0", "Green phosphor terminal, sharp corners, monospace & TTY0 lyrics", "绿色荧光终端、直角边框、等宽字体与 TTY0 歌词")
                            MupaThemePreset.MANGA_INK -> mupaTr("Panel komik hitam-putih tegas, border 1.5dp & halftone", "Bold B&W comic panels, 1.5dp border & halftone", "黑白漫画分镜、1.5dp 描边与网点纹理")
                            MupaThemePreset.ANALOG_WALKMAN -> mupaTr("Titanium brushed, aksen LCD amber & film grain Hi-Fi", "Brushed titanium, amber LCD accents & Hi-Fi grain", "拉丝钛金属、琥珀 LCD 点缀与 Hi-Fi 胶片颗粒")
                            MupaThemePreset.MIYU_EDITION -> mupaTr("Edisi resmi maskot Miyu — obsidian, silver & koral", "Official Miyu mascot edition — obsidian, silver & coral", "Miyu 吉祥物限定版 — 黑曜、银灰与珊瑚")
                        }
                        Text(
                            text = mupaTr(
                                "Saat ini: ${preferences.themePreset.displayName} · $presetDesc",
                                "Current: ${preferences.themePreset.displayName} · $presetDesc",
                                "当前：${preferences.themePreset.displayName} · $presetDesc",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // 7 Whole-App Look Themes (Grid 2 kolom dengan pratinjau geometri & karakter nyata)
                    val themeRows = remember { MupaThemePreset.entries.chunked(2) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        themeRows.forEach { rowPresets ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                rowPresets.forEach { preset ->
                                    val spec = preset.paletteSpec()
                                    val presetLook = preset.lookSpec()
                                    val isSelected = preferences.themePreset == preset
                                    val isLiquidPreset = preset == MupaThemePreset.LIQUID
                                    val isTerminal = preset == MupaThemePreset.TERMINAL_CRT
                                    val isManga = preset == MupaThemePreset.MANGA_INK
                                    val isWalkman = preset == MupaThemePreset.ANALOG_WALKMAN
                                    val isMiyu = preset == MupaThemePreset.MIYU_EDITION
                                    val cardShape = RoundedCornerShape(
                                        when {
                                            isTerminal -> 3.dp
                                            isManga -> 5.dp
                                            isWalkman -> 7.dp
                                            else -> 14.dp
                                        },
                                    )
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(cardShape)
                                            .background(
                                                when {
                                                    isTerminal -> Brush.verticalGradient(listOf(spec.background, spec.surface1))
                                                    isManga -> Brush.verticalGradient(listOf(spec.surface1, spec.background))
                                                    isLiquidPreset && isSelected -> Brush.verticalGradient(
                                                        listOf(
                                                            Color.White.copy(alpha = 0.16f),
                                                            Color(0xFF171B26).copy(alpha = 0.62f),
                                                            Color.White.copy(alpha = 0.08f),
                                                        ),
                                                    )
                                                    isSelected -> Brush.verticalGradient(listOf(spec.surface2, spec.surface1))
                                                    else -> Brush.verticalGradient(
                                                        listOf(
                                                            spec.surface1.copy(alpha = 0.70f),
                                                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                                                        ),
                                                    )
                                                },
                                            )
                                            .border(
                                                width = when {
                                                    isSelected -> 1.6.dp
                                                    isManga -> 1.3.dp
                                                    else -> 1.dp
                                                },
                                                brush = if (isLiquidPreset && isSelected) {
                                                    Brush.linearGradient(
                                                        listOf(
                                                            Color.White.copy(alpha = 0.80f),
                                                            Color.White.copy(alpha = 0.18f),
                                                            Color(0xFFDDF4FF).copy(alpha = 0.45f),
                                                            Color.White.copy(alpha = 0.60f),
                                                        ),
                                                    )
                                                } else {
                                                    val borderColor = when {
                                                        isSelected -> spec.primary
                                                        isTerminal -> spec.primary.copy(alpha = 0.52f)
                                                        isManga -> Color.White.copy(alpha = 0.58f)
                                                        isWalkman -> spec.primary.copy(alpha = 0.36f)
                                                        else -> MaterialTheme.colorScheme.outlineVariant
                                                    }
                                                    Brush.linearGradient(listOf(borderColor, borderColor))
                                                },
                                                shape = cardShape,
                                            )
                                            .clickable { onThemePresetChange(preset) }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    ) {
                                        if (isMiyu) {
                                            androidx.compose.foundation.Image(
                                                painter = androidx.compose.ui.res.painterResource(id = com.xeno.mupa.R.drawable.miyu_chibi_smug),
                                                contentDescription = "Miyu",
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(spec.surface2)
                                                    .border(1.dp, spec.primary.copy(alpha = 0.7f), CircleShape),
                                            )
                                        } else {
                                            val swatchShape = if (presetLook.usesSharpGeometry) RoundedCornerShape(3.dp) else CircleShape
                                            Box(
                                                modifier = Modifier
                                                    .size(26.dp)
                                                    .clip(swatchShape)
                                                    .background(
                                                        when {
                                                            isTerminal -> Brush.verticalGradient(listOf(spec.background, spec.surface2))
                                                            isManga -> Brush.linearGradient(listOf(Color.Black, Color(0xFF1A1A20)))
                                                            isLiquidPreset -> Brush.linearGradient(
                                                                listOf(
                                                                    Color.White.copy(alpha = 0.92f),
                                                                    Color(0xFFAADFFF).copy(alpha = 0.72f),
                                                                    Color(0xFF283244),
                                                                ),
                                                            )
                                                            else -> Brush.linearGradient(listOf(spec.primary, spec.secondary))
                                                        },
                                                    )
                                                    .border(
                                                        width = if (isManga || isTerminal) 1.2.dp else 1.dp,
                                                        color = if (isTerminal) spec.primary else spec.liquidRimAccent.copy(alpha = 0.75f),
                                                        shape = swatchShape,
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                when {
                                                    isSelected -> Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = if (isTerminal || isManga) spec.primary else MupaPalette.LogoCharcoal,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                    isTerminal -> Text(
                                                        text = ">_",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                        ),
                                                        color = spec.primary,
                                                    )
                                                    isManga -> Box(
                                                        modifier = Modifier
                                                            .size(8.dp)
                                                            .clip(CircleShape)
                                                            .background(spec.secondary),
                                                    )
                                                }
                                            }
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = preset.displayName,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                    fontFamily = if (isTerminal) androidx.compose.ui.text.font.FontFamily.Monospace else MaterialTheme.typography.labelLarge.fontFamily,
                                                ),
                                                color = if (isTerminal) spec.primary else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val tagLabel = when (preset) {
                                                MupaThemePreset.TERMINAL_CRT -> "Mono · TTY0"
                                                MupaThemePreset.MANGA_INK -> mupaTr("Komik · 1.5dp", "Comic · 1.5dp", "漫画 · 1.5dp")
                                                MupaThemePreset.ANALOG_WALKMAN -> "Hi-Fi · Grain"
                                                MupaThemePreset.MIYU_EDITION -> mupaTr("Maskot :3", "Mascot :3", "吉祥物 :3")
                                                MupaThemePreset.LIQUID -> "Glass iOS"
                                                MupaThemePreset.FROSTED -> mupaTr("Slate Sejuk", "Cool Slate", "冷灰磨砂")
                                                MupaThemePreset.AMBER -> "Flagship"
                                            }
                                            Text(
                                                text = tagLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                                if (rowPresets.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Maskot Anime Miyu & Pilihan Ikon Aplikasi
                    com.xeno.mupa.ui.components.MiyuShowcaseBanner(
                        mascotEnabled = preferences.mascotEnabled,
                        onToggleMascot = { onMascotEnabledChange(!preferences.mascotEnabled) },
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = mupaTr("Ikon Aplikasi", "App Icon", "应用图标"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            com.xeno.mupa.core.model.MupaAppIconStyle.entries.forEach { iconStyle ->
                                val isIconSelected = preferences.appIconStyle == iconStyle
                                val tileShape = RoundedCornerShape(12.dp)
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(tileShape)
                                        .background(
                                            if (isIconSelected) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                            },
                                        )
                                        .border(
                                            width = if (isIconSelected) 1.5.dp else 1.dp,
                                            color = if (isIconSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            },
                                            shape = tileShape,
                                        )
                                        .clickable { onAppIconStyleChange(iconStyle) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val previewBg = when (iconStyle) {
                                        com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_CORAL -> Color(0xFFFF5A3C)
                                        else -> Color(0xFF16161A)
                                    }
                                    val previewDrawable = when (iconStyle) {
                                        com.xeno.mupa.core.model.MupaAppIconStyle.CLASSIC -> com.xeno.mupa.R.drawable.ic_launcher_foreground
                                        else -> com.xeno.mupa.R.drawable.ic_launcher_miyu_foreground
                                    }
                                    val localizedIconName = when (iconStyle) {
                                        com.xeno.mupa.core.model.MupaAppIconStyle.CLASSIC -> mupaTr("Mupa Klasik", "Mupa Classic", "Mupa 经典")
                                        com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_DARK -> "Miyu Dark"
                                        com.xeno.mupa.core.model.MupaAppIconStyle.MIYU_CORAL -> "Miyu Coral"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(previewBg)
                                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        androidx.compose.foundation.Image(
                                            painter = androidx.compose.ui.res.painterResource(id = previewDrawable),
                                            contentDescription = localizedIconName,
                                            modifier = Modifier.size(36.dp),
                                        )
                                    }
                                    Text(
                                        text = localizedIconName,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isIconSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isIconSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "group_appearance") {
            SettingsGroupCard(title = mupaTr("Tampilan", "Appearance", "外观")) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mupaTr("Permukaan Melayang", "Floating Surfaces", "悬浮材质"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = when (preferences.glassStyle) {
                                GlassStyle.SOLID -> mupaTr("Mini Player & Bar Bawah: Solid — satin tenang mengikuti palet tema.", "Mini Player & Nav Bar: Solid — calm satin matching your theme.", "迷你播放器与底栏：纯色缎面，随主题色调变化。")
                                GlassStyle.CRYSTAL -> mupaTr("Mini Player & Bar Bawah: Frosted — kaca buram matte dengan blur lembut.", "Mini Player & Nav Bar: Frosted — matte glass with soft blur.", "迷你播放器与底栏：磨砂雾面玻璃，柔和模糊。")
                                GlassStyle.LIQUID_PLUS -> mupaTr("Mini Player & Bar Bawah: Liquid — iOS Liquid Glass bening, kilau cembung & tepian spekular.", "Mini Player & Nav Bar: Liquid — clear iOS Liquid Glass with convex sheen & specular rim.", "迷你播放器与底栏：通透液态玻璃，凸面光泽与高光边缘。")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    SurfaceStylePreviewStrip(
                        selectedStyle = preferences.glassStyle,
                        selectedTheme = preferences.themePreset,
                        isOled = preferences.isOledMode,
                        crystalFrostIntensity = preferences.crystalFrostIntensity,
                        crystalTintIntensity = preferences.crystalTintIntensity,
                        crystalGlareProtection = preferences.crystalGlareProtection,
                    )

                    MupaSegmentedTabs(
                        items = listOf("Solid", "Frosted", "Liquid"),
                        selectedIndex = GlassStyle.entries.indexOf(preferences.glassStyle).coerceIn(0, 2),
                        onSelect = { idx ->
                            GlassStyle.entries.getOrNull(idx)?.let(onGlassStyleChange)
                        },
                    )

                    AnimatedVisibility(
                        visible = preferences.glassStyle == GlassStyle.CRYSTAL,
                        enter = expandVertically(animationSpec = MupaMotion.standardTween(260)) + fadeIn(MupaMotion.standardTween(220)),
                        exit = shrinkVertically(animationSpec = MupaMotion.standardTween(220)) + fadeOut(MupaMotion.standardTween(160)),
                    ) {
                        CrystalGlassFineTunerPanel(
                            frostIntensity = preferences.crystalFrostIntensity,
                            tintIntensity = preferences.crystalTintIntensity,
                            glareProtection = preferences.crystalGlareProtection,
                            themePrimary = themePrimary,
                            themePrimaryTint = themePrimaryTint,
                            onTuningChange = onCrystalGlassTuningChange,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Gaya Pemutar Penuh: Mupa Aura (gaya khas Mupa) vs Full Bleed (sampul penuh tepi-ke-tepi)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mupaTr("Mode Pemutar Penuh", "Full Player Style", "全屏播放器样式"),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val fullPlayerDesc = when (preferences.fullPlayerStyle) {
                            FullPlayerStyle.MUPA_AURA -> mupaTr("Gaya khas Mupa — sampul berbingkai presisi dengan aura Ultra Dynamic", "Mupa signature — framed cover with Ultra Dynamic aura", "Mupa 标志样式 — 精致方框封面配动态光晕")
                            FullPlayerStyle.FULL_BLEED -> mupaTr("Sampul penuh tepi-ke-tepi meleleh mulus ke panel kontrol", "Edge-to-edge artwork melting seamlessly into controls", "全屏铺满封面，柔和融入底部控制区")
                            FullPlayerStyle.VINYL_TURNTABLE -> mupaTr("Piringan hitam raksasa di sisi kiri dengan kilau statis & tonearm progresif 120 Hz", "Oversized left-side vinyl disc with sheen & progressive 120 Hz tonearm", "左侧大黑胶唱片配光泽与 120 Hz 渐进唱臂")
                        }
                        Text(
                            text = "${preferences.fullPlayerStyle.displayName} · $fullPlayerDesc",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    MupaSegmentedTabs(
                        items = FullPlayerStyle.entries.map { it.displayName },
                        selectedIndex = FullPlayerStyle.entries.indexOf(preferences.fullPlayerStyle)
                            .coerceIn(0, FullPlayerStyle.entries.lastIndex),
                        onSelect = { idx ->
                            FullPlayerStyle.entries.getOrNull(idx)?.let(onFullPlayerStyleChange)
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Gaya Top Sheet / Bilah Status atas: Fade Hitam vs Blur
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Top Sheet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val topSheetDesc = when (preferences.topSheetStyle) {
                            TopSheetStyle.FADE_BLACK -> mupaTr("Gradasi gelap ringkas di bilah status — super hemat baterai", "Compact dark gradient under status bar — ultra battery-friendly", "状态栏下方简约暗色渐变 — 极低功耗")
                            TopSheetStyle.BLUR -> mupaTr("Efek blur progresif lembut di bilah status", "Soft progressive blur under status bar", "状态栏下方柔和渐进模糊")
                        }
                        Text(
                            text = topSheetDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    MupaSegmentedTabs(
                        items = TopSheetStyle.entries.map {
                            when (it) {
                                TopSheetStyle.FADE_BLACK -> mupaTr("Fade Hitam", "Black Fade", "纯黑渐变")
                                TopSheetStyle.BLUR -> mupaTr("Blur", "Blur", "模糊")
                            }
                        },
                        selectedIndex = TopSheetStyle.entries.indexOf(preferences.topSheetStyle)
                            .coerceIn(0, TopSheetStyle.entries.lastIndex),
                        onSelect = { idx ->
                            TopSheetStyle.entries.getOrNull(idx)?.let(onTopSheetStyleChange)
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MupaSettingRow(
                    title = "Ultra Dynamic",
                    subtitle = mupaTr(
                        "Latar & kilau warna mengikuti palet sampul lagu secara halus",
                        "Background & glow softly adapt to the album cover palette",
                        "背景与光晕随专辑封面色彩柔和变化",
                    ),
                    checked = preferences.isAuroraEnabled,
                    onCheckedChange = onUltraDynamicChange,
                    enabled = true,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MupaSettingRow(
                    title = mupaTr("Mode OLED", "OLED Mode", "OLED 纯黑模式"),
                    subtitle = mupaTr(
                        "Latar dasar hitam pekat #000000 — Liquid Glass, blur & warna dinamis tetap aktif",
                        "Pure #000000 black base — Liquid Glass, blur & dynamic colors stay active",
                        "纯黑 #000000 底色 — 液态玻璃、模糊与动态色彩保持开启",
                    ),
                    checked = preferences.isOledMode,
                    onCheckedChange = onOledModeChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MupaSettingRow(
                    title = mupaTr("Mode Performa", "Performance Mode", "性能模式"),
                    subtitle = mupaTr(
                        "Hemat baterai & GPU: latar statis tanpa blur atau drift",
                        "Save battery & GPU: static background without blur or drift",
                        "省电与降载 GPU：静态背景，关闭模糊与光晕漂移",
                    ),
                    checked = preferences.isPerformanceMode,
                    onCheckedChange = onPerformanceModeChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MupaSettingRow(
                    title = "Splash Screen",
                    subtitle = mupaTr(
                        "Tampilkan animasi pembuka saat masuk; jika mati langsung ke aplikasi",
                        "Show opening animation on launch; turn off to enter immediately",
                        "启动时显示开屏动画；关闭后直接进入应用",
                    ),
                    checked = preferences.splashScreenEnabled,
                    onCheckedChange = onSplashScreenEnabledChange,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                val widgetCtx = LocalContext.current
                var widgetPinFeedback by remember { mutableStateOf<String?>(null) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = mupaTr("Widget Layar Utama", "Home Screen Widgets", "桌面小组件"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = widgetPinFeedback
                            ?: mupaTr(
                                "Pasang widget ambient Mupa yang ikut warna sampul album langsung ke beranda HP.",
                                "Pin an ambient Mupa widget matching your album cover right to your home screen.",
                                "将随专辑封面变色的 Mupa 氛围小组件添加到手机桌面。",
                            ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.entries.forEach { size ->
                            val sizeLabel = when (size) {
                                com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.CARD_4X2 -> mupaTr("4×2 Kartu", "4×2 Card", "4×2 卡片")
                                com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.BAR_4X1 -> mupaTr("4×1 Bar", "4×1 Bar", "4×1 长条")
                                com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize.COMPACT_2X2 -> mupaTr("2×2 Kompak", "2×2 Compact", "2×2 紧凑")
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MupaRadii.Pill)
                                    .background(themePrimaryTint)
                                    .border(1.dp, themePrimary.copy(alpha = 0.30f), MupaRadii.Pill)
                                    .clickable {
                                        val ok = com.xeno.mupa.widget.MupaWidgetUpdater.requestPinWidget(widgetCtx, size)
                                        widgetPinFeedback = if (ok) {
                                            mupaText(
                                                "Konfirmasi pemasangan widget ${size.label} di launcher.",
                                                "Confirm placing the $sizeLabel widget on your launcher.",
                                                "请在桌面确认添加 $sizeLabel 小组件。",
                                            )
                                        } else {
                                            mupaText(
                                                "Launcher belum mendukung pin otomatis — tambahkan lewat menu Widget HP.",
                                                "Auto-pin isn't supported by this launcher — add it from your phone's Widgets menu.",
                                                "当前桌面不支持自动添加，请在系统小组件菜单中手动添加。",
                                            )
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = sizeLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = themePrimary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // v5.1.0: Apple Music Animated Artwork toggle
                run {
                    val animArtCtx = LocalContext.current
                    var animArtEnabled by remember {
                        mutableStateOf(com.xeno.mupa.data.artwork.AnimatedArtworkConfig.isEnabled)
                    }
                    MupaSettingRow(
                        title = mupaTr("Animasi Sampul Apple Music", "Apple Music Animated Artwork", "Apple Music 动态封面"),
                        subtitle = mupaTr(
                            "Putar sampul album bergerak (HLS tanpa login) di layar Now Playing Full Bleed & Aura. Otomatis jeda saat Hemat Data/Thermal.",
                            "Play looping album covers (HLS, no login) in Full Bleed & Aura Now Playing. Auto-pauses in Data Saver / Thermal mode.",
                            "在沉浸与光晕播放页播放动态专辑封面（免登录 HLS），省流或发热时自动暂停。",
                        ),
                        checked = animArtEnabled,
                        onCheckedChange = { enabled ->
                            animArtEnabled = enabled
                            com.xeno.mupa.data.artwork.AnimatedArtworkConfig.setEnabled(animArtCtx, enabled)
                        },
                    )
                }
            }
        }
    }

@Composable
private fun CrystalGlassFineTunerPanel(
    frostIntensity: Float,
    tintIntensity: Float,
    glareProtection: Float,
    themePrimary: Color,
    themePrimaryTint: Color,
    onTuningChange: (Float, Float, Float, Boolean) -> Unit,
) {
    val haptics = LocalMupaHaptics.current
    var draftFrost by remember(frostIntensity) { mutableFloatStateOf(frostIntensity.coerceIn(0f, 1f)) }
    var draftTint by remember(tintIntensity) { mutableFloatStateOf(tintIntensity.coerceIn(0f, 1f)) }
    var draftGlare by remember(glareProtection) { mutableFloatStateOf(glareProtection.coerceIn(0f, 1f)) }

    val isModified = kotlin.math.abs(draftFrost - 0.50f) > 0.01f ||
        kotlin.math.abs(draftTint - 0.50f) > 0.01f ||
        kotlin.math.abs(draftGlare - 0.50f) > 0.01f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("crystal_glass_fine_tuner_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(themePrimaryTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = themePrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = mupaTr("Penyetel Crystal Glass", "Crystal Glass Fine-Tuner", "晶莹磨砂微调"),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = mupaTr(
                            "Atur frost, tint, & proteksi silau putih secara instan",
                            "Tune frost blur, tint density & white-glare protection live",
                            "实时调节磨砂模糊、染色浓度与高亮防眩光",
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(if (isModified) themePrimaryTint else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                    .border(
                        width = 1.dp,
                        color = if (isModified) themePrimary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                        shape = MupaRadii.Pill,
                    )
                    .clickable(enabled = isModified) {
                        haptics.tick()
                        draftFrost = 0.50f
                        draftTint = 0.50f
                        draftGlare = 0.50f
                        onTuningChange(0.50f, 0.50f, 0.50f, true)
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("crystal_glass_reset_button"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = mupaTr("Reset", "Reset", "重置"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isModified) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
        }

        val frostBlurDp = com.xeno.mupa.core.designsystem.component.MupaCrystalGlassTuningMath.blurRadiusDp(draftFrost).roundToInt()
        CrystalGlassSliderRow(
            title = mupaTr("Intensitas Frost", "Frost Intensity", "磨砂强度"),
            valueBadge = "${(draftFrost * 100f).roundToInt()}% · ${frostBlurDp}dp",
            value = draftFrost,
            themePrimary = themePrimary,
            sliderTestTag = "crystal_frost_slider",
            onValueChange = { next ->
                val prevNotch = (draftFrost * 10f).roundToInt()
                val nextNotch = (next * 10f).roundToInt()
                if (prevNotch != nextNotch) haptics.tick()
                draftFrost = next
                onTuningChange(draftFrost, draftTint, draftGlare, false)
            },
            onValueChangeFinished = {
                onTuningChange(draftFrost, draftTint, draftGlare, true)
            },
        )

        CrystalGlassSliderRow(
            title = mupaTr("Intensitas Tint", "Tint Intensity", "染色浓度"),
            valueBadge = "${(draftTint * 100f).roundToInt()}%",
            value = draftTint,
            themePrimary = themePrimary,
            sliderTestTag = "crystal_tint_slider",
            onValueChange = { next ->
                val prevNotch = (draftTint * 10f).roundToInt()
                val nextNotch = (next * 10f).roundToInt()
                if (prevNotch != nextNotch) haptics.tick()
                draftTint = next
                onTuningChange(draftFrost, draftTint, draftGlare, false)
            },
            onValueChangeFinished = {
                onTuningChange(draftFrost, draftTint, draftGlare, true)
            },
        )

        CrystalGlassSliderRow(
            title = mupaTr("Proteksi Silau", "Glare Protection", "防眩光保护"),
            valueBadge = "${(draftGlare * 100f).roundToInt()}%",
            value = draftGlare,
            themePrimary = themePrimary,
            sliderTestTag = "crystal_glare_slider",
            onValueChange = { next ->
                val prevNotch = (draftGlare * 10f).roundToInt()
                val nextNotch = (next * 10f).roundToInt()
                if (prevNotch != nextNotch) haptics.tick()
                draftGlare = next
                onTuningChange(draftFrost, draftTint, draftGlare, false)
            },
            onValueChangeFinished = {
                onTuningChange(draftFrost, draftTint, draftGlare, true)
            },
        )
    }
}

@Composable
private fun CrystalGlassSliderRow(
    title: String,
    valueBadge: String,
    value: Float,
    themePrimary: Color,
    sliderTestTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = valueBadge,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = TABULAR_NUMS_FEATURE,
                ),
                color = themePrimary,
            )
        }
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = themePrimary,
                activeTrackColor = themePrimary,
                inactiveTrackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .testTag(sliderTestTag),
        )
    }
}
