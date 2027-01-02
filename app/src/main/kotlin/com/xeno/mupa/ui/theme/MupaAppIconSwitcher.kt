package com.xeno.mupa.ui.theme

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.xeno.mupa.core.model.MupaAppIconStyle
import com.xeno.mupa.core.model.quietly

/**
 * Mengganti ikon aplikasi launcher antara Mupa Klasik & Maskot Anime Miyu (:3)
 * via activity-alias standar Android tanpa menghapus data aplikasi.
 */
object MupaAppIconSwitcher {
    private const val ALIAS_CLASSIC = "com.xeno.mupa.MainActivityDefault"
    private const val ALIAS_MIYU_DARK = "com.xeno.mupa.MainActivityMiyuDark"
    private const val ALIAS_MIYU_CORAL = "com.xeno.mupa.MainActivityMiyuCoral"

    fun applyIcon(context: Context, style: MupaAppIconStyle) {
        val pm = context.packageManager
        val pkg = context.packageName
        val targetAlias = when (style) {
            MupaAppIconStyle.CLASSIC -> ALIAS_CLASSIC
            MupaAppIconStyle.MIYU_DARK -> ALIAS_MIYU_DARK
            MupaAppIconStyle.MIYU_CORAL -> ALIAS_MIYU_CORAL
        }
        val allAliases = listOf(ALIAS_CLASSIC, ALIAS_MIYU_DARK, ALIAS_MIYU_CORAL)
        quietly {
            // Aktifkan target lebih dulu sebelum mematikan alias lama agar launcher tidak kehilangan shortcut
            pm.setComponentEnabledSetting(
                ComponentName(pkg, targetAlias),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
            allAliases.filter { it != targetAlias }.forEach { alias ->
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, alias),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}
