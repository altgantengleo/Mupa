package com.xeno.mupa.data.spotify

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SpotifyAuthUiState(
    val isSignedIn: Boolean = false,
    val isTokenExpired: Boolean = false,
    val accountName: String = "",
    val savedAtMs: Long = 0L,
)

/**
 * Brankas Sesi Spotify terenkripsi Android Keystore AES-256-GCM (Mupa v5.9.0):
 * - Menyimpan `bearerToken` & `clientToken` hasil login WebView Spotify secara terenkripsi lokal.
 * - Tidak pernah menulis plaintext token ke disk maupun log.
 * - Mengaktifkan Spotify Search Catalog, Beranda Personal Spotify, & Sync 1-Ketuk tanpa login ulang.
 */
object MupaSpotifyAuthStore {
    private const val PREFS_NAME = "mupa_spotify_auth_vault"
    private const val KEYSTORE_ALIAS = "MupaSpotifyAuthAesKey"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    private const val KEY_ENC_BEARER = "enc_bearer"
    private const val KEY_ENC_CLIENT_TOKEN = "enc_client_token"
    private const val KEY_APP_PLATFORM = "app_platform"
    private const val KEY_APP_VERSION = "app_version"
    private const val KEY_ACCOUNT_NAME = "account_name"
    private const val KEY_SAVED_AT_MS = "saved_at_ms"

    private val _state = MutableStateFlow(SpotifyAuthUiState())
    val state: StateFlow<SpotifyAuthUiState> = _state.asStateFlow()

    fun init(context: Context) {
        val appCtx = context.applicationContext ?: context
        SpotifyAuthConfig.onTokenExpiredCallback = {
            _state.value = _state.value.copy(isTokenExpired = true)
        }
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val bearer = prefs.getString(KEY_ENC_BEARER, null)?.let { decrypt(it) }.orEmpty()
        val clientToken = prefs.getString(KEY_ENC_CLIENT_TOKEN, null)?.let { decrypt(it) }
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
                savedAtMs = savedAtMs,
            )
            _state.value = SpotifyAuthUiState(
                isSignedIn = true,
                isTokenExpired = false,
                accountName = accountName.ifBlank { "Akun Spotify Tersambung" },
                savedAtMs = savedAtMs,
            )
        } else {
            SpotifyAuthConfig.clearSession()
            _state.value = SpotifyAuthUiState()
        }
    }

    fun saveSession(
        context: Context,
        bearerToken: String,
        clientToken: String? = null,
        appPlatform: String? = null,
        appVersion: String? = null,
        accountName: String? = null,
    ): Boolean {
        val cleanBearer = bearerToken.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        if (cleanBearer.length <= 20) return false
        val encBearer = encrypt(cleanBearer) ?: return false
        val encClient = clientToken?.trim()?.takeIf { it.isNotBlank() }?.let { encrypt(it) }
        val safeName = accountName?.trim()?.takeIf { it.isNotBlank() }
            ?: SpotifyAuthConfig.activeAccountName().ifBlank { "Akun Spotify Tersambung" }
        val now = System.currentTimeMillis()

        val appCtx = context.applicationContext ?: context
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENC_BEARER, encBearer)
            .apply {
                if (encClient != null) putString(KEY_ENC_CLIENT_TOKEN, encClient)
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
            savedAtMs = now,
        )
        _state.value = SpotifyAuthUiState(
            isSignedIn = true,
            isTokenExpired = false,
            accountName = safeName,
            savedAtMs = now,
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
        )
    }

    fun populateCapturedSession(session: SpotifyCapturedSession): Boolean {
        val bearer = SpotifyAuthConfig.activeBearerToken() ?: return false
        session.recordHeader("authorization", "Bearer $bearer")
        SpotifyAuthConfig.activeClientToken()?.let { session.recordHeader("client-token", it) }
        session.recordHeader("app-platform", SpotifyAuthConfig.activeAppPlatform())
        SpotifyAuthConfig.activeAppVersion()?.let { session.recordHeader("spotify-app-version", it) }
        return true
    }

    fun clearSession(context: Context) {
        val appCtx = context.applicationContext ?: context
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        SpotifyAuthConfig.clearSession()
        _state.value = SpotifyAuthUiState()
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
}
