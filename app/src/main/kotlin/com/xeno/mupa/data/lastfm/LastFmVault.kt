package com.xeno.mupa.data.lastfm

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface LastFmVault {
    var sessionKey: String?
    var pendingToken: String?
    var username: String
    var scrobbleEnabled: Boolean
}

/** Kunci sesi Last.fm berlaku selamanya, jadi disimpan terenkripsi seperti akun lain di Mupa. */
internal class KeystoreLastFmVault(context: Context) : LastFmVault {
    private val prefs = context.getSharedPreferences("mupa_lastfm_vault", Context.MODE_PRIVATE)

    override var sessionKey: String?
        get() = readSecret("session")
        set(value) = writeSecret("session", value)

    override var pendingToken: String?
        get() = readSecret("token")
        set(value) = writeSecret("token", value)

    override var username: String
        get() = prefs.getString("username", null).orEmpty()
        set(value) = prefs.edit().putString("username", value).apply()

    override var scrobbleEnabled: Boolean
        get() = prefs.getBoolean("scrobble", true)
        set(value) = prefs.edit().putBoolean("scrobble", value).apply()

    private fun writeSecret(name: String, value: String?) =
        prefs.edit().putString(name, value?.let(::encrypt)).apply()

    // Tanpa nilai tersimpan, Keystore tidak disentuh sama sekali.
    private fun readSecret(name: String): String? = prefs.getString(name, null)?.let(::decrypt)

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    private fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.doFinal(plain.toByteArray())
        listOf(cipher.iv, sealed).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }
    }.getOrNull()

    private fun decrypt(encoded: String): String? = runCatching {
        val (iv, sealed) = encoded.split(':').map { Base64.decode(it, Base64.NO_WRAP) }
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        String(cipher.doFinal(sealed))
    }.getOrNull()

    private companion object {
        const val ALIAS = "MupaLastFmAesKey"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
