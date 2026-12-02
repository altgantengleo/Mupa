package com.xeno.mupa.data.pulse

import android.content.Context
import android.net.Uri

/**
 * Deteksi diam-diam aplikasi pendamping khusus pemilik (`com.xeno.mupa.admin` — PonAdmin).
 * - `isAdminInstalled`: menandai perangkat pemilik sebagai `role = "admin"`.
 * - `isAdminShortcutEnabled`: hanya true jika PonAdmin terpasang, toggle di PonAdmin ON,
 *   DAN tidak sedang disembunyikan dari dalam Mupa utama.
 */
object MupaAdminBridge {
    private const val ADMIN_PACKAGE = "com.xeno.mupa.admin"
    private const val PREFS_NAME = "mupa_admin_bridge_local"
    private const val KEY_HIDDEN_IN_MUPA = "hidden_in_mupa"
    private val BRIDGE_URI = Uri.parse("content://com.xeno.mupa.admin.bridge/config")

    fun isAdminInstalled(context: Context): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo(ADMIN_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun hideShortcutInMupa(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_HIDDEN_IN_MUPA, true)
            .apply()
    }

    fun isAdminShortcutEnabled(context: Context): Boolean {
        if (!isAdminInstalled(context)) return false
        val remoteEnabled = runCatching {
            context.contentResolver.query(BRIDGE_URI, arrayOf("shortcut_enabled"), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getInt(0) == 1 else false
            } ?: false
        }.getOrDefault(false)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!remoteEnabled) {
            // Reset flag tersembunyi lokal jika user mematikan toggle di PonAdmin,
            // sehingga saat nanti dinyalakan lagi di PonAdmin pintasan muncul kembali.
            if (prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false)) {
                prefs.edit().putBoolean(KEY_HIDDEN_IN_MUPA, false).apply()
            }
            return false
        }
        return !prefs.getBoolean(KEY_HIDDEN_IN_MUPA, false)
    }

    fun openPonAdmin(context: Context): Boolean {
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(ADMIN_PACKAGE)
                ?: return false
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
