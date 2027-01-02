package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.component.mupaTactilePress
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaEngineLevel
import com.xeno.mupa.core.model.MupaEngineStatus
import com.xeno.mupa.playback.MupaAudioCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Hasil "Siapkan sambungan sekarang". */
sealed interface EngineWarmUp {
    data class Ready(val millis: Long) : EngineWarmUp
    data object Offline : EngineWarmUp
    data object HeldByDataSaver : EngineWarmUp
}

/** Semua yang bisa dilakukan dari halaman MupaEngine. */
@Immutable
class EngineActions(
    val setLevel: (MupaEngineLevel) -> Unit = {},
    val setOverdriveParts: (songs: Boolean, covers: Boolean, search: Boolean) -> Unit = { _, _, _ -> },
    val setSongSpace: (gigabytes: Int) -> Unit = {},
    val warmUp: suspend () -> EngineWarmUp = { EngineWarmUp.Offline },
    val unlock: (code: String) -> Boolean = { false },
    val setHidden: (Boolean) -> Unit = {},
    val removeCodes: () -> Unit = {},
)

private const val WARM_UP_NOTE_MS = 2_200L

/** Halaman MupaEngine: satu pilihan tingkat, lalu apa yang benar-benar berjalan menurut [MupaEngineStatus]. */
internal fun LazyListScope.engineItems(
    engine: MupaEngineStatus,
    actions: EngineActions,
    onEmblemTap: () -> Unit,
    onHidden: () -> Unit,
) {
    item(key = "engine_level") {
        LevelCard(engine.level, engine.levels, actions.setLevel, onEmblemTap)
    }
    item(key = "engine_now") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabHeading(mupaTr(id = "Yang berjalan sekarang", en = "Running now", zh = "当前运行"))
            RunningValues(engine)
        }
    }
    item(key = "engine_space") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabHeading(mupaTr(id = "Ruang lagu di HP", en = "Song space on this phone", zh = "手机上的歌曲空间"))
            SongSpace(engine, actions.setSongSpace)
            WarmUpButton(actions.warmUp, Modifier.padding(top = 4.dp))
        }
    }
    item(key = "engine_more") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabHeading(mupaTr(id = "Lainnya", en = "More", zh = "更多"))
            LabCard {
                if (engine.level == MupaEngineLevel.OVERDRIVE) OverdriveParts(engine, actions.setOverdriveParts)
                LabRow(
                    mupaTr(id = "Sembunyikan MupaEngine", en = "Hide MupaEngine", zh = "隐藏 MupaEngine"),
                    mupaTr(id = "Tidak tampil lagi di Pengaturan", en = "No longer shown in Settings", zh = "不再显示在设置中"),
                    {
                        actions.setHidden(true)
                        onHidden()
                    },
                )
                if (engine.levels.size > 2) {
                    LabRow(
                        mupaTr(id = "Hapus kode Overdrive dan UNLI", en = "Remove the Overdrive and UNLI codes", zh = "移除 Overdrive 和 UNLI 代码"),
                        mupaTr(id = "Kembali ke dua tingkat biasa", en = "Back to the two usual levels", zh = "恢复为两个普通级别"),
                        actions.removeCodes,
                        Modifier.testTag("engine_remove_codes"),
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelCard(level: MupaEngineLevel, levels: List<MupaEngineLevel>, onLevelChange: (MupaEngineLevel) -> Unit, onEmblemTap: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(mupaAppleTonalFill()).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LevelRing((levels.indexOf(level) + 1f) / levels.size, levels.size, onEmblemTap)
        AnimatedContent(
            targetState = level,
            transitionSpec = { fadeIn(tween(220, delayMillis = 80)) togetherWith fadeOut(tween(110)) },
            label = "engineLevel",
        ) { shown ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(levelName(shown), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em), color = MaterialTheme.colorScheme.onSurface)
                Text(
                    levelDetail(shown),
                    Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    minLines = 2,
                )
            }
        }
        MupaSegments(levels.map { levelName(it) }, levels.indexOf(level), { onLevelChange(levels[it]) }, Modifier.testTag("engine_levels"))
    }
}

/** Cincin yang terisi sesuai tingkat. Titik cahaya yang lewat makin cepat di tingkat yang lebih tinggi. */
@Composable
private fun LevelRing(fill: Float, parts: Int, onTap: () -> Unit) {
    val ticker = rememberFxStageTicker(animate = true)
    val shown = animateFloatAsState(fill, tween(620), label = "engineRing")
    val from = MaterialTheme.colorScheme.primary
    val to = MaterialTheme.colorScheme.tertiary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    val gap = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .size(188.dp, 160.dp)
            .trackOnScreen(ticker)
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onTap)
            .drawBehind {
                val time = ticker.read().timeSec
                val level = shown.value
                val center = Offset(size.width / 2, size.height * 0.56f)
                val radius = 66.dp.toPx()
                fun at(progress: Float, r: Float): Offset {
                    val a = (RING_START + RING_SWEEP * progress) * (PI / 180).toFloat()
                    return center + Offset(cos(a) * r, sin(a) * r)
                }
                drawCircle(Brush.radialGradient(listOf(from.copy(alpha = 0.05f + 0.15f * level), Color.Transparent), center, radius * 1.5f), radius * 1.5f, center)
                val box = Size(radius * 2, radius * 2)
                val corner = center - Offset(radius, radius)
                val line = Stroke(11.dp.toPx(), cap = StrokeCap.Round)
                drawArc(rail, RING_START, RING_SWEEP, false, corner, box, style = line)
                drawArc(Brush.horizontalGradient(listOf(from, to), corner.x, corner.x + box.width), RING_START, RING_SWEEP * level, false, corner, box, style = line)
                for (i in 0 until 3) {
                    val p = (time * (0.12f + 0.2f * level) + i / 3f) % 1f
                    drawCircle(Color.White, 2.4.dp.toPx(), at(level * p, radius), alpha = sin(p * PI.toFloat()) * 0.9f)
                }
                for (i in 1 until parts) {
                    val p = i.toFloat() / parts
                    drawLine(gap, at(p, radius - 7.dp.toPx()), at(p, radius + 7.dp.toPx()), 3.dp.toPx())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Bolt,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 16.dp).size(62.dp).graphicsLayer {
                val beat = 1f + 0.03f * shown.value * sin(ticker.read().timeSec * 2.2f)
                scaleX = beat
                scaleY = beat
            },
        )
    }
}

private const val RING_START = 140.4f
private const val RING_SWEEP = 259.2f

@Composable
private fun RunningValues(engine: MupaEngineStatus) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(mupaAppleTonalFill()).padding(vertical = 4.dp)) {
        ValueRow(Icons.Rounded.SkipNext, mupaTr(id = "Lagu yang disiapkan", en = "Songs prepared ahead", zh = "预备歌曲"), songCount(engine.songsAhead), "engine_value_songs")
        ValueRow(Icons.Rounded.CellTower, mupaTr(id = "Tahan saat sinyal putus", en = "Plays on without signal", zh = "断网可继续播放"), duration(engine.bufferSeconds), "engine_value_buffer")
        ValueRow(Icons.Rounded.Image, mupaTr(id = "Sampul tampil", en = "Covers appear", zh = "封面显示"), coverSpeed(engine.coverFadeMs), "engine_value_cover")
        ValueRow(
            Icons.Rounded.Search,
            mupaTr(id = "Pencarian sekaligus", en = "Searches at once", zh = "同时搜索"),
            mupaTr(id = "${engine.searchLanes} jalur", en = "${engine.searchLanes} lanes", zh = "${engine.searchLanes} 路"),
            "engine_value_search",
        )
        val held = when {
            engine.isDataSaverOn -> mupaTr(id = "Hemat Kuota sedang aktif, jadi angkanya diperkecil dulu.", en = "Data Saver is on, so these are lowered for now.", zh = "省流模式已开启，数值暂时降低。")
            engine.isMetered -> mupaTr(id = "Kamu sedang memakai data seluler, jadi angkanya diperkecil dulu.", en = "You are on mobile data, so these are lowered for now.", zh = "正在使用移动数据，数值暂时降低。")
            else -> null
        }
        if (held != null) {
            Text(held, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp).testTag("engine_held"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ValueRow(icon: ImageVector, label: String, value: String, tag: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        AnimatedContent(
            targetState = value,
            transitionSpec = { fadeIn(tween(200, delayMillis = 60)) togetherWith fadeOut(tween(100)) },
            contentAlignment = Alignment.CenterEnd,
            label = tag,
        ) {
            Text(it, Modifier.testTag(tag), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun SongSpace(engine: MupaEngineStatus, onCacheLimitChange: (Int) -> Unit) {
    val context = LocalContext.current
    var used by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { used = withContext(Dispatchers.IO) { MupaAudioCache.computeDiskUsageBytes(context) } }
    val limit = engine.songSpaceBytes
    val openedWith = MupaAudioCache.openedLimitBytes
    val filled by animateFloatAsState((used.toFloat() / limit).coerceIn(0f, 1f), tween(520), label = "songSpace")
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.13f)
    LabPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(sizeText(used), Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface)
            Text(
                mupaTr(id = "terpakai dari ${sizeText(limit)}", en = "used of ${sizeText(limit)}", zh = "/ ${sizeText(limit)}"),
                Modifier.alignByBaseline().testTag("engine_space_limit"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            Modifier.fillMaxWidth().padding(vertical = 8.dp).height(8.dp).drawBehind {
                val round = CornerRadius(size.height / 2)
                drawRoundRect(rail, cornerRadius = round)
                if (used > 0L) drawRoundRect(accent, size = Size((size.width * filled).coerceAtLeast(size.height), size.height), cornerRadius = round)
            },
        )
        AnimatedVisibility(engine.level == MupaEngineLevel.UNLI, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            MupaSegments((1..5).map { "$it GB" }, engine.unliSpaceGb - 1, { onCacheLimitChange(it + 1) }, Modifier.padding(top = 4.dp).testTag("engine_space_choice"))
        }
        AnimatedVisibility(openedWith != 0L && limit != openedWith, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(
                if (used > limit) {
                    mupaTr(
                        id = "Saat Mupa dibuka lagi, lagu yang paling lama tidak diputar dikeluarkan sampai muat.",
                        en = "The next time Mupa opens, the songs you have not played for longest are removed until the rest fits.",
                        zh = "下次打开 Mupa 时，将移除最久未播放的歌曲，直到空间足够。",
                    )
                } else {
                    mupaTr(id = "Batas baru berlaku saat Mupa dibuka lagi.", en = "The new limit applies the next time Mupa opens.", zh = "新上限将在下次打开 Mupa 时生效。")
                },
                Modifier.padding(top = 4.dp).testTag("engine_space_note"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private sealed interface WarmUpStep {
    data object Idle : WarmUpStep
    data object Working : WarmUpStep
    data class Done(val result: EngineWarmUp) : WarmUpStep
}

@Composable
private fun WarmUpButton(onWarmUp: suspend () -> EngineWarmUp, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    var step by remember { mutableStateOf<WarmUpStep>(WarmUpStep.Idle) }
    Row(
        modifier
            .mupaTactilePress(interaction, pressedScale = 0.97f)
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(mupaAppleTonalFill(strong = true))
            .clickable(enabled = step == WarmUpStep.Idle, role = Role.Button) {
                scope.launch {
                    step = WarmUpStep.Working
                    step = WarmUpStep.Done(onWarmUp())
                    delay(WARM_UP_NOTE_MS)
                    step = WarmUpStep.Idle
                }
            }
            .testTag("engine_warm_up")
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn(tween(180, delayMillis = 60)) togetherWith fadeOut(tween(90)) },
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(start = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            label = "warmUp",
        ) { now ->
            Text(
                when (now) {
                    WarmUpStep.Idle -> mupaTr(id = "Siapkan sambungan sekarang", en = "Prepare the connection now", zh = "立即准备连接")
                    WarmUpStep.Working -> mupaTr(id = "Menyiapkan…", en = "Preparing…", zh = "准备中…")
                    is WarmUpStep.Done -> when (val result = now.result) {
                        is EngineWarmUp.Ready -> mupaTr(id = "Siap dalam ${result.millis} milidetik", en = "Ready in ${result.millis} ms", zh = "${result.millis} 毫秒内就绪")
                        EngineWarmUp.Offline -> mupaTr(id = "Belum ada internet", en = "No internet yet", zh = "尚无网络")
                        EngineWarmUp.HeldByDataSaver -> mupaTr(id = "Dilewati karena Hemat Kuota aktif", en = "Skipped while Data Saver is on", zh = "省流模式已开启，已跳过")
                    }
                },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun OverdriveParts(engine: MupaEngineStatus, onChange: (Boolean, Boolean, Boolean) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    val songs = engine.overdriveSongs
    val covers = engine.overdriveCovers
    val search = engine.overdriveSearch
    val turn by animateFloatAsState(if (isOpen) 180f else 0f, tween(260), label = "overdriveParts")
    LabRow(
        mupaTr(id = "Atur sendiri", en = "Choose the parts", zh = "自行设置"),
        mupaTr(id = "Pilih bagian Overdrive yang dipakai", en = "Pick which Overdrive parts to use", zh = "选择要使用的 Overdrive 功能"),
        { isOpen = !isOpen },
        Modifier.testTag("engine_parts"),
    ) {
        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = turn })
    }
    AnimatedVisibility(isOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.16f)).padding(horizontal = 16.dp, vertical = 4.dp)) {
            MupaSettingRow(
                title = mupaTr(id = "Siapkan tiga lagu", en = "Prepare three songs", zh = "预备三首歌"),
                subtitle = mupaTr(id = "Pindah lagu tanpa menunggu, khusus Wi-Fi", en = "Skip without waiting, Wi-Fi only", zh = "切歌无需等待，仅限 Wi-Fi"),
                checked = songs,
                onCheckedChange = { onChange(it, covers, search) },
            )
            MupaSettingRow(
                title = mupaTr(id = "Sampul seketika", en = "Instant covers", zh = "封面即时显示"),
                subtitle = mupaTr(id = "Gambar tampil tanpa efek muncul", en = "Pictures show without fading in", zh = "图片直接显示，无淡入"),
                checked = covers,
                onCheckedChange = { onChange(songs, it, search) },
            )
            MupaSettingRow(
                title = mupaTr(id = "Pencarian lebar", en = "Wide search", zh = "广泛搜索"),
                subtitle = mupaTr(id = "Lebih banyak sumber dicari sekaligus", en = "More sources searched at once", zh = "同时搜索更多来源"),
                checked = search,
                onCheckedChange = { onChange(songs, covers, it) },
            )
        }
    }
}

@Composable
internal fun levelName(level: MupaEngineLevel): String = when (level) {
    MupaEngineLevel.BASIC -> mupaTr(id = "Biasa", en = "Normal", zh = "普通")
    MupaEngineLevel.FAST -> mupaTr(id = "Kencang", en = "Fast", zh = "快速")
    MupaEngineLevel.OVERDRIVE -> "Overdrive"
    MupaEngineLevel.UNLI -> "UNLI"
}

@Composable
private fun levelDetail(level: MupaEngineLevel): String = when (level) {
    MupaEngineLevel.BASIC -> mupaTr(id = "Paling hemat baterai dan kuota.", en = "Easiest on battery and data.", zh = "最省电、最省流量。")
    MupaEngineLevel.FAST -> mupaTr(id = "Lagu berikutnya disiapkan lebih awal.", en = "The next songs are prepared earlier.", zh = "提前准备接下来的歌曲。")
    MupaEngineLevel.OVERDRIVE -> mupaTr(id = "Lebih banyak yang disiapkan, sampul langsung tampil.", en = "Prepares more, and covers show at once.", zh = "准备更多歌曲，封面立即显示。")
    MupaEngineLevel.UNLI -> mupaTr(id = "Semua di batas tertinggi. Paling pas untuk Wi-Fi.", en = "Everything at its highest. Best on Wi-Fi.", zh = "全部开到最高，最适合 Wi-Fi。")
}

@Composable
private fun songCount(count: Int): String = when (count) {
    0 -> mupaTr(id = "Tidak ada", en = "None", zh = "无")
    1 -> mupaTr(id = "1 lagu", en = "1 song", zh = "1 首")
    else -> mupaTr(id = "$count lagu", en = "$count songs", zh = "$count 首")
}

@Composable
private fun duration(seconds: Int): String = when {
    seconds < 60 -> mupaTr(id = "$seconds detik", en = "$seconds seconds", zh = "$seconds 秒")
    seconds % 60 == 30 -> (seconds / 60).let { mupaTr(id = "$it½ menit", en = "$it½ minutes", zh = "$it 分半") }
    else -> (seconds / 60).let { mupaTr(id = "$it menit", en = if (it == 1) "1 minute" else "$it minutes", zh = "$it 分钟") }
}

@Composable
private fun coverSpeed(fadeMs: Int): String = when {
    fadeMs <= 0 -> mupaTr(id = "Seketika", en = "At once", zh = "立即")
    fadeMs < 100 -> mupaTr(id = "Hampir seketika", en = "Almost at once", zh = "几乎立即")
    else -> mupaTr(id = "Muncul halus", en = "Fade in gently", zh = "柔和淡入")
}

/** 163 MB, 1,5 GB. */
internal fun sizeText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    if (mb < 1000) return "${mb.toInt()} MB"
    val gb = mb / 1024
    return if (gb % 1.0 < 0.05) "${gb.toInt()} GB" else String.format(labLocale(), "%.1f GB", gb)
}
