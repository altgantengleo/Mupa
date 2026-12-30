package com.xeno.mupa.ui.update

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.data.update.GitHubReleaseInfo
import com.xeno.mupa.data.update.MupaGitHubUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

/** Satu alur unduh -> periksa -> pasang untuk lembar pembaruan dan Pengaturan. */
@Stable
class MupaApkUpdateState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    var isDownloading by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var statusText by mutableStateOf<String?>(null)
        private set
    private var downloadedApk by mutableStateOf<File?>(null)

    val isReadyToInstall: Boolean get() = downloadedApk?.exists() == true

    fun downloadOrInstall(release: GitHubReleaseInfo) {
        if (isDownloading) return
        downloadedApk?.takeIf { it.exists() }?.let {
            install(it)
            return
        }
        isDownloading = true
        progress = 0f
        statusText = mupaText("Mengunduh...", "Downloading...", "下载中...")
        scope.launch {
            val result = MupaGitHubUpdater.downloadReleaseApk(context, release) { done, total ->
                if (total > 0L) {
                    progress = (done.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                    val size = String.format(Locale.US, "%.1f / %.1f MB", done / BYTES_PER_MB, total / BYTES_PER_MB)
                    statusText = mupaText("Mengunduh $size", "Downloading $size", "正在下载 $size")
                }
            }
            isDownloading = false
            result.onSuccess { apk ->
                if (MupaGitHubUpdater.hasSignatureConflict(context, apk)) {
                    apk.delete()
                    statusText = signatureConflictText(Build.VERSION.SDK_INT)
                } else {
                    downloadedApk = apk
                    install(apk)
                }
            }.onFailure { statusText = it.message }
        }
    }

    private fun install(apk: File) {
        statusText = if (MupaGitHubUpdater.launchApkInstaller(context, apk)) {
            mupaText(
                "Ketuk Pasang di layar berikutnya. Datamu tetap aman.",
                "Tap Install on the next screen. Your data stays safe.",
                "请在下一个界面点击安装，数据会保留。",
            )
        } else {
            mupaText(
                "Izinkan Mupa memasang aplikasi, lalu ketuk Pasang APK lagi.",
                "Allow Mupa to install apps, then tap Install APK again.",
                "请允许 Mupa 安装应用，然后再次点击安装 APK。",
            )
        }
    }

    private companion object {
        const val BYTES_PER_MB = 1024f * 1024f
    }
}

@Composable
fun rememberMupaApkUpdateState(): MupaApkUpdateState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) { MupaApkUpdateState(context, scope) }
}

/** Android 8 tidak mengenal rotasi kunci, jadi di sana copot-pasang memang satu-satunya jalan. */
internal fun signatureConflictText(sdkInt: Int): String =
    if (sdkInt < Build.VERSION_CODES.P) {
        mupaText(
            "Kunci aplikasi berbeda, jadi Android 8 menolak memperbarui langsung. Simpan cadangan dulu di " +
                "Pengaturan → Data & Cadangan, baru copot Mupa dan pasang versi ini.",
            "The app key differs, so Android 8 won't update in place. Save a backup first in " +
                "Settings → Data & Backup, then uninstall Mupa and install this version.",
            "应用签名不同，Android 8 无法直接更新。请先在 设置 → 数据与备份 中备份，再卸载 Mupa 并安装此版本。",
        )
    } else {
        mupaText(
            "APK ini ditandatangani dengan kunci yang bukan milik Mupa terpasang, jadi tidak dipasang. " +
                "Jangan copot Mupa. Unduh ulang dari halaman GitHub resmi.",
            "This APK isn't signed with the installed Mupa's key, so it was not installed. " +
                "Don't uninstall Mupa. Download it again from the official GitHub page.",
            "此 APK 的签名与已安装的 Mupa 不符，因此未安装。请勿卸载 Mupa，请从官方 GitHub 页面重新下载。",
        )
    }
