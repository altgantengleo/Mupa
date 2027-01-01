package com.xeno.mupa.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.xeno.mupa.testing.BadSignalServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Membaca audio lewat sinyal jelek dengan pembaca dan batas waktu yang dipakai pemutar. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class BadSignalPlaybackTest {
    private val audio = ByteArray(1_500_000) { (it * 31 + it / 977).toByte() }
    private val server = BadSignalServer { BadSignalServer.audio(audio, it) }

    // Sama dengan streamingOkHttp di MupaPlaybackService.
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .addInterceptor(server.route())
        .build()
    private val heard = ByteArrayOutputStream()

    @After
    fun tearDown() = server.close()

    /** Membaca dari [from] sampai habis; yang sudah terbaca tersimpan di [heard] walau gagal di tengah. */
    private fun listen(from: Long = 0L) {
        val source = MupaChunkedRangeDataSource(OkHttpDataSource.Factory(client).createDataSource())
        source.open(DataSpec.Builder().setUri(Uri.parse("https://rr1---sn-test.googlevideo.com/videoplayback?clen=${audio.size}")).setPosition(from).build())
        val buffer = ByteArray(16 * 1024)
        try {
            while (true) {
                val n = source.read(buffer, 0, buffer.size)
                if (n == C.RESULT_END_OF_INPUT) return
                heard.write(buffer, 0, n)
            }
        } finally {
            source.close()
        }
    }

    @Test
    fun `connection that keeps dropping still delivers every byte once`() {
        server.cutEveryBytes = 200_000
        listen()
        assertArrayEquals(audio, heard.toByteArray())
    }

    @Test
    fun `short silence in the middle of a song is waited out`() {
        server.bytesPerSecond = 400_000
        thread(isDaemon = true) {
            Thread.sleep(1_000L)
            server.isSilent = true
            Thread.sleep(5_000L)
            server.isSilent = false
        }
        listen()
        assertArrayEquals(audio, heard.toByteArray())
    }

    /** Wi-Fi ke data: sambungan lama diam tanpa ditutup. Harus selesai lewat sambungan baru, tanpa mengulang. */
    @Test
    fun `switching network in the middle of a song continues from the same byte`() {
        server.bytesPerSecond = 400_000
        thread(isDaemon = true) {
            Thread.sleep(1_000L)
            server.switchNetwork()
        }
        val started = System.nanoTime()
        listen()
        assertArrayEquals(audio, heard.toByteArray())
        val tookMs = (System.nanoTime() - started) / 1_000_000L
        assertTrue("butuh $tookMs ms", tookMs < 15_000L)
    }

    /** Sinyal mati total harus cepat dilaporkan agar pemulihan mengambil alih, lalu lanjut dari byte terakhir. */
    @Test
    fun `dead signal is reported and the song continues where it stopped`() {
        server.bytesPerSecond = 400_000
        thread(isDaemon = true) {
            Thread.sleep(1_000L)
            server.isSilent = true
        }
        val started = System.nanoTime()
        val error = runCatching { listen() }.exceptionOrNull()
        val tookMs = (System.nanoTime() - started) / 1_000_000L
        assertTrue("$error", error is IOException)
        assertTrue("butuh $tookMs ms", tookMs < 20_000L)

        server.isSilent = false
        server.bytesPerSecond = 0
        listen(from = heard.size().toLong())
        assertArrayEquals(audio, heard.toByteArray())
    }
}
