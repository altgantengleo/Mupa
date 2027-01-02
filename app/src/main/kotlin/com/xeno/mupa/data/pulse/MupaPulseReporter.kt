package com.xeno.mupa.data.pulse

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.xeno.mupa.core.model.quietly
import com.xeno.mupa.streaming.api.awaitResponse
import com.xeno.mupa.streaming.api.runSuspendCatching
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xeno.mupa.BuildConfig
import com.xeno.mupa.MainActivity
import com.xeno.mupa.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

data class MupaPulseBanner(
    val id: String,
    val title: String,
    val body: String,
    val isDirect: Boolean = false,
)

/**
 * Mupa Pulse Reporter v3 (Secure & 100× KV-Quota Optimized):
 * - URL endpoint disuntikkan melalui `BuildConfig.MUPA_PULSE_BASE_URL` (dari `local.properties` /
 *   secret CI, tidak pernah hardcoded di source code publik).
 * - Memisahkan **KV Write** (`POST /ping`, maksimal 1× tiap 3 menit atau saat lagu/profil berubah)
 *   dan **KV Read** (`GET /inbox`, tiap 15 detik selama foreground) — 100× lebih hemat kuota gratis
 *   Cloudflare KV & lebih hemat baterai dengan 0 background wakeup!
 * - v8.3.1 Privasi: MATI secara bawaan. Tidak ada satu pun request (ping maupun inbox) sebelum pengguna
 *   mengaktifkannya di Pengaturan -> Tentang; saat dimatikan, ID anonim di perangkat ikut dihapus.
 */
object MupaPulseReporter {
    private const val PREFS_NAME = "mupa_pulse_prefs"
    private const val KEY_ANON_ID = "anon_install_id"
    private const val KEY_SHARING_ENABLED = "activity_sharing_enabled"
    private const val KEY_LAST_BROADCAST_ID = "last_seen_broadcast_id"
    private const val KEY_LAST_DIRECT_ID = "last_seen_direct_id"
    private const val CHANNEL_ID = "mupa_broadcast_channel"
    private const val NOTIFICATION_ID_BROADCAST = 9260
    private const val NOTIFICATION_ID_DIRECT = 9261

    private const val PING_WRITE_INTERVAL_MS = 3L * 60L * 1000L
    private const val INBOX_READ_INTERVAL_MS = 14_000L

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val _activeBanner = MutableStateFlow<MupaPulseBanner?>(null)
    val activeBanner: StateFlow<MupaPulseBanner?> = _activeBanner.asStateFlow()

    private val _sharingEnabled = MutableStateFlow(false)
    val sharingEnabled: StateFlow<Boolean> = _sharingEnabled.asStateFlow()

    /** `false` bila build ini tidak membawa endpoint Pulse sama sekali (mis. build komunitas / CI). */
    val isAvailable: Boolean get() = baseUrl().isNotBlank()

    @Volatile
    private var lastPingWriteElapsedMs: Long = 0L

    @Volatile
    private var lastInboxReadElapsedMs: Long = 0L

    @Volatile
    private var lastSentFingerprint: String? = null

    @Volatile
    private var lastUploadedAvatarKey: String? = null

    @Volatile
    private var sharedClient: OkHttpClient? = null

    private val fallbackClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val client: OkHttpClient
        get() = sharedClient ?: fallbackClient

    /** Pakai bersama OkHttpClient utama aplikasi agar 0 thread Okio Watchdog/Dispatcher ganda. */
    fun attachHttpClient(okHttpClient: OkHttpClient) {
        sharedClient = okHttpClient
    }

    private fun baseUrl(): String = BuildConfig.MUPA_PULSE_BASE_URL.trim().trimEnd('/')

    fun dismissBanner() {
        _activeBanner.value = null
    }

    fun isSharingEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SHARING_ENABLED, false)
            .also { _sharingEnabled.value = it }

    fun setSharingEnabled(context: Context, enabled: Boolean) {
        val editor = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SHARING_ENABLED, enabled)
        if (!enabled) editor.remove(KEY_ANON_ID)
        editor.apply()
        _sharingEnabled.value = enabled
        lastPingWriteElapsedMs = 0L
        lastInboxReadElapsedMs = 0L
        lastSentFingerprint = null
        lastUploadedAvatarKey = null
        if (!enabled) dismissBanner()
    }

    private fun getOrCreateAnonId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_ANON_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString(KEY_ANON_ID, generated).apply()
        return generated
    }

    private fun encodeTinyAvatarThumbnail(avatarPath: String?): String? {
        if (avatarPath.isNullOrBlank()) return null
        val file = File(avatarPath)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
            val sample = (maxDim / 72).coerceAtLeast(1)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
            val scaled = Bitmap.createScaledBitmap(decoded, 72, 72, true)
            if (scaled != decoded) decoded.recycle()
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 66, out)
            scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    /**
     * Dipanggil saat app dibuka atau tiap 15 detik di foreground:
     * - Menjalankan `POST /ping` (KV Write) hanya jika sudah ≥ 3 menit ATAU lagu/profil berubah.
     * - Di antara jeda 3 menit, menjalankan `GET /inbox` (KV Read) super ringan untuk DM/Broadcast.
     */
    suspend fun syncForeground(
        context: Context,
        profileName: String = "Mupa",
        avatarPath: String? = null,
        nowPlayingLabel: String? = null,
    ) {
        val base = baseUrl()
        if (base.isBlank()) return

        val appContext = context.applicationContext
        if (!isSharingEnabled(appContext)) return
        val cleanName = profileName.trim().ifBlank { "Mupa" }.take(32)
        val cleanSong = nowPlayingLabel?.trim()?.take(64).orEmpty()
        val fingerprint = "$cleanName|$cleanSong|${avatarPath.orEmpty()}"

        val now = SystemClock.elapsedRealtime()
        val needsWrite = lastPingWriteElapsedMs == 0L ||
            (now - lastPingWriteElapsedMs) >= PING_WRITE_INTERVAL_MS ||
            (fingerprint != lastSentFingerprint && (now - lastPingWriteElapsedMs) >= 12_000L)

        if (needsWrite) {
            sendPresenceWrite(appContext, base, cleanName, avatarPath, cleanSong, fingerprint)
        } else if (lastInboxReadElapsedMs == 0L || (now - lastInboxReadElapsedMs) >= INBOX_READ_INTERVAL_MS) {
            pollInboxRead(appContext, base)
        }
    }

    private suspend fun sendPresenceWrite(
        appContext: Context,
        base: String,
        cleanName: String,
        avatarPath: String?,
        cleanSong: String,
        fingerprint: String,
    ) {
        val role = if (MupaAdminBridge.isAdminInstalled(appContext)) "admin" else "user"
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                val avatarKey = avatarPath?.let { p ->
                    val f = File(p)
                    if (f.exists()) "$p:${f.lastModified()}" else null
                }
                val shouldUploadAvatar = avatarKey != null && avatarKey != lastUploadedAvatarKey
                val avatarB64 = if (shouldUploadAvatar) encodeTinyAvatarThumbnail(avatarPath) else null

                val payload = JSONObject()
                    .put("id", getOrCreateAnonId(appContext))
                    .put("v", BuildConfig.VERSION_NAME)
                    .put("n", cleanName)
                    .put("role", role)
                    .put("song", cleanSong)
                    .apply {
                        if (!avatarB64.isNullOrBlank()) put("avatar", avatarB64)
                    }
                    .toString()

                val req = Request.Builder()
                    .url("$base/ping")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .header("User-Agent", "Mupa-Android/${BuildConfig.VERSION_NAME}")
                    .header("Cache-Control", "no-cache")
                    .build()

                client.newCall(req).awaitResponse().use { res ->
                    if (res.isSuccessful) {
                        val ts = SystemClock.elapsedRealtime()
                        lastPingWriteElapsedMs = ts
                        lastInboxReadElapsedMs = ts
                        lastSentFingerprint = fingerprint
                        if (shouldUploadAvatar && !avatarB64.isNullOrBlank()) {
                            lastUploadedAvatarKey = avatarKey
                        }
                        val bodyText = res.body?.string().orEmpty()
                        if (bodyText.isNotBlank()) handleMessagesPayload(appContext, bodyText)
                    }
                }
            }
        }
    }

    private suspend fun pollInboxRead(appContext: Context, base: String) {
        withContext(Dispatchers.IO) {
            runSuspendCatching {
                val id = URLEncoder.encode(getOrCreateAnonId(appContext), "UTF-8")
                val req = Request.Builder()
                    .url("$base/inbox?id=$id")
                    .get()
                    .header("User-Agent", "Mupa-Android/${BuildConfig.VERSION_NAME}")
                    .header("Cache-Control", "no-cache")
                    .build()
                client.newCall(req).awaitResponse().use { res ->
                    if (res.isSuccessful) {
                        lastInboxReadElapsedMs = SystemClock.elapsedRealtime()
                        val bodyText = res.body?.string().orEmpty()
                        if (bodyText.isNotBlank()) handleMessagesPayload(appContext, bodyText)
                    }
                }
            }
        }
    }

    private fun handleMessagesPayload(context: Context, responseJson: String) {
        if (!isSharingEnabled(context)) return
        val root = runCatching { JSONObject(responseJson) }.getOrNull() ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        val direct = root.optJSONObject("direct")
        if (direct != null) {
            val id = direct.optString("id").trim()
            val title = direct.optString("title").trim()
            val body = direct.optString("body").trim()
            if (id.isNotBlank() && title.isNotBlank() && body.isNotBlank() &&
                prefs.getString(KEY_LAST_DIRECT_ID, null) != id
            ) {
                prefs.edit().putString(KEY_LAST_DIRECT_ID, id).apply()
                _activeBanner.value = MupaPulseBanner(id = id, title = title, body = body, isDirect = true)
                showSystemNotification(context, NOTIFICATION_ID_DIRECT, title, body)
                return
            }
        }

        val bc = root.optJSONObject("broadcast")
        if (bc != null) {
            val id = bc.optString("id").trim()
            val title = bc.optString("title").trim()
            val body = bc.optString("body").trim()
            if (id.isNotBlank() && title.isNotBlank() && body.isNotBlank() &&
                prefs.getString(KEY_LAST_BROADCAST_ID, null) != id
            ) {
                prefs.edit().putString(KEY_LAST_BROADCAST_ID, id).apply()
                _activeBanner.value = MupaPulseBanner(id = id, title = title, body = body, isDirect = false)
                showSystemNotification(context, NOTIFICATION_ID_BROADCAST, title, body)
            }
        }
    }

    private fun showSystemNotification(context: Context, notifId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pesan Mupa",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Pemberitahuan & pesan singkat dari Mupa"
            }
            manager.createNotificationChannel(channel)
        }
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        quietly { NotificationManagerCompat.from(context).notify(notifId, notif) }
    }
}
