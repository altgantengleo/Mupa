package com.xeno.mupa.data.update

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.ui.update.signatureConflictText
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MupaUpdaterSafetyTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val good = ByteArray(50_000) { (it % 251).toByte() }
    private val damaged = good.copyOf(30_000)
    private val updatesDir = File(context.cacheDir, "updates")

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun serve(vararg files: Pair<String, ByteArray>) {
        val byUrl = files.toMap()
        MupaGitHubUpdater.attachHttpClient(
            OkHttpClient.Builder().addInterceptor { chain ->
                val bytes = byUrl[chain.request().url.toString()]
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (bytes == null) 404 else 200)
                    .message("-")
                    .body((bytes ?: ByteArray(0)).toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }.build(),
        )
    }

    private fun release(sha: String?, fallbackSha: String? = null) = GitHubReleaseInfo(
        tagName = "v9.0.0", title = "t", body = "", htmlUrl = "", publishedAt = "",
        apkDownloadUrl = ARM, fallbackApkDownloadUrl = UNIVERSAL, apkFileName = "Mupa.apk",
        apkSizeBytes = good.size.toLong(), isPrerelease = false,
        apkSha256 = sha, fallbackApkSha256 = fallbackSha,
    )

    private fun download(release: GitHubReleaseInfo) =
        runBlocking { MupaGitHubUpdater.downloadReleaseApk(context, release) { _, _ -> } }

    @After
    fun reset() {
        MupaGitHubUpdater.attachHttpClient(OkHttpClient())
        updatesDir.deleteRecursively()
    }

    @Test
    fun matchingHash_isAccepted() {
        serve(ARM to good)
        val file = download(release(sha(good))).getOrThrow()
        assertArrayEquals(good, file.readBytes())
        assertEquals("Mupa.apk", file.name)
    }

    @Test
    fun damagedApk_isRejectedAndDeleted() {
        serve(ARM to damaged, UNIVERSAL to damaged)
        val result = download(release(sha(good), sha(good)))
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()!!.message!!.contains("rusak"))
        assertEquals(emptyList<String>(), updatesDir.list()!!.toList())
    }

    @Test
    fun damagedArm64_fallsBackToTheIntactUniversalApk() {
        serve(ARM to damaged, UNIVERSAL to good)
        assertArrayEquals(good, download(release(sha(damaged + 1), sha(good))).getOrThrow().readBytes())
    }

    @Test
    fun withoutHash_unreadableApkIsStillRejected() {
        serve(ARM to damaged, UNIVERSAL to damaged)
        assertTrue(download(release(null)).isFailure)
        assertEquals(emptyList<String>(), updatesDir.list()!!.toList())
    }

    @Test
    fun rotatedKey_isNotAConflict_butForeignKeyIs() {
        assertFalse(MupaGitHubUpdater.isSignerRejected(setOf("lama"), setOf("baru", "lama")))
        assertFalse(MupaGitHubUpdater.isSignerRejected(setOf("baru"), setOf("baru", "lama")))
        assertTrue(MupaGitHubUpdater.isSignerRejected(setOf("lama"), setOf("asing")))
        assertFalse(MupaGitHubUpdater.isSignerRejected(setOf("lama"), emptySet()))
    }

    @Test
    fun conflictAdvice_neverSuggestsUninstallingOnAndroid9AndUp() {
        assertTrue(signatureConflictText(33).contains("Jangan copot"))
        val android8 = signatureConflictText(27)
        assertTrue(android8.indexOf("cadangan") in 0 until android8.indexOf("copot"))
    }

    @Test
    fun hashComesFromGitHub_whenUpdateJsonHasNone_andOnlyForTheSameFile() {
        val github = MupaGitHubUpdater.parseGitHubRelease(
            JSONObject(
                """{"tag_name":"v9.0.0","assets":[
                {"name":"Mupa-arm64-v9.apk","browser_download_url":"$ARM","digest":"sha256:${sha(good)}"},
                {"name":"Mupa-universal-v9.apk","browser_download_url":"$UNIVERSAL","digest":"sha256:${sha(damaged)}"}]}""",
            ),
        )
        fun pick(manifest: GitHubReleaseInfo) = MupaGitHubUpdater.pickBestCandidate(
            MupaGitHubUpdater.ManifestFetchOutcome.Ready(manifest), github, MupaUpdateChannel.RELEASE,
        )!!
        val merged = pick(release(null))
        // Robolectric memakai ABI x86, jadi GitHub memilih universal; sidik tiap berkas tetap milik berkasnya.
        listOf(merged.apkDownloadUrl to merged.apkSha256, merged.fallbackApkDownloadUrl to merged.fallbackApkSha256)
            .forEach { (url, hash) -> if (hash != null) assertEquals(if (url == ARM) sha(good) else sha(damaged), hash) }
        assertEquals(sha(damaged), merged.fallbackApkSha256)
        assertNull(pick(release(null).copy(fallbackApkDownloadUrl = "https://x.test/lain.apk")).fallbackApkSha256)
    }

    @Test
    fun malformedHash_isIgnoredInsteadOfBlockingUpdates() {
        assertEquals(sha(good), MupaGitHubUpdater.parseSha256("SHA256:" + sha(good).uppercase()))
        listOf(null, "", "sha512:abc", "bukan-sidik").forEach { assertNull(MupaGitHubUpdater.parseSha256(it)) }
    }

    private companion object {
        const val ARM = "https://x.test/arm64.apk"
        const val UNIVERSAL = "https://x.test/universal.apk"
    }
}
