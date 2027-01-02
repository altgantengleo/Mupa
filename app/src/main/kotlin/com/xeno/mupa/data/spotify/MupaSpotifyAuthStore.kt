package com.xeno.mupa.data.spotify

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SpotifyAuthUiState(
    val isSignedIn: Boolean = false,
    val isTokenExpired: Boolean = false,
    val accountName: String = "",
    val savedAtMs: Long = 0L,
    val canAutoRefresh: Boolean = false,
)

/**
 * Brankas Sesi Spotify terenkripsi Android Keystore AES-256-GCM (v7.3.5):
 * - Menyimpan `bearerToken`, `sp_dc` cookie (~1 tahun), `clientToken`, `clientId`, & `appVersion`.
 * - Mendukung penyegaran diam-diam (`refreshFromCookie`) agar sesi tidak mati tiap ~1 jam.
 * - Tidak pernah menulis plaintext token/cookie ke disk maupun log.
 */
object MupaSpotifyAuthStore {
    private const val PREFS_NAME = "mupa_spotify_auth_vault"
    private const val KEYSTORE_ALIAS = "MupaSpotifyAuthAesKey"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    private const val KEY_ENC_BEARER = "enc_bearer"
    private const val KEY_ENC_SP_DC = "enc_sp_dc"
    private const val KEY_ENC_CLIENT_TOKEN = "enc_client_token"
    private const val KEY_CLIENT_ID = "client_id"
    private const val KEY_APP_PLATFORM = "app_platform"
    private const val KEY_APP_VERSION = "app_version"
    private const val KEY_ACCOUNT_NAME = "account_name"
    private const val KEY_SAVED_AT_MS = "saved_at_ms"

    /** Ditulis saat pengguna memutuskan akun: cookie WebView tidak boleh menghidupkan sesi lagi. */
    private const val KEY_DISCONNECTED = "user_disconnected"

    private const val CLIENT_TOKEN_URL = "https://clienttoken.spotify.com/v1/clienttoken"
    private val SESSION_SCRIPT_REGEX = Regex(
        """<script[^>]*id=["']session["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val APP_SERVER_CONFIG_REGEX = Regex(
        """<script[^>]*id=["']appServerConfig["'][^>]*>([^<]+)</script>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
    )
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val refreshMutex = Mutex()

    /** Naik setiap akun diputuskan agar refresh yang masih berjalan tidak menyimpan ulang sesi lama. */
    private val sessionGeneration = java.util.concurrent.atomic.AtomicInteger(0)

    private val _state = MutableStateFlow(SpotifyAuthUiState())
    val state: StateFlow<SpotifyAuthUiState> = _state.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        SpotifyAuthConfig.onTokenExpiredCallback = {
            _state.value = _state.value.copy(isTokenExpired = true)
        }
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val bearer = prefs.getString(KEY_ENC_BEARER, null)?.let { decrypt(it) }.orEmpty()
        val storedSpDc = prefs.getString(KEY_ENC_SP_DC, null)?.let { decrypt(it) }
        val userDisconnected = prefs.getBoolean(KEY_DISCONNECTED, false)
        val fallbackSpDc = storedSpDc ?: if (userDisconnected) null else readSpDcFromCookieManager()
        val clientToken = prefs.getString(KEY_ENC_CLIENT_TOKEN, null)?.let { decrypt(it) }
        val clientId = prefs.getString(KEY_CLIENT_ID, null)
        val platform = prefs.getString(KEY_APP_PLATFORM, "WebPlayer")
        val version = prefs.getString(KEY_APP_VERSION, null)
        val accountName = prefs.getString(KEY_ACCOUNT_NAME, null).orEmpty()
        val savedAtMs = prefs.getLong(KEY_SAVED_AT_MS, 0L)

        if (bearer.length > 20) {
            SpotifyAuthConfig.updateSession(
                bearer = bearer,
                clientToken = clientToken,
                appPlatform = platform,
                appVersion = version,
                accountName = accountName,
                spDc = fallbackSpDc,
                clientId = clientId,
                savedAtMs = savedAtMs,
            )
            // Jika sesi lama sudah berumur > 55 menit tanpa auto-refresh, tandai perlu disegarkan
            val ageMs = (System.currentTimeMillis() - savedAtMs).coerceAtLeast(0L)
            val staleNoCookie = ageMs > TOKEN_SOFT_MAX_AGE_MS && fallbackSpDc.isNullOrBlank()
            if (staleNoCookie) {
                SpotifyAuthConfig.markTokenExpired()
            }
            _state.value = SpotifyAuthUiState(
                isSignedIn = true,
                isTokenExpired = staleNoCookie,
                accountName = accountName.ifBlank { "Akun Spotify Tersambung" },
                savedAtMs = savedAtMs,
                canAutoRefresh = !fallbackSpDc.isNullOrBlank(),
            )
        } else if (!fallbackSpDc.isNullOrBlank()) {
            SpotifyAuthConfig.updateSpDc(fallbackSpDc)
            _state.value = SpotifyAuthUiState(
                isSignedIn = true,
                isTokenExpired = true,
                accountName = accountName.ifBlank { "Akun Spotify Tersambung" },
                savedAtMs = savedAtMs,
                canAutoRefresh = true,
            )
        } else {
            SpotifyAuthConfig.clearSession()
            _state.value = SpotifyAuthUiState()
        }
    }

    internal fun readSpDcFromCookieManager(): String? = runCatching {
        val raw = CookieManager.getInstance().getCookie(MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN).orEmpty()
        raw.split(';')
            .firstOrNull { it.substringBefore('=').trim() == "sp_dc" }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.length >= 16 }
    }.getOrNull()

    fun saveSession(
        context: Context,
        bearerToken: String,
        clientToken: String? = null,
        appPlatform: String? = null,
        appVersion: String? = null,
        accountName: String? = null,
        spDc: String? = null,
        clientId: String? = null,
    ): Boolean {
        val cleanBearer = bearerToken.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        if (cleanBearer.length <= 20) return false
        val encBearer = encrypt(cleanBearer) ?: return false
        val cleanSpDc = spDc?.trim()?.takeIf { it.length >= 16 }
        val encSpDc = cleanSpDc?.let { encrypt(it) }
        val encClient = clientToken?.trim()?.takeIf { it.isNotBlank() }?.let { encrypt(it) }
        val safeClientId = clientId?.trim()?.takeIf { it.isNotBlank() }
        val safeName = accountName?.trim()?.takeIf { it.isNotBlank() }
            ?: SpotifyAuthConfig.activeAccountName().ifBlank { "Akun Spotify Tersambung" }
        val now = System.currentTimeMillis()

        val appCtx = context.applicationContext ?: context
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENC_BEARER, encBearer)
            .remove(KEY_DISCONNECTED)
            .apply {
                if (encSpDc != null) putString(KEY_ENC_SP_DC, encSpDc)
                if (encClient != null) putString(KEY_ENC_CLIENT_TOKEN, encClient)
                if (!safeClientId.isNullOrBlank()) putString(KEY_CLIENT_ID, safeClientId)
                if (!appPlatform.isNullOrBlank()) putString(KEY_APP_PLATFORM, appPlatform.trim())
                if (!appVersion.isNullOrBlank()) putString(KEY_APP_VERSION, appVersion.trim())
                putString(KEY_ACCOUNT_NAME, safeName)
                putLong(KEY_SAVED_AT_MS, now)
            }
            .apply()

        SpotifyAuthConfig.updateSession(
            bearer = cleanBearer,
            clientToken = clientToken,
            appPlatform = appPlatform,
            appVersion = appVersion,
            accountName = safeName,
            spDc = cleanSpDc,
            clientId = safeClientId,
            savedAtMs = now,
        )
        _state.value = SpotifyAuthUiState(
            isSignedIn = true,
            isTokenExpired = false,
            accountName = safeName,
            savedAtMs = now,
            canAutoRefresh = !cleanSpDc.isNullOrBlank(),
        )
        return true
    }

    fun saveFromCapturedSession(context: Context, session: SpotifyCapturedSession, accountName: String? = null): Boolean {
        val bearer = session.bearerTokens().firstOrNull() ?: return false
        val headers = session.snapshotHeaders()
        return saveSession(
            context = context,
            bearerToken = bearer,
            clientToken = headers["client-token"],
            appPlatform = headers["app-platform"],
            appVersion = headers["spotify-app-version"],
            accountName = accountName,
            spDc = session.spDcCookie() ?: readSpDcFromCookieManager(),
            clientId = session.clientId(),
        )
    }

    fun populateCapturedSession(session: SpotifyCapturedSession): Boolean {
        val bearer = SpotifyAuthConfig.rawBearerToken()
        if (bearer != null) {
            session.recordHeader("authorization", "Bearer $bearer")
        }
        SpotifyAuthConfig.activeSpDcCookie()?.let { session.recordHeader(SpotifyCapturedSession.MUPA_SP_DC_HEADER, it) }
        SpotifyAuthConfig.activeClientToken()?.let { session.recordHeader("client-token", it) }
        SpotifyAuthConfig.activeClientId()?.let { session.recordClientId(it) }
        session.recordHeader("app-platform", SpotifyAuthConfig.activeAppPlatform())
        SpotifyAuthConfig.activeAppVersion()?.let { session.recordHeader("spotify-app-version", it) }
        return bearer != null || SpotifyAuthConfig.hasRefreshableCookie()
    }

    /**
     * Segarkan `accessToken` Spotify diam-diam menggunakan cookie `sp_dc` (~1 tahun) mengikuti pola Mochy 10.4.0.
     * Single-flight via `refreshMutex` agar tidak memicu stampede HTTP 429 saat beberapa panggilan kena 401 bersamaan.
     */
    suspend fun refreshFromCookie(
        context: Context,
        okHttpClient: OkHttpClient,
        spDcOverride: String? = null,
    ): Boolean = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val generationAtStart = sessionGeneration.get()
            val userDisconnected = (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_DISCONNECTED, false)
            val spDc = spDcOverride?.trim()?.takeIf { it.length >= 16 }
                ?: SpotifyAuthConfig.activeSpDcCookie()
                ?: (if (userDisconnected) null else readSpDcFromCookieManager())
                ?: return@withContext false

            val baseHeaders = mapOf(
                "Cookie" to "sp_dc=$spDc",
                "User-Agent" to MupaSpotifyImporter.DESKTOP_UA,
                "Origin" to MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN,
                "Referer" to "${MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN}/",
            )

            // 1. Coba endpoint JSON resmi web player
            var freshToken: String? = null
            var freshClientId: String? = SpotifyAuthConfig.activeClientId()
            var freshVersion: String? = SpotifyAuthConfig.activeAppVersion()

            runSuspendCatching {
                val req = Request.Builder()
                    .url("https://open.spotify.com/get_access_token?reason=transport&productType=web-player")
                    .header("Accept", "application/json")
                    .apply { baseHeaders.forEach { (k, v) -> header(k, v) } }
                    .build()
                okHttpClient.newCall(req).awaitResponse().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                        val tok = (obj["accessToken"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.length > 20 }
                        val anon = (obj["isAnonymous"] as? JsonPrimitive)?.booleanOrNull
                        if (tok != null && anon != true) {
                            freshToken = tok
                            (obj["clientId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { freshClientId = it }
                        }
                    }
                }
            }

            // 2. Cadangan: parsing inline <script id="session"> & <script id="appServerConfig"> di open.spotify.com
            if (freshToken == null) {
                runSuspendCatching {
                    val req = Request.Builder()
                        .url("${MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN}/")
                        .header("Accept", "text/html,application/xhtml+xml")
                        .apply { baseHeaders.forEach { (k, v) -> header(k, v) } }
                        .build()
                    okHttpClient.newCall(req).awaitResponse().use { resp ->
                        if (resp.isSuccessful) {
                            val html = resp.body?.string().orEmpty()
                            val sessionRaw = SESSION_SCRIPT_REGEX.find(html)?.groupValues?.get(1)
                            val parsed = sessionRaw?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
                            val tok = (parsed?.get("accessToken") as? JsonPrimitive)?.contentOrNull?.takeIf { it.length > 20 }
                            val anon = (parsed?.get("isAnonymous") as? JsonPrimitive)?.booleanOrNull
                            if (tok != null && anon != true) {
                                freshToken = tok
                                (parsed["clientId"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { freshClientId = it }
                            }
                            if (freshVersion.isNullOrBlank()) {
                                val cfgRaw = APP_SERVER_CONFIG_REGEX.find(html)?.groupValues?.get(1)?.trim()
                                if (!cfgRaw.isNullOrBlank()) {
                                    val decoded = String(Base64.decode(cfgRaw, Base64.DEFAULT), Charsets.UTF_8)
                                    val cfgObj = json.parseToJsonElement(decoded).jsonObject
                                    (cfgObj["clientVersion"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                                        freshVersion = it
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val token = freshToken ?: return@withContext false
            val freshClientToken = ensureClientToken(
                okHttpClient = okHttpClient,
                clientIdOverride = freshClientId,
                versionOverride = freshVersion,
            ) ?: SpotifyAuthConfig.activeClientToken()

            // Pengguna memutuskan akun saat refresh berjalan: jangan simpan ulang sesinya.
            if (sessionGeneration.get() != generationAtStart) return@withContext false
            saveSession(
                context = context,
                bearerToken = token,
                clientToken = freshClientToken,
                appVersion = freshVersion,
                spDc = spDc,
                clientId = freshClientId,
            )
            true
        }
    }

    /** Ambil `client-token` segar dari `clienttoken.spotify.com` bila WebView belum sempat mengirimnya. */
    suspend fun ensureClientToken(
        okHttpClient: OkHttpClient,
        clientIdOverride: String? = null,
        versionOverride: String? = null,
    ): String? = withContext(Dispatchers.IO) {
        val cid = clientIdOverride?.takeIf { it.isNotBlank() } ?: SpotifyAuthConfig.activeClientId() ?: return@withContext null
        val ver = versionOverride?.takeIf { it.isNotBlank() }
            ?: SpotifyAuthConfig.activeAppVersion()
            ?: fetchClientVersion(okHttpClient)
            ?: return@withContext null
        val body = buildJsonObject {
            putJsonObject("client_data") {
                put("client_version", ver)
                put("client_id", cid)
                putJsonObject("js_sdk_data") {
                    put("device_brand", "unknown")
                    put("device_model", "unknown")
                    put("os", "windows")
                    put("os_version", "NT 10.0")
                    put("device_id", UUID.randomUUID().toString())
                    put("device_type", "computer")
                }
            }
        }.toString()
        runSuspendCatching {
            val req = Request.Builder()
                .url(CLIENT_TOKEN_URL)
                .header("Accept", "application/json")
                .header("User-Agent", MupaSpotifyImporter.DESKTOP_UA)
                .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            okHttpClient.newCall(req).awaitResponse().use { resp ->
                if (!resp.isSuccessful) return@use null
                val parsed = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val granted = (parsed["granted_token"] as? JsonObject)
                    ?.let { (it["token"] as? JsonPrimitive)?.contentOrNull }
                    ?.takeIf { it.isNotBlank() }
                if (granted != null) SpotifyAuthConfig.updateClientToken(granted)
                granted
            }
        }.getOrNull()
    }

    private suspend fun fetchClientVersion(okHttpClient: OkHttpClient): String? = runSuspendCatching {
        val req = Request.Builder()
            .url("${MupaSpotifyImporter.SPOTIFY_PLAYER_ORIGIN}/")
            .header("User-Agent", MupaSpotifyImporter.DESKTOP_UA)
            .build()
        okHttpClient.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            val raw = APP_SERVER_CONFIG_REGEX.find(resp.body?.string().orEmpty())?.groupValues?.get(1)?.trim()
                ?: return@use null
            val decoded = String(Base64.decode(raw, Base64.DEFAULT), Charsets.UTF_8)
            (json.parseToJsonElement(decoded).jsonObject["clientVersion"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    fun clearSession(context: Context) {
        sessionGeneration.incrementAndGet()
        val appCtx = context.applicationContext ?: context
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putBoolean(KEY_DISCONNECTED, true)
            .apply()
        clearWebViewSession()
        SpotifyAuthConfig.clearSession()
        _state.value = SpotifyAuthUiState()
    }

    /**
     * Hapus cookie & storage WebView. CookieManager tidak punya penghapusan per-domain; ini aman karena
     * sesi YouTube disimpan di brankasnya sendiri dan WebView-nya sudah dibersihkan setelah login.
     */
    private fun clearWebViewSession() {
        quietly {
            val cookies = CookieManager.getInstance()
            cookies.removeAllCookies { quietly { cookies.flush() } }
            WebStorage.getInstance().deleteAllData()
        }
    }

    private fun getOrCreateAesKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            gen.generateKey()
        }
    }.getOrNull()

    private fun encrypt(plain: String): String? = runCatching {
        val key = getOrCreateAesKey() ?: return null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + enc.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(enc, 0, combined, 1 + iv.size, enc.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val key = getOrCreateAesKey() ?: return null
        val raw = Base64.decode(encoded, Base64.NO_WRAP)
        if (raw.size < 14) return null
        val ivLen = raw[0].toInt() and 0xFF
        if (ivLen < 8 || raw.size <= 1 + ivLen) return null
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val cipherBytes = raw.copyOfRange(1 + ivLen, raw.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    private const val TOKEN_SOFT_MAX_AGE_MS = 55 * 60 * 1_000L
}
