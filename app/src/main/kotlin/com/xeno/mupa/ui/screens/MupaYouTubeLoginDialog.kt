package com.xeno.mupa.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.data.auth.MupaPoTokenManager
import com.xeno.mupa.data.auth.MupaYouTubeAuthStore
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig

/**
 * Dialog Login YouTube Music aman (v5.1.0):
 * - Menghapus penanda `"; wv"` dari User-Agent WebView agar Google Sign-In berjalan mulus.
 * - Begitu cookie `SAPISID` terdeteksi di `music.youtube.com`, mengekstrak `VISITOR_DATA` & `DATASYNC_ID`,
 *   mengenkripsi sesi ke Android Keystore AES-256-GCM (`MupaYouTubeAuthStore`), lalu langsung
 *   menghapus seluruh cookie & storage WebView global (`clearWebSession`) demi keamanan!
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MupaYouTubeLoginDialog(
    onDismiss: () -> Unit,
    onSignedIn: (String) -> Unit,
) {
    val context = LocalContext.current
    var captured by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf(
            com.xeno.mupa.core.designsystem.theme.mupaText(
                "Masuk ke akun Google / YouTube Music",
                "Sign in to Google / YouTube Music",
                "登录 Google / YouTube Music 账户",
            ),
        )
    }
    var activeWebView by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            quietly {
                activeWebView?.stopLoading()
                activeWebView?.destroy()
                activeWebView = null
            }
            clearWebViewSession()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E0E12))
                .statusBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = com.xeno.mupa.core.designsystem.theme.mupaTr("Masuk YouTube Music", "YouTube Music Sign In", "登录 YouTube Music"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = com.xeno.mupa.core.designsystem.theme.mupaTr("Tutup", "Close", "关闭"),
                        tint = Color.White,
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            activeWebView = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            // Hapus "; wv" agar halaman login Google menerima WebView ini
                            settings.userAgentString = settings.userAgentString.replace("; wv", "")
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (captured || view == null || url.isNullOrBlank()) return
                                    if (!url.startsWith("https://music.youtube.com")) return

                                    val cookie = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                                    if (InnerTubeAuthConfig.extractSapisidFromCookie(cookie) == null) return

                                    captured = true
                                    statusText = com.xeno.mupa.core.designsystem.theme.mupaText(
                                        "Mengenkripsi sesi ke Android Keystore…",
                                        "Encrypting session to Android Keystore…",
                                        "正在将登录会话加密至 Android Keystore…",
                                    )
                                    view.evaluateJavascript(
                                        """
                                        (function() {
                                          try {
                                            var d = (window.ytcfg && window.ytcfg.data_) ? window.ytcfg.data_ : {};
                                            return JSON.stringify({
                                              visitorData: d.VISITOR_DATA || "",
                                              dataSyncId: d.DATASYNC_ID || "",
                                              accountName: d.ACCOUNT_NAME || ""
                                            });
                                          } catch (e) { return "{}"; }
                                        })();
                                        """.trimIndent(),
                                    ) { raw ->
                                        val unquoted = raw
                                            ?.trim()
                                            ?.removePrefix("\"")
                                            ?.removeSuffix("\"")
                                            ?.replace("\\\"", "\"")
                                            ?.replace("\\\\", "\\")
                                            .orEmpty()
                                        val visitor = Regex(""""visitorData"\s*:\s*"([^"]*)"""").find(unquoted)?.groupValues?.getOrNull(1)
                                        val syncId = Regex(""""dataSyncId"\s*:\s*"([^"]*)"""").find(unquoted)?.groupValues?.getOrNull(1)
                                        val accName = Regex(""""accountName"\s*:\s*"([^"]*)"""").find(unquoted)?.groupValues?.getOrNull(1)
                                            ?.takeIf { it.isNotBlank() }
                                            ?: com.xeno.mupa.core.designsystem.theme.mupaText(
                                                "Akun YouTube Music Tersambung",
                                                "YouTube Music Account Connected",
                                                "YouTube Music 账户已连接",
                                            )

                                        val saved = MupaYouTubeAuthStore.saveSession(
                                            context = context,
                                            cookie = cookie,
                                            visitorData = visitor,
                                            dataSyncId = syncId,
                                            accountLabel = accName,
                                        )
                                        clearWebViewSession()
                                        if (saved) {
                                            MupaPoTokenManager.preWarmIfNeeded(context)
                                            onSignedIn(accName)
                                        } else {
                                            onDismiss()
                                        }
                                    }
                                }
                            }
                            loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com%2F")
                        }
                    },
                )
            }
        }
    }
}

private fun clearWebViewSession() {
    quietly {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }
}
