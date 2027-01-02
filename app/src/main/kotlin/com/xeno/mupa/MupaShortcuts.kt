package com.xeno.mupa

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.xeno.mupa.core.designsystem.theme.mupaText
import com.xeno.mupa.core.model.quietly

/** Tujuan yang dibuka dari menu ikon aplikasi. */
enum class MupaShortcut(internal val id: String, internal val icon: Int) {
    RESUME("resume", R.drawable.ic_shortcut_play),
    SEARCH("search", R.drawable.ic_shortcut_search),
    MIX("mix", R.drawable.ic_shortcut_mix),
    DOWNLOADS("downloads", R.drawable.ic_shortcut_download),
}

internal object MupaShortcuts {
    private const val EXTRA_SHORTCUT = "com.xeno.mupa.extra.SHORTCUT"

    /** Dibuat di kode, bukan XML, supaya mengikuti bahasa yang dipilih di dalam aplikasi. */
    fun publish(context: Context) {
        quietly {
            ShortcutManagerCompat.setDynamicShortcuts(
                context,
                MupaShortcut.entries.mapIndexed { rank, shortcut ->
                    ShortcutInfoCompat.Builder(context, shortcut.id)
                        .setShortLabel(label(shortcut))
                        .setIcon(IconCompat.createWithResource(context, shortcut.icon))
                        .setRank(rank)
                        .setIntent(
                            Intent(context, MainActivity::class.java)
                                .setAction(Intent.ACTION_VIEW)
                                .putExtra(EXTRA_SHORTCUT, shortcut.id),
                        )
                        .build()
                },
            )
        }
    }

    /** Hanya sekali: layar yang dibuat ulang memakai intent yang sama. */
    fun consume(intent: Intent?): MupaShortcut? {
        val id = intent?.getStringExtra(EXTRA_SHORTCUT) ?: return null
        intent.removeExtra(EXTRA_SHORTCUT)
        return MupaShortcut.entries.firstOrNull { it.id == id }
    }

    private fun label(shortcut: MupaShortcut) = when (shortcut) {
        MupaShortcut.RESUME -> mupaText("Lanjut putar", "Resume", "继续播放")
        MupaShortcut.SEARCH -> mupaText("Cari", "Search", "搜索")
        MupaShortcut.MIX -> mupaText("Mix hari ini", "Today's mix", "今日混音")
        MupaShortcut.DOWNLOADS -> mupaText("Unduhan", "Downloads", "下载")
    }
}
