package com.xeno.mupa.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.xeno.mupa.streaming.innertube.InnerTubeAuthConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class YouTubeAuthUiState(
    val isSignedIn: Boolean = false,
    val accountLabel: String = "",
    val antiAutoDubEnabled: Boolean = true,
    val preferPremium256k: Boolean = true,
    val hasPoToken: Boolean = false,
)

/**
 * Brankas Kredensial YouTube Music terenkripsi Android Keystore AES-256-GCM (v5.1.0):
 * - Menyimpan cookie `SAPISID`, `VISITOR_DATA`, & `DATASYNC_ID` dalam bentuk terenkripsi lokal.
 * - Tidak pernah menulis plaintext cookie ke disk maupun log.
 * - Sinkron otomatis ke `InnerTubeAuthConfig` untuk mengaktifkan audio YouTube Premium 256 kbps (`itag 141/774`).
 */
object MupaYouTubeAuthStore {
    private const val PREFS_NAME = "mupa_ytm_auth_vault"
    private const val KEYSTORE_ALIAS = "MupaYtmAuthAesKey"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    private const val KEY_ENC_COOKIE = "enc_cookie"
    private const val KEY_VISITOR_DATA = "visitor_data"
    private const val KEY_DATA_SYNC_ID = "data_sync_id"
    private const val KEY_ACCOUNT_LABEL = "account_label"
    private const val KEY_ANTI_AUTODUB = "anti_autodub"
    private const val KEY_PREFER_PREMIUM = "prefer_premium_256k"

    private val _state = MutableStateFlow(YouTubeAuthUiState())
    val state: StateFlow<YouTubeAuthUiState> = _state.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val antiAutoDub = prefs.getBoolean(KEY_ANTI_AUTODUB, true)
        val preferPremium = prefs.getBoolean(KEY_PREFER_PREMIUM, true)
        InnerTubeAuthConfig.antiAutoDubEnabled = antiAutoDub
        InnerTubeAuthConfig.preferPremium256k = preferPremium

        val encCookie = prefs.getString(KEY_ENC_COOKIE, null)
        val cookie = encCookie?.let { decrypt(it) }
        val visitor = prefs.getString(KEY_VISITOR_DATA, null)
        val dataSyncId = prefs.getString(KEY_DATA_SYNC_ID, null)
        val label = prefs.getString(KEY_ACCOUNT_LABEL, null).orEmpty()

        if (!cookie.isNullOrBlank()) {
            InnerTubeAuthConfig.updateSession(cookie = cookie, visitorData = visitor, dataSyncId = dataSyncId)
        } else {
            InnerTubeAuthConfig.clearSession()
        }

        _state.value = YouTubeAuthUiState(
            isSignedIn = InnerTubeAuthConfig.hasValidAuth(),
            accountLabel = label.ifBlank { if (InnerTubeAuthConfig.hasValidAuth()) "Akun YouTube Music Tersambung" else "" },
            antiAutoDubEnabled = antiAutoDub,
            preferPremium256k = preferPremium,
            hasPoToken = InnerTubeAuthConfig.activePoToken() != null,
        )
    }

    fun saveSession(
        context: Context,
        cookie: String,
        visitorData: String? = null,
        dataSyncId: String? = null,
        accountLabel: String? = null,
    ): Boolean {
        val sapisid = InnerTubeAuthConfig.extractSapisidFromCookie(cookie) ?: return false
        if (sapisid.isBlank()) return false
        val encrypted = encrypt(cookie) ?: return false
        val safeLabel = accountLabel?.trim()?.takeIf { it.isNotBlank() } ?: "Akun YouTube Music Tersambung"

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ENC_COOKIE, encrypted)
            .putString(KEY_VISITOR_DATA, visitorData?.trim().orEmpty())
            .putString(KEY_DATA_SYNC_ID, dataSyncId?.trim().orEmpty())
            .putString(KEY_ACCOUNT_LABEL, safeLabel)
            .apply()

        InnerTubeAuthConfig.updateSession(cookie = cookie, visitorData = visitorData, dataSyncId = dataSyncId)
        _state.value = _state.value.copy(
            isSignedIn = InnerTubeAuthConfig.hasValidAuth(),
            accountLabel = safeLabel,
        )
        return true
    }

    fun signOut(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_ENC_COOKIE)
            .remove(KEY_VISITOR_DATA)
            .remove(KEY_DATA_SYNC_ID)
            .remove(KEY_ACCOUNT_LABEL)
            .apply()
        InnerTubeAuthConfig.clearSession()
        _state.value = _state.value.copy(
            isSignedIn = false,
            accountLabel = "",
            hasPoToken = false,
        )
    }

    fun setAntiAutoDubEnabled(context: Context, enabled: Boolean) {
        InnerTubeAuthConfig.antiAutoDubEnabled = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ANTI_AUTODUB, enabled)
            .apply()
        _state.value = _state.value.copy(antiAutoDubEnabled = enabled)
    }

    fun setPreferPremium256k(context: Context, enabled: Boolean) {
        InnerTubeAuthConfig.preferPremium256k = enabled
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PREFER_PREMIUM, enabled)
            .apply()
        _state.value = _state.value.copy(preferPremium256k = enabled)
    }

    fun refreshPoTokenBadge() {
        _state.value = _state.value.copy(hasPoToken = InnerTubeAuthConfig.activePoToken() != null)
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey) ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            gen.init(spec)
            gen.generateKey()
        }
    }.getOrNull()

    private fun encrypt(plain: String): String? = runCatching {
        val key = getOrCreateKey() ?: return@runCatching null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        Base64.encodeToString(combined, Base64.NO_WRAP)
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val key = getOrCreateKey() ?: return@runCatching null
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        if (combined.size < 14) return@runCatching null
        val ivLen = combined[0].toInt() and 0xFF
        if (ivLen < 12 || combined.size <= 1 + ivLen) return@runCatching null
        val iv = combined.copyOfRange(1, 1 + ivLen)
        val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()
}
