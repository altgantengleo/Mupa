package com.xeno.mupa.streaming.innertube

import java.security.MessageDigest

/**
 * State konfigurasi autentikasi YouTube Music & Anti-AutoDub (v5.1.0):
 * - Disinkronkan dari `MupaYouTubeAuthStore` (terenkripsi Android Keystore AES-256-GCM di modul :app).
 * - Membuka akses audio YouTube Premium 256 kbps (`itag 141` AAC-LC / `itag 774` Opus) pada akun
 *   berlangganan resmi via `WEB_REMIX` + tanda tangan `SAPISIDHASH` + `dataSyncId` + `poToken`.
 * - Anti-AutoDub (`xtags`) aktif secara default agar stream selalu memilih `acont=original`.
 */
object InnerTubeAuthConfig {

    @Volatile
    var cookie: String? = null
        private set

    @Volatile
    var sapisid: String? = null
        private set

    @Volatile
    var visitorData: String? = null
        private set

    @Volatile
    var dataSyncId: String? = null
        private set

    @Volatile
    var poToken: String? = null
        private set

    @Volatile
    var poTokenExpiresAtMs: Long = 0L
        private set

    @Volatile
    var antiAutoDubEnabled: Boolean = true

    @Volatile
    var preferPremium256k: Boolean = true

    fun updateSession(
        cookie: String?,
        visitorData: String? = null,
        dataSyncId: String? = null,
    ) {
        val cleanCookie = cookie?.trim()?.takeIf { it.isNotBlank() }
        val extractedSapisid = cleanCookie?.let { extractSapisidFromCookie(it) }
        this.cookie = cleanCookie
        this.sapisid = extractedSapisid
        this.visitorData = visitorData?.trim()?.takeIf { it.isNotBlank() }
        this.dataSyncId = dataSyncId?.trim()?.takeIf { it.isNotBlank() }
    }

    fun updatePoToken(token: String?, ttlMs: Long = 50 * 60_000L) {
        val clean = token?.trim()?.takeIf { it.isNotBlank() }
        this.poToken = clean
        this.poTokenExpiresAtMs = if (clean != null) System.currentTimeMillis() + ttlMs else 0L
    }

    fun clearSession() {
        cookie = null
        sapisid = null
        visitorData = null
        dataSyncId = null
        poToken = null
        poTokenExpiresAtMs = 0L
    }

    fun hasValidAuth(): Boolean = !cookie.isNullOrBlank() && !sapisid.isNullOrBlank()

    fun activePoToken(nowMs: Long = System.currentTimeMillis()): String? {
        val tok = poToken
        return if (!tok.isNullOrBlank() && nowMs < poTokenExpiresAtMs) tok else null
    }

    fun extractSapisidFromCookie(rawCookie: String): String? {
        val pairs = rawCookie.split(';')
        var fallback: String? = null
        for (pair in pairs) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val name = pair.substring(0, eq).trim()
            val value = pair.substring(eq + 1).trim()
            if (value.isBlank()) continue
            if (name == "SAPISID") return value
            if (name == "__Secure-3PAPISID") fallback = value
        }
        return fallback
    }

    /**
     * Menghitung header `Authorization: SAPISIDHASH <epochSec>_<sha1>` standar YouTube Music `WEB_REMIX`.
     */
    fun computeSapisidHash(
        sapisid: String,
        origin: String = "https://music.youtube.com",
        epochSeconds: Long = System.currentTimeMillis() / 1_000L,
    ): String {
        val input = "$epochSeconds $sapisid $origin"
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val hex = buildString(40) {
            for (b in digest) {
                append(String.format("%02x", b))
            }
        }
        return "SAPISIDHASH ${epochSeconds}_$hex"
    }
}
