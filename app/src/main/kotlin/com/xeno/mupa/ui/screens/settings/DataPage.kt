package com.xeno.mupa.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.core.designsystem.component.MupaSettingRow
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.haptic.LocalMupaHaptics
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.model.MupaEngineStatus
import com.xeno.mupa.data.artwork.ArtworkRepairProgress
import com.xeno.mupa.data.offline.MobileDownloadChoice
import com.xeno.mupa.data.offline.MobileDownloadPolicy
import com.xeno.mupa.data.playlists.AutoOfflinePlaylistPrefs
import com.xeno.mupa.data.stats.DataUsageBar
import com.xeno.mupa.data.stats.DataUsageRange
import com.xeno.mupa.data.stats.DataUsageViewSnapshot
import com.xeno.mupa.data.stats.MupaDataUsageTracker
import com.xeno.mupa.performance.FlagshipHyperEngine
import com.xeno.mupa.performance.MupaNetworkDiagnosticsRunner
import com.xeno.mupa.playback.MupaAudioCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import kotlin.math.max

/** Halaman Data & Cadangan. [message] berganti setelah pembersihan selesai, jadi dipakai untuk menghitung ulang ruang. */
internal fun LazyListScope.dataItems(
    engine: MupaEngineStatus,
    message: String?,
    coverRepair: ArtworkRepairProgress?,
    onDataSaverChange: (Boolean) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onClearSongs: () -> Unit,
    onClearPictures: () -> Unit,
    onRepairCovers: () -> Unit,
    extraLyrics: @Composable () -> Unit,
) {
    item(key = "data_usage") {
        LabSection(mupaTr(id = "Pemakaian data", en = "Data usage", zh = "流量使用")) { UsageCard() }
    }
    item(key = "data_saver") {
        LabSection(mupaTr(id = "Hemat Kuota", en = "Data Saver", zh = "省流模式")) { SaverCard(engine, onDataSaverChange) }
    }
    item(key = "data_offline") {
        LabSection(mupaTr(id = "Tanpa internet", en = "Without internet", zh = "离线时")) { OfflineCard(engine) }
    }
    item(key = "data_network") {
        LabSection(mupaTr(id = "Sambungan", en = "Connection", zh = "网络连接")) { LabCard { NetworkTestRow() } }
    }
    item(key = "data_backup") {
        LabSection(mupaTr(id = "Cadangan", en = "Backup", zh = "备份")) {
            LabCard {
                LabRow(
                    mupaTr(id = "Buat cadangan", en = "Make a backup", zh = "创建备份"),
                    mupaTr(id = "Favorit, playlist, dan pengaturan jadi satu berkas", en = "Favorites, playlists and settings in one file", zh = "收藏、歌单和设置合成一个文件"),
                    onExportBackup,
                    trailing = { LabChevron() },
                )
                LabRow(
                    mupaTr(id = "Pulihkan cadangan", en = "Restore a backup", zh = "恢复备份"),
                    mupaTr(id = "Pilih berkas cadangan dari HP", en = "Pick a backup file from this phone", zh = "从手机中选择备份文件"),
                    onImportBackup,
                    trailing = { LabChevron() },
                )
            }
        }
    }
    item(key = "data_space") {
        LabSection(mupaTr(id = "Ruang di HP", en = "Space on this phone", zh = "手机空间")) {
            SpaceCard(engine, message, coverRepair, onClearSongs, onClearPictures, onRepairCovers)
        }
    }
    item(key = "data_lyrics") {
        LabSection(mupaTr(id = "Sumber lirik tambahan", en = "Extra lyric sources", zh = "更多歌词来源")) { LabPanel { extraLyrics() } }
    }
}

// --- Pemakaian data ---

private val SaverBlue = Color(0xFF38BDF8)

@Composable
private fun UsageCard() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var rangeIndex by rememberSaveable { mutableIntStateOf(0) }
    val range = DataUsageRange.entries[rangeIndex]
    var usage by remember { mutableStateOf<DataUsageViewSnapshot?>(null) }
    var picked by remember(range) { mutableStateOf<Int?>(null) }
    LaunchedEffect(range, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                usage = withContext(Dispatchers.IO) {
                    MupaDataUsageTracker.sampleNow(context)
                    MupaDataUsageTracker.getSnapshot(context, range)
                }
                delay(REFRESH_MS)
            }
        }
    }
    val shown = usage
    val bar = picked?.let { shown?.takeIf { s -> s.range == range }?.bars?.getOrNull(it) }
    LabPanel {
        Text(
            MupaDataUsageTracker.formatBytes(bar?.totalBytes ?: shown?.totalBytes ?: 0L),
            Modifier.testTag("data_total"),
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            when {
                shown == null -> rangeName(range)
                bar != null -> barTime(shown.range, bar)
                else -> usageSummary(shown)
            },
            Modifier.testTag("data_summary"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 1,
        )
        MupaSegments(DataUsageRange.entries.map { rangeName(it) }, rangeIndex, { rangeIndex = it }, Modifier.padding(vertical = 8.dp))
        if (shown != null) UsageBars(shown, picked.takeIf { shown.range == range }) { picked = if (picked == it) null else it }
        val saved = bar?.estimatedSavedBytes ?: shown?.estimatedSavedBytes ?: 0L
        if (saved > 0L) {
            val size = MupaDataUsageTracker.formatBytes(saved)
            Text(
                mupaTr(id = "Hemat Kuota menahan sekitar $size", en = "Data Saver kept back about $size", zh = "省流模式约节省 $size"),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = SaverBlue,
            )
        }
    }
}

private const val REFRESH_MS = 3_000L

/** Batang pemakaian. Ketuk atau geser untuk melihat isinya; bagian biru dipakai saat Hemat Kuota menyala. */
@Composable
private fun UsageBars(usage: DataUsageViewSnapshot, picked: Int?, onPick: (Int) -> Unit) {
    val bars = usage.bars
    val gap = if (usage.range == DataUsageRange.MONTH) 2.5.dp else 8.dp
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val haptics = LocalMupaHaptics.current
    val rise = remember(usage.range) { Animatable(0f) }
    LaunchedEffect(usage.range) { rise.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
    val pick by rememberUpdatedState(onPick)
    val current by rememberUpdatedState(picked)
    val summary = usageSummary(usage)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(96.dp)
            .testTag("data_bars")
            .semantics { contentDescription = summary }
            .pointerInput(bars.size) {
                detectTapGestures {
                    haptics.tick()
                    pick(barAt(it.x, size.width, bars.size))
                }
            }
            .pointerInput(bars.size) {
                detectHorizontalDragGestures { change, _ ->
                    val index = barAt(change.position.x, size.width, bars.size)
                    if (index != current) {
                        haptics.tick()
                        pick(index)
                    }
                }
            },
    ) {
        val space = gap.toPx()
        val width = (size.width - space * (bars.size - 1)) / bars.size
        val round = CornerRadius(5.dp.toPx().coerceAtMost(width / 2))
        val foot = CornerRadius(2.dp.toPx().coerceAtMost(width / 2))
        val peak = max(usage.peakBytes, 1L)
        bars.forEachIndexed { i, bar ->
            // Batang kiri naik lebih dulu.
            val own = (rise.value * 1.5f - 0.5f * i / bars.size).coerceIn(0f, 1f)
            val share = if (bar.totalBytes > 0L) (bar.totalBytes.toFloat() / peak).coerceAtLeast(0.08f) else 0.04f
            val tall = size.height * share * own
            val left = i * (width + space)
            val box = Rect(left, size.height - tall, left + width, size.height)
            val shape = Path().apply { addRoundRect(RoundRect(box, round, round, foot, foot)) }
            if (bar.totalBytes <= 0L) {
                drawPath(shape, rail)
                return@forEachIndexed
            }
            val strong = if (picked != null) i == picked else bar.isCurrent || bar.totalBytes == usage.peakBytes
            val alpha = if (strong) 1f else 0.42f
            val saver = tall * bar.saverBytes / bar.totalBytes
            clipPath(shape) {
                drawRect(accent.copy(alpha = alpha), box.topLeft, box.size)
                if (saver > 0f) drawRect(SaverBlue.copy(alpha = alpha), box.topLeft, Size(width, saver))
            }
        }
    }
    AxisLabels(usage, picked)
}

internal fun barAt(x: Float, width: Int, count: Int): Int = (x / width * count).toInt().coerceIn(0, count - 1)

@Composable
private fun AxisLabels(usage: DataUsageViewSnapshot, picked: Int?) {
    val bars = usage.bars
    val isMonth = usage.range == DataUsageRange.MONTH
    val shown = if (isMonth) listOf(0, bars.size / 2, bars.lastIndex) else bars.indices.toList()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isMonth) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp)) {
        shown.forEach { i ->
            val isStrong = if (picked != null) i == picked else bars[i].isCurrent
            Text(
                axisLabel(usage.range, bars[i]),
                if (isMonth) Modifier else Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall,
                color = if (isStrong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun rangeName(range: DataUsageRange): String = when (range) {
    DataUsageRange.TODAY -> mupaTr(id = "Hari ini", en = "Today", zh = "今天")
    DataUsageRange.YESTERDAY -> mupaTr(id = "Kemarin", en = "Yesterday", zh = "昨天")
    DataUsageRange.WEEK -> mupaTr(id = "Minggu", en = "Week", zh = "一周")
    DataUsageRange.MONTH -> mupaTr(id = "Bulan", en = "Month", zh = "一月")
}

private fun dateText(ms: Long, pattern: String): String = SimpleDateFormat(pattern, labLocale()).format(Date(ms))

@Composable
private fun axisLabel(range: DataUsageRange, bar: DataUsageBar): String = when (range) {
    DataUsageRange.TODAY, DataUsageRange.YESTERDAY -> dateText(bar.startMs, "HH")
    DataUsageRange.WEEK -> dateText(bar.startMs, "EEE").removeSuffix(".")
    DataUsageRange.MONTH -> if (bar.isCurrent) rangeName(DataUsageRange.TODAY) else dateText(bar.startMs, mupaTr(id = "d MMM", en = "MMM d", zh = "M月d日"))
}

/** "Pukul 08 sampai 12", "Rabu, 30 Des". */
@Composable
private fun barTime(range: DataUsageRange, bar: DataUsageBar): String = when (range) {
    DataUsageRange.TODAY, DataUsageRange.YESTERDAY -> {
        val from = dateText(bar.startMs, "HH")
        val to = (from.toInt() + MupaDataUsageTracker.SLOT_HOURS).toString().padStart(2, '0')
        mupaTr(id = "Pukul $from sampai $to", en = "From $from:00 to $to:00", zh = "$from:00 至 $to:00")
    }
    else -> if (bar.isCurrent) rangeName(DataUsageRange.TODAY) else dateText(bar.startMs, mupaTr(id = "EEEE, d MMM", en = "EEEE, MMM d", zh = "M月d日 EEEE"))
}

/** "Hari ini, paling banyak 59,5 MB pukul 08". */
@Composable
internal fun usageSummary(usage: DataUsageViewSnapshot): String {
    val range = when (usage.range) {
        DataUsageRange.WEEK -> mupaTr(id = "7 hari terakhir", en = "Last 7 days", zh = "最近 7 天")
        DataUsageRange.MONTH -> mupaTr(id = "30 hari terakhir", en = "Last 30 days", zh = "最近 30 天")
        else -> rangeName(usage.range)
    }
    val peak = usage.bars.maxByOrNull { it.totalBytes }?.takeIf { it.totalBytes > 0L }
        ?: return mupaTr(id = "$range, belum ada pemakaian", en = "$range, nothing used yet", zh = "$range，暂无使用")
    val size = MupaDataUsageTracker.formatBytes(peak.totalBytes)
    return when (usage.range) {
        DataUsageRange.TODAY, DataUsageRange.YESTERDAY -> dateText(peak.startMs, "HH").let {
            mupaTr(id = "$range, paling banyak $size pukul $it", en = "$range, most at $it:00 ($size)", zh = "$range，$it:00 最多（$size）")
        }
        DataUsageRange.WEEK -> dateText(peak.startMs, "EEEE").let {
            mupaTr(id = "$range, paling banyak $size hari $it", en = "$range, most on $it ($size)", zh = "$range，$it 最多（$size）")
        }
        DataUsageRange.MONTH -> dateText(peak.startMs, mupaTr(id = "d MMM", en = "MMM d", zh = "M月d日")).let {
            mupaTr(id = "$range, paling banyak $size tanggal $it", en = "$range, most on $it ($size)", zh = "$range，$it 最多（$size）")
        }
    }
}

// --- Hemat Kuota ---

@Composable
private fun SaverCard(engine: MupaEngineStatus, onDataSaverChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    LabPanel {
        Text(
            saverStatus(engine),
            Modifier.padding(top = 2.dp, bottom = 4.dp).testTag("data_saver_status"),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (engine.isDataSaverOn) SaverBlue else MaterialTheme.colorScheme.onSurface,
        )
        MupaSettingRow(
            title = mupaTr(id = "Hemat Kuota", en = "Data Saver", zh = "省流模式"),
            subtitle = mupaTr(id = "Suara dan sampul lebih ringan, lagu berikutnya tidak disiapkan dulu", en = "Lighter sound and covers, next songs are not prepared", zh = "音质与封面更省流量，不预先准备下一首"),
            checked = engine.isDataSaverChosen,
            onCheckedChange = onDataSaverChange,
        )
        MupaSettingRow(
            title = mupaTr(id = "Nyala sendiri di data seluler", en = "Turn on by itself on mobile data", zh = "使用移动数据时自动开启"),
            subtitle = mupaTr(id = "Di Wi-Fi kembali ke kualitas penuh", en = "Full quality again on Wi-Fi", zh = "连接 Wi-Fi 后恢复完整音质"),
            checked = engine.savesDataOnCellular,
            onCheckedChange = { FlagshipHyperEngine.setAutoDataSaverOnCellular(context, it) },
        )
        MupaSettingRow(
            title = mupaTr(id = "Dahulukan lagu di HP", en = "Use songs on this phone first", zh = "优先使用手机中的歌曲"),
            subtitle = mupaTr(id = "Lagu yang sudah diunduh tidak memakai kuota", en = "Downloaded songs use no data", zh = "已下载的歌曲不消耗流量"),
            checked = engine.prefersSavedSongs,
            onCheckedChange = { FlagshipHyperEngine.setPreferOfflineWhenStreaming(context, it) },
        )
    }
}

@Composable
internal fun saverStatus(engine: MupaEngineStatus): String = when {
    !engine.isDataSaverOn -> mupaTr(id = "Mati. Lagu diputar kualitas penuh.", en = "Off. Songs play in full quality.", zh = "已关闭。以完整音质播放。")
    engine.isDataSaverChosen -> mupaTr(id = "Nyala. Sekitar 0,4 MB per menit.", en = "On. About 0.4 MB a minute.", zh = "已开启。每分钟约 0.4 MB。")
    engine.savesDataOnCellular && engine.isMetered -> mupaTr(
        id = "Nyala karena kamu memakai data seluler. Sekitar 0,4 MB per menit.",
        en = "On because you are on mobile data. About 0.4 MB a minute.",
        zh = "正在使用移动数据，已自动开启。每分钟约 0.4 MB。",
    )
    else -> mupaTr(
        id = "Nyala mengikuti Penghemat Data di HP. Sekitar 0,4 MB per menit.",
        en = "On because this phone's Data Saver is on. About 0.4 MB a minute.",
        zh = "已跟随手机的流量节省程序开启。每分钟约 0.4 MB。",
    )
}

// --- Tanpa internet ---

@Composable
private fun OfflineCard(engine: MupaEngineStatus) {
    val context = LocalContext.current
    LaunchedEffect(context) { AutoOfflinePlaylistPrefs.ensureLoaded(context) }
    val makesPlaylists by AutoOfflinePlaylistPrefs.enabledFlow.collectAsStateWithLifecycle()
    val download by MobileDownloadPolicy.choice.collectAsStateWithLifecycle()
    LabPanel {
        MupaSettingRow(
            title = mupaTr(id = "Musik tetap jalan", en = "Music keeps playing", zh = "音乐继续播放"),
            subtitle = mupaTr(id = "Dilanjutkan dengan lagu yang sudah ada di HP", en = "Goes on with songs already on this phone", zh = "继续播放手机中已有的歌曲"),
            checked = engine.keepsPlayingOffline,
            onCheckedChange = { FlagshipHyperEngine.setKeepsPlayingWithoutInternet(context, it) },
        )
        MupaSettingRow(
            title = mupaTr(id = "Playlist dari unduhan", en = "Playlists from downloads", zh = "由下载生成歌单"),
            subtitle = mupaTr(id = "Favorit Offline dan Unduhan Terbaru dibuat sendiri", en = "Offline Favorites and Recent Downloads are made for you", zh = "自动生成离线收藏与最近下载"),
            checked = makesPlaylists,
            onCheckedChange = { AutoOfflinePlaylistPrefs.setEnabled(context, it) },
        )
        Text(
            mupaTr(id = "Mengunduh banyak lagu di data seluler", en = "Downloading many songs on mobile data", zh = "使用移动数据批量下载"),
            Modifier.padding(top = 8.dp, bottom = 2.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        MupaSegments(
            listOf(
                mupaTr(id = "Tanya dulu", en = "Ask first", zh = "先询问"),
                mupaTr(id = "Tunggu Wi-Fi", en = "Wait for Wi-Fi", zh = "等待 Wi-Fi"),
                mupaTr(id = "Langsung", en = "Right away", zh = "直接下载"),
            ),
            download.ordinal,
            { MobileDownloadPolicy.set(context, MobileDownloadChoice.entries[it]) },
            Modifier.padding(bottom = 4.dp),
        )
    }
}

// --- Ruang di HP ---

@Composable
private fun NetworkTestRow() {
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }
    fun test() {
        if (isRunning) return
        isRunning = true
        scope.launch {
            try {
                result = MupaNetworkDiagnosticsRunner.resetAndDiagnose()
            } finally {
                isRunning = false
            }
        }
    }
    LabRow(
        mupaTr(id = "Uji jaringan", en = "Test the network", zh = "测试网络"),
        if (isRunning) {
            mupaTr(id = "Menyambung ulang dan mengukur…", en = "Reconnecting and measuring…", zh = "正在重新连接并测速…")
        } else {
            result ?: mupaTr(id = "Sambungkan ulang dan ukur kecepatannya, sekitar 0,5 MB", en = "Reconnect and measure the speed, about 0.5 MB", zh = "重新连接并测速，约 0.5 MB")
        },
        onClick = ::test,
        trailing = { MupaTextButton(text = mupaTr("Uji", "Test", "测试"), accent = true, onClick = ::test) },
    )
}

@Composable
private fun SpaceCard(
    engine: MupaEngineStatus,
    message: String?,
    repair: ArtworkRepairProgress?,
    onClearSongs: () -> Unit,
    onClearPictures: () -> Unit,
    onRepairCovers: () -> Unit,
) {
    val context = LocalContext.current
    var songs by remember { mutableLongStateOf(0L) }
    var pictures by remember { mutableLongStateOf(0L) }
    LaunchedEffect(message) {
        val (a, b) = withContext(Dispatchers.IO) { MupaAudioCache.computeDiskUsageBytes(context) to MupaAudioCache.computeArtworkCacheBytes(context) }
        songs = a
        pictures = b
    }
    LabCard {
        LabRow(
            mupaTr(id = "Lagu yang pernah diputar", en = "Songs played before", zh = "播放过的歌曲"),
            mupaTr(
                id = "${sizeText(songs)} dari ${sizeText(engine.songSpaceBytes)}, diputar lagi tanpa kuota",
                en = "${sizeText(songs)} of ${sizeText(engine.songSpaceBytes)}, plays again without data",
                zh = "${sizeText(songs)} / ${sizeText(engine.songSpaceBytes)}，再次播放不耗流量",
            ),
            onClick = null,
            trailing = { ClearButton("data_clear_songs", songs > 0L, onClearSongs) },
        )
        LabRow(
            mupaTr(id = "Sampul dan lirik", en = "Covers and lyrics", zh = "封面与歌词"),
            mupaTr(id = "${sizeText(pictures)}, diambil lagi saat dibutuhkan", en = "${sizeText(pictures)}, fetched again when needed", zh = "${sizeText(pictures)}，需要时重新获取"),
            onClick = null,
            trailing = { ClearButton("data_clear_pictures", pictures > 0L, onClearPictures) },
        )
        val isRepairing = repair?.isRunning == true
        LabRow(
            mupaTr(id = "Perbaiki sampul kosong", en = "Fix missing covers", zh = "修复缺失封面"),
            if (isRepairing && repair.totalBrokenCount > 0) {
                mupaTr(
                    id = "Memeriksa ${repair.checkedCount} dari ${repair.totalBrokenCount}",
                    en = "Checking ${repair.checkedCount} of ${repair.totalBrokenCount}",
                    zh = "正在检查 ${repair.checkedCount} / ${repair.totalBrokenCount}",
                )
            } else {
                mupaTr(id = "Di playlist, Favorit, dan riwayat putar", en = "In playlists, Favorites and play history", zh = "歌单、收藏与播放历史中")
            },
            onClick = { if (!isRepairing) onRepairCovers() },
            trailing = { LabChevron() },
        )
    }
}

@Composable
private fun ClearButton(tag: String, isEnabled: Boolean, onClick: () -> Unit) {
    if (isEnabled) MupaTextButton(text = mupaTr(id = "Bersihkan", en = "Clear", zh = "清理"), accent = true, onClick = onClick, modifier = Modifier.testTag(tag))
}
