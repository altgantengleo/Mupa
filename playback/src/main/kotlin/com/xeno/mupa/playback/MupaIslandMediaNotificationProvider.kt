package com.xeno.mupa.playback

import android.app.Notification
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList

/**
 * Pembungkus penyedia notifikasi Media3 agar notifikasi MediaStyle tetap diklasifikasi
 * CATEGORY_TRANSPORT + VISIBILITY_PUBLIC + ONGOING saat buffering/menghubungkan ulang,
 * menjaga Xiaomi HyperIsland, Samsung Now Bar, OnePlus Fluid Cloud & Live Updates tetap hidup.
 */
@OptIn(UnstableApi::class)
internal class MupaIslandMediaNotificationProvider(
    private val delegate: MediaNotification.Provider,
    private val shouldKeepIslandAlive: () -> Boolean,
    private val isForegroundHeld: () -> Boolean,
    private val show: (MediaNotification) -> Unit,
) : MediaNotification.Provider {
    private var latest: MediaNotification? = null

    /** Android menolak foreground: lagu dan sampul di notifikasi tetap diperbarui, hanya tanpa foreground. */
    fun showLatestWithoutForeground() {
        latest?.let(show)
    }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val base = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            // Sampul yang selesai dimuat saat player IDLE juga membuat Media3 melepas foreground.
            { notification ->
                if (!isForegroundHeld()) {
                    latest = notification
                    try {
                        onNotificationChangedCallback.onNotificationChanged(notification)
                    } catch (_: IllegalStateException) {
                        // ForegroundServiceStartNotAllowedException. Media3 tidak menangkapnya di jalur sampul ini,
                        // sehingga seluruh aplikasi ikut tertutup.
                        showLatestWithoutForeground()
                    }
                }
            },
        )
        val p = mediaSession.player
        val keepAlive = shouldKeepIslandAlive() ||
            p.isPlaying ||
            isForegroundHeld() ||
            // Media3 1.6+ tetap menampilkan notifikasi saat IDLE: sesudah gagal, pengguna harus bisa menggesernya.
            (p.playWhenReady && p.playbackState != Player.STATE_IDLE) ||
            p.playbackState == Player.STATE_BUFFERING
        base.notification.apply {
            visibility = Notification.VISIBILITY_PUBLIC
            category = Notification.CATEGORY_TRANSPORT
            if (keepAlive) {
                flags = flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
            }
        }
        latest = base
        return base
    }

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo = delegate.notificationChannelInfo

    override fun handleCustomCommand(
        session: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(session, action, extras)
}
