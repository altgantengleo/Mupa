package com.xeno.mupa.ui.screens.settings

import kotlin.math.sin
import kotlin.math.roundToInt
import kotlin.math.PI
import com.xeno.mupa.playback.fx.MupaReverbPreset
import com.xeno.mupa.core.designsystem.theme.MupaAppLanguageState
import com.xeno.mupa.core.designsystem.theme.LocalMupaStrings
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.geometry.Rect
import androidx.compose.material3.Switch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset
import com.xeno.mupa.ui.player.SavedAudioProfileOption
import java.util.Locale
import kotlin.math.abs

/**
 * Audio Lab: suara yang sedang terdengar di atas, lalu suasana, efek, dan jalur suara di bawahnya.
 * Semua gambar menampilkan keadaan sebenarnya; tidak ada yang sekadar hiasan.
 */
@Composable
internal fun AudioLabHubContent(
    eqPresetLabel: String,
    eqGainsDb: List<Float>,
    eqSubBassDb: Float = 0f,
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
    onUpdateConfig: (MupaAudioFxConfig) -> Unit = {},
    onCopyProfileFrom: (String) -> Unit = {},
    onResetActiveProfile: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = LocalMupaStrings.current
    val haptics = LocalMupaHaptics.current
    val eqActive = eqSubBassDb > 0.25f || eqGainsDb.any { abs(it) > 0.25f }
    val fxActive = audioFxConfig.hasAnyEffectEnabled

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ActiveDeviceProfileBanner(
            deviceLabel = outputRouteLabel,
            deviceKind = activeProfileKind,
            activeProfileKey = activeProfileKey,
            isProfileSaved = isProfileSaved,
            savedProfiles = savedProfiles,
            onCopyProfileFrom = onCopyProfileFrom,
            onResetActiveProfile = onResetActiveProfile,
        )

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(mupaAppleTonalFill())
                .clickable(role = Role.Button, onClick = onOpenEqualizer)
                .testTag("audio_lab_equalizer"),
        ) {
            EqGraph(gainsDb = eqGainsDb, subBassDb = eqSubBassDb, height = 168.dp)
            LabRow(
                title = mupaTr(id = "Equalizer", en = "Equalizer", zh = "均衡器"),
                detail = if (eqActive) eqPresetLabel else mupaTr(id = "Datar, suara asli lagu", en = "Flat, the original sound", zh = "平直，原声"),
                isOn = eqActive,
            ) { Chevron() }
        }

        LabHeading(
            mupaTr(id = "Suasana", en = "Scenes", zh = "场景"),
            Modifier.padding(top = 8.dp),
        )
        val scenes = MupaFxScenePreset.entries
        scenes.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { scene ->
                    SceneTile(
                        scene = scene,
                        label = localizedLabSceneLabel(scene),
                        isSelected = if (scene == MupaFxScenePreset.OFF) !fxActive else fxActive && audioFxConfig.activeSceneId == scene.id,
                        onClick = {
                            haptics.click()
                            onApplyScene(scene)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        LabHeading(
            s.audioLabFxTitle,
            Modifier.padding(top = 8.dp),
            action = mupaTr(id = "Atur semua", en = "Adjust all", zh = "全部调整"),
            onAction = onOpenAudioFx,
        )
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(mupaAppleTonalFill()).padding(vertical = 4.dp)) {
            effectRows(audioFxConfig).forEach { effect ->
                LabRow(
                    title = effect.title,
                    detail = effect.detail,
                    isOn = effect.isOn,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onOpenAudioFx),
                ) {
                    Switch(
                        checked = effect.isOn,
                        onCheckedChange = { on ->
                            haptics.click()
                            onUpdateConfig(effect.toggled(on).copy(activeSceneId = "custom"))
                        },
                        modifier = Modifier.testTag("audio_lab_switch_${effect.key}").semantics { contentDescription = effect.title },
                    )
                }
            }
        }

        LabHeading(s.audioLabSignalPathTitle, Modifier.padding(top = 8.dp))
        SignalChain(eqOn = eqActive, fxOn = fxActive, limiterOn = audioFxConfig.loudness.limiterEnabled, onClick = onOpenSignalPath)

        val speedChanged = abs(playbackSpeed - 1f) > 0.01f
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(mupaAppleTonalFill()).clickable(role = Role.Button, onClick = onOpenCrossfade)) {
            LabRow(
                title = s.audioLabTransitionTitle,
                detail = transitionDetail(crossfadeLabel, superCrossfadeEnabled) +
                    if (speedChanged) String.format(labLocale(), " · %.2f×", playbackSpeed) else "",
                isOn = crossfadeLabel != "Mati" || superCrossfadeEnabled,
            ) { Chevron() }
        }
    }
}

@Composable
private fun transitionDetail(crossfadeLabel: String, superCrossfade: Boolean): String {
    val seconds = crossfadeLabel.removeSuffix(" dtk")
    return when {
        crossfadeLabel == "Mati" && !superCrossfade -> mupaTr(id = "Tanpa crossfade", en = "No crossfade", zh = "无交叉淡入淡出")
        superCrossfade -> mupaTr(id = "Super Crossfade $seconds detik", en = "Super Crossfade, ${seconds}s", zh = "超级交叉淡入淡出 $seconds 秒")
        else -> mupaTr(id = "Crossfade $seconds detik", en = "Crossfade, ${seconds}s", zh = "交叉淡入淡出 $seconds 秒")
    }
}

private fun labLocale(): Locale = Locale.forLanguageTag(MupaAppLanguageState.current.bcp47Tag)

private class EffectRow(
    val key: String,
    val title: String,
    val detail: String,
    val isOn: Boolean,
    val toggled: (Boolean) -> MupaAudioFxConfig,
)

@Composable
private fun effectRows(c: MupaAudioFxConfig): List<EffectRow> {
    val off = mupaTr(id = "Mati", en = "Off", zh = "关闭")
    val reverb = MupaReverbPreset.entries.firstOrNull { it.id == c.reverb.presetId }?.label ?: mupaTr(id = "Kustom", en = "Custom", zh = "自定义")
    val seconds = (1f / c.eightD.rotationSpeedHz.coerceAtLeast(0.05f)).roundToInt()
    return listOf(
        EffectRow("reverb", mupaTr(id = "Reverb ruang", en = "Room reverb", zh = "空间混响"), if (c.reverb.enabled) "$reverb, ${(c.reverb.mix * 100).roundToInt()}%" else off, c.reverb.enabled) { c.copy(reverb = c.reverb.copy(enabled = it)) },
        EffectRow("spatial", mupaTr(id = "Spatial audio", en = "Spatial audio", zh = "空间音频"), if (c.spatial.enabled) c.spatial.mode.label else off, c.spatial.enabled) { c.copy(spatial = c.spatial.copy(enabled = it)) },
        EffectRow(
            "eight_d", mupaTr(id = "8D Orbit", en = "8D Orbit", zh = "8D 环绕"),
            if (c.eightD.enabled) mupaTr(id = "Satu putaran $seconds detik", en = "One turn in ${seconds}s", zh = "每圈 $seconds 秒") else off, c.eightD.enabled,
        ) { c.copy(eightD = c.eightD.copy(enabled = it)) },
        EffectRow(
            "loudness", mupaTr(id = "Loudness", en = "Loudness", zh = "响度"),
            if (c.loudness.enabled) String.format(labLocale(), "+%.1f dB", c.loudness.boostDb) else off, c.loudness.enabled,
        ) { c.copy(loudness = c.loudness.copy(enabled = it)) },
        EffectRow(
            "seat", mupaTr(id = "Posisi duduk", en = "Seat position", zh = "听位"),
            if (c.seatPan.enabled) mupaTr(id = "Digeser dari tengah", en = "Moved off centre", zh = "偏离中央") else off, c.seatPan.enabled,
        ) { c.copy(seatPan = c.seatPan.copy(enabled = it)) },
    )
}

@Composable
private fun Chevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun LabRow(title: String, detail: String, isOn: Boolean, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing()
    }
}

@Composable
private fun SceneTile(scene: MupaFxScenePreset, label: String, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(if (isSelected) accent else mupaAppleTonalFill(), tween(220), label = "sceneFill")
    val ink by animateColorAsState(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface, tween(220), label = "sceneInk")
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .height(104.dp)
            .mupaTactilePress(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(20.dp))
            .background(fill)
            .semantics { selected = isSelected }
            .clickable(interaction, LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Canvas(Modifier.size(width = 52.dp, height = 34.dp)) { drawScene(scene, ink) }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Satu gambar kecil per suasana, menggambarkan apa yang terjadi pada suaranya. */
private fun DrawScope.drawScene(scene: MupaFxScenePreset, ink: Color) {
    val w = size.width
    val h = size.height
    val line = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    val faint = ink.copy(alpha = 0.4f)
    fun wave(cycles: Float, tall: (Float) -> Float, color: Color) {
        val path = Path()
        for (i in 0..60) {
            val t = i / 60f
            val y = h / 2 - sin(t * cycles * 2 * PI.toFloat()) * h * 0.42f * tall(t)
            if (i == 0) path.moveTo(0f, y) else path.lineTo(w * t, y)
        }
        drawPath(path, color, style = line)
    }
    when (scene) {
        MupaFxScenePreset.OFF -> wave(2f, { 1f }, ink)
        MupaFxScenePreset.SLOWED_REVERB -> {
            wave(1f, { 1f }, faint)
            wave(1.6f, { 1f - it * 0.85f }, ink)
        }
        MupaFxScenePreset.STUDIO_WARM -> for (i in 0..5) {
            val tall = floatArrayOf(1f, 0.86f, 0.7f, 0.55f, 0.42f, 0.32f)[i] * h * 0.94f
            val x = w * (0.06f + i * 0.17f)
            drawLine(ink, Offset(x, (h + tall) / 2), Offset(x, (h - tall) / 2), 3.6.dp.toPx(), StrokeCap.Round)
        }
        MupaFxScenePreset.HEADPHONE_AIR -> {
            val c = Offset(w * 0.4f, h / 2)
            drawCircle(ink, 3.6.dp.toPx(), c)
            for (k in 1..2) {
                val r = h * (0.1f + k * 0.19f)
                val color = if (k == 1) ink else faint
                drawArc(color, -50f, 100f, false, c - Offset(r, r), Size(r * 2, r * 2), style = line)
                drawArc(color, 130f, 100f, false, c - Offset(r, r), Size(r * 2, r * 2), style = line)
            }
        }
        MupaFxScenePreset.LATE_NIGHT -> {
            val r = h * 0.44f
            val c = Offset(r + 1.dp.toPx(), h / 2)
            val moon = Path().apply { addOval(Rect(c, r)) }
            val bite = Path().apply { addOval(Rect(c + Offset(r * 0.62f, -r * 0.32f), r * 0.9f)) }
            drawPath(Path().apply { op(moon, bite, PathOperation.Difference) }, ink)
            drawCircle(faint, 1.8.dp.toPx(), Offset(w * 0.78f, h * 0.24f))
            drawCircle(faint, 1.4.dp.toPx(), Offset(w * 0.92f, h * 0.6f))
        }
        MupaFxScenePreset.EIGHT_D_ORBIT -> {
            val c = Offset(w * 0.42f, h / 2)
            val rx = w * 0.4f
            val ry = h * 0.32f
            drawOval(faint, c - Offset(rx, ry), Size(rx * 2, ry * 2), style = line)
            drawCircle(ink, 5.dp.toPx(), c)
            drawCircle(ink, 4.dp.toPx(), c + Offset(rx * 0.72f, ry * 0.7f))
        }
    }
}

/** Urutan yang dilewati suara; tahap yang tidak mengubah apa pun tampil redup. */
@Composable
private fun SignalChain(eqOn: Boolean, fxOn: Boolean, limiterOn: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val stages = listOf(
        mupaTr(id = "Lagu", en = "Song", zh = "歌曲") to true,
        "EQ" to eqOn,
        mupaTr(id = "Efek", en = "Effects", zh = "音效") to fxOn,
        "Limiter" to limiterOn,
        mupaTr(id = "Keluar", en = "Output", zh = "输出") to true,
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(mupaAppleTonalFill())
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("audio_lab_signal_path")
            .padding(horizontal = 8.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FxStageCanvas(animate = true, modifier = Modifier.height(20.dp)) { clock ->
            val y = size.height / 2
            fun x(i: Int) = size.width * (i + 0.5f) / stages.size
            drawLine(rail, Offset(x(0), y), Offset(x(stages.lastIndex), y), 2.dp.toPx(), StrokeCap.Round)
            // Titik kecil mengalir hanya saat ada suara.
            if (clock.isLive) {
                for (k in 0..3) {
                    val t = (clock.timeSec * 0.22f + k / 4f) % 1f
                    drawCircle(accent.copy(alpha = 0.7f), 2.5.dp.toPx(), Offset(x(0) + (x(stages.lastIndex) - x(0)) * t, y))
                }
            }
            stages.forEachIndexed { i, (_, on) ->
                if (on) {
                    drawCircle(accent, 7.dp.toPx(), Offset(x(i), y))
                } else {
                    drawCircle(rail.copy(alpha = 1f), 4.dp.toPx(), Offset(x(i), y))
                }
            }
        }
        Row {
            stages.forEach { (label, on) ->
                Text(
                    label,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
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
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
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
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = deviceLabel,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
                style = MaterialTheme.typography.bodyMedium,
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
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = mupaTr(id = "Salin profil dari perangkat lain", en = "Copy profile from another device", zh = "从其他设备复制配置"),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.LocalMupaStrings.current.copyAction,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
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
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
                    .clickable(onClick = onResetActiveProfile),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = mupaTr(id = "Reset dan hapus profil perangkat ini", en = "Reset and remove this device profile", zh = "重置并删除此设备配置"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
