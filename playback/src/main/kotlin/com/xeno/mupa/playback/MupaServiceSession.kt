package com.xeno.mupa.playback
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.session.CommandButton
import com.xeno.mupa.playback.MupaPlaybackService.Companion.COMMAND_TOGGLE_FAVORITE
import com.xeno.mupa.playback.MupaPlaybackService.Companion.COMMAND_TOGGLE_SHUFFLE
import com.xeno.mupa.playback.MupaPlaybackService.Companion.EXTRA_OPEN_NOW_PLAYING
import com.xeno.mupa.playback.MupaPlaybackService.Companion.NOTIFICATION_CHANNEL_ID
import com.xeno.mupa.playback.MupaPlaybackService.Companion.SESSION_ACTIVITY_REQUEST_CODE
import kotlinx.coroutines.launch

/* Tombol dan notifikasi sesi media: favorit, acak, dan membuka layar pemutar. */

internal fun MupaPlaybackService.ensureMediaNotificationChannel() {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    val channel = NotificationChannel(
        NOTIFICATION_CHANNEL_ID,
        "Pemutar Musik Mupa",
        NotificationManager.IMPORTANCE_LOW,
    ).apply {
        description = "Kontrol pemutaran, layar kunci, HyperIsland & notifikasi pulau dinamis"
        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
    }
    nm.createNotificationChannel(channel)
}

/** Tanpa layar aplikasi (misalnya di mobil), layanan sendiri yang menyimpan favorit. */
internal fun MupaPlaybackService.toggleFavoriteFromSession() {
    val item = (mediaLibrarySession?.player ?: player)?.currentMediaItem
    if (MupaMediaSessionBridge.onToggleFavoriteCommand != null || item == null) {
        MupaMediaSessionBridge.dispatchToggleFavorite()
        refreshSessionCustomLayout()
        return
    }
    serviceScope.launch {
        val isFavorite = mediaCatalog.get().toggleFavorite(item.toTrack())
        publishFavoriteIfCurrent(item.mediaId, isFavorite)
    }
}

internal fun MupaPlaybackService.refreshFavoriteWithoutScreen(item: MediaItem?) {
    if (item == null || MupaMediaSessionBridge.onToggleFavoriteCommand != null) return
    serviceScope.launch { publishFavoriteIfCurrent(item.mediaId, mediaCatalog.get().isFavorite(item.toTrack())) }
}

internal fun MupaPlaybackService.publishFavoriteIfCurrent(mediaId: String, isFavorite: Boolean) {
    mainHandler.post {
        val current = (mediaLibrarySession?.player ?: player)?.currentMediaItem?.mediaId
        if (current == mediaId && MupaMediaSessionBridge.onToggleFavoriteCommand == null) {
            MupaMediaSessionBridge.updateState(isFavorite, MupaMediaSessionBridge.isShuffleEnabled)
        }
    }
}

/** Tanpa layar aplikasi, layanan sendiri yang mengingat lagu dan detik terakhir. */
internal fun MupaPlaybackService.savePlaceWithoutScreen() {
    if (MupaMediaSessionBridge.onPlayPauseCommand != null) return
    val p = mediaLibrarySession?.player ?: player ?: return
    val queue = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).toTrack() }
    val index = p.currentMediaItemIndex
    val positionMs = p.currentPosition
    serviceScope.launch(placeDispatcher) { queueStore.get().savePlace(queue, index, positionMs) }
}

/** Tanpa layar aplikasi, menyalakan acak mengocok lagu yang belum diputar. */
internal fun MupaPlaybackService.toggleShuffleFromSession() {
    val p = mediaLibrarySession?.player ?: player
    val withoutScreen = MupaMediaSessionBridge.onToggleShuffleCommand == null
    MupaMediaSessionBridge.dispatchToggleShuffle()
    if (withoutScreen && MupaMediaSessionBridge.isShuffleEnabled && p != null) {
        val from = p.currentMediaItemIndex + 1
        if (from < p.mediaItemCount) {
            val upcoming = (from until p.mediaItemCount).map(p::getMediaItemAt).shuffled()
            MupaMediaSessionBridge.markQueueEditedByService()
            p.replaceMediaItems(from, p.mediaItemCount, upcoming)
        }
    }
    refreshSessionCustomLayout()
}

internal fun MupaPlaybackService.buildSessionActivityPendingIntent(): PendingIntent? {
    val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        putExtra(EXTRA_OPEN_NOW_PLAYING, true)
    } ?: return null
    return PendingIntent.getActivity(
        this,
        SESSION_ACTIVITY_REQUEST_CODE,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

internal fun MupaPlaybackService.buildCustomLayoutButtons(): List<CommandButton> {
    val isFav = MupaMediaSessionBridge.isCurrentFavorite
    val isShuf = MupaMediaSessionBridge.isShuffleEnabled
    val favoriteBtn = CommandButton.Builder(if (isFav) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
        .setDisplayName(if (isFav) "Hapus Favorit" else "Favorit")
        .setCustomIconResId(if (isFav) serviceConfig.favoriteOnIconRes else serviceConfig.favoriteOffIconRes)
        .setSessionCommand(COMMAND_TOGGLE_FAVORITE)
        .setEnabled(true)
        .build()
    val shuffleBtn = CommandButton.Builder(if (isShuf) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF)
        .setDisplayName(if (isShuf) "Matikan Acak" else "Acak")
        .setCustomIconResId(if (isShuf) serviceConfig.shuffleOnIconRes else serviceConfig.shuffleOffIconRes)
        .setSessionCommand(COMMAND_TOGGLE_SHUFFLE)
        .setEnabled(true)
        .build()
    return listOf(favoriteBtn, shuffleBtn)
}

internal fun MupaPlaybackService.refreshSessionCustomLayout() {
    val session = mediaLibrarySession ?: return
    val buttons = buildCustomLayoutButtons()
    if (Looper.myLooper() == Looper.getMainLooper()) {
        session.setCustomLayout(buttons)
    } else {
        mainHandler.post { mediaLibrarySession?.setCustomLayout(buttons) }
    }
}
