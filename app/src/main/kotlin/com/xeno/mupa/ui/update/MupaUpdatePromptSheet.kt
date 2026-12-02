package com.xeno.mupa.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.designsystem.theme.MupaRadii
import com.xeno.mupa.data.update.GitHubReleaseInfo
import com.xeno.mupa.data.update.MupaGitHubUpdater
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MupaUpdatePromptSheet(
    release: GitHubReleaseInfo,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePrimary = MaterialTheme.colorScheme.primary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }

    ModalBottomSheet(
        onDismissRequest = {
            if (!isDownloading && !release.forceUpdate) onDismiss()
        },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(themePrimary.copy(alpha = 0.16f))
                        .border(1.dp, themePrimary.copy(alpha = 0.34f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudSync,
                        contentDescription = null,
                        tint = themePrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = release.title.ifBlank { "Pembaruan Mupa ${release.tagName}" },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} → ${release.tagName}" +
                            if (release.isPrerelease) " · Beta" else " · Stabil",
                        style = MaterialTheme.typography.labelMedium,
                        color = themePrimary,
                    )
                }
            }

            if (release.body.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MupaRadii.Card)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Card)
                        .padding(14.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Yang Baru",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = release.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isDownloading) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(MupaRadii.Pill),
                    color = themePrimary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                )
            }

            statusText?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!release.forceUpdate) {
                    Box(
                        modifier = Modifier
                            .clip(MupaRadii.Pill)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MupaRadii.Pill)
                            .clickable(enabled = !isDownloading) {
                                MupaGitHubUpdater.snoozeVersion(context, release.tagName)
                                onSnooze()
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Nanti",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(MupaRadii.Pill)
                        .background(themePrimary)
                        .clickable(enabled = !isDownloading) {
                            if (release.apkDownloadUrl == null) {
                                MupaGitHubUpdater.openReleasesPage(context, release.htmlUrl)
                                return@clickable
                            }
                            val cached = downloadedApk
                            if (cached != null && cached.exists()) {
                                val started = MupaGitHubUpdater.launchApkInstaller(context, cached)
                                statusText = if (started) {
                                    "Installer dibuka · Ketuk Pasang untuk memperbarui."
                                } else {
                                    "Aktifkan izin pasang aplikasi lalu ketuk Pasang APK lagi."
                                }
                                return@clickable
                            }
                            isDownloading = true
                            progress = 0f
                            statusText = "Mengunduh ${release.apkFileName ?: "APK"}..."
                            scope.launch {
                                val dl = MupaGitHubUpdater.downloadReleaseApk(context, release) { done, total ->
                                    if (total > 0L) {
                                        progress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                        statusText = String.format(
                                            Locale.US,
                                            "Mengunduh %.1f / %.1f MB",
                                            done / (1024f * 1024f),
                                            total / (1024f * 1024f),
                                        )
                                    }
                                }
                                isDownloading = false
                                dl.onSuccess { apk ->
                                    downloadedApk = apk
                                    val conflict = MupaGitHubUpdater.hasSignatureConflict(context, apk)
                                    val started = MupaGitHubUpdater.launchApkInstaller(context, apk)
                                    statusText = when {
                                        conflict -> "Kunci tanda tangan diperbarui. Jika gagal pasang, copot Mupa lama dulu sekali — update selanjutnya otomatis tanpa konflik."
                                        started -> "Installer dibuka · Ketuk Pasang untuk memperbarui."
                                        else -> "Izinkan sumber tidak dikenal, lalu ketuk Pasang APK."
                                    }
                                }.onFailure { err ->
                                    statusText = err.message ?: "Unduhan gagal. Coba buka halaman GitHub."
                                }
                            }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = when {
                            isDownloading -> "Mengunduh..."
                            downloadedApk?.exists() == true -> "Pasang APK"
                            release.apkDownloadUrl != null -> "Unduh & Pasang"
                            else -> "Buka Rilis GitHub"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color.Black,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable {
                            MupaGitHubUpdater.openReleasesPage(context, release.htmlUrl)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Buka di GitHub",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
