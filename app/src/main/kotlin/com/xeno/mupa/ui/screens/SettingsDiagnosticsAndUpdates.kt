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

@Composable
internal fun MupaGitHubUpdateBlock(
    themePrimary: Color,
    themePrimaryTint: Color,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedChannel by remember { mutableStateOf(com.xeno.mupa.data.update.MupaGitHubUpdater.getChannel(context)) }
    var isChecking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<com.xeno.mupa.data.update.MupaUpdateCheckResult?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadStatusText by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<java.io.File?>(null) }

    fun triggerCheck(channelOverride: com.xeno.mupa.data.update.MupaUpdateChannel = selectedChannel) {
        if (isChecking || isDownloading) return
        isChecking = true
        downloadStatusText = null
        scope.launch {
            checkResult = com.xeno.mupa.data.update.MupaGitHubUpdater.checkLatestRelease(
                channel = channelOverride,
                forceNetwork = true,
            )
            isChecking = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(themePrimaryTint)
                        .border(1.dp, themePrimary.copy(alpha = 0.28f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isChecking) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = themePrimary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = mupaTr("Pembaruan GitHub", "GitHub Updates", "GitHub 更新"),
                            tint = themePrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = mupaTr("Pembaruan GitHub", "GitHub Updates", "GitHub 更新"),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = when (val res = checkResult) {
                        null -> mupaTr(
                            "${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_OWNER}/${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_NAME} · Cek rilis APK langsung",
                            "${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_OWNER}/${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_NAME} · Check APK releases directly",
                            "${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_OWNER}/${com.xeno.mupa.data.update.MupaGitHubUpdater.REPO_NAME} · 直接检查 APK 更新",
                        )
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpToDate -> {
                            val tagSuffix = res.latestTag?.let { " (GitHub: $it)" }.orEmpty()
                            mupaTr(
                                "Mupa v${res.currentVersion} sudah paling baru$tagSuffix",
                                "Mupa v${res.currentVersion} is up to date$tagSuffix",
                                "Mupa v${res.currentVersion} 已是最新版本$tagSuffix",
                            )
                        }
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable ->
                            mupaTr(
                                "${res.release.tagName} tersedia · Siap diunduh",
                                "${res.release.tagName} available · Ready to download",
                                "${res.release.tagName} 可用 · 可立即下载",
                            )
                        is com.xeno.mupa.data.update.MupaUpdateCheckResult.Error ->
                            mupaTr(
                                "Gagal memeriksa: ${res.message}",
                                "Check failed: ${res.message}",
                                "检查失败：${res.message}",
                            )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (checkResult is com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable) {
                            themePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(MupaRadii.Pill)
                    .background(themePrimaryTint)
                    .border(1.dp, themePrimary.copy(alpha = 0.34f), MupaRadii.Pill)
                    .clickable(enabled = !isChecking && !isDownloading) { triggerCheck() }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isChecking) mupaTr("Mengecek...", "Checking...", "检查中...") else mupaTr("Cek", "Check", "检查"),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = themePrimary,
                )
            }
        }

        // Pemilih kanal rilis: Stabil (update.json CDN) vs Beta (Prerelease GitHub)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            com.xeno.mupa.data.update.MupaUpdateChannel.entries.forEach { channel ->
                val isSelected = channel == selectedChannel
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MupaRadii.Pill)
                        .background(
                            if (isSelected) themePrimaryTint
                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.45f),
                        )
                        .border(
                            1.dp,
                            if (isSelected) themePrimary.copy(alpha = 0.42f)
                            else MaterialTheme.colorScheme.outlineVariant,
                            MupaRadii.Pill,
                        )
                        .clickable(enabled = !isChecking && !isDownloading) {
                            selectedChannel = channel
                            com.xeno.mupa.data.update.MupaGitHubUpdater.setChannel(context, channel)
                            triggerCheck(channel)
                        }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = channel.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (isSelected) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        val available = checkResult as? com.xeno.mupa.data.update.MupaUpdateCheckResult.UpdateAvailable
        if (available != null) {
            val rel = available.release
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Card)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.48f))
                    .border(1.dp, themePrimary.copy(alpha = 0.28f), MupaRadii.Card)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = rel.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (rel.body.isNotBlank()) {
                    Text(
                        text = rel.body.lines().take(5).joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isDownloading) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(MupaRadii.Pill),
                        color = themePrimary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    )
                }
                downloadStatusText?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (rel.apkDownloadUrl != null) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MupaRadii.Pill)
                                .background(themePrimary)
                                .clickable(enabled = !isDownloading) {
                                    val cached = downloadedApk
                                    if (cached != null && cached.exists()) {
                                        val started = com.xeno.mupa.data.update.MupaGitHubUpdater.launchApkInstaller(context, cached)
                                        if (!started) {
                                            downloadStatusText = "Aktifkan izin pasang aplikasi lalu ketuk Pasang lagi."
                                        }
                                        return@clickable
                                    }
                                    isDownloading = true
                                    downloadProgress = 0f
                                    downloadStatusText = "Mengunduh ${rel.apkFileName ?: "APK"}..."
                                    scope.launch {
                                        val dl = com.xeno.mupa.data.update.MupaGitHubUpdater.downloadReleaseApk(
                                            context = context,
                                            release = rel,
                                        ) { done, total ->
                                            if (total > 0L) {
                                                downloadProgress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                                val doneMb = done / (1024f * 1024f)
                                                val totalMb = total / (1024f * 1024f)
                                                downloadStatusText = String.format(
                                                    java.util.Locale.US,
                                                    "Mengunduh %.1f / %.1f MB",
                                                    doneMb,
                                                    totalMb,
                                                )
                                            }
                                        }
                                        isDownloading = false
                                        dl.onSuccess { apk ->
                                            downloadedApk = apk
                                            val conflict = com.xeno.mupa.data.update.MupaGitHubUpdater.hasSignatureConflict(context, apk)
                                            val started = com.xeno.mupa.data.update.MupaGitHubUpdater.launchApkInstaller(context, apk)
                                            downloadStatusText = when {
                                                conflict -> "Kunci tanda tangan diperbarui. Jika gagal pasang, copot Mupa lama dulu sekali — update berikutnya otomatis tanpa konflik."
                                                started -> "Installer dibuka · Ketuk Pasang untuk memperbarui."
                                                else -> "Izinkan sumber tidak dikenal, lalu ketuk Pasang APK."
                                            }
                                        }.onFailure { err ->
                                            downloadStatusText = err.message ?: "Gagal mengunduh APK."
                                        }
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = when {
                                    isDownloading -> mupaTr("Mengunduh...", "Downloading...", "下载中...")
                                    downloadedApk?.exists() == true -> mupaTr("Pasang APK", "Install APK", "安装 APK")
                                    else -> mupaTr("Unduh & Pasang", "Download & Install", "下载并安装")
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                            .clickable {
                                com.xeno.mupa.data.update.MupaGitHubUpdater.openReleasesPage(context, rel.htmlUrl)
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "GitHub",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Layar Atribusi & Lisensi terpisah membaca teks penuh dari assets/NOTICE.txt (Fase 2S — D).
 */
@Composable
fun AttributionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val noticeText = remember(context) {
        runCatching {
            context.assets.open("NOTICE.txt").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse {
            "Mupa — Open-Source Android Music Player (GNU GPL-3.0).\n" +
                "Pustaka: AndroidX/Media3 (Apache-2.0), Kotlin & Coroutines (Apache-2.0), " +
                "Hilt (Apache-2.0), OkHttp & Coil 3 (Apache-2.0), Haze (Apache-2.0), " +
                "Plus Jakarta Sans (OFL-1.1), NewPipeExtractor (GPL-3.0), Rust crates (MIT/Apache-2.0/MPL-2.0)."
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = MupaSpacing.ScreenHorizontal,
            end = MupaSpacing.ScreenHorizontal,
            top = 8.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "attr_topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("attribution_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = mupaTr("Kembali ke Pengaturan", "Back to Settings", "返回设置"),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = mupaTr("Atribusi & Lisensi", "Attribution & Licenses", "归属与开源许可"),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        item(key = "attr_body") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MupaRadii.Card)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                    .padding(16.dp),
            ) {
                Text(
                    text = noticeText.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun MupaDataUsageChartCard(
    themePrimary: Color,
) {
    val context = LocalContext.current
    val trackerVersion by com.xeno.mupa.data.stats.MupaDataUsageTracker.version.collectAsStateWithLifecycle()
    var selectedRangeIndex by rememberSaveable { mutableIntStateOf(0) }
    var selectedBarIndex by remember(selectedRangeIndex) { mutableStateOf<Int?>(null) }
    val ranges = com.xeno.mupa.data.stats.DataUsageRange.entries
    val selectedRange = ranges.getOrElse(selectedRangeIndex) { com.xeno.mupa.data.stats.DataUsageRange.TODAY }
    val dataSaverBlue = Color(0xFF38BDF8)

    // Auto-refresh akurat setiap 3 detik selama kartu Pemakaian Data tampil di layar (tanpa notifikasi)
    androidx.compose.runtime.LaunchedEffect(context) {
        while (true) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.xeno.mupa.data.stats.MupaDataUsageTracker.sampleNow(context)
            }
            kotlinx.coroutines.delay(3_000L)
        }
    }

    val snapshot = remember(trackerVersion, selectedRange) {
        com.xeno.mupa.data.stats.MupaDataUsageTracker.getSnapshot(context, selectedRange)
    }
    val inspectedBar = selectedBarIndex?.let { snapshot.bars.getOrNull(it) }

    SettingsGroupCard(title = mupaTr("Pemakaian Data", "Data Usage", "流量使用")) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalBytes),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = TABULAR_NUMS_FEATURE,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitleText = if (inspectedBar != null) {
                        buildString {
                            append(inspectedBar.detailLabel)
                            append(" · ")
                            append(com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(inspectedBar.totalBytes))
                            if (inspectedBar.saverBytes > 0L) {
                                append(mupaText(" (hemat ~", " (saved ~", " (节省约 "))
                                append(com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(inspectedBar.estimatedSavedBytes))
                                append(")")
                            }
                        }
                    } else {
                        mupaTr(
                            "Auto-refresh 3 dtk · ${selectedRange.label}",
                            "Auto-refresh 3s · ${selectedRange.label}",
                            "每 3 秒自动刷新 · ${selectedRange.label}",
                        )
                    }
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (inspectedBar != null) {
                            if (inspectedBar.saverBytes > inspectedBar.normalBytes) dataSaverBlue else themePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Pill estimasi kuota yang berhasil dihemat saat Data Saver aktif (warna biru minimalis)
                if (snapshot.estimatedSavedBytes > 0L) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = mupaTr(
                                "Hemat ~${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.estimatedSavedBytes)}",
                                "Saved ~${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.estimatedSavedBytes)}",
                                "节省约 ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.estimatedSavedBytes)}",
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = TABULAR_NUMS_FEATURE,
                            ),
                            color = dataSaverBlue,
                            modifier = Modifier
                                .clip(MupaRadii.Pill)
                                .background(dataSaverBlue.copy(alpha = 0.14f))
                                .border(1.dp, dataSaverBlue.copy(alpha = 0.34f), MupaRadii.Pill)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                } else if (snapshot.peakBytes > 0L) {
                    Text(
                        text = mupaTr(
                            "Puncak ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.peakBytes)}",
                            "Peak ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.peakBytes)}",
                            "峰值 ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.peakBytes)}",
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Pemilih rentang minimalis (Hari Ini · Kemarin · 1 Minggu · 1 Bulan maks)
            MupaSegmentedTabs(
                items = ranges.map { it.label },
                selectedIndex = selectedRangeIndex.coerceIn(0, ranges.lastIndex),
                onSelect = { selectedRangeIndex = it },
            )

            // Grafik batang bertumpuk (Stacked): Normal (warna tema) + Hemat Kuota (biru) bisa tercampur di jam/hari apa pun!
            val isMonth = selectedRange == com.xeno.mupa.data.stats.DataUsageRange.MONTH
            val maxBytes = snapshot.peakBytes.coerceAtLeast(1L)
            val barSpacing = if (isMonth) 2.5.dp else 8.dp
            val chartHeight = 96.dp

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                    horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    snapshot.bars.forEachIndexed { idx, bar ->
                        val rawFraction = if (snapshot.peakBytes > 0L) {
                            (bar.totalBytes.toFloat() / maxBytes.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val targetFraction = if (bar.totalBytes > 0L) rawFraction.coerceAtLeast(0.08f) else 0.04f
                        val animFraction by androidx.compose.animation.core.animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = MupaMotion.emphasizedTween(280),
                            label = "dataUsageBar_$idx",
                        )
                        val isSelected = selectedBarIndex == idx
                        val isPeak = snapshot.peakBytes > 0L && bar.totalBytes == snapshot.peakBytes
                        val emphasize = isSelected || bar.isCurrent || isPeak
                        val normalColor = when {
                            bar.totalBytes <= 0L -> MaterialTheme.colorScheme.surfaceContainerHigh
                            emphasize -> themePrimary.copy(alpha = 0.90f)
                            else -> themePrimary.copy(alpha = 0.40f)
                        }
                        val saverColor = when {
                            emphasize -> dataSaverBlue
                            else -> dataSaverBlue.copy(alpha = 0.68f)
                        }
                        val barShape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clickable {
                                    selectedBarIndex = if (selectedBarIndex == idx) null else idx
                                },
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (bar.totalBytes <= 0L) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animFraction)
                                        .clip(barShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                            } else {
                                val saverWeight = (bar.saverBytes.toFloat() / bar.totalBytes.toFloat()).coerceIn(0f, 1f)
                                val normalWeight = (1f - saverWeight).coerceIn(0f, 1f)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(animFraction)
                                        .clip(barShape),
                                ) {
                                    if (saverWeight > 0.001f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(saverWeight)
                                                .background(saverColor),
                                        )
                                    }
                                    if (normalWeight > 0.001f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(normalWeight)
                                                .background(normalColor),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Label sumbu X minimalis
                if (isMonth) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val firstLbl = snapshot.bars.firstOrNull()?.label.orEmpty()
                        val midLbl = snapshot.bars.getOrNull(snapshot.bars.size / 2)?.label.orEmpty()
                        val lastLbl = snapshot.bars.lastOrNull()?.label.orEmpty()
                        Text(
                            text = firstLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = midLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = lastLbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = themePrimary,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(barSpacing),
                    ) {
                        snapshot.bars.forEachIndexed { idx, bar ->
                            val highlight = selectedBarIndex == idx || (selectedBarIndex == null && bar.isCurrent)
                            Text(
                                text = bar.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (highlight) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Legenda ringkas Normal vs Hemat Kuota (biru)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(themePrimary),
                        )
                        Text(
                            text = mupaTr(
                                "Normal · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalNormalBytes)}",
                                "Standard · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalNormalBytes)}",
                                "标准 · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalNormalBytes)}",
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dataSaverBlue),
                        )
                        Text(
                            text = mupaTr(
                                "Hemat Kuota · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalSaverBytes)}",
                                "Data Saver · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalSaverBytes)}",
                                "省流 · ${com.xeno.mupa.data.stats.MupaDataUsageTracker.formatBytes(snapshot.totalSaverBytes)}",
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = TABULAR_NUMS_FEATURE),
                            color = if (snapshot.totalSaverBytes > 0L) dataSaverBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * v7.3.7: Bagian "Sumber Lirik Tambahan (Resource)" di Pengaturan -> Data & Cadangan.
 * Memungkinkan pengunduhan paket resource lirik kurasi & penambahan mirror URL kustom secara permanen
 * sehingga langsung tersedia di lembar Sumber Lirik tanpa rebuild APK.
 */
@Composable
internal fun MupaLyricsResourcesSection(
    themePrimary: Color,
) {
    val store = com.xeno.mupa.data.lyrics.MupaLyricsResourceStore.activeInstance
    val resources by (store?.resources ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList()) })
        .collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var statusNote by remember { mutableStateOf<String?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customProtocol by remember { mutableStateOf(com.xeno.mupa.data.lyrics.LyricsResourceProtocol.YOULYPLUS_MIRROR) }
    var customErr by remember { mutableStateOf<String?>(null) }

    if (showAddDialog && store != null) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = mupaTr("Tambah Resource Lirik", "Add Lyrics Resource", "添加歌词资源"),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it.take(36); customErr = null },
                        singleLine = true,
                        label = { Text(mupaTr("Nama sumber", "Source name", "资源名称")) },
                        placeholder = { Text("Mirror YouLyPlus") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it; customErr = null },
                        singleLine = true,
                        label = { Text("Base URL (HTTPS)") },
                        placeholder = { Text("https://lyricsplus.binimum.org") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        com.xeno.mupa.data.lyrics.LyricsResourceProtocol.entries.forEach { proto ->
                            val selected = customProtocol == proto
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MupaRadii.Pill)
                                    .background(if (selected) themePrimary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        1.dp,
                                        if (selected) themePrimary else MaterialTheme.colorScheme.outlineVariant,
                                        MupaRadii.Pill,
                                    )
                                    .clickable { customProtocol = proto }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = proto.id.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                    color = if (selected) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (!customErr.isNullOrBlank()) {
                        Text(
                            text = customErr!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                MupaTextButton(
                    text = mupaTr("Simpan", "Save", "保存"),
                    accent = true,
                    onClick = {
                        scope.launch {
                            val res = store.addCustomResource(customName, customProtocol, customUrl)
                            res.fold(
                                onSuccess = {
                                    customName = ""
                                    customUrl = ""
                                    customErr = null
                                    showAddDialog = false
                                    statusNote = mupaText(
                                        "Resource \"${it.name}\" tersimpan permanen di Sumber Lirik.",
                                        "Resource \"${it.name}\" saved permanently to Lyrics Sources.",
                                        "资源“${it.name}”已永久保存到歌词来源。",
                                    )
                                },
                                onFailure = { customErr = it.message },
                            )
                        }
                    },
                )
            },
            dismissButton = {
                MupaTextButton(
                    text = mupaTr("Batal", "Cancel", "取消"),
                    onClick = { showAddDialog = false },
                )
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = mupaTr("Sumber Lirik Tambahan (Resource)", "Extra Lyrics Resources", "扩展歌词资源"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = mupaTr(
                    "8 bawaan + ${resources.count { it.enabled }} ekstra",
                    "8 built-in + ${resources.count { it.enabled }} extra",
                    "8 内置 + ${resources.count { it.enabled }} 扩展",
                ),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = themePrimary,
            )
        }
        Text(
            text = statusNote ?: mupaTr(
                "Unduh paket resource cadangan (butuh internet 1×) atau tambah mirror URL — otomatis tersimpan permanen di Sumber Lirik.",
                "Download curated backup resources (needs internet once) or add custom mirror URLs — saved permanently in Lyrics Sources.",
                "下载精选备用歌词资源（仅首次联网）或添加自定义镜像地址，将永久显示在歌词来源中。",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (isDownloading) themePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MupaSecondaryButton(
                text = if (isDownloading) {
                    mupaTr("Mengunduh…", "Downloading…", "下载中…")
                } else {
                    mupaTr("Unduh Resource", "Download Pack", "下载资源包")
                },
                icon = Icons.Rounded.CloudSync,
                onClick = {
                    if (isDownloading || store == null) return@MupaSecondaryButton
                    isDownloading = true
                    statusNote = mupaText(
                        "Memverifikasi & mengunduh paket resource lirik…",
                        "Verifying & downloading lyrics resource pack…",
                        "正在校验并下载歌词资源包…",
                    )
                    scope.launch {
                        val res = store.downloadCuratedPack()
                        statusNote = res.fold(
                            onSuccess = { n ->
                                mupaText(
                                    "$n resource lirik terverifikasi & aktif permanen di Sumber Lirik.",
                                    "$n lyrics resources verified & permanently active in Lyrics Sources.",
                                    "已校验 $n 个歌词资源，现已永久加入歌词来源。",
                                )
                            },
                            onFailure = {
                                mupaText(
                                    "Gagal mengunduh resource — cek koneksi internet.",
                                    "Failed to download resources — check internet connection.",
                                    "下载资源失败，请检查网络连接。",
                                )
                            },
                        )
                        isDownloading = false
                    }
                },
                modifier = Modifier.weight(1f),
            )
            MupaSecondaryButton(
                text = mupaTr("+ URL Kustom", "+ Custom URL", "+ 自定义源"),
                icon = Icons.Rounded.Edit,
                onClick = {
                    customErr = null
                    showAddDialog = true
                },
                modifier = Modifier.weight(1f),
            )
        }

        if (resources.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                resources.forEach { resEntry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = resEntry.name,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = if (resEntry.enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${resEntry.protocol.label} · ${resEntry.baseUrl.removePrefix("https://")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MupaTextButton(
                            text = if (resEntry.enabled) mupaTr("Aktif", "On", "开启") else mupaTr("Mati", "Off", "关闭"),
                            accent = resEntry.enabled,
                            onClick = { store?.setEnabled(resEntry.id, !resEntry.enabled) },
                        )
                        MupaTextButton(
                            text = mupaTr("Hapus", "Remove", "移除"),
                            onClick = { store?.removeResource(resEntry.id) },
                        )
                    }
                }
            }
        }
    }
}
