package com.xeno.mupa.data.auth

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pengelola Headless WebView PO Token & VisitorData dengan Auto-Teardown Background (v5.1.0):
 * - Menyimpan token hasil ekstraksi selama 50 menit (GVS reuse) agar tidak membebani CPU/jaringan.
 * - `onAppBackgrounded()` langsung menghancurkan WebView headless untuk membebaskan ~50 MB RAM!
 */
object MupaPoTokenManager {
    private const val PO_TOKEN_TTL_MS = 50 * 60_000L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val isWarming = AtomicBoolean(false)

    @Volatile
    private var headlessWebView: WebView? = null

    @Volatile
    private var pendingTimeoutRunnable: Runnable? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun preWarmIfNeeded(context: Context) {
        if (!InnerTubeAuthConfig.hasValidAuth()) return
        if (InnerTubeAuthConfig.activePoToken() != null) return
        if (!isWarming.compareAndSet(false, true)) return

        val appCtx = context.applicationContext
        mainHandler.post {
            runCatching {
                val wv = WebView(appCtx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (view == null) return
                            if (url == null || !url.startsWith("https://music.youtube.com")) {
                                return
                            }
                            view.evaluateJavascript(
                                """
                                (function() {
                                  try {
                                    var cfg = window.ytcfg && window.ytcfg.data_ ? window.ytcfg.data_ : {};
                                    var po = cfg.PO_TOKEN || cfg.BOTGUARD_PO_TOKEN || "";
                                    return po;
                                  } catch (e) { return ""; }
                                })();
                                """.trimIndent(),
                            ) { raw ->
                                val clean = raw?.trim()?.trim('"')?.takeIf { it.length >= 24 && it != "null" }
                                if (clean != null) {
                                    InnerTubeAuthConfig.updatePoToken(clean, PO_TOKEN_TTL_MS)
                                    MupaYouTubeAuthStore.refreshPoTokenBadge()
                                }
                                teardownInternal()
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: android.webkit.RenderProcessGoneDetail?,
                        ): Boolean {
                            teardownInternal()
                            return true
                        }
                    }
                }
                headlessWebView = wv
                wv.loadUrl("https://music.youtube.com/")
                // Batas aman 12 detik agar headless WebView tidak pernah menggantung di RAM
                val timeoutRun = Runnable { teardownInternal() }
                pendingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
                pendingTimeoutRunnable = timeoutRun
                mainHandler.postDelayed(timeoutRun, 12_000L)
            }.onFailure {
                teardownInternal()
            }
        }
    }

    /** Dipanggil saat aplikasi masuk latar belakang (`TRIM_MEMORY_UI_HIDDEN` / background) untuk membebaskan ~50 MB RAM. */
    fun onAppBackgrounded() {
        mainHandler.post { teardownInternal() }
    }

    private fun teardownInternal() {
        pendingTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingTimeoutRunnable = null
        quietly {
            headlessWebView?.let { wv ->
                wv.stopLoading()
                wv.loadUrl("about:blank")
                wv.destroy()
            }
        }
        headlessWebView = null
        isWarming.set(false)
    }
}
