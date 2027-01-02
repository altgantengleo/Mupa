package com.xeno.mupa.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.xeno.mupa.core.designsystem.component.MupaPrimaryButton
import com.xeno.mupa.core.designsystem.component.MupaSegments
import com.xeno.mupa.data.update.MupaGitHubUpdater
import com.xeno.mupa.data.update.MupaUpdateChannel
import com.xeno.mupa.data.update.MupaUpdateCheckResult
import com.xeno.mupa.ui.screens.settings.LabCard
import com.xeno.mupa.ui.screens.settings.LabRow
import com.xeno.mupa.ui.update.rememberMupaApkUpdateState
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xeno.mupa.core.designsystem.component.MupaSecondaryButton
import com.xeno.mupa.core.designsystem.component.MupaTextButton
import com.xeno.mupa.core.designsystem.component.mupaAppleTonalFill
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.designsystem.theme.mupaTr
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.core.designsystem.theme.MupaSpacing

@Composable
internal fun AppUpdateCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var channel by remember { mutableStateOf(MupaGitHubUpdater.getChannel(context)) }
    var isChecking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<MupaUpdateCheckResult?>(null) }
    val update = rememberMupaApkUpdateState()

    fun check() {
        if (isChecking || update.isDownloading) return
        isChecking = true
        scope.launch {
            try {
                result = MupaGitHubUpdater.checkLatestRelease(channel = channel, forceNetwork = true)
            } finally {
                isChecking = false
            }
        }
    }

    LabCard {
        LabRow(
            mupaTr(id = "Versi baru", en = "New version", zh = "新版本"),
            if (isChecking) {
                mupaTr(id = "Memeriksa di GitHub…", en = "Checking on GitHub…", zh = "正在 GitHub 上检查…")
            } else {
                when (val it = result) {
                    null -> mupaTr(id = "Diambil dari halaman rilis di GitHub", en = "Comes from the releases page on GitHub", zh = "来自 GitHub 发布页")
                    is MupaUpdateCheckResult.UpToDate -> mupaTr(id = "Mupa ${it.currentVersion} sudah paling baru", en = "Mupa ${it.currentVersion} is the latest", zh = "Mupa ${it.currentVersion} 已是最新版本")
                    is MupaUpdateCheckResult.UpdateAvailable -> mupaTr(id = "${it.release.tagName} sudah tersedia", en = "${it.release.tagName} is available", zh = "${it.release.tagName} 可用")
                    is MupaUpdateCheckResult.Error -> mupaTr(id = "Belum berhasil: ${it.message}", en = "That did not work: ${it.message}", zh = "未成功：${it.message}")
                }
            },
            onClick = null,
            trailing = { MupaTextButton(text = mupaTr("Cek", "Check", "检查"), accent = true, onClick = ::check) },
        )
        val channels = MupaUpdateChannel.entries
        MupaSegments(
            channels.map { if (it == MupaUpdateChannel.RELEASE) mupaTr("Stabil", "Stable", "稳定版") else "Beta" },
            channels.indexOf(channel),
            onSelect = {
                if (!isChecking && !update.isDownloading) {
                    channel = channels[it]
                    MupaGitHubUpdater.setChannel(context, channel)
                    check()
                }
            },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
        )
        (result as? MupaUpdateCheckResult.UpdateAvailable)?.release?.let { release ->
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(release.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
                if (release.body.isNotBlank()) {
                    Text(
                        release.body.lines().take(5).joinToString("\n"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (update.isDownloading) {
                    LinearProgressIndicator(
                        progress = { update.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(MupaRadii.Pill),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    )
                }
                update.statusText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (release.apkDownloadUrl != null) {
                        MupaPrimaryButton(
                            text = when {
                                update.isDownloading -> mupaTr("Mengunduh…", "Downloading…", "下载中…")
                                update.isReadyToInstall -> mupaTr("Pasang", "Install", "安装")
                                else -> mupaTr("Unduh & Pasang", "Download & Install", "下载并安装")
                            },
                            onClick = { update.downloadOrInstall(release) },
                            modifier = Modifier.weight(1f),
                            enabled = !update.isDownloading,
                        )
                    }
                    MupaSecondaryButton(text = "GitHub", onClick = { MupaGitHubUpdater.openReleasesPage(context, release.htmlUrl) })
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
                "Hilt (Apache-2.0), OkHttp & Coil 3 (Apache-2.0), " +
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
                    .background(mupaAppleTonalFill())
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
                    text = mupaTr("Tambah sumber lirik", "Add a lyric source", "添加歌词来源"),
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
                        label = { Text(mupaTr("Alamat (https)", "Address (https)", "地址（https）")) },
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
                                    .background(if (selected) themePrimary.copy(alpha = 0.22f) else mupaAppleTonalFill())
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
                                        "${it.name} ditambahkan",
                                        "${it.name} added",
                                        "已添加 ${it.name}",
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
                text = mupaTr(
                    "8 bawaan, ${resources.count { it.enabled }} tambahan",
                    "8 built in, ${resources.count { it.enabled }} added",
                    "8 个内置，${resources.count { it.enabled }} 个扩展",
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = statusNote ?: mupaTr(
                "Dipakai kalau sumber bawaan tidak punya liriknya",
                "Used when the built-in sources have no lyrics",
                "内置来源没有歌词时使用",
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
                    mupaTr("Unduh paket", "Get the pack", "下载资源包")
                },
                icon = Icons.Rounded.CloudSync,
                onClick = {
                    if (isDownloading || store == null) return@MupaSecondaryButton
                    isDownloading = true
                    statusNote = mupaText(
                        "Mengunduh dan memeriksa sumber lirik…",
                        "Getting and checking the lyric sources…",
                        "正在下载并检查歌词来源…",
                    )
                    scope.launch {
                        val res = store.downloadCuratedPack()
                        statusNote = res.fold(
                            onSuccess = { n ->
                                mupaText(
                                    "$n sumber lirik siap dipakai",
                                    "$n lyric sources ready to use",
                                    "$n 个歌词来源已就绪",
                                )
                            },
                            onFailure = {
                                mupaText(
                                    "Belum berhasil. Periksa internet, lalu coba lagi.",
                                    "That did not work. Check the internet and try again.",
                                    "未成功，请检查网络后重试。",
                                )
                            },
                        )
                        isDownloading = false
                    }
                },
                modifier = Modifier.weight(1f),
            )
            MupaSecondaryButton(
                text = mupaTr("Alamat sendiri", "Own address", "自定义地址"),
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
                            .background(mupaAppleTonalFill())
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
