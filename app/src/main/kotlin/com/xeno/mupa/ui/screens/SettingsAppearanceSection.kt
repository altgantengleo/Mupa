package com.xeno.mupa.ui.screens

import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.model.MupaAppIconStyle
import com.xeno.mupa.core.model.MupaAppLanguage
import com.xeno.mupa.data.artwork.AnimatedArtworkConfig
import com.xeno.mupa.ui.components.MiyuShowcaseBanner
import com.xeno.mupa.ui.screens.settings.LabCard
import com.xeno.mupa.ui.screens.settings.LabChoice
import com.xeno.mupa.ui.screens.settings.LabPanel
import com.xeno.mupa.ui.screens.settings.LabSection
import com.xeno.mupa.ui.screens.settings.LabSliderTrack
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.xeno.mupa.ui.screens.settings.LabSwitchRow
import com.xeno.mupa.widget.MupaWidgetUpdater
import com.xeno.mupa.widget.MupaWidgetUpdater.WidgetSize
import kotlin.math.roundToInt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.MupaPalette
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.TABULAR_NUMS_FEATURE
import com.xeno.mupa.core.designsystem.theme.lookSpec
import com.xeno.mupa.core.designsystem.theme.paletteSpec
import com.xeno.mupa.core.model.FullPlayerStyle
import com.xeno.mupa.core.model.GlassStyle
import com.xeno.mupa.core.model.MupaThemePreset
import com.xeno.mupa.core.model.TopSheetStyle
import com.xeno.mupa.core.model.UserPreferences

import androidx.compose.foundation.lazy.LazyListScope

/** Halaman Tampilan & Tema. */
internal fun LazyListScope.appearanceItems(
    preferences: UserPreferences,
    onGlassStyleChange: (GlassStyle) -> Unit,
    onCrystalGlassTuningChange: (Float, Float, Float, Boolean) -> Unit,
    onThemePresetChange: (MupaThemePreset) -> Unit,
    onMascotEnabledChange: (Boolean) -> Unit,
    onAppIconStyleChange: (MupaAppIconStyle) -> Unit,
    onFullPlayerStyleChange: (FullPlayerStyle) -> Unit,
    onTopSheetStyleChange: (TopSheetStyle) -> Unit,
    onAppLanguageChange: (MupaAppLanguage) -> Unit,
    onOledModeChange: (Boolean) -> Unit,
    onUltraDynamicChange: (Boolean) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onSplashScreenEnabledChange: (Boolean) -> Unit,
) {
    item(key = "appearance_language") {
        LabSection(LocalMupaStrings.current.languageTitle) {
            val languages = MupaAppLanguage.entries
            MupaSegments(languages.map { it.nativeLabel }, languages.indexOf(preferences.appLanguage), { onAppLanguageChange(languages[it]) })
        }
    }
    item(key = "appearance_theme") {
        LabSection(mupaTr(id = "Tema", en = "Theme", zh = "主题")) { ThemeGrid(preferences.themePreset, onThemePresetChange) }
    }
    item(key = "appearance_icon") {
        LabSection(mupaTr(id = "Miyu dan ikon", en = "Miyu and icon", zh = "Miyu 与图标")) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MiyuShowcaseBanner(isOn = preferences.mascotEnabled, onChange = onMascotEnabledChange)
                AppIconTiles(preferences.appIconStyle, onAppIconStyleChange)
            }
        }
    }
    item(key = "appearance_glass") {
        LabSection(mupaTr("Permukaan Melayang", "Floating Surfaces", "悬浮材质")) {
            LabPanel { GlassStylePicker(preferences, onGlassStyleChange, onCrystalGlassTuningChange) }
        }
    }
    item(key = "appearance_player") {
        LabSection(mupaTr(id = "Pemutar penuh", en = "Full player", zh = "全屏播放器")) {
            LabCard {
                LabChoice(
                    mupaTr(id = "Gaya", en = "Style", zh = "样式"),
                    when (preferences.fullPlayerStyle) {
                        FullPlayerStyle.MUPA_AURA -> mupaTr(id = "Sampul berbingkai dengan cahaya warnanya", en = "A framed cover glowing in its own colors", zh = "带边框的封面，散发自身色彩的光晕")
                        FullPlayerStyle.FULL_BLEED -> mupaTr(id = "Sampul memenuhi layar lalu melebur ke tombol", en = "The cover fills the screen and melts into the controls", zh = "封面铺满屏幕，融入控制区")
                        FullPlayerStyle.VINYL_TURNTABLE -> mupaTr(id = "Piringan hitam besar yang berputar", en = "A big spinning record", zh = "旋转的大黑胶唱片")
                    },
                    FullPlayerStyle.entries.map { it.displayName },
                    preferences.fullPlayerStyle.ordinal,
                    onSelect = { onFullPlayerStyleChange(FullPlayerStyle.entries[it]) },
                )
                val context = LocalContext.current
                var isAnimated by remember { mutableStateOf(AnimatedArtworkConfig.isEnabled) }
                LabSwitchRow(
                    mupaTr(id = "Sampul bergerak", en = "Moving covers", zh = "动态封面"),
                    mupaTr(
                        id = "Kalau albumnya punya di Apple Music. Berhenti saat Hemat Kuota atau HP panas.",
                        en = "When the album has one on Apple Music. Stops with Data Saver or a hot phone.",
                        zh = "专辑在 Apple Music 上有动态封面时显示。省流或手机发热时停止。",
                    ),
                    isAnimated,
                    onChange = {
                        isAnimated = it
                        AnimatedArtworkConfig.setEnabled(context, it)
                    },
                )
            }
        }
    }
    item(key = "appearance_screen") {
        LabSection(mupaTr(id = "Layar", en = "Screen", zh = "屏幕")) {
            LabCard {
                LabSwitchRow(
                    "Ultra Dynamic",
                    mupaTr(id = "Latar ikut warna sampul lagu", en = "The background follows the cover's colors", zh = "背景随封面色彩变化"),
                    preferences.isAuroraEnabled,
                    onUltraDynamicChange,
                )
                LabSwitchRow(
                    mupaTr("Mode OLED", "OLED Mode", "OLED 纯黑模式"),
                    mupaTr(id = "Latar hitam pekat, kaca dan warna sampul tetap ada", en = "Pure black background, glass and cover colors stay", zh = "纯黑背景，保留玻璃与封面色彩"),
                    preferences.isOledMode,
                    onOledModeChange,
                )
                LabSwitchRow(
                    mupaTr("Mode Performa", "Performance Mode", "性能模式"),
                    mupaTr(id = "Latar diam tanpa blur, lebih hemat baterai", en = "A still background without blur, easier on the battery", zh = "静态背景、无模糊，更省电"),
                    preferences.isPerformanceMode,
                    onPerformanceModeChange,
                )
                LabSwitchRow(
                    mupaTr(id = "Animasi pembuka", en = "Opening animation", zh = "开屏动画"),
                    mupaTr(id = "Tampil sebentar saat Mupa dibuka", en = "Shown briefly when Mupa opens", zh = "打开 Mupa 时短暂显示"),
                    preferences.splashScreenEnabled,
                    onSplashScreenEnabledChange,
                )
                LabChoice(
                    mupaTr(id = "Tepi atas layar", en = "Top edge of the screen", zh = "屏幕顶部边缘"),
                    if (preferences.topSheetStyle == TopSheetStyle.FADE_BLACK) {
                        mupaTr(id = "Isi halaman menggelap di bawah jam, paling hemat baterai", en = "The page darkens under the clock, easiest on the battery", zh = "内容在时钟下方变暗，最省电")
                    } else {
                        mupaTr(id = "Isi halaman mengabur di bawah jam", en = "The page blurs under the clock", zh = "内容在时钟下方变模糊")
                    },
                    TopSheetStyle.entries.map { if (it == TopSheetStyle.FADE_BLACK) mupaTr("Gelap", "Dark", "变暗") else mupaTr("Blur", "Blur", "模糊") },
                    preferences.topSheetStyle.ordinal,
                    onSelect = { onTopSheetStyleChange(TopSheetStyle.entries[it]) },
                )
            }
        }
    }
    item(key = "appearance_widget") {
        LabSection(mupaTr(id = "Widget layar utama", en = "Home screen widgets", zh = "桌面小组件")) { LabCard { WidgetRows() } }
    }
}

@Composable
private fun ThemeGrid(selected: MupaThemePreset, onSelect: (MupaThemePreset) -> Unit) {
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
                    val isSelected = selected == preset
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
                            .selectable(isSelected, role = Role.RadioButton) { onSelect(preset) }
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
                                MupaThemePreset.TERMINAL_CRT -> mupaTr("Terminal hijau", "Green terminal", "绿色终端")
                                MupaThemePreset.MANGA_INK -> mupaTr("Komik hitam putih", "Black and white comic", "黑白漫画")
                                MupaThemePreset.ANALOG_WALKMAN -> mupaTr("Pemutar kaset", "Cassette player", "磁带随身听")
                                MupaThemePreset.MIYU_EDITION -> mupaTr("Warna Miyu", "Miyu's colors", "Miyu 配色")
                                MupaThemePreset.LIQUID -> mupaTr("Bawaan", "Default", "默认")
                                MupaThemePreset.FROSTED -> mupaTr("Abu sejuk", "Cool gray", "冷灰")
                                MupaThemePreset.AMBER -> mupaTr("Koral hangat", "Warm coral", "暖珊瑚")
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
}

@Composable
private fun AppIconTiles(selected: MupaAppIconStyle, onSelect: (MupaAppIconStyle) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MupaAppIconStyle.entries.forEach { iconStyle ->
            val isIconSelected = selected == iconStyle
            val tileShape = RoundedCornerShape(12.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(tileShape)
                    .background(
                        if (isIconSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        } else {
                            mupaAppleTonalFill()
                        },
                    )
                    .selectable(isIconSelected, role = Role.RadioButton) { onSelect(iconStyle) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val previewBg = when (iconStyle) {
                    MupaAppIconStyle.MIYU_CORAL -> Color(0xFFFF5A3C)
                    else -> Color(0xFF16161A)
                }
                val previewDrawable = when (iconStyle) {
                    MupaAppIconStyle.CLASSIC -> com.xeno.mupa.R.drawable.ic_launcher_foreground
                    else -> com.xeno.mupa.R.drawable.ic_launcher_miyu_foreground
                }
                val localizedIconName = when (iconStyle) {
                    MupaAppIconStyle.CLASSIC -> mupaTr("Mupa Klasik", "Mupa Classic", "Mupa 经典")
                    MupaAppIconStyle.MIYU_DARK -> "Miyu Dark"
                    MupaAppIconStyle.MIYU_CORAL -> "Miyu Coral"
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

@Composable
private fun GlassStylePicker(
    preferences: UserPreferences,
    onStyleChange: (GlassStyle) -> Unit,
    onTuningChange: (Float, Float, Float, Boolean) -> Unit,
) {
    SurfaceStylePreviewStrip(
        selectedStyle = preferences.glassStyle,
        selectedTheme = preferences.themePreset,
        isOled = preferences.isOledMode,
        crystalFrostIntensity = preferences.crystalFrostIntensity,
        crystalTintIntensity = preferences.crystalTintIntensity,
        crystalGlareProtection = preferences.crystalGlareProtection,
    )
    Text(
        when (preferences.glassStyle) {
            GlassStyle.SOLID -> mupaTr(id = "Mini player dan bilah bawah polos, ikut warna tema", en = "A plain mini player and bottom bar in the theme's colors", zh = "迷你播放器与底栏为纯色，随主题变化")
            GlassStyle.CRYSTAL -> mupaTr(id = "Mini player dan bilah bawah seperti kaca buram", en = "A mini player and bottom bar like frosted glass", zh = "迷你播放器与底栏如磨砂玻璃")
            GlassStyle.LIQUID_PLUS -> mupaTr(id = "Mini player dan bilah bawah seperti kaca cair yang bening", en = "A mini player and bottom bar like clear liquid glass", zh = "迷你播放器与底栏如清澈的液态玻璃")
        },
        Modifier.padding(vertical = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    MupaSegments(listOf("Solid", "Frosted", "Liquid"), preferences.glassStyle.ordinal, { onStyleChange(GlassStyle.entries[it]) })
    AnimatedVisibility(
        visible = preferences.glassStyle == GlassStyle.CRYSTAL,
        enter = expandVertically(MupaMotion.standardTween(260)) + fadeIn(MupaMotion.standardTween(220)),
        exit = shrinkVertically(MupaMotion.standardTween(220)) + fadeOut(MupaMotion.standardTween(160)),
    ) {
        CrystalGlassFineTunerPanel(
            frostIntensity = preferences.crystalFrostIntensity,
            tintIntensity = preferences.crystalTintIntensity,
            glareProtection = preferences.crystalGlareProtection,
            onTuningChange = onTuningChange,
        )
    }
}

@Composable
private fun WidgetRows() {
    val context = LocalContext.current
    var result by remember { mutableStateOf<String?>(null) }
    val sizes = WidgetSize.entries
    LabChoice(
        mupaTr(id = "Pasang widget", en = "Add a widget", zh = "添加小组件"),
        result ?: mupaTr(id = "Warnanya ikut sampul lagu", en = "Its color follows the song's cover", zh = "颜色随歌曲封面变化"),
        sizes.map {
            when (it) {
                WidgetSize.CARD_4X2 -> mupaTr("4×2 Kartu", "4×2 Card", "4×2 卡片")
                WidgetSize.BAR_4X1 -> mupaTr("4×1 Bar", "4×1 Bar", "4×1 长条")
                WidgetSize.COMPACT_2X2 -> mupaTr("2×2 Kompak", "2×2 Compact", "2×2 紧凑")
            }
        },
        selectedIndex = -1,
        onSelect = {
            result = if (MupaWidgetUpdater.requestPinWidget(context, sizes[it])) {
                mupaText("Setujui di layar utama HP", "Confirm it on your home screen", "请在桌面上确认")
            } else {
                mupaText("Layar utama HP ini belum mendukungnya. Tambahkan lewat menu Widget HP.", "This home screen can't do that. Add it from the phone's Widgets menu.", "此桌面不支持，请从系统小组件菜单中添加。")
            }
        },
    )
}

@Composable
private fun CrystalGlassFineTunerPanel(
    frostIntensity: Float,
    tintIntensity: Float,
    glareProtection: Float,
    onTuningChange: (Float, Float, Float, Boolean) -> Unit,
) {
    val haptics = LocalMupaHaptics.current
    val themePrimary = MaterialTheme.colorScheme.primary
    val themePrimaryTint = themePrimary.copy(alpha = 0.14f)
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
            .clip(RoundedCornerShape(16.dp))
            .background(mupaAppleTonalFill(strong = true))
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("crystal_glass_fine_tuner_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                mupaTr(id = "Atur kaca buram", en = "Adjust the frosted glass", zh = "调整磨砂玻璃"),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(if (isModified) themePrimaryTint else mupaAppleTonalFill())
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
                    text = mupaTr("Atur ulang", "Reset", "重置"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isModified) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                )
            }
        }

        CrystalGlassSliderRow(
            title = mupaTr("Keburaman", "Blur", "模糊度"),
            valueBadge = "${(draftFrost * 100f).roundToInt()}%",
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
            title = mupaTr("Kepekatan warna", "Color depth", "颜色深度"),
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
            title = mupaTr("Redam silau", "Glare control", "防眩光"),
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
        LabSliderTrack(
            label = title,
            valueText = valueBadge,
            value = value,
            range = 0f..1f,
            onChange = onValueChange,
            modifier = Modifier.testTag(sliderTestTag),
            color = themePrimary,
            onFinished = onValueChangeFinished,
        )
    }
}
