package com.xeno.mupa.ui.screens.settings

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.mupaThemeCardSurface
import com.xeno.mupa.core.designsystem.theme.LocalMupaAppearance
import com.xeno.mupa.core.designsystem.theme.LocalMupaLanguage
import com.xeno.mupa.core.designsystem.theme.LocalMupaThermalSaver
import com.xeno.mupa.core.designsystem.theme.MupaMotion
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.ui.player.SavedAudioProfileOption
import java.util.Locale
import kotlin.math.abs

/**
 * Audio Lab — Hub Audio tunggal (4 baris penuh vertikal ala Mochy v7.3.2):
 * 1. Equalizer (Big Card + panel mixer miring 3-knob aman di dalam batas kartu)
 * 2. Efek & Reverb (Big Card + outline italic "FX" proporsional bebas clipping/overflow!)
 * 3. Transisi & Pemutaran (Compact Card — gabungan lengkap Crossfade, Super Crossfade & kualitas)
 * 4. Signal Path (Compact Card — output aktif + diagnostik real-time)
 */
@Composable
internal fun AudioLabHubContent(
    eqPresetLabel: String,
    eqGainsDb: List<Float>,
    audioFxConfig: MupaAudioFxConfig,
    crossfadeLabel: String,
    superCrossfadeEnabled: Boolean,
    outputRouteLabel: String,
    activeProfileKey: String = "speaker",
    activeProfileKind: String = "speaker",
    isProfileSaved: Boolean = false,
    savedProfiles: List<SavedAudioProfileOption> = emptyList(),
    playbackSpeed: Float,
    onOpenEqualizer: () -> Unit,
    onOpenAudioFx: () -> Unit,
    onOpenCrossfade: () -> Unit,
    onOpenSignalPath: () -> Unit,
    onApplyScene: (MupaFxScenePreset) -> Unit,
    onCopyProfileFrom: (String) -> Unit = {},
    onResetActiveProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current
    val accent = MaterialTheme.colorScheme.primary
    val eqActive = eqGainsDb.any { abs(it) > 0.25f } || !eqPresetLabel.equals("Flat", ignoreCase = true)
    val fxActive = audioFxConfig.hasAnyEffectEnabled
    val currentLang = LocalMupaLanguage.current
    val fxStatus = remember(audioFxConfig, currentLang) { formatFxStatusShort(audioFxConfig) }
    val transitionActive = crossfadeLabel != "Mati" || superCrossfadeEnabled
    val speedChanged = abs(playbackSpeed - 1.0f) > 0.01f
    val localizedCrossfade = when {
        crossfadeLabel == "Mati" -> mupaTr(id = "Mati", en = "Off", zh = "关闭")
        crossfadeLabel.endsWith(" dtk") -> {
            val sec = crossfadeLabel.removeSuffix(" dtk")
            mupaTr(id = "$sec dtk", en = "${sec}s", zh = "${sec}秒")
        }
        else -> crossfadeLabel
    }
    val transitionStatus = when {
        superCrossfadeEnabled -> mupaTr(
            id = "SUPER CROSSFADE · $crossfadeLabel · KUALITAS",
            en = "SUPER CROSSFADE · $localizedCrossfade · QUALITY",
            zh = "超级交叉淡入 · $localizedCrossfade · 音质",
        ).uppercase(Locale.US)
        transitionActive -> mupaTr(
            id = "CROSSFADE $crossfadeLabel · KUALITAS",
            en = "CROSSFADE $localizedCrossfade · QUALITY",
            zh = "交叉淡入 $localizedCrossfade · 音质",
        ).uppercase(Locale.US)
        else -> mupaTr(
            id = "CROSSFADE MATI · KUALITAS",
            en = "CROSSFADE OFF · QUALITY",
            zh = "交叉淡入关闭 · 音质",
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Banner memori profil perangkat aktif (TWS 1 ≠ TWS 2)
        ActiveDeviceProfileBanner(
            deviceLabel = outputRouteLabel,
            deviceKind = activeProfileKind,
            activeProfileKey = activeProfileKey,
            isProfileSaved = isProfileSaved,
            savedProfiles = savedProfiles,
            onCopyProfileFrom = onCopyProfileFrom,
            onResetActiveProfile = onResetActiveProfile,
        )

        // Quick Scene 1-tap strip — rapi dalam kontainer tipis dengan badge speed aktif
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .mupaThemeCardSurface(shape = RoundedCornerShape(22.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = mupaTr(id = "QUICK SCENE", en = "QUICK SCENE", zh = "快捷场景"),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.1.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(
                            if (speedChanged) accent.copy(alpha = 0.20f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = String.format(Locale.US, "%.2f×", playbackSpeed),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (speedChanged) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MupaFxScenePreset.entries.forEach { scene ->
                    val selected = if (scene == MupaFxScenePreset.OFF) {
                        !fxActive
                    } else {
                        fxActive && audioFxConfig.activeSceneId == scene.id
                    }
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(
                                if (selected) accent.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) accent.copy(alpha = 0.60f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                                shape = MupaRadii.Pill,
                            )
                            .clickable { onApplyScene(scene) }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = localizedLabSceneLabel(scene),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Row 1 — Big Card: Equalizer
        BigLabRowCard(
            title = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
            subtitle = s.audioLabEqSubtitle,
            status = "$eqPresetLabel · AUTOEQ".uppercase(Locale.US),
            active = eqActive,
            onClick = onOpenEqualizer,
        ) {
            EqualizerTiltSketch(eqGainsDb = eqGainsDb, active = eqActive)
        }

        // Row 2 — Big Card: Efek & Reverb
        BigLabRowCard(
            title = s.audioLabFxTitle,
            subtitle = "Spatial · Freeverb+ · 8D · Limiter",
            status = fxStatus,
            active = fxActive,
            onClick = onOpenAudioFx,
        ) {
            FxOutlineSheenSketch(active = fxActive)
        }

        // Row 3 — Compact Card: Transisi & Pemutaran (menggantikan kotak Audio & Pemutaran lama)
        CompactLabRowCard(
            title = s.audioLabTransitionTitle,
            status = transitionStatus,
            active = transitionActive,
            onClick = onOpenCrossfade,
        ) {
            TransitionWaveSketch(active = transitionActive)
        }

        // Row 4 — Compact Card: Signal Path
        CompactLabRowCard(
            title = s.audioLabSignalPathTitle,
            status = outputRouteLabel.uppercase(Locale.US),
            active = true,
            onClick = onOpenSignalPath,
        ) {
            SignalNodesSketch(active = fxActive || eqActive)
        }
    }
}

@Composable
private fun localizedLabSceneLabel(scene: MupaFxScenePreset): String = when (scene) {
    MupaFxScenePreset.OFF -> mupaTr(id = scene.label, en = "Off", zh = "关闭")
    MupaFxScenePreset.SLOWED_REVERB -> mupaTr(id = scene.label, en = scene.label, zh = "慢放 + 混响")
    MupaFxScenePreset.STUDIO_WARM -> mupaTr(id = scene.label, en = scene.label, zh = "暖色录音室")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaTr(id = scene.label, en = scene.label, zh = "耳机空气感")
    MupaFxScenePreset.LATE_NIGHT -> mupaTr(id = scene.label, en = scene.label, zh = "深夜模式")
    MupaFxScenePreset.EIGHT_D_ORBIT -> mupaTr(id = scene.label, en = scene.label, zh = "8D 环绕")
}

private fun formatLabSceneLabelNonComposable(scene: MupaFxScenePreset): String = when (scene) {
    MupaFxScenePreset.OFF -> mupaText(id = scene.label, en = "Off", zh = "关闭")
    MupaFxScenePreset.SLOWED_REVERB -> mupaText(id = scene.label, en = scene.label, zh = "慢放 + 混响")
    MupaFxScenePreset.STUDIO_WARM -> mupaText(id = scene.label, en = scene.label, zh = "暖色录音室")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaText(id = scene.label, en = scene.label, zh = "耳机空气感")
    MupaFxScenePreset.LATE_NIGHT -> mupaText(id = scene.label, en = scene.label, zh = "深夜模式")
    MupaFxScenePreset.EIGHT_D_ORBIT -> mupaText(id = scene.label, en = scene.label, zh = "8D 环绕")
}

private fun formatFxStatusShort(config: MupaAudioFxConfig): String {
    if (!config.hasAnyEffectEnabled) {
        return mupaText(
            id = "ALL OFF · PURE BYPASS",
            en = "ALL OFF · PURE BYPASS",
            zh = "全部关闭 · 纯净直通",
        )
    }
    val scene = MupaFxScenePreset.entries.firstOrNull {
        it.id == config.activeSceneId && it != MupaFxScenePreset.OFF
    }
    if (scene != null) {
        return "${formatLabSceneLabelNonComposable(scene)} · ${config.activeEffectCount} FX".uppercase(Locale.US)
    }
    val labels = config.activeStageLabels()
    return when {
        labels.size <= 2 -> labels.joinToString(", ").uppercase(Locale.US)
        else -> "${labels.take(2).joinToString(", ")} +${labels.size - 2}".uppercase(Locale.US)
    }
}

@Composable
private fun BigLabRowCard(
    title: String,
    subtitle: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .mupaThemeCardSurface(shape = shape)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        // Pendaran aksen sangat lembut di sudut kanan bawah saat aktif
        if (active) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color.Transparent, Color.Transparent, accent.copy(alpha = 0.12f)),
                        ),
                    ),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds(),
        ) { sketch() }
        Column(
            modifier = Modifier
                .fillMaxWidth(0.66f)
                .padding(start = 22.dp, end = 8.dp, top = 20.dp, bottom = 18.dp),
        ) {
            LabStatusLine(status = status, active = active)
            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 25.sp,
                    letterSpacing = (-0.03).em,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactLabRowCard(
    title: String,
    status: String,
    active: Boolean,
    onClick: () -> Unit,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .mupaThemeCardSurface(shape = shape)
            .clip(shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clipToBounds(),
        ) { sketch() }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(0.68f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LabStatusLine(status = status, active = active)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LabStatusLine(
    status: String,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val dot by animateColorAsState(
        targetValue = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f),
        animationSpec = tween(280),
        label = "labStatusDot",
    )
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                letterSpacing = 0.35.sp,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Panel mixer miring -12° berskala rapi sehingga seluruh sudut aman berada di dalam kartu. */
@Composable
private fun BoxScope.EqualizerTiltSketch(
    eqGainsDb: List<Float>,
    active: Boolean,
) {
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f)
    val cardFill = MaterialTheme.colorScheme.surfaceContainerHigh
    val lowRaw = if (eqGainsDb.size >= 2) (eqGainsDb[0] + eqGainsDb[1]) * 0.5f else 0f
    val midRaw = if (eqGainsDb.size >= 3) eqGainsDb[2] else 0f
    val highRaw = if (eqGainsDb.size >= 5) (eqGainsDb[3] + eqGainsDb[4]) * 0.5f else 0f
    val low by animateFloatAsState(lowRaw, MupaMotion.criticallyDampedSpring(stiffness = 260f), label = "eqLow")
    val mid by animateFloatAsState(midRaw, MupaMotion.criticallyDampedSpring(stiffness = 260f), label = "eqMid")
    val high by animateFloatAsState(highRaw, MupaMotion.criticallyDampedSpring(stiffness = 260f), label = "eqHigh")

    Canvas(modifier = Modifier.fillMaxSize()) {
        val panel = size.height * 0.72f
        val origin = Offset(size.width - panel - 20.dp.toPx(), (size.height - panel) * 0.5f)
        val panelStroke = Stroke(width = 2.2.dp.toPx())
        val knobStroke = Stroke(width = 2.8.dp.toPx())
        rotate(-12f, Offset(origin.x + panel * 0.5f, origin.y + panel * 0.5f)) {
            drawRoundRect(ink, origin, Size(panel, panel), CornerRadius(panel * 0.22f), style = panelStroke)
            val top = origin.y + panel * 0.18f
            val bottom = origin.y + panel * 0.82f
            val midY = (top + bottom) * 0.5f
            val halfSpan = (bottom - top) * 0.44f
            val knobR = 7.5.dp.toPx()
            val knobColor = if (active) accent else ink.copy(alpha = 0.80f)
            for (i in 0..2) {
                val gain = when (i) {
                    0 -> low
                    1 -> mid
                    else -> high
                }.coerceIn(-12f, 12f)
                val x = origin.x + panel * (0.26f + i * 0.24f)
                drawLine(ink, Offset(x, top), Offset(x, bottom), 2.8.dp.toPx(), cap = StrokeCap.Round)
                val y = midY - (gain / 12f) * halfSpan
                if (active) {
                    drawCircle(accent.copy(alpha = 0.22f), knobR + 4.dp.toPx(), Offset(x, y))
                }
                drawCircle(cardFill, knobR, Offset(x, y))
                drawCircle(knobColor, knobR, Offset(x, y), style = knobStroke)
            }
        }
    }
}

/**
 * Tipografi outline italic "FX" proporsional bebas overflow/clipping (fix v7.3.2):
 * - Ukuran dikunci ~54% tinggi kartu agar penuh ruang tapi aman atas/bawah
 * - Padding kanan 26.dp agar miring italic huruf "X" tidak keluar tepi kanan maupun menabrak judul "Efek & Reverb"
 */
@Composable
private fun BoxScope.FxOutlineSheenSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val sketchColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (active) 0.42f else 0.30f)
    val measurer = rememberTextMeasurer()
    val appearance = LocalMupaAppearance.current
    val isThermalSaver = LocalMupaThermalSaver.current
    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    val animate = active && !appearance.isPerformanceMode && !isThermalSaver && !isRobolectric

    val glow by animateFloatAsState(if (active) 1f else 0f, tween(380), label = "fxGlow")
    val sheenPhase = remember { mutableFloatStateOf(0.25f) }

    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        var startNs = 0L
        while (true) {
            withFrameNanos { nowNs ->
                if (startNs == 0L) startNs = nowNs
                sheenPhase.floatValue = (((nowNs - startNs) / 1_000_000_000f) * 0.28f) % 1f
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .drawWithCache {
                val maxBoxFontSp = (size.height / density * 0.48f).coerceIn(36f, 68f)
                val style = TextStyle(
                    fontWeight = FontWeight.Light,
                    fontStyle = FontStyle.Italic,
                    fontSize = maxBoxFontSp.sp,
                    letterSpacing = (-1.5).sp,
                    drawStyle = Stroke(width = 1.6.dp.toPx()),
                )
                val layout = measurer.measure("FX", style, maxLines = 1, softWrap = false)
                // Tambah kompensasi overhang miring italic (~12% lebar) agar F & X sama-sama aman di dalam kartu
                val italicRightMargin = layout.size.width * 0.12f
                val topLeft = Offset(
                    x = (size.width - layout.size.width - italicRightMargin - 22.dp.toPx())
                        .coerceAtLeast(size.width * 0.62f),
                    y = (size.height - layout.size.height) * 0.5f,
                )
                val halfBand = 46.dp.toPx()
                onDrawBehind {
                    if (glow > 0.02f) {
                        drawText(
                            layout,
                            color = accent.copy(alpha = 0.12f * glow),
                            topLeft = topLeft,
                        )
                    }
                    drawText(layout, color = sketchColor, topLeft = topLeft)
                    val g = glow
                    if (g > 0.02f) {
                        val x = topLeft.x + layout.size.width * (sheenPhase.floatValue * 1.6f - 0.3f)
                        drawText(
                            layout,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, accent.copy(alpha = 0.90f * g), Color.Transparent),
                                startX = x - halfBand,
                                endX = x + halfBand,
                            ),
                            topLeft = topLeft,
                        )
                    }
                }
            },
    )
}

/** Sketch dua kurva silang equal-power dengan titik persilangan di tengah. */
@Composable
private fun BoxScope.TransitionWaveSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val base = MaterialTheme.colorScheme.onSurfaceVariant
    val alpha by animateFloatAsState(if (active) 0.92f else 0.34f, tween(300), label = "txSketch")
    Canvas(
        modifier = Modifier
            .fillMaxHeight()
            .width(64.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 40.dp, top = 22.dp, bottom = 22.dp),
    ) {
        val w = size.width
        val h = size.height
        val outPath = Path().apply {
            moveTo(0f, 0f)
            cubicTo(w * 0.5f, 0f, w * 0.5f, h, w, h)
        }
        val inPath = Path().apply {
            moveTo(0f, h)
            cubicTo(w * 0.5f, h, w * 0.5f, 0f, w, 0f)
        }
        drawPath(outPath, base.copy(alpha = alpha * 0.50f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(inPath, (if (active) accent else base).copy(alpha = alpha), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
        if (active) {
            drawCircle(accent.copy(alpha = 0.85f), 2.8.dp.toPx(), Offset(w * 0.5f, h * 0.5f))
        }
    }
}

/** Sketch 4 node rantai sinyal audio untuk Signal Path. */
@Composable
private fun BoxScope.SignalNodesSketch(active: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    Canvas(
        modifier = Modifier
            .fillMaxHeight()
            .width(74.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 40.dp),
    ) {
        val y = size.height * 0.5f
        val xs = listOf(0.08f, 0.36f, 0.64f, 0.92f).map { size.width * it }
        drawLine(accent.copy(alpha = 0.40f), Offset(xs.first(), y), Offset(xs.last(), y), 2.dp.toPx(), StrokeCap.Round)
        xs.forEachIndexed { i, x ->
            val lit = i == 0 || i == xs.lastIndex || active
            if (lit && active) {
                drawCircle(accent.copy(alpha = 0.18f), 7.5.dp.toPx(), Offset(x, y))
            }
            drawRoundRect(
                color = if (lit) accent else muted,
                topLeft = Offset(x - 4.dp.toPx(), y - 4.dp.toPx()),
                size = Size(8.dp.toPx(), 8.dp.toPx()),
                cornerRadius = CornerRadius(2.8.dp.toPx(), 2.8.dp.toPx()),
            )
        }
    }
}

@Composable
private fun ActiveDeviceProfileBanner(
    deviceLabel: String,
    deviceKind: String,
    activeProfileKey: String,
    isProfileSaved: Boolean,
    savedProfiles: List<SavedAudioProfileOption>,
    onCopyProfileFrom: (String) -> Unit,
    onResetActiveProfile: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    var showCopyMenu by remember { mutableStateOf(false) }
    val otherProfiles = remember(savedProfiles, activeProfileKey) {
        savedProfiles.filter { it.key != activeProfileKey }
    }
    val deviceIcon = when (deviceKind) {
        "bluetooth" -> Icons.Rounded.BluetoothAudio
        "usb" -> Icons.Rounded.Usb
        "wired" -> Icons.Rounded.Headphones
        else -> Icons.Rounded.Speaker
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .mupaThemeCardSurface(shape = RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    if (isProfileSaved) accent.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = deviceIcon,
                contentDescription = null,
                tint = if (isProfileSaved) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = deviceLabel,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (isProfileSaved) {
                    com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.deviceSavedProfile
                } else {
                    com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.deviceDefaultProfile
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isProfileSaved) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (otherProfiles.isNotEmpty()) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(MupaRadii.Pill)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                        .clickable { showCopyMenu = true }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = mupaTr(id = "Salin profil dari perangkat lain", en = "Copy profile from another device", zh = "从其他设备复制配置"),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.copyAction,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                DropdownMenu(
                    expanded = showCopyMenu,
                    onDismissRequest = { showCopyMenu = false },
                ) {
                    otherProfiles.forEach { src ->
                        DropdownMenuItem(
                            text = { Text(mupaTr(id = "Salin dari ${src.label}", en = "Copy from ${src.label}", zh = "从 ${src.label} 复制")) },
                            onClick = {
                                showCopyMenu = false
                                onCopyProfileFrom(src.key)
                            },
                        )
                    }
                }
            }
        }
        if (isProfileSaved) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable(onClick = onResetActiveProfile),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = mupaTr(id = "Reset dan hapus profil perangkat ini", en = "Reset and remove this device profile", zh = "重置并删除此设备配置"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
