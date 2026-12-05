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
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.widget.RemoteViews
import com.xeno.mupa.MainActivity
import com.xeno.mupa.R
import com.xeno.mupa.playback.MupaMediaSessionBridge
import com.xeno.mupa.playback.MupaPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class MupaWidgetCompact2x2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MupaWidgetUpdater.refreshAll(context)
    }
}

class MupaWidgetBar4x1Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        MupaWidgetUpdater.refreshAll(context)
    }
}

class MupaWidgetCard4x2Provider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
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
            MupaPlaybackService.ACTION_WIDGET_FAVORITE -> {
                MupaMediaSessionBridge.dispatchToggleFavorite()
                true
            }
            else -> false
        }
        if (!handledDirect) {
            val svcIntent = Intent(context, MupaPlaybackService::class.java).setAction(action)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(svcIntent)
                } else {
                    context.startService(svcIntent)
                }
            }.onFailure {
                val launch = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                }
                runCatching { context.startActivity(launch) }
            }
        }
    }
}

/**
 * Pengelola pembaruan reaktif untuk ketiga widget layar utama Mupa (2×2, 4×1, 4×2).
 * - Zero background polling (0% baterai saat idle).
 * - Ekstraksi warna aksen dinamis dari sampul album untuk nuansa kaca ambient.
 * - Menyimpan snapshot terakhir di SharedPreferences agar widget langsung tampil setelah reboot.
 */
object MupaWidgetUpdater {
    private const val PREFS_NAME = "mupa_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ARTWORK = "artwork"
    private const val KEY_PLAYING = "playing"
    private const val KEY_FAVORITE = "favorite"
    private const val DEFAULT_ACCENT = 0xFFFF5A3C.toInt()
    private const val FAV_ACTIVE_COLOR = 0xFFFF5A3C.toInt()
    private const val FAV_IDLE_COLOR = 0xCCF6F4EF.toInt()

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedArtworkKey: String? = null

    @Volatile
    private var cachedArtworkBitmap: Bitmap? = null

    @Volatile
    private var cachedAccentColor: Int = DEFAULT_ACCENT

    @Volatile
    private var cachedSecondaryColor: Int = 0xFF2B2038.toInt()

    @Volatile
    private var cachedBackdropKey: String? = null

    @Volatile
    private var cachedBackdropBitmap: Bitmap? = null

    enum class WidgetSize(val label: String) {
        CARD_4X2("4×2 Kartu"),
        BAR_4X1("4×1 Bar"),
        COMPACT_2X2("2×2 Kompak"),
    }

    /**
     * Meminta launcher menambahkan widget Mupa ke layar utama secara langsung (Android 8+).
     * Mengembalikan false jika launcher tidak mendukung pin otomatis.
     */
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

    private data class LoadedArtwork(
        val bitmap: Bitmap,
        val accentColor: Int,
        val secondaryColor: Int,
    )

    fun updatePlaybackState(
        context: Context,
        title: String?,
        artist: String?,
        artworkUrl: String?,
        isPlaying: Boolean,
        isFavorite: Boolean,
    ) {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TITLE, title.orEmpty())
            .putString(KEY_ARTIST, artist.orEmpty())
            .putString(KEY_ARTWORK, artworkUrl.orEmpty())
            .putBoolean(KEY_PLAYING, isPlaying)
            .putBoolean(KEY_FAVORITE, isFavorite)
            .apply()
        refreshAll(appCtx)
    }

    fun refreshAll(context: Context) {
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

        val cachedBmp = if (artworkUrl != null && cachedArtworkKey == artworkUrl && cachedArtworkBitmap?.isRecycled == false) {
            cachedArtworkBitmap
        } else {
            null
        }
        val accent = if (cachedBmp != null) cachedAccentColor else DEFAULT_ACCENT
        val secondary = if (cachedBmp != null) cachedSecondaryColor else 0xFF231D2E.toInt()

        // Push sinkron instan agar launcher langsung menerima layout & PendingIntent tanpa menunggu jaringan
        pushAllWidgets(appCtx, mgr, ids2x2, ids4x1, ids4x2, title, artist, cachedBmp, accent, secondary, isPlaying, isFavorite)

        if (artworkUrl != null && cachedBmp == null) {
            ioScope.launch {
                val loaded = loadArtworkAndAccent(artworkUrl) ?: return@launch
                pushAllWidgets(
                    appCtx, mgr, ids2x2, ids4x1, ids4x2, title, artist,
                    loaded.bitmap, loaded.accentColor, loaded.secondaryColor, isPlaying, isFavorite,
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
        bmp: Bitmap?,
        accentColor: Int,
        secondaryColor: Int,
        isPlaying: Boolean,
        isFavorite: Boolean,
    ) {
        val backdrop = getOrCreateAmbientBackdrop(accentColor, secondaryColor)
        runCatching {
            if (ids2x2.isNotEmpty()) {
                val views = buildViews(appCtx, R.layout.widget_mupa_2x2, title, artist, bmp, backdrop, accentColor, isPlaying, isFavorite, hasPrev = false, hasFav = false, hasBrand = true)
                mgr.updateAppWidget(ids2x2, views)
            }
            if (ids4x1.isNotEmpty()) {
                val views = buildViews(appCtx, R.layout.widget_mupa_4x1, title, artist, bmp, backdrop, accentColor, isPlaying, isFavorite, hasPrev = true, hasFav = false, hasBrand = false)
                mgr.updateAppWidget(ids4x1, views)
            }
            if (ids4x2.isNotEmpty()) {
                val views = buildViews(appCtx, R.layout.widget_mupa_4x2, title, artist, bmp, backdrop, accentColor, isPlaying, isFavorite, hasPrev = true, hasFav = true, hasBrand = true)
                mgr.updateAppWidget(ids4x2, views)
            }
        }
    }

    private fun buildViews(
        context: Context,
        layoutRes: Int,
        title: String,
        artist: String,
        coverBitmap: Bitmap?,
        backdropBitmap: Bitmap?,
        accentColor: Int,
        isPlaying: Boolean,
        isFavorite: Boolean,
        hasPrev: Boolean,
        hasFav: Boolean,
        hasBrand: Boolean,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutRes)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        if (backdropBitmap != null && !backdropBitmap.isRecycled) {
            views.setInt(R.id.widget_tint_overlay, "setColorFilter", 0)
            views.setImageViewBitmap(R.id.widget_tint_overlay, backdropBitmap)
        } else {
            views.setInt(R.id.widget_tint_overlay, "setColorFilter", accentColor)
        }
        if (hasBrand) {
            views.setTextColor(R.id.widget_brand, makePastelBrandTint(accentColor))
        }

        if (coverBitmap != null && !coverBitmap.isRecycled) {
            views.setInt(R.id.widget_cover, "setBackgroundResource", 0)
            views.setImageViewBitmap(R.id.widget_cover, coverBitmap)
        } else {
            views.setInt(R.id.widget_cover, "setBackgroundResource", R.drawable.bg_widget_cover_placeholder)
            views.setImageViewResource(R.id.widget_cover, R.drawable.ic_notification)
        }
        views.setImageViewResource(
            R.id.widget_btn_play,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MupaPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val openPending = PendingIntent.getActivity(
            context,
            2100 + layoutRes % 100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, openPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openPending)

        views.setOnClickPendingIntent(
            R.id.widget_btn_play,
            actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PLAY_PAUSE, 2201),
        )
        views.setOnClickPendingIntent(
            R.id.widget_btn_next,
            actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_NEXT, 2202),
        )
        if (hasPrev) {
            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_PREV, 2203),
            )
        }
        if (hasFav) {
            views.setImageViewResource(
                R.id.widget_btn_fav,
                if (isFavorite) R.drawable.ic_notif_favorite_filled else R.drawable.ic_notif_favorite_border,
            )
            views.setInt(
                R.id.widget_btn_fav,
                "setColorFilter",
                if (isFavorite) FAV_ACTIVE_COLOR else FAV_IDLE_COLOR,
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_fav,
                actionPendingIntent(context, MupaPlaybackService.ACTION_WIDGET_FAVORITE, 2204),
            )
        }
        return views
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

    private fun loadArtworkAndAccent(artworkUrl: String?): LoadedArtwork? {
        if (artworkUrl.isNullOrBlank()) return null
        val existing = cachedArtworkBitmap
        if (cachedArtworkKey == artworkUrl && existing != null && !existing.isRecycled) {
            return LoadedArtwork(existing, cachedAccentColor, cachedSecondaryColor)
        }
        val raw = runCatching {
            if (artworkUrl.startsWith("/")) {
                val f = File(artworkUrl)
                if (!f.exists()) return@runCatching null
                BitmapFactory.decodeFile(f.absolutePath)
            } else if (artworkUrl.startsWith("http")) {
                val conn = (URL(artworkUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4_000
                    readTimeout = 5_000
                    instanceFollowRedirects = true
                }
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else {
                null
            }
        }.getOrNull() ?: return null

        val accent = runCatching { extractVibrantAccent(raw) }.getOrDefault(DEFAULT_ACCENT)
        val secondary = deriveSecondaryTone(accent)
        val out = runCatching {
            val target = 320
            val side = minOf(raw.width, raw.height).coerceAtLeast(1)
            val x = (raw.width - side) / 2
            val y = (raw.height - side) / 2
            val square = Bitmap.createBitmap(raw, x, y, side, side)
            val scaled = Bitmap.createScaledBitmap(square, target, target, true)
            val rounded = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(rounded)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f, 0f, target.toFloat(), target.toFloat()), 48f, 48f, paint)
            if (scaled !== square) scaled.recycle()
            if (square !== raw) square.recycle()
            rounded
        }.getOrNull()
        runCatching { raw.recycle() }
        if (out == null) return null

        cachedArtworkKey = artworkUrl
        cachedArtworkBitmap = out
        cachedAccentColor = accent
        cachedSecondaryColor = secondary
        return LoadedArtwork(out, accent, secondary)
    }

    /**
     * v2.4 Dynamic Widget Backdrop: membangun gradien kaca ambient dua-orb (360x180 ringan, <250KB)
     * agar widget 2x2, 4x1, dan 4x2 memancarkan warna album art secara harmonis.
     */
    private fun getOrCreateAmbientBackdrop(accentColor: Int, secondaryColor: Int): Bitmap? {
        val key = "$accentColor|$secondaryColor"
        val cached = cachedBackdropBitmap
        if (cachedBackdropKey == key && cached != null && !cached.isRecycled) return cached
        return runCatching {
            val w = 360
            val h = 180
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
            val radius = 34f

            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        withAlpha(accentColor, 92),
                        withAlpha(secondaryColor, 68),
                        Color.argb(18, 12, 12, 16),
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rect, radius, radius, basePaint)

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.16f, h * 0.25f, w * 0.56f,
                    intArrayOf(withAlpha(accentColor, 118), Color.TRANSPARENT),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(rect, radius, radius, glowPaint)

            val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                shader = LinearGradient(
                    0f, 0f, w.toFloat(), h.toFloat(),
                    intArrayOf(
                        Color.argb(96, 255, 255, 255),
                        Color.argb(26, 255, 255, 255),
                        Color.argb(12, 255, 255, 255),
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(RectF(1f, 1f, w - 1f, h - 1f), radius, radius, sheenPaint)

            cachedBackdropKey = key
            cachedBackdropBitmap = bmp
            bmp
        }.getOrNull()
    }

    private fun deriveSecondaryTone(accentColor: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(accentColor, hsv)
        hsv[0] = (hsv[0] + 34f) % 360f
        hsv[1] = (hsv[1] * 0.72f).coerceIn(0.25f, 0.70f)
        hsv[2] = (hsv[2] * 0.45f).coerceIn(0.18f, 0.45f)
        return Color.HSVToColor(0xFF, hsv)
    }

    private fun makePastelBrandTint(accentColor: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(accentColor, hsv)
        hsv[1] = (hsv[1] * 0.45f).coerceIn(0.18f, 0.48f)
        hsv[2] = 0.96f
        return Color.HSVToColor(0xDD, hsv)
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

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
                // Prioritaskan warna jenuh yang hidup namun bukan putih silau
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
        val tuned = floatArrayOf(
            bestHue,
            bestSat.coerceIn(0.42f, 0.78f),
            bestVal.coerceIn(0.58f, 0.88f),
        )
        return Color.HSVToColor(0xFF, tuned)
    }
}
