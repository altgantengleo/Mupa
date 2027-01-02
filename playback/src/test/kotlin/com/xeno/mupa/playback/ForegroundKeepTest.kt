package com.xeno.mupa.playback

import android.app.Application
import android.app.Notification
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

/**
 * Android 12+ menolak foreground baru dari latar belakang. Jadi foreground tidak boleh lepas saat crossfade, dan
 * penolakannya tidak boleh menutup aplikasi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class ForegroundKeepTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `crossfade hands the session over before the old song is stopped`() {
        val first = ExoPlayer.Builder(context).build().apply {
            setMediaItems(listOf("a", "b", "c").map { MediaItem.Builder().setMediaId(it).setUri("file:///$it").build() })
            playWhenReady = true
        }
        val seen = mutableListOf<String>()
        first.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) seen += "old stopped"
            }
        })
        val engine = MupaCrossfadeEngine(
            context = context,
            initialActivePlayer = first,
            initialActiveMixDsp = null,
            dataSourceFactory = DefaultDataSource.Factory(context),
            audioProcessorsFactory = { MupaMixDspProcessor().let { listOf(it) to it } },
            onActivePlayerSwapped = { next ->
                seen += "session on ${next.currentMediaItem?.mediaId}"
                assertTrue(next.playWhenReady)
                assertEquals(3, next.mediaItemCount)
            },
        )
        fun call(name: String, vararg args: Any): Any? = MupaCrossfadeEngine::class.java.declaredMethods
            .single { it.name == name }.apply { isAccessible = true }.invoke(engine, *args)

        val next = call("ensureStandbyPlayer") as ExoPlayer
        next.setMediaItem(first.getMediaItemAt(1))
        next.playWhenReady = true
        call("performZeroSeekDeckSwap", next)

        assertEquals(listOf("session on b", "old stopped"), seen)
        assertEquals(0, first.mediaItemCount)
        assertEquals(C.USAGE_MEDIA, next.audioAttributes.usage)
        first.release()
        next.release()
    }

    @Test
    fun `cover that arrives when Android refuses the foreground is still shown`() {
        val player = ExoPlayer.Builder(context).build()
        val session = MediaSession.Builder(context, player).build()
        var coverLoaded: MediaNotification.Provider.Callback? = null
        val shown = mutableListOf<MediaNotification>()
        val provider = MupaIslandMediaNotificationProvider(
            delegate = object : MediaNotification.Provider {
                override fun createNotification(
                    mediaSession: MediaSession,
                    customLayout: ImmutableList<CommandButton>,
                    actionFactory: MediaNotification.ActionFactory,
                    onNotificationChangedCallback: MediaNotification.Provider.Callback,
                ): MediaNotification {
                    coverLoaded = onNotificationChangedCallback
                    return MediaNotification(1, Notification())
                }

                override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle) = false

                override fun getNotificationChannelInfo() = MediaNotification.Provider.NotificationChannelInfo("musik", "Musik")
            },
            shouldKeepIslandAlive = { false },
            isForegroundHeld = { false },
            show = { shown += it },
        )
        val actions = Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(MediaNotification.ActionFactory::class.java),
        ) { _, _, _ -> null } as MediaNotification.ActionFactory
        val first = provider.createNotification(session, ImmutableList.of(), actions) {
            throw android.app.ForegroundServiceStartNotAllowedException("ditolak")
        }
        provider.showLatestWithoutForeground()

        val withCover = MediaNotification(1, Notification())
        coverLoaded!!.onNotificationChanged(withCover)

        assertSame(first, shown[0])
        assertSame(withCover, shown[1])
        session.release()
        player.release()
    }
}
