package com.xeno.mupa.data.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

enum class MupaUpdateChannel(val label: String, val description: String) {
    RELEASE("Stabil (Release)", "Hanya rilis resmi siap pakai"),
    BETA("Beta / Prerelease", "Termasuk uji coba & rilis awal GitHub"),
}

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkDownloadUrl: String?,
    val fallbackApkDownloadUrl: String? = null,
    val apkFileName: String?,
    val apkSizeBytes: Long,
    val isPrerelease: Boolean,
    val forceUpdate: Boolean = false,
    val iosIpaUrl: String? = null,
    val altStoreSourceUrl: String? = null,
    val apkSha256: String? = null,
    val fallbackApkSha256: String? = null,
)

sealed interface MupaUpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : MupaUpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestTag: String?) : MupaUpdateCheckResult
    data class Error(val message: String) : MupaUpdateCheckResult
}

/**
 * Zero-Server Multi-Platform Updater untuk Mupa (v2.5 — 100% Pure Kotlin, 0 Rust, 0 Server 24/7).
 * - Prioritas 1 (Kanal Stabil): `update.json` via jsDelivr CDN -> fallback raw.githubusercontent.com -> fallback GitHub API.
 *   Anti rate-limit 60 req/jam, mendukung flag `enabled` & `forceUpdate` untuk kontrol late-update.
 * - Kanal Beta: memeriksa GitHub Releases + prerelease dan mengambil versi tertinggi.
 * - Dilengkapi cache TTL 15 menit dan snooze 24 jam agar tidak mengganggu pengguna.
 */
object MupaGitHubUpdater {
    const val REPO_OWNER = "altgantengleo"
    const val REPO_NAME = "Mupa"
    const val RELEASES_WEB_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases"

    private const val UPDATE_JSON_CDN_URL =
        "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@main/update.json"
    private const val UPDATE_JSON_RAW_URL =
        "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/update.json"
    private const val LATEST_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    private const val ALL_RELEASES_API_URL =
        "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=10"

    private const val PREFS_NAME = "mupa_updater_prefs"
    private const val KEY_CHANNEL = "update_channel"
    private const val KEY_SNOOZED_TAG = "snoozed_tag"
    private const val KEY_SNOOZED_UNTIL_MS = "snoozed_until_ms"
    private const val SNOOZE_DURATION_MS = 24L * 60L * 60L * 1000L
    private const val CACHE_TTL_MS = 15L * 60L * 1000L

    @Volatile
    private var lastCheckElapsedMs: Long = 0L

    @Volatile
    private var lastCheckChannel: MupaUpdateChannel? = null

    @Volatile
    private var lastCachedResult: MupaUpdateCheckResult? = null

    @Volatile
    private var sharedBaseClient: OkHttpClient? = null

    fun attachHttpClient(baseClient: OkHttpClient) {
        sharedBaseClient = baseClient
    }

    private fun activeHttpClient(): OkHttpClient =
        sharedBaseClient?.newBuilder()
            ?.connectTimeout(12, TimeUnit.SECONDS)
            ?.readTimeout(45, TimeUnit.SECONDS)
            ?.followRedirects(true)
            ?.build()
            ?: client

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun getChannel(context: Context): MupaUpdateChannel {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CHANNEL, null)
        return MupaUpdateChannel.entries.firstOrNull { it.name == raw } ?: MupaUpdateChannel.RELEASE
    }

    fun setChannel(context: Context, channel: MupaUpdateChannel) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CHANNEL, channel.name)
            .apply()
        invalidateCache()
    }

    fun invalidateCache() {
        lastCheckElapsedMs = 0L
        lastCachedResult = null
    }

    fun snoozeVersion(context: Context, tagName: String, nowMs: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SNOOZED_TAG, tagName)
            .putLong(KEY_SNOOZED_UNTIL_MS, nowMs + SNOOZE_DURATION_MS)
            .apply()
    }

    fun shouldShowStartupPrompt(
        context: Context,
        release: GitHubReleaseInfo,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (release.forceUpdate) return true
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val snoozedTag = prefs.getString(KEY_SNOOZED_TAG, null)
        val snoozedUntil = prefs.getLong(KEY_SNOOZED_UNTIL_MS, 0L)
        if (snoozedTag == release.tagName && nowMs < snoozedUntil) {
            return false
        }
        return true
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
        channel: MupaUpdateChannel = MupaUpdateChannel.RELEASE,
        forceNetwork: Boolean = false,
    ): MupaUpdateCheckResult = withContext(Dispatchers.IO) {
        val now = android.os.SystemClock.elapsedRealtime()
        val cached = lastCachedResult
        if (!forceNetwork &&
            cached != null &&
            lastCheckChannel == channel &&
            (now - lastCheckElapsedMs) in 0L..CACHE_TTL_MS
        ) {
            return@withContext cached
        }

        val result = try {
            val manifestRelease = fetchStaticUpdateManifest()
            val githubRelease = when (channel) {
                MupaUpdateChannel.RELEASE -> {
                    if (manifestRelease is ManifestFetchOutcome.Disabled) {
                        null
                    } else {
                        // v5.6.0 Fix: SELALU cek /releases/latest meskipun update.json ada di repo,
                        // agar rilis terbaru di GitHub Releases (mis. v3.2.0) tidak tertutup update.json lama (v2.6.0)!
                        // Jika GitHub API kena rate-limit 403, tetap aman fallback ke manifestRelease.
                        val apiRes = runSuspendCatching {
                            fetchJsonObject(LATEST_API_URL)?.let { parseGitHubRelease(it) }
                        }
                        if (apiRes.isFailure && manifestRelease == null) {
                            throw apiRes.exceptionOrNull()!!
                        }
                        apiRes.getOrNull()
                    }
                }
                MupaUpdateChannel.BETA -> fetchNewestFromReleasesList()
            }

            // Pilih kandidat terbaik (jika manifest dinonaktifkan secara eksplisit -> tahan late update!)
            val candidate = pickBestCandidate(
                manifest = manifestRelease,
                github = githubRelease,
                channel = channel,
            )

            if (candidate == null) {
                MupaUpdateCheckResult.UpToDate(currentVersion = currentVersion, latestTag = null)
            } else if (isNewerVersion(remoteTag = candidate.tagName, localVersion = currentVersion)) {
                MupaUpdateCheckResult.UpdateAvailable(candidate)
            } else {
                MupaUpdateCheckResult.UpToDate(
                    currentVersion = currentVersion,
                    latestTag = candidate.tagName,
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            MupaUpdateCheckResult.Error(
                t.message?.takeIf { it.isNotBlank() } ?: mupaText("Gagal memeriksa pembaruan", "Couldn't check for updates", "检查更新失败"),
            )
        }

        if (result !is MupaUpdateCheckResult.Error) {
            lastCheckElapsedMs = now
            lastCheckChannel = channel
            lastCachedResult = result
        }
        result
    }

    internal sealed interface ManifestFetchOutcome {
        data object Disabled : ManifestFetchOutcome
        data class Ready(val info: GitHubReleaseInfo) : ManifestFetchOutcome
    }

    internal fun pickBestCandidate(
        manifest: ManifestFetchOutcome?,
        github: GitHubReleaseInfo?,
        channel: MupaUpdateChannel,
    ): GitHubReleaseInfo? {
        if (manifest is ManifestFetchOutcome.Disabled && channel == MupaUpdateChannel.RELEASE) {
            // Pemilik repo sengaja mematikan update sementara di update.json (kontrol late update)
            return null
        }
        val manifestInfo = (manifest as? ManifestFetchOutcome.Ready)?.info
        if (manifestInfo != null && github != null) {
            if (isNewerVersion(github.tagName, manifestInfo.tagName)) return github
            // Lengkapi sidik jari dari GitHub API bila update.json tidak mencantumkannya.
            return manifestInfo.copy(
                apkSha256 = manifestInfo.apkSha256 ?: github.sha256For(manifestInfo.apkDownloadUrl),
                fallbackApkSha256 = manifestInfo.fallbackApkSha256
                    ?: github.sha256For(manifestInfo.fallbackApkDownloadUrl),
            )
        }
        return manifestInfo ?: github
    }

    private fun GitHubReleaseInfo.sha256For(url: String?): String? = when (url) {
        null -> null
        apkDownloadUrl -> apkSha256
        fallbackApkDownloadUrl -> fallbackApkSha256
        else -> null
    }

    /** Terima `sha256:<hex>` (GitHub API) atau `<hex>` (update.json); selain itu dianggap tidak ada. */
    internal fun parseSha256(raw: String?): String? =
        raw?.trim()?.lowercase()?.removePrefix("sha256:")?.takeIf { SHA256_HEX.matches(it) }

    private val SHA256_HEX = Regex("[0-9a-f]{64}")

    private suspend fun fetchStaticUpdateManifest(): ManifestFetchOutcome? {
        // Prioritaskan raw.githubusercontent.com terlebih dahulu dengan cache-buster 5 menit agar
        // pembaruan rilis langsung terbaca (tidak tertahan cache CDN jsDelivr 12-24 jam).
        val bucket = System.currentTimeMillis() / (5L * 60L * 1000L)
        val urls = listOf("$UPDATE_JSON_RAW_URL?t=$bucket", UPDATE_JSON_CDN_URL)
        for (url in urls) {
            val obj = runSuspendCatching { fetchJsonObject(url) }.getOrNull() ?: continue
            if (!obj.optBoolean("enabled", true)) {
                return ManifestFetchOutcome.Disabled
            }
            val latestVer = obj.optString("latestVersion").trim()
            if (latestVer.isBlank()) continue
            val tag = obj.optString("tag").ifBlank { "v$latestVer" }
            val title = obj.optString("title").ifBlank { "Mupa $tag" }
            val publishedAt = obj.optString("publishedAt")
            val forceUpdate = obj.optBoolean("forceUpdate", false)
            val releasePage = obj.optString("releasePageUrl").ifBlank { RELEASES_WEB_URL }

            val changelogArr = obj.optJSONArray("changelog")
            val bodyLines = buildList {
                if (changelogArr != null) {
                    for (i in 0 until changelogArr.length()) {
                        val line = changelogArr.optString(i).trim()
                        if (line.isNotBlank()) add("• $line")
                    }
                }
            }
            val body = bodyLines.joinToString("\n")

            val androidObj = obj.optJSONObject("android")
            val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
            val isDesktopOrX86 = primaryAbi.contains("x86", ignoreCase = true)
            val preferredArm64 = !isDesktopOrX86 && Build.SUPPORTED_ABIS.any { it.contains("arm64", ignoreCase = true) }
            val arm64Url = androidObj?.optString("arm64Url")?.takeIf { it.isNotBlank() }
            val universalUrl = androidObj?.optString("universalUrl")?.takeIf { it.isNotBlank() }
            val apkUrl = if (preferredArm64) (arm64Url ?: universalUrl) else (universalUrl ?: arm64Url)
            val fallbackUrl = if (apkUrl == arm64Url) universalUrl else arm64Url
            val arm64Sha = parseSha256(androidObj?.optString("arm64Sha256"))
            val universalSha = parseSha256(androidObj?.optString("universalSha256"))
            val apkName = if (preferredArm64 && arm64Url != null) {
                androidObj.optString("arm64FileName").takeIf { it.isNotBlank() } ?: "Mupa-arm64-$tag.apk"
            } else {
                androidObj?.optString("universalFileName")?.takeIf { it.isNotBlank() } ?: "Mupa-universal-$tag.apk"
            }
            val apkSize = androidObj?.optLong("sizeBytes", 0L) ?: 0L

            val iosObj = obj.optJSONObject("ios")
            return ManifestFetchOutcome.Ready(
                GitHubReleaseInfo(
                    tagName = tag,
                    title = title,
                    body = body,
                    htmlUrl = releasePage,
                    publishedAt = publishedAt,
                    apkDownloadUrl = apkUrl,
                    fallbackApkDownloadUrl = fallbackUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    isPrerelease = false,
                    forceUpdate = forceUpdate,
                    iosIpaUrl = iosObj?.optString("ipaUrl")?.takeIf { it.isNotBlank() },
                    altStoreSourceUrl = iosObj?.optString("altStoreSourceUrl")?.takeIf { it.isNotBlank() },
                    apkSha256 = if (apkUrl == arm64Url) arm64Sha else universalSha,
                    fallbackApkSha256 = if (apkUrl == arm64Url) universalSha else arm64Sha,
                ),
            )
        }
        return null
    }

    suspend fun downloadReleaseApk(
        context: Context,
        release: GitHubReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        val sources = listOfNotNull(
            release.apkDownloadUrl?.let { it to release.apkSha256 },
            release.fallbackApkDownloadUrl?.let { it to release.fallbackApkSha256 },
        ).distinctBy { it.first }
        if (sources.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException(
                    mupaText("APK tidak ditemukan pada rilis ini.", "No APK found in this release.", "此版本中没有 APK。"),
                ),
            )
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { old -> if (old.isFile) quietly { old.delete() } }
        val safeName = (release.apkFileName ?: "Mupa-${release.tagName}.apk").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetFile = File(updatesDir, safeName)
        // Nama .part baru diganti setelah lolos pemeriksaan, jadi berkas setengah jadi tidak pernah bisa dipasang.
        val partFile = File(updatesDir, "$safeName.part")
        var lastError: Throwable? = null
        for ((url, expectedSha256) in sources) {
            try {
                val actualSha256 = downloadTo(partFile, url, release.apkSizeBytes, onProgress)
                val isIntact = if (expectedSha256 != null) {
                    actualSha256 == expectedSha256
                } else {
                    context.packageManager.getPackageArchiveInfo(partFile.absolutePath, 0) != null
                }
                if (!isIntact) {
                    throw IllegalStateException(
                        mupaText(
                            "APK yang diunduh rusak dan sudah dihapus. Coba lagi.",
                            "The downloaded APK was damaged and has been deleted. Try again.",
                            "下载的 APK 已损坏并已删除，请重试。",
                        ),
                    )
                }
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                return@withContext Result.success(targetFile)
            } catch (t: Throwable) {
                partFile.delete()
                if (t is CancellationException) throw t
                lastError = t
            }
        }
        // Galat jaringan bawaan OkHttp berbahasa Inggris teknis; tampilkan kalimat yang bisa ditindaklanjuti.
        Result.failure(
            lastError as? IllegalStateException ?: IllegalStateException(
                mupaText(
                    "Unduhan terputus. Periksa internet lalu coba lagi.",
                    "Download interrupted. Check your connection and try again.",
                    "下载中断，请检查网络后重试。",
                ),
                lastError,
            ),
        )
    }

    /** @return SHA-256 dari byte yang benar-benar ditulis. */
    private suspend fun downloadTo(
        target: File,
        url: String,
        knownSize: Long,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "Mupa-Android/${BuildConfig.VERSION_NAME}")
            .build()
        val digest = MessageDigest.getInstance("SHA-256")
        activeHttpClient().newCall(request).awaitResponse().use { response ->
            val body = response.body
            if (!response.isSuccessful || body == null) {
                throw IllegalStateException(
                    mupaText(
                        "Unduhan gagal (HTTP ${response.code}).",
                        "Download failed (HTTP ${response.code}).",
                        "下载失败（HTTP ${response.code}）。",
                    ),
                )
            }
            val total = body.contentLength().takeIf { it > 0L } ?: knownSize
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)
            body.byteStream().use { input ->
                FileOutputStream(target).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Apakah Android akan menolak [apkFile] sebagai pembaruan karena kuncinya berbeda. Di Android 9+ APK bisa
     * membawa riwayat rotasi kunci; selama kunci terpasang ada di riwayat itu, pembaruan tetap diterima.
     */
    @Suppress("DEPRECATION")
    fun hasSignatureConflict(context: Context, apkFile: File): Boolean = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val flag = PackageManager.GET_SIGNING_CERTIFICATES
            val installed = pm.getPackageInfo(context.packageName, flag).signingInfo
            val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flag)?.signingInfo
            val archiveHistory = archive?.takeIf { !it.hasMultipleSigners() }?.signingCertificateHistory
            isSignerRejected(
                installed = installed?.apkContentsSigners.toKeySet(),
                archiveWithHistory = archive?.apkContentsSigners.toKeySet() + archiveHistory.toKeySet(),
            )
        } else {
            val flag = PackageManager.GET_SIGNATURES
            isSignerRejected(
                installed = pm.getPackageInfo(context.packageName, flag).signatures.toKeySet(),
                archiveWithHistory = pm.getPackageArchiveInfo(apkFile.absolutePath, flag)?.signatures.toKeySet(),
            )
        }
    }.getOrDefault(false)

    private fun Array<Signature>?.toKeySet(): Set<String> = this?.mapTo(HashSet()) { it.toCharsString() }.orEmpty()

    /** Data kunci yang tidak terbaca bukan bukti konflik; Android tetap memeriksanya saat memasang. */
    internal fun isSignerRejected(installed: Set<String>, archiveWithHistory: Set<String>): Boolean =
        installed.isNotEmpty() && archiveWithHistory.isNotEmpty() && installed.none { it in archiveWithHistory }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            quietly { context.startActivity(permIntent) }
            return false
        }
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
        return true
    }

    fun openReleasesPage(context: Context, url: String = RELEASES_WEB_URL) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        quietly { context.startActivity(intent) }
    }

    /** Bandingkan semver remote vs lokal secara akurat (abaikan prefix `v` & suffix prerelease). */
    fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
        val remoteParts = parseSemverParts(remoteTag)
        val localParts = parseSemverParts(localVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }

    private fun parseSemverParts(raw: String): List<Int> {
        val cleaned = raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { it.toIntOrNull() }
    }

    private suspend fun fetchJsonObject(url: String): JSONObject? {
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json, application/vnd.github+json")
            .header("User-Agent", "Mupa-Android/${BuildConfig.VERSION_NAME}")
            .build()
        activeHttpClient().newCall(req).awaitResponse().use { res ->
            if (res.code == 404) return null
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code}")
            }
            val text = res.body?.string().orEmpty()
            return if (text.isBlank()) null else JSONObject(text)
        }
    }

    private suspend fun fetchNewestFromReleasesList(): GitHubReleaseInfo? {
        val req = Request.Builder()
            .url(ALL_RELEASES_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Mupa-Android/${BuildConfig.VERSION_NAME}")
            .build()
        activeHttpClient().newCall(req).awaitResponse().use { res ->
            if (!res.isSuccessful) {
                if (res.code == 404) return null
                throw IllegalStateException("GitHub API HTTP ${res.code}")
            }
            val text = res.body?.string().orEmpty()
            if (text.isBlank()) return null
            val arr = JSONArray(text)
            var best: GitHubReleaseInfo? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val parsed = parseGitHubRelease(obj)
                if (best == null || isNewerVersion(parsed.tagName, best.tagName)) {
                    best = parsed
                }
            }
            return best
        }
    }

    internal fun parseGitHubRelease(obj: JSONObject): GitHubReleaseInfo {
        val tagName = obj.optString("tag_name").ifBlank { "v0.0.0" }
        val title = obj.optString("name").ifBlank { "Mupa $tagName" }
        val body = obj.optString("body").trim()
        val htmlUrl = obj.optString("html_url").ifBlank { RELEASES_WEB_URL }
        val publishedAt = obj.optString("published_at")
        val isPrerelease = obj.optBoolean("prerelease", false)

        val assets = obj.optJSONArray("assets")
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        val isDesktopOrX86 = primaryAbi.contains("x86", ignoreCase = true)
        val preferredArm64 = !isDesktopOrX86 && Build.SUPPORTED_ABIS.any { it.contains("arm64", ignoreCase = true) }
        var bestAsset: JSONObject? = null
        var bestScore = -1
        var universalFallbackUrl: String? = null
        var universalFallbackSha: String? = null
        var iosIpaUrl: String? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").lowercase()
                if (name.endsWith(".ipa") && iosIpaUrl == null) {
                    iosIpaUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    continue
                }
                if (!name.endsWith(".apk")) continue
                if (name.contains("universal") && !name.contains("debug")) {
                    universalFallbackUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                    universalFallbackSha = parseSha256(asset.optString("digest"))
                }
                val score = when {
                    preferredArm64 && name.contains("arm64") && !name.contains("debug") -> 100
                    preferredArm64 && name.contains("arm64") -> 85
                    name.contains("universal") && !name.contains("debug") -> 75
                    !name.contains("debug") -> 65
                    else -> 40
                }
                if (score > bestScore) {
                    bestScore = score
                    bestAsset = asset
                }
            }
        }

        val primaryUrl = bestAsset?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
        return GitHubReleaseInfo(
            tagName = tagName,
            title = title,
            body = body,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            apkDownloadUrl = primaryUrl,
            fallbackApkDownloadUrl = universalFallbackUrl?.takeIf { it != primaryUrl },
            apkFileName = bestAsset?.optString("name")?.takeIf { it.isNotBlank() },
            apkSizeBytes = bestAsset?.optLong("size", 0L) ?: 0L,
            isPrerelease = isPrerelease,
            iosIpaUrl = iosIpaUrl,
            apkSha256 = parseSha256(bestAsset?.optString("digest")),
            fallbackApkSha256 = universalFallbackSha,
        )
    }
}
