package com.xeno.mupa.performance

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.core.content.ContextCompat
import com.xeno.mupa.R
import com.xeno.mupa.playback.MupaPlaybackService

/**
 * Pengelola Lirik Live Update untuk Android 16 (API 36) & Xiaomi HyperOS 3.0 Super Island.
 *
 * Menggunakan protokol standar Android 16 Promoted Ongoing (`EXTRA_REQUEST_PROMOTED_ONGOING`,
 * `Notification.ProgressStyle`, `setShortCriticalText`) agar diterjemahkan langsung oleh
 * `PromotedNotificationParamUtils` HyperOS 3.0 ke kapsul Super Island tanpa bentrok signature OEM.
 */
object MupaLiveIslandLyricsManager {
    private const val TAG = "MupaLiveIsland"
    private const val PREFS_NAME = "mupa_audio_prefs"
    private const val KEY_ENABLED = "live_island_lyrics_enabled"
    private const val KEY_ASKED_NOTIF_PERM = "asked_notif_perm_v47"
    private const val CHANNEL_ID = "mupa_live_island_lyrics_v2"
    private const val NOTIFICATION_ID = 1042
    private const val CONTENT_INTENT_REQ = 1043
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val PROGRESS_MAX = 1000

    @Volatile
    private var cachedEnabled: Boolean? = null

    @Volatile
    private var isCurrentlyPosted: Boolean = false

    @Volatile
    private var lastTrackId: String = ""

    @Volatile
    private var lastLineIndex: Int = -2

    @Volatile
    private var lastLyricText: String = ""

    @Volatile
    private var channelCreated: Boolean = false

    fun isEnabled(context: Context): Boolean {
        cachedEnabled?.let { return it }
        val defaultOn = Build.VERSION.SDK_INT >= 36
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val value = prefs.getBoolean(KEY_ENABLED, defaultOn)
        cachedEnabled = value
        return value
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        cachedEnabled = enabled
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        if (!enabled) {
            cancel(context)
        }
    }

    fun shouldAutoRequestNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (!isEnabled(context) || hasNotificationPermission(context)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED_NOTIF_PERM, false)) return false
        prefs.edit().putBoolean(KEY_ASKED_NOTIF_PERM, true).apply()
        return true
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val appCtx = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appCtx,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return nm?.areNotificationsEnabled() != false
    }

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun buildNotificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun buildPromotionSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= 36) {
            return Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return buildNotificationSettingsIntent(context)
    }

    fun postTestPreview(context: Context): String {
        if (!hasNotificationPermission(context)) {
            return "Izin notifikasi belum aktif — ketuk Izinkan dulu"
        }
        val appCtx = context.applicationContext
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return "NotificationManager tidak tersedia"
        ensureChannel(nm)

        val notif = buildLiveLyricNotification(
            context = appCtx,
            lyricLine = "♪ Lirik Live Mupa aktif di Island",
            nextLine = "Putar lagu & pindah aplikasi untuk melihat lirik langsung",
            trackTitle = "Mupa Live Island",
            artistName = "Siap digunakan",
            progressRatio = 0.45f,
        )
        val promotable = if (Build.VERSION.SDK_INT >= 36) {
            runCatching { notif.hasPromotableCharacteristics() }.getOrDefault(false)
        } else {
            true
        }
        return runCatching {
            nm.notify(NOTIFICATION_ID, notif)
            isCurrentlyPosted = true
            lastTrackId = "__test__"
            lastLineIndex = -1
            lastLyricText = "test"
            Log.d(TAG, "postTestPreview: posted promotable=$promotable canPromote=${canPostPromoted(appCtx)}")
            if (Build.VERSION.SDK_INT >= 36 && !canPostPromoted(appCtx)) {
                "Notifikasi terkirim, aktifkan izin Live Update agar masuk Super Island"
            } else {
                "Terkirim! Cek kapsul status bar / Super Island sekarang"
            }
        }.getOrElse { err ->
            "Gagal mengirim notifikasi: ${err.message}"
        }
    }

    fun update(
        context: Context,
        trackId: String,
        trackTitle: String,
        artistName: String,
        lineIndex: Int,
        currentLyric: String,
        nextLyric: String,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        if (!isEnabled(context)) {
            if (isCurrentlyPosted) cancel(context)
            return
        }
        if (!hasNotificationPermission(context)) return

        val cleanedCur = currentLyric.replace(Regex("""\s+"""), " ").trim()
        val cleanedNext = nextLyric.replace(Regex("""\s+"""), " ").trim()
        val displayLine = when {
            cleanedCur.isNotBlank() && cleanedCur != "♪" -> cleanedCur
            cleanedNext.isNotBlank() && cleanedNext != "♪" -> "♪ $cleanedNext"
            trackTitle.isNotBlank() -> "♪ $trackTitle"
            else -> return
        }

        if (isCurrentlyPosted &&
            trackId == lastTrackId &&
            lineIndex == lastLineIndex &&
            displayLine == lastLyricText
        ) {
            return
        }

        val appCtx = context.applicationContext
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val ratio = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val notif = buildLiveLyricNotification(
            context = appCtx,
            lyricLine = displayLine,
            nextLine = cleanedNext,
            trackTitle = trackTitle,
            artistName = artistName,
            progressRatio = ratio,
        )

        runCatching {
            nm.notify(NOTIFICATION_ID, notif)
            isCurrentlyPosted = true
            lastTrackId = trackId
            lastLineIndex = lineIndex
            lastLyricText = displayLine
        }
    }

    fun cancel(context: Context) {
        if (!isCurrentlyPosted && lastTrackId.isEmpty()) return
        isCurrentlyPosted = false
        lastTrackId = ""
        lastLineIndex = -2
        lastLyricText = ""
        runCatching {
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
        }
    }

    private fun buildLiveLyricNotification(
        context: Context,
        lyricLine: String,
        nextLine: String,
        trackTitle: String,
        artistName: String,
        progressRatio: Float,
    ): Notification {
        val pillText = compactPillText(lyricLine, maxChars = 26)
        val subtitle = buildString {
            append(trackTitle.ifBlank { "Mupa" })
            if (artistName.isNotBlank()) {
                append(" · ")
                append(artistName)
            }
        }
        val expandedBody = buildString {
            append(lyricLine)
            if (nextLine.isNotBlank() && nextLine != "♪" && nextLine != lyricLine) {
                append("\n")
                append(nextLine)
            }
            append("\n")
            append(subtitle)
        }

        val contentIntent = buildOpenNowPlayingIntent(context)
        val extras = Bundle().apply {
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        }

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(lyricLine)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setColorized(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addExtras(extras)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
                if (Build.VERSION.SDK_INT >= 36) {
                    setShortCriticalText(pillText)
                    val progressVal = (progressRatio * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)
                    val progressStyle = Notification.ProgressStyle()
                        .setStyledByProgress(true)
                        .setProgress(progressVal)
                        .setProgressSegments(
                            listOf(Notification.ProgressStyle.Segment(PROGRESS_MAX)),
                        )
                    setStyle(progressStyle)
                } else {
                    setStyle(
                        Notification.BigTextStyle()
                            .bigText(expandedBody)
                            .setBigContentTitle(trackTitle.ifBlank { "Mupa" }),
                    )
                }
            }

        return builder.build()
    }

    internal fun compactPillText(raw: String, maxChars: Int = 26): String {
        val cleaned = raw.replace(Regex("""\s+"""), " ").trim()
        if (cleaned.length <= maxChars) return cleaned
        val cut = cleaned.substring(0, maxChars - 1)
        val lastSpace = cut.lastIndexOf(' ')
        val trimmed = if (lastSpace >= maxChars / 2) cut.substring(0, lastSpace) else cut
        return "${trimmed.trimEnd(',', '.', ';', ':')}…"
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (channelCreated) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Lirik Live Island",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Menampilkan baris lirik aktif di kapsul Android 16 Live Update / HyperOS Super Island"
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
        channelCreated = true
    }

    private fun buildOpenNowPlayingIntent(context: Context): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            putExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
        } ?: return null
        return PendingIntent.getActivity(
            context,
            CONTENT_INTENT_REQ,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
