package com.xeno.mupa.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import android.os.Bundle
import android.os.PowerManager
import android.view.View
import android.widget.RemoteViews
import com.xeno.mupa.MainActivity
import com.xeno.mupa.R
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class MupaWidgetCompact2x2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MupaWidgetUpdater.refreshAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        MupaWidgetUpdater.refreshAll(context)
    }
}

class MupaWidgetBar4x1Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MupaWidgetUpdater.refreshAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        MupaWidgetUpdater.refreshAll(context)
    }
}

class MupaWidgetCard4x2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MupaWidgetUpdater.refreshAll(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        MupaWidgetUpdater.refreshAll(context)
    }
}

class MupaWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val handledDirect = when (action) {
            MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE -> MupaMediaSessionBridge.dispatchPlayPause()
            MupaPlaybackService.ACTION_WIDGET_NEXT -> MupaMediaSessionBridge.dispatchSkipNext()
            MupaPlaybackService.ACTION_WIDGET_PREV -> MupaMediaSessionBridge.dispatchSkipPrevious()
            MupaPlaybackService.ACTION_WIDGET_REPEAT -> MupaMediaSessionBridge.dispatchCycleRepeat()
            MupaPlaybackService.ACTION_WIDGET_FAVORITE -> {
                MupaMediaSessionBridge.dispatchToggleFavorite()
                true
            }
            else -> false
        }
        if (!handledDirect) {
            // v5.6.2 Fix Cold-Start Widget Play: hindari ForegroundServiceStartNotAllowedException Android 12-16
            // dan masalah service kosong (mediaItemCount == 0) dengan membangunkan MainActivity + auto-play.
            val launch = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                putExtra(MupaWidgetUpdater.EXTRA_WIDGET_AUTO_PLAY, action == MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE)
            }
            runCatching { context.startActivity(launch) }
        }
    }
}

/**
 * Mupa v3.8.0 — Pengelola widget layar utama bergaya Frosted Artwork + Live Synced Lyrics:
 * - Zero background polling (0% baterai saat idle, saat 0 widget, atau saat layar mati).
 * - Backdrop buram frosted 120×120 (2-pass separable box blur, hanya beberapa KB via Binder IPC).
 * - Double-buffered ViewFlipper bebas flicker untuk transisi lirik langsung di 2×2 & 4×2.
 * - Responsive height collapse pada 2×2 agar tidak pernah terpotong di grid kecil HyperOS.
 */
object MupaWidgetUpdater {
    @Volatile
    private var sharedHttpClient: OkHttpClient? = null

    fun attachHttpClient(client: OkHttpClient) {
        sharedHttpClient = client
    }
    const val EXTRA_WIDGET_AUTO_PLAY = "com.xeno.mupa.extra.WIDGET_AUTO_PLAY"

    private const val PREFS_NAME = "mupa_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ARTWORK = "artwork"
    private const val KEY_PLAYING = "playing"
    private const val KEY_FAVORITE = "favorite"
    private const val KEY_REPEAT = "repeat"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val DEFAULT_ACCENT = 0xFFFF5A3C.toInt()
    private const val FAV_ACTIVE_COLOR = 0xFFFF5A3C.toInt()
    private const val IDLE_ICON_COLOR = 0xCCF6F4EF.toInt()
    private const val COMPACT_2X2_BELOW_DP = 138

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedArtworkKey: String? = null

    @Volatile
    private var cachedRoundedCover: Bitmap? = null

    @Volatile
    private var cachedCircleCover: Bitmap? = null

    @Volatile
    private var cachedFrostedBackdrop: Bitmap? = null

    @Volatile
    private var cachedAccentColor: Int = DEFAULT_ACCENT

    @Volatile
    private var liveCurrentLyric: String = ""

    @Volatile
    private var liveNextLyric: String = ""

    @Volatile
    private var livePositionMs: Long = 0L

    @Volatile
    private var liveDurationMs: Long = 0L

    @Volatile
    private var lastPersistedProgressEpochSec: Long = -1L

    private data class FlipState(var child: Int = 0, var lastPrimary: String = "")
    private val flipStates = ConcurrentHashMap<Int, FlipState>()

    enum class WidgetSize(val label: String) {
        CARD_4X2("4×2 Kartu"),
        BAR_4X1("4×1 Bar"),
        COMPACT_2X2("2×2 Kompak"),
    }

    fun requestPinWidget(context: Context, size: WidgetSize): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        val providerClass = when (size) {
            WidgetSize.CARD_4X2 -> MupaWidgetCard4x2Provider::class.java
            WidgetSize.BAR_4X1 -> MupaWidgetBar4x1Provider::class.java
            WidgetSize.COMPACT_2X2 -> MupaWidgetCompact2x2Provider::class.java
        }
        val component = ComponentName(context, providerClass)
        return runCatching { mgr.requestPinAppWidget(component, null, null) }.getOrDefault(false)
    }

    fun hasAnyWidget(context: Context): Boolean {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx)
        return mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetCompact2x2Provider::class.java)).isNotEmpty() ||
            mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetBar4x1Provider::class.java)).isNotEmpty() ||
            mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetCard4x2Provider::class.java)).isNotEmpty()
    }

    private fun isScreenInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isInteractive != false
    }

    private data class LoadedArtwork(
        val roundedCover: Bitmap,
        val circleCover: Bitmap,
        val frostedBackdrop: Bitmap,
        val accentColor: Int,
    )

    fun updatePlaybackState(
        context: Context,
        title: String?,
        artist: String?,
        artworkUrl: String?,
        isPlaying: Boolean,
        isFavorite: Boolean,
        isRepeatActive: Boolean = false,
        positionMs: Long = livePositionMs,
        durationMs: Long = liveDurationMs,
        currentLyric: String = liveCurrentLyric,
        nextLyric: String = liveNextLyric,
    ) {
        val appCtx = context.applicationContext
        livePositionMs = positionMs.coerceAtLeast(0L)
        liveDurationMs = durationMs.coerceAtLeast(0L)
        liveCurrentLyric = currentLyric
        liveNextLyric = nextLyric
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TITLE, title.orEmpty())
            .putString(KEY_ARTIST, artist.orEmpty())
            .putString(KEY_ARTWORK, artworkUrl.orEmpty())
            .putBoolean(KEY_PLAYING, isPlaying)
            .putBoolean(KEY_FAVORITE, isFavorite)
            .putBoolean(KEY_REPEAT, isRepeatActive)
            .putLong(KEY_POSITION_MS, livePositionMs)
            .putLong(KEY_DURATION_MS, liveDurationMs)
            .apply()
        refreshAll(appCtx)
    }

    /**
     * Pembaruan ringan v5.6.2 (anti-kedip & hemat Binder IPC):
     * - Jika hanya detik progres yang berubah (bukan pergantian lirik), kirim `partiallyUpdateAppWidget()`
     *   hanya untuk progress bar & timestamp di 4×2 (0 bitmap dikirim ulang, 0 flicker ViewFlipper!).
     * - Checkpoint posisi ke SharedPreferences setiap 5 detik agar progress tidak reset ke 0:00 pasca proses mati.
     */
    fun updateLiveTick(
        context: Context,
        positionMs: Long,
        durationMs: Long,
        currentLyric: String,
        nextLyric: String,
    ) {
        val appCtx = context.applicationContext
        if (!isScreenInteractive(appCtx) || !hasAnyWidget(appCtx)) return
        val lyricChanged = currentLyric != liveCurrentLyric || nextLyric != liveNextLyric
        val secChanged = (positionMs / 1000L) != (livePositionMs / 1000L) || durationMs != liveDurationMs
        if (!lyricChanged && !secChanged) return
        livePositionMs = positionMs.coerceAtLeast(0L)
        liveDurationMs = durationMs.coerceAtLeast(0L)
        liveCurrentLyric = currentLyric
        liveNextLyric = nextLyric

        val posSec = livePositionMs / 1000L
        if (lastPersistedProgressEpochSec < 0L || kotlin.math.abs(posSec - lastPersistedProgressEpochSec) >= 5L) {
            lastPersistedProgressEpochSec = posSec
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putLong(KEY_POSITION_MS, livePositionMs)
                .putLong(KEY_DURATION_MS, liveDurationMs)
                .apply()
        }

        if (lyricChanged) {
            refreshAll(appCtx, animateLyricFlip = true)
        } else {
            pushPartialProgressTick(appCtx)
        }
    }

    private fun pushPartialProgressTick(appCtx: Context) {
        val mgr = AppWidgetManager.getInstance(appCtx)
        val ids4x2 = mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetCard4x2Provider::class.java))
        if (ids4x2.isEmpty()) return
        val progress = if (liveDurationMs > 0L) {
            ((livePositionMs * 1000L) / liveDurationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        val partial = RemoteViews(appCtx.packageName, R.layout.widget_mupa_4x2).apply {
            setProgressBar(R.id.widget_progress, 1000, progress, false)
            setTextViewText(R.id.widget_elapsed, formatClock(livePositionMs))
            setTextViewText(R.id.widget_duration, formatClock(liveDurationMs))
        }
        runCatching {
            ids4x2.forEach { widgetId ->
                mgr.partiallyUpdateAppWidget(widgetId, partial)
            }
        }
    }

    fun refreshAll(context: Context, animateLyricFlip: Boolean = false) {
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx)
        val ids2x2 = mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetCompact2x2Provider::class.java))
        val ids4x1 = mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetBar4x1Provider::class.java))
        val ids4x2 = mgr.getAppWidgetIds(ComponentName(appCtx, MupaWidgetCard4x2Provider::class.java))
        if (ids2x2.isEmpty() && ids4x1.isEmpty() && ids4x2.isEmpty()) return

        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = prefs.getString(KEY_TITLE, null)?.takeIf { it.isNotBlank() } ?: "Mupa"
        val artist = prefs.getString(KEY_ARTIST, null)?.takeIf { it.isNotBlank() } ?: "Ketuk untuk memutar"
        val artworkUrl = prefs.getString(KEY_ARTWORK, null)?.takeIf { it.isNotBlank() }
        val isPlaying = prefs.getBoolean(KEY_PLAYING, false)
        val isFavorite = prefs.getBoolean(KEY_FAVORITE, false)
        val isRepeatActive = prefs.getBoolean(KEY_REPEAT, false)
        if (liveDurationMs <= 0L) {
            val savedDur = prefs.getLong(KEY_DURATION_MS, 0L).coerceAtLeast(0L)
            val savedPos = prefs.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L)
            if (savedDur > 0L) {
                liveDurationMs = savedDur
                livePositionMs = savedPos.coerceAtMost(savedDur)
            }
        }

        val cached = if (
            artworkUrl != null &&
            cachedArtworkKey == artworkUrl &&
            cachedRoundedCover?.isRecycled == false &&
            cachedCircleCover?.isRecycled == false &&
            cachedFrostedBackdrop?.isRecycled == false
        ) {
            LoadedArtwork(
                roundedCover = cachedRoundedCover!!,
                circleCover = cachedCircleCover!!,
                frostedBackdrop = cachedFrostedBackdrop!!,
                accentColor = cachedAccentColor,
            )
        } else {
            null
        }

        pushAllWidgets(
            appCtx = appCtx,
            mgr = mgr,
            ids2x2 = ids2x2,
            ids4x1 = ids4x1,
            ids4x2 = ids4x2,
            title = title,
            artist = artist,
            art = cached,
            isPlaying = isPlaying,
            isFavorite = isFavorite,
            isRepeatActive = isRepeatActive,
            animateLyricFlip = animateLyricFlip,
        )

        if (artworkUrl != null && cached == null) {
            ioScope.launch {
                val loaded = loadArtworkAndFrosted(appCtx, artworkUrl) ?: return@launch
                pushAllWidgets(
                    appCtx = appCtx,
                    mgr = mgr,
                    ids2x2 = ids2x2,
                    ids4x1 = ids4x1,
                    ids4x2 = ids4x2,
                    title = title,
                    artist = artist,
                    art = loaded,
                    isPlaying = isPlaying,
                    isFavorite = isFavorite,
                    isRepeatActive = isRepeatActive,
                    animateLyricFlip = false,
                )
            }
        }
    }

    private fun pushAllWidgets(
        appCtx: Context,
        mgr: AppWidgetManager,
        ids2x2: IntArray,
        ids4x1: IntArray,
        ids4x2: IntArray,
        title: String,
        artist: String,
        art: LoadedArtwork?,
        isPlaying: Boolean,
        isFavorite: Boolean,
        isRepeatActive: Boolean,
        animateLyricFlip: Boolean,
    ) {
        val accent = art?.accentColor ?: DEFAULT_ACCENT
        val hasSynced = liveCurrentLyric.isNotBlank()
        val primaryLine = if (hasSynced) liveCurrentLyric else title
        val secondaryLine = if (hasSynced) liveNextLyric else artist
        val headerLine = if (hasSynced) "$title — $artist" else "MUPA"

        runCatching {
            ids2x2.forEach { widgetId ->
                val minHeightDp = mgr.getAppWidgetOptions(widgetId)
                    .getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 160)
                val compact = minHeightDp in 1 until COMPACT_2X2_BELOW_DP
                val views = build2x2Views(
                    context = appCtx,
                    widgetId = widgetId,
                    header = headerLine,
                    primaryLine = primaryLine,
                    secondaryLine = if (compact) "" else secondaryLine,
                    art = art,
                    accentColor = accent,
                    isPlaying = isPlaying,
                    animateLyricFlip = animateLyricFlip,
                )
                mgr.updateAppWidget(widgetId, views)
            }

            if (ids4x1.isNotEmpty()) {
                val views = build4x1Views(
                    context = appCtx,
                    title = title,
                    artist = artist,
                    art = art,
                    isPlaying = isPlaying,
                )
                mgr.updateAppWidget(ids4x1, views)
            }

            ids4x2.forEach { widgetId ->
                val views = build4x2Views(
                    context = appCtx,
                    widgetId = widgetId,
                    header = headerLine,
                    primaryLine = primaryLine,
                    secondaryLine = secondaryLine,
                    art = art,
                    accentColor = accent,
                    isPlaying = isPlaying,
                    isFavorite = isFavorite,
                    isRepeatActive = isRepeatActive,
                    animateLyricFlip = animateLyricFlip,
                )
                mgr.updateAppWidget(widgetId, views)
            }
        }
    }

    private fun build2x2Views(
        context: Context,
        widgetId: Int,
        header: String,
        primaryLine: String,
        secondaryLine: String,
        art: LoadedArtwork?,
        accentColor: Int,
        isPlaying: Boolean,
        animateLyricFlip: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_mupa_2x2)
        bindBackdrop(views, art?.frostedBackdrop)
        val miniCover = art?.roundedCover
        if (miniCover != null && !miniCover.isRecycled) {
            views.setInt(R.id.widget_cover, "setBackgroundResource", 0)
            views.setImageViewBitmap(R.id.widget_cover, miniCover)
        } else {
            views.setInt(R.id.widget_cover, "setBackgroundResource", R.drawable.bg_widget_cover_placeholder)
            views.setImageViewResource(R.id.widget_cover, R.drawable.ic_notification)
        }
        views.setTextViewText(R.id.widget_brand, header)
        views.setTextColor(R.id.widget_brand, makePastelBrandTint(accentColor))
        bindFlipperLyric(views, widgetId, primaryLine, secondaryLine, animateLyricFlip)
        views.setImageViewResource(
            R.id.widget_btn_play,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        val openPending = openAppPendingIntent(context, 2102)
        views.setOnClickPendingIntent(android.R.id.background, openPending)
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openPending)
        views.setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PREV, 2203))
        views.setOnClickPendingIntent(R.id.widget_btn_play, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE, 2201))
        views.setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_NEXT, 2202))
        return views
    }

    private fun build4x1Views(
        context: Context,
        title: String,
        artist: String,
        art: LoadedArtwork?,
        isPlaying: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_mupa_4x1)
        bindBackdrop(views, art?.frostedBackdrop)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        val circle = art?.circleCover
        if (circle != null && !circle.isRecycled) {
            views.setInt(R.id.widget_cover, "setBackgroundResource", 0)
            views.setImageViewBitmap(R.id.widget_cover, circle)
        } else {
            views.setInt(R.id.widget_cover, "setBackgroundResource", R.drawable.bg_widget_cover_placeholder)
            views.setImageViewResource(R.id.widget_cover, R.drawable.ic_notification)
        }
        views.setImageViewResource(
            R.id.widget_btn_play,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )

        val openPending = openAppPendingIntent(context, 2101)
        views.setOnClickPendingIntent(android.R.id.background, openPending)
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openPending)
        views.setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PREV, 2203))
        views.setOnClickPendingIntent(R.id.widget_btn_play, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE, 2201))
        views.setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_NEXT, 2202))
        return views
    }

    private fun build4x2Views(
        context: Context,
        widgetId: Int,
        header: String,
        primaryLine: String,
        secondaryLine: String,
        art: LoadedArtwork?,
        accentColor: Int,
        isPlaying: Boolean,
        isFavorite: Boolean,
        isRepeatActive: Boolean,
        animateLyricFlip: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_mupa_4x2)
        bindBackdrop(views, art?.frostedBackdrop)
        views.setTextViewText(R.id.widget_brand, header)
        views.setTextColor(R.id.widget_brand, makePastelBrandTint(accentColor))
        bindFlipperLyric(views, widgetId, primaryLine, secondaryLine, animateLyricFlip)

        val progress = if (liveDurationMs > 0L) {
            ((livePositionMs * 1000L) / liveDurationMs).toInt().coerceIn(0, 1000)
        } else {
            0
        }
        views.setProgressBar(R.id.widget_progress, 1000, progress, false)
        views.setTextViewText(R.id.widget_elapsed, formatClock(livePositionMs))
        views.setTextViewText(R.id.widget_duration, formatClock(liveDurationMs))

        val cover = art?.roundedCover
        if (cover != null && !cover.isRecycled) {
            views.setInt(R.id.widget_cover, "setBackgroundResource", 0)
            views.setImageViewBitmap(R.id.widget_cover, cover)
        } else {
            views.setInt(R.id.widget_cover, "setBackgroundResource", R.drawable.bg_widget_cover_placeholder)
            views.setImageViewResource(R.id.widget_cover, R.drawable.ic_notification)
        }
        views.setImageViewResource(
            R.id.widget_btn_play,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        views.setImageViewResource(
            R.id.widget_btn_fav,
            if (isFavorite) R.drawable.ic_notif_favorite_filled else R.drawable.ic_notif_favorite_border,
        )
        views.setInt(R.id.widget_btn_fav, "setColorFilter", if (isFavorite) FAV_ACTIVE_COLOR else IDLE_ICON_COLOR)
        views.setInt(R.id.widget_btn_repeat, "setColorFilter", if (isRepeatActive) makePastelBrandTint(accentColor) else IDLE_ICON_COLOR)

        val openPending = openAppPendingIntent(context, 2104)
        views.setOnClickPendingIntent(android.R.id.background, openPending)
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openPending)
        views.setOnClickPendingIntent(R.id.widget_btn_fav, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_FAVORITE, 2204))
        views.setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PREV, 2203))
        views.setOnClickPendingIntent(R.id.widget_btn_play, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE, 2201))
        views.setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_NEXT, 2202))
        views.setOnClickPendingIntent(R.id.widget_btn_repeat, actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_REPEAT, 2205))
        return views
    }

    private fun bindBackdrop(views: RemoteViews, backdrop: Bitmap?) {
        if (backdrop != null && !backdrop.isRecycled) {
            views.setViewVisibility(R.id.widget_backdrop, View.VISIBLE)
            views.setImageViewBitmap(R.id.widget_backdrop, backdrop)
        } else {
            views.setViewVisibility(R.id.widget_backdrop, View.GONE)
        }
    }

    /**
     * Trik anti-flicker ViewFlipper: hanya memanggil setDisplayedChild saat lirik benar-benar berganti;
     * pada tick progres biasa, kedua slot A & B ditulis seragam tanpa flip sehingga animasi tidak terulang.
     */
    private fun bindFlipperLyric(
        views: RemoteViews,
        widgetId: Int,
        primary: String,
        secondary: String,
        allowFlip: Boolean,
    ) {
        val st = flipStates.getOrPut(widgetId) { FlipState() }
        val nextVisibility = if (secondary.isBlank()) View.GONE else View.VISIBLE
        if (allowFlip && st.lastPrimary.isNotEmpty() && st.lastPrimary != primary) {
            val nextChild = if (st.child == 0) 1 else 0
            st.child = nextChild
            st.lastPrimary = primary
            if (nextChild == 0) {
                views.setTextViewText(R.id.widget_lyric_a, primary)
                views.setTextViewText(R.id.widget_next_a, secondary)
                views.setViewVisibility(R.id.widget_next_a, nextVisibility)
            } else {
                views.setTextViewText(R.id.widget_lyric_b, primary)
                views.setTextViewText(R.id.widget_next_b, secondary)
                views.setViewVisibility(R.id.widget_next_b, nextVisibility)
            }
            views.setDisplayedChild(R.id.widget_lyric_flipper, nextChild)
        } else {
            st.lastPrimary = primary
            views.setTextViewText(R.id.widget_lyric_a, primary)
            views.setTextViewText(R.id.widget_next_a, secondary)
            views.setViewVisibility(R.id.widget_next_a, nextVisibility)
            views.setTextViewText(R.id.widget_lyric_b, primary)
            views.setTextViewText(R.id.widget_next_b, secondary)
            views.setViewVisibility(R.id.widget_next_b, nextVisibility)
        }
    }

    private fun openAppPendingIntent(context: Context, reqCode: Int): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
        }
        return PendingIntent.getActivity(
            context,
            reqCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MupaWidgetActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun formatClock(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return "%d:%02d".format(m, s)
    }

    private suspend fun loadArtworkAndFrosted(context: Context, artworkUrl: String?): LoadedArtwork? {
        if (artworkUrl.isNullOrBlank()) return null
        if (
            cachedArtworkKey == artworkUrl &&
            cachedRoundedCover?.isRecycled == false &&
            cachedCircleCover?.isRecycled == false &&
            cachedFrostedBackdrop?.isRecycled == false
        ) {
            return LoadedArtwork(
                roundedCover = cachedRoundedCover!!,
                circleCover = cachedCircleCover!!,
                frostedBackdrop = cachedFrostedBackdrop!!,
                accentColor = cachedAccentColor,
            )
        }

        // Prioritas #1: Coil SingletonImageLoader (hit RAM cache 0ms + 384MB Disk cache offline + semua format WebP/AVIF/content/file/http!)
        val fromCoil = runCatching {
            val loader = SingletonImageLoader.get(context)
            val request = ImageRequest.Builder(context)
                .data(artworkUrl)
                .size(320, 320)
                .allowHardware(false)
                .build()
            val result = loader.execute(request)
            (result as? SuccessResult)?.image?.toBitmap()
        }.getOrNull()

        val raw = fromCoil ?: runCatching {
            when {
                artworkUrl.startsWith("content://") -> {
                    val uri = Uri.parse(artworkUrl)
                    val fromStream = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                    fromStream ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        runCatching {
                            context.contentResolver.loadThumbnail(uri, android.util.Size(256, 256), null)
                        }.getOrNull()
                    } else {
                        null
                    }
                }
                artworkUrl.startsWith("file://") -> {
                    val path = Uri.parse(artworkUrl).path
                    if (path.isNullOrBlank()) null else BitmapFactory.decodeFile(path)
                }
                artworkUrl.startsWith("/") -> {
                    val f = File(artworkUrl)
                    if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath)
                }
                artworkUrl.startsWith("http") -> {
                    val client = sharedHttpClient
                    val fromOkHttp = if (client != null) {
                        runCatching {
                            val req = Request.Builder()
                                .url(artworkUrl)
                                .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                                .get()
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) null
                                else resp.body?.byteStream()?.use { BitmapFactory.decodeStream(it) }
                            }
                        }.getOrNull()
                    } else {
                        null
                    }
                    fromOkHttp ?: runCatching {
                        val conn = (URL(artworkUrl).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 4_000
                            readTimeout = 5_000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36")
                        }
                        try {
                            conn.inputStream.use { BitmapFactory.decodeStream(it) }
                        } finally {
                            conn.disconnect()
                        }
                    }.getOrNull()
                }
                else -> null
            }
        }.getOrNull() ?: return null

        val accent = runCatching { extractVibrantAccent(raw) }.getOrDefault(DEFAULT_ACCENT)
        val side = minOf(raw.width, raw.height).coerceAtLeast(1)
        val x = (raw.width - side) / 2
        val y = (raw.height - side) / 2
        val square = runCatching { Bitmap.createBitmap(raw, x, y, side, side) }.getOrNull()
        // Jangan pernah recycle bitmap milik Coil RAM cache!
        // Catatan penting Android: Bitmap.createBitmap(raw, 0, 0, w, h) pada bitmap immutable persegi
        // mengembalikan referensi `raw` ITU SENDIRI (square === raw), sehingga `square.recycle()`
        // sebelumnya mematikan bitmap aktif Coil yang sedang digambar Compose -> FATAL CRASH!
        if (fromCoil == null && square !== raw) {
            runCatching { raw.recycle() }
        }
        if (square == null) return null

        val rounded = runCatching { buildMaskedCover(square, size = 256, cornerFraction = 0.16f) }.getOrNull()
        val circle = runCatching { buildMaskedCover(square, size = 192, cornerFraction = 0.50f) }.getOrNull()
        val frosted = runCatching { buildFrostedBackdrop(square) }.getOrNull()
        if (square !== raw || fromCoil == null) {
            runCatching { square.recycle() }
        }
        if (rounded == null || circle == null || frosted == null) return null

        cachedArtworkKey = artworkUrl
        cachedRoundedCover = rounded
        cachedCircleCover = circle
        cachedFrostedBackdrop = frosted
        cachedAccentColor = accent
        return LoadedArtwork(rounded, circle, frosted, accent)
    }

    private fun buildMaskedCover(square: Bitmap, size: Int, cornerFraction: Float): Bitmap {
        val scaled = Bitmap.createScaledBitmap(square, size, size, true)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = size * cornerFraction
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        if (scaled !== square) scaled.recycle()
        return out
    }

    /**
     * Backdrop frosted 120×120 (2-pass separable box blur, radius=3) — super cepat (<3ms),
     * ringan di Binder IPC, dan mulus saat di-upscale GPU oleh ImageView centerCrop.
     */
    private fun buildFrostedBackdrop(square: Bitmap): Bitmap {
        val dim = 96
        val small = Bitmap.createScaledBitmap(square, dim, dim, true)
        val src = IntArray(dim * dim)
        val tmp = IntArray(dim * dim)
        small.getPixels(src, 0, dim, 0, 0, dim, dim)
        if (small !== square) small.recycle()

        val radius = 6
        repeat(3) {
            boxBlurHorizontal(src, tmp, dim, dim, radius)
            boxBlurVertical(tmp, src, dim, dim, radius)
        }

        val out = Bitmap.createBitmap(dim, dim, Bitmap.Config.ARGB_8888)
        out.setPixels(src, 0, dim, 0, 0, dim, dim)
        return out
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = src[row + k.coerceIn(0, w - 1)]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outPx = src[row + (x - r).coerceIn(0, w - 1)]
                val inPx = src[row + (x + r + 1).coerceIn(0, w - 1)]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var rSum = 0
            var gSum = 0
            var bSum = 0
            for (k in -r..r) {
                val px = src[k.coerceIn(0, h - 1) * w + x]
                rSum += (px shr 16) and 0xFF
                gSum += (px shr 8) and 0xFF
                bSum += px and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                val outPx = src[(y - r).coerceIn(0, h - 1) * w + x]
                val inPx = src[(y + r + 1).coerceIn(0, h - 1) * w + x]
                rSum += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
                gSum += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    private fun makePastelBrandTint(accentColor: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(accentColor, hsv)
        hsv[1] = (hsv[1] * 0.42f).coerceIn(0.16f, 0.45f)
        hsv[2] = 0.96f
        return Color.HSVToColor(0xE6, hsv)
    }

    private fun extractVibrantAccent(bitmap: Bitmap): Int {
        val sample = Bitmap.createScaledBitmap(bitmap, 16, 16, true)
        val hsv = FloatArray(3)
        var bestScore = -1f
        var bestHue = 12f
        var bestSat = 0.65f
        var bestVal = 0.85f
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val pixel = sample.getPixel(x, y)
                if (Color.alpha(pixel) < 200) continue
                Color.colorToHSV(pixel, hsv)
                val s = hsv[1]
                val v = hsv[2]
                if (v < 0.16f || s < 0.14f) continue
                val score = s * (1f - kotlin.math.abs(v - 0.65f))
                if (score > bestScore) {
                    bestScore = score
                    bestHue = hsv[0]
                    bestSat = s
                    bestVal = v
                }
            }
        }
        if (sample !== bitmap) sample.recycle()
        if (bestScore < 0.12f) return DEFAULT_ACCENT
        return Color.HSVToColor(
            0xFF,
            floatArrayOf(bestHue, bestSat.coerceIn(0.42f, 0.78f), bestVal.coerceIn(0.58f, 0.88f)),
        )
    }
}
