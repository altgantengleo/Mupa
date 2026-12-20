package com.xeno.mupa.streaming.api

/**
 * Bridge kredensial sesi Spotify lock-free lintas modul (`:app` <-> `:streaming:aggregator`).
 * - Diisi oleh `MupaSpotifyAuthStore` (Android Keystore AES-256-GCM) saat startup & login.
 * - Menyimpan `sp_dc` terenkripsi di vault agar `accessToken` (~1 jam) dapat disegarkan diam-diam.
 */
object SpotifyAuthConfig {
    @Volatile
    private var bearerToken: String = ""

    @Volatile
    private var spDcCookie: String = ""

    @Volatile
    private var clientToken: String = ""

    @Volatile
    private var clientId: String = ""

    @Volatile
    private var appPlatform: String = "WebPlayer"

    @Volatile
    private var spotifyAppVersion: String = ""

    @Volatile
    private var accountName: String = ""

    @Volatile
    var isTokenExpired: Boolean = false
        private set

    @Volatile
    var savedAtMs: Long = 0L
        private set

    @Volatile
    var onTokenExpiredCallback: (() -> Unit)? = null

    fun hasActiveToken(): Boolean = bearerToken.length > 20 && !isTokenExpired

    fun hasSavedSession(): Boolean = bearerToken.length > 20 || spDcCookie.length >= 16

    fun hasRefreshableCookie(): Boolean = spDcCookie.length >= 16

    fun activeBearerToken(): String? = bearerToken.takeIf { it.length > 20 && !isTokenExpired }

    fun rawBearerToken(): String? = bearerToken.takeIf { it.length > 20 }

    fun activeSpDcCookie(): String? = spDcCookie.takeIf { it.length >= 16 }

    fun activeClientToken(): String? = clientToken.takeIf { it.isNotBlank() }

    fun activeClientId(): String? = clientId.takeIf { it.isNotBlank() }

    fun activeAppPlatform(): String = appPlatform.ifBlank { "WebPlayer" }

    fun activeAppVersion(): String? = spotifyAppVersion.takeIf { it.isNotBlank() }

    fun activeAccountName(): String = accountName

    fun updateSession(
        bearer: String,
        clientToken: String? = null,
        appPlatform: String? = null,
        appVersion: String? = null,
        accountName: String? = null,
        spDc: String? = null,
        clientId: String? = null,
        savedAtMs: Long = System.currentTimeMillis(),
    ) {
        val cleanBearer = bearer.trim().removePrefix("Bearer ").removePrefix("bearer ").trim()
        if (cleanBearer.length <= 20) return
        this.bearerToken = cleanBearer
        if (!clientToken.isNullOrBlank()) this.clientToken = clientToken.trim()
        if (!appPlatform.isNullOrBlank()) this.appPlatform = appPlatform.trim()
        if (!appVersion.isNullOrBlank()) this.spotifyAppVersion = appVersion.trim()
        if (!accountName.isNullOrBlank()) this.accountName = accountName.trim()
        if (!spDc.isNullOrBlank() && spDc.trim().length >= 16) this.spDcCookie = spDc.trim()
        if (!clientId.isNullOrBlank()) this.clientId = clientId.trim()
        this.savedAtMs = savedAtMs
        this.isTokenExpired = false
    }

    fun updateSpDc(spDc: String?) {
        val clean = spDc?.trim().orEmpty()
        if (clean.length >= 16) {
            this.spDcCookie = clean
        }
    }

    fun updateClientToken(token: String?) {
        if (!token.isNullOrBlank()) {
            this.clientToken = token.trim()
        }
    }

    fun markTokenExpired() {
        if (!isTokenExpired) {
            isTokenExpired = true
            onTokenExpiredCallback?.invoke()
        }
    }

    fun clearSession() {
        bearerToken = ""
        spDcCookie = ""
        clientToken = ""
        clientId = ""
        appPlatform = "WebPlayer"
        spotifyAppVersion = ""
        accountName = ""
        savedAtMs = 0L
        isTokenExpired = false
    }
}
