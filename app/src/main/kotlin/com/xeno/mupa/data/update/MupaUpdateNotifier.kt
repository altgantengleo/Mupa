package com.xeno.mupa.data.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xeno.mupa.MainActivity
import com.xeno.mupa.R
import com.xeno.mupa.core.designsystem.theme.mupaText

/**
 * Smart 3x Update Notification (v2.5 — Clean-Room, 0 Background Job, 0% Baterai Idle).
 * Menumpang pengecekan saat aplikasi dibuka: mengirim maksimal 3 pengingat per rilis
 * (Hari ke-0, Hari ke-14, Hari ke-90). Ketuk notifikasi -> buka Bottom Sheet Update langsung.
 */
object MupaUpdateNotifier {
    const val EXTRA_OPEN_UPDATE_SHEET = "com.xeno.mupa.EXTRA_OPEN_UPDATE_SHEET"

    private const val CHANNEL_ID = "mupa_updates"
    private const val NOTIFICATION_ID = 2501
    private const val PREFS_NAME = "mupa_update_notify_prefs"
    private const val KEY_TRACKED_TAG = "tracked_tag"
    private const val KEY_FIRST_SEEN_MS = "first_seen_ms"
    private const val KEY_POSTED_COUNT = "posted_count"
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val REMINDER_OFFSETS_MS = longArrayOf(0L, 14L * DAY_MS, 90L * DAY_MS)

    fun maybeNotifyForRelease(
        context: Context,
        release: GitHubReleaseInfo,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = release.tagName.ifBlank { release.title }
        val sameRelease = prefs.getString(KEY_TRACKED_TAG, null) == key
        val firstSeen = if (sameRelease) prefs.getLong(KEY_FIRST_SEEN_MS, nowMs) else nowMs
        val posted = if (sameRelease) prefs.getInt(KEY_POSTED_COUNT, 0) else 0

        val dueCount = REMINDER_OFFSETS_MS.count { offset -> nowMs >= firstSeen + offset }
        if (dueCount <= posted) {
            if (!sameRelease) {
                prefs.edit()
                    .putString(KEY_TRACKED_TAG, key)
                    .putLong(KEY_FIRST_SEEN_MS, firstSeen)
                    .putInt(KEY_POSTED_COUNT, posted)
                    .apply()
            }
            return
        }

        ensureNotificationChannel(context)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_SHEET, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = release.body.lines()
            .firstOrNull { it.isNotBlank() }
            ?.removePrefix("•")
            ?.trim()
            ?: mupaText(
                "Ketuk untuk mengunduh dan memasang pembaruan terbaru.",
                "Tap to download and install the latest update.",
                "点击下载并安装最新版本。",
            )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(mupaText(
                "Mupa ${release.tagName} Tersedia",
                "Mupa ${release.tagName} Available",
                "Mupa ${release.tagName} 可更新",
            ))
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val sent = runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)

        if (sent) {
            prefs.edit()
                .putString(KEY_TRACKED_TAG, key)
                .putLong(KEY_FIRST_SEEN_MS, firstSeen)
                .putInt(KEY_POSTED_COUNT, dueCount)
                .apply()
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            mupaText("Pembaruan Mupa", "Mupa Updates", "Mupa 更新"),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = mupaText(
                "Pemberitahuan rilis versi baru Mupa (maksimal 3 pengingat per rilis).",
                "New Mupa version alerts (up to 3 reminders per release).",
                "Mupa 新版本提醒（每个版本最多 3 次）。",
            )
        }
        mgr.createNotificationChannel(channel)
    }
}
