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
import androidx.core.content.ContextCompat
import com.xeno.mupa.R
import com.xeno.mupa.playback.MupaPlaybackService
import org.json.JSONObject

/**
 * Pengelola Lirik Live Update untuk Android 16 (API 36) & Xiaomi HyperOS 3.0 Super Island.
 *
 * Prinsip hemat daya & anti-spam:
 * - Hanya aktif saat aplikasi berada di background, lagu sedang diputar, dan lirik tersinkron tersedia.
 * - Deduplikasi ketat berdasarkan (trackId, lineIndex, text) -> hanya memanggil notify() saat baris berubah.
 * - Otomatis membatalkan notifikasi begitu kembali ke foreground, jeda, atau dimatikan.
 */
object MupaLiveIslandLyricsManager {
    private const val PREFS_NAME = "mupa_audio_prefs"
    private const val KEY_ENABLED = "live_island_lyrics_enabled"
    private const val CHANNEL_ID = "mupa_live_island_lyrics_v1"
    private const val NOTIFICATION_ID = 1042
    private const val CONTENT_INTENT_REQ = 1043
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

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

    fun canPostPromoted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.canPostPromotedNotifications() }.getOrDefault(false)
    }

    fun buildPromotionSettingsIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= 36) {
            return Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
    ) {
        if (!isEnabled(context)) {
            if (isCurrentlyPosted) cancel(context)
            return
        }
        val cleanLine = currentLyric.replace(Regex("""\s+"""), " ").trim()
        if (cleanLine.isBlank() || cleanLine == "♪") {
            if (isCurrentlyPosted && lastTrackId != trackId) {
                cancel(context)
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        if (isCurrentlyPosted &&
            trackId == lastTrackId &&
            lineIndex == lastLineIndex &&
            cleanLine == lastLyricText
        ) {
            return
        }

        val appCtx = context.applicationContext
        val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        ensureChannel(nm)

        val pillText = compactPillText(cleanLine, maxChars = 32)
        val subtitle = buildString {
            append(trackTitle.ifBlank { "Mupa" })
            if (artistName.isNotBlank()) {
                append(" · ")
                append(artistName)
            }
        }
        val expandedBody = buildString {
            append(cleanLine)
            val cleanNext = nextLyric.replace(Regex("""\s+"""), " ").trim()
            if (cleanNext.isNotBlank() && cleanNext != "♪") {
                append("\n")
                append(cleanNext)
            }
            append("\n")
            append(subtitle)
        }

        val contentIntent = buildOpenNowPlayingIntent(appCtx)
        val extras = Bundle().apply {
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
            if (isXiaomiHyperOsDevice()) {
                runCatching {
                    putString("miui.focus.param", buildHyperOsIslandJson(pillText, cleanLine, subtitle))
                }
            }
        }

        val builder = Notification.Builder(appCtx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(cleanLine)
            .setContentText(subtitle)
            .setSubText("Lirik Live")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_STATUS)
            .setStyle(Notification.BigTextStyle().bigText(expandedBody).setBigContentTitle(trackTitle.ifBlank { "Mupa" }))
            .addExtras(extras)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
                if (Build.VERSION.SDK_INT >= 36) {
                    setShortCriticalText(pillText)
                }
            }

        runCatching {
            nm.notify(NOTIFICATION_ID, builder.build())
            isCurrentlyPosted = true
            lastTrackId = trackId
            lastLineIndex = lineIndex
            lastLyricText = cleanLine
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

    internal fun compactPillText(raw: String, maxChars: Int = 32): String {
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
            description = "Menampilkan baris lirik aktif pada kapsul Android 16 Live Update / HyperOS Super Island"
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

    private fun isXiaomiHyperOsDevice(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        val b = Build.BRAND.lowercase()
        return m.contains("xiaomi") || b.contains("xiaomi") || b.contains("redmi") || b.contains("poco")
    }

    private fun buildHyperOsIslandJson(pillText: String, fullLine: String, subtitle: String): String {
        val textInfo = JSONObject().apply {
            put("title", pillText)
            put("content", subtitle)
            put("showHighlightColor", true)
        }
        val paramIsland = JSONObject().apply {
            put("islandProperty", 1)
            put("bigIslandArea", JSONObject().apply {
                put("textInfo", textInfo)
            })
            put("smallIslandArea", JSONObject().apply {
                put("combinePicInfo", JSONObject().apply {
                    put("title", pillText)
                })
            })
        }
        val paramV2 = JSONObject().apply {
            put("protocol", 3)
            put("business", "media")
            put("ticker", pillText)
            put("enableFloat", false)
            put("islandFirstFloat", false)
            put("aodTitle", fullLine)
            put("param_island", paramIsland)
        }
        return JSONObject().apply {
            put("param_v2", paramV2)
        }.toString()
    }
}
