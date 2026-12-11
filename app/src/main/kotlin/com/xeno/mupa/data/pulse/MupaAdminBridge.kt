package com.xeno.mupa.data.pulse

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Deteksi diam-diam aplikasi pendamping khusus pemilik (`com.xeno.mupa.admin` — PonAdmin).
 * - `isAdminInstalled`: menandai perangkat pemilik sebagai `role = "admin"`.
 * - `isAdminShortcutEnabledAsync`: SELALU berjalan di `Dispatchers.IO` dengan timeout 1,2 detik
 *   (tidak pernah memblokir Main UI Thread bila HyperOS membekukan PonAdmin di background!).
 */
object MupaAdminBridge {
    private const val ADMIN_PACKAGE = "com.xeno.mupa.admin"
    private const val PREFS_NAME = "mupa_admin_bridge_local"
    private const val KEY_HIDDEN_IN_MUPA = "hidden_in_mupa"
    private const val KEY_CACHED_ENABLED = "cached_shortcut_enabled"
    private val BRIDGE_URI = Uri.parse("content://com.xeno.mupa.admin.bridge/config")

    fun isAdminInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(ADMIN_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    /** Baca status pintasan tersimpan secara instan (0 ms, aman di Main Thread / Compose). */
    fun getCachedAdminShortcutEnabled(context: Context): Boolean {
        if (!isAdminInstalled(context)) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false)) return false
        return prefs.getBoolean(KEY_CACHED_ENABLED, false)
    }

    fun hideShortcutInMupa(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDDEN_IN_MUPA, true)
            .apply()
    }

    /** Kueri ContentProvider PonAdmin secara asinkron dengan timeout ketat 1,2 detik (anti-freeze / anti-ANR!). */
    suspend fun isAdminShortcutEnabledAsync(context: Context): Boolean {
        val appCtx = context.applicationContext ?: context
        if (!isAdminInstalled(appCtx)) return false
        val remoteEnabled = withTimeoutOrNull(1_200L) {
            withContext(Dispatchers.IO) {
                runCatching {
                    appCtx.contentResolver.query(BRIDGE_URI, arrayOf("shortcut_enabled"), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getInt(0) == 1 else false
                    } ?: false
                }.getOrNull()
            }
        }
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (remoteEnabled == null) {
            // Timeout / provider dibekukan HyperOS -> pakai nilai cache terakhir tanpa freeze!
            return !prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false) && prefs.getBoolean(KEY_CACHED_ENABLED, false)
        }
        prefs.edit().putBoolean(KEY_CACHED_ENABLED, remoteEnabled).apply()
        if (!remoteEnabled) {
            if (prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false)) {
                prefs.edit().putBoolean(KEY_HIDDEN_IN_MUPA, false).apply()
            }
            return false
        }
        return !prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false)
    }

    fun isAdminShortcutEnabled(context: Context): Boolean = getCachedAdminShortcutEnabled(context)

    fun openPonAdmin(context: Context): Boolean {
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(ADMIN_PACKAGE)
                ?: return false
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
