package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xeno.mupa.core.designsystem.component.mupaAllowsLiquidMotion
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.playback.fx.MupaAudioFxConfig
import com.xeno.mupa.playback.fx.MupaFxScenePreset

private const val REVEAL_MS = 550
private const val STAGE_START = 4f
private const val WINDOW_SPEED = 0.3f

/** Suasana yang sedang dipakai; `null` berarti efeknya diatur sendiri. */
internal val MupaAudioFxConfig.selectedScene: MupaFxScenePreset?
    get() = if (!hasAnyEffectEnabled) {
        MupaFxScenePreset.OFF
    } else {
        MupaFxScenePreset.entries.firstOrNull { it != MupaFxScenePreset.OFF && it.id == activeSceneId }
    }

/** Gambar di panggung. Racikan sendiri memakai gambar efek yang paling terasa, jadi tetap sesuai dengan suaranya. */
internal val MupaAudioFxConfig.stagePicture: MupaFxScenePreset
    get() = selectedScene ?: when {
        eightD.enabled -> MupaFxScenePreset.EIGHT_D_ORBIT
        reverb.enabled -> MupaFxScenePreset.SLOWED_REVERB
        spatial.enabled || seatPan.enabled -> MupaFxScenePreset.HEADPHONE_AIR
        else -> MupaFxScenePreset.STUDIO_WARM
    }

/** Enam suasana: yang dipakai hidup di panggung besar, sisanya nyaris diam di jendela kecil di bawahnya. */
@Composable
internal fun LabScenes(config: MupaAudioFxConfig, onApplyScene: (MupaFxScenePreset) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalMupaHaptics.current
    val scenes = MupaFxScenePreset.entries
    val selected = config.selectedScene
    var tapped by remember { mutableIntStateOf(-1) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SceneStage(
            picture = config.stagePicture,
            title = selected?.let { sceneName(it) } ?: mupaTr(id = "Racikanmu", en = "Your mix", zh = "自定义"),
            detail = sceneDetail(selected),
            // Gambar baru membuka dari atas jendela yang diketuk.
            origin = if (tapped < 0) 0.5f else (tapped + 0.5f) / scenes.size,
        )
        val ticker = rememberFxStageTicker(animate = true, pauseMs = 50L)
        Row(Modifier.fillMaxWidth().selectableGroup().trackOnScreen(ticker), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            scenes.forEachIndexed { index, scene ->
                SceneWindow(
                    scene = scene,
                    isSelected = scene == selected,
                    ticker = ticker,
                    onClick = {
                        haptics.click()
                        tapped = index
                        onApplyScene(scene)
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SceneStage(picture: MupaFxScenePreset, title: String, detail: String, origin: Float) {
    val arts = remember { arrayOfNulls<LabSceneArt>(MupaFxScenePreset.entries.size) }
    fun art(scene: MupaFxScenePreset) = arts[scene.ordinal] ?: LabSceneArt.of(scene).also { arts[scene.ordinal] = it }

    val canMove = mupaAllowsLiquidMotion()
    val reveal = remember { Animatable(1f) }
    val opening = remember { Path() }
    var before by remember { mutableStateOf(picture) }
    var shown by remember { mutableStateOf(picture) }
    LaunchedEffect(picture) {
        if (picture == shown) return@LaunchedEffect
        if (canMove) reveal.snapTo(0f)
        before = shown
        shown = picture
        reveal.animateTo(1f, tween(REVEAL_MS, easing = LinearEasing))
    }

    Box(Modifier.fillMaxWidth().height(204.dp).clip(RoundedCornerShape(28.dp)).testTag("audio_lab_stage")) {
        FxStageCanvas(animate = true) { clock ->
            val time = STAGE_START + clock.timeSec
            if (reveal.value < 1f) {
                with(art(before)) { render(time, 1f) }
                val x = size.width * origin
                opening.rewind()
                opening.addOval(Rect(Offset(x, size.height), labRevealRadius(size, x, reveal.value)))
                clipPath(opening) { with(art(shown)) { render(time, 1f) } }
            } else {
                with(art(shown)) { render(time, 1f) }
            }
        }
        AnimatedContent(
            targetState = title to detail,
            transitionSpec = { fadeIn(tween(240, delayMillis = 90)) togetherWith fadeOut(tween(120)) },
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.44f to Color(0x00090A0F), 1f to Color(0xA8090A0F))),
            contentAlignment = Alignment.BottomStart,
            label = "sceneCaption",
        ) { (name, about) ->
            // Wadah animasi memaksa isinya setinggi panggung, jadi teksnya didorong ke bawah dari sini.
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.Bottom) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(about, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFDFE0E4), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SceneWindow(scene: MupaFxScenePreset, isSelected: Boolean, ticker: FxStageTicker, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val art = remember(scene) { LabSceneArt.of(scene) }
    val interaction = remember { MutableInteractionSource() }
    val accent = MaterialTheme.colorScheme.primary
    val ring by animateColorAsState(if (isSelected) accent else Color.White.copy(alpha = 0.08f), tween(220), label = "sceneRing")
    val ink by animateColorAsState(if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, tween(220), label = "sceneInk")
    val name = sceneName(scene)
    Column(
        modifier
            .mupaTactilePress(interaction, pressedScale = 0.95f)
            .clip(RoundedCornerShape(16.dp))
            .selectable(isSelected, interaction, LocalIndication.current, role = Role.RadioButton, onClick = onClick)
            .testTag("audio_lab_scene_${scene.id}")
            .padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))) {
            val time = 2f + scene.ordinal * 1.7f + ticker.read().timeSec * WINDOW_SPEED
            with(art) { render(time, 0f) }
            val width = (if (isSelected) 2.dp else 1.dp).toPx()
            drawRoundRect(ring, Offset(width / 2, width / 2), Size(size.width - width, size.height - width), CornerRadius(16.dp.toPx() - width / 2), Stroke(width))
        }
        Text(
            shortSceneName(scene),
            // Pembaca layar menyebut nama lengkapnya.
            Modifier.clearAndSetSemantics { text = AnnotatedString(name) },
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun shortSceneName(scene: MupaFxScenePreset): String = when (scene) {
    MupaFxScenePreset.OFF -> mupaTr(id = "Mati", en = "Off", zh = "关闭")
    MupaFxScenePreset.SLOWED_REVERB -> mupaTr(id = "Slowed", en = "Slowed", zh = "慢放")
    MupaFxScenePreset.STUDIO_WARM -> mupaTr(id = "Warm", en = "Warm", zh = "暖声")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaTr(id = "Air", en = "Air", zh = "空气")
    MupaFxScenePreset.LATE_NIGHT -> mupaTr(id = "Night", en = "Night", zh = "深夜")
    MupaFxScenePreset.EIGHT_D_ORBIT -> "8D"
}

@Composable
private fun sceneDetail(scene: MupaFxScenePreset?): String = when (scene) {
    null -> mupaTr(id = "Efek kamu atur sendiri", en = "Effects you set yourself", zh = "音效由你自行调整")
    MupaFxScenePreset.OFF -> mupaTr(id = "Suara asli lagu, tanpa efek", en = "The song as it is, no effects", zh = "原声，无音效")
    MupaFxScenePreset.SLOWED_REVERB -> mupaTr(id = "Tempo 0,85× dengan gema panjang", en = "0.85× speed with a long echo", zh = "0.85 倍速，悠长回声")
    MupaFxScenePreset.STUDIO_WARM -> mupaTr(id = "Ruang studio kecil, suara lebih tebal", en = "A small studio room, fuller sound", zh = "小型录音室，声音更饱满")
    MupaFxScenePreset.HEADPHONE_AIR -> mupaTr(id = "Lebih lega dan tidak cepat lelah", en = "More open and easier on the ears", zh = "更开阔，久听不累")
    MupaFxScenePreset.LATE_NIGHT -> mupaTr(id = "Keras dan pelan diratakan, nyaman malam hari", en = "Loud and quiet evened out for the night", zh = "音量起伏更平稳，适合夜晚")
    MupaFxScenePreset.EIGHT_D_ORBIT -> mupaTr(id = "Suara berputar mengelilingi kepala", en = "Sound circles around your head", zh = "声音环绕头部旋转")
}
