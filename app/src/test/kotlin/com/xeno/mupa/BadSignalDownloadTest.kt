package com.xeno.mupa

import com.xeno.mupa.data.offline.AudioFileDownloader
import com.xeno.mupa.streaming.api.runSuspendCatching
import com.xeno.mupa.testing.BadSignalServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/** Mengunduh lewat sinyal jelek dengan pengunduh yang asli. */
class BadSignalDownloadTest {
    private val audio = ByteArray(2_500_000) { (it * 31 + it / 977).toByte() }
    private val server = BadSignalServer { BadSignalServer.audio(audio, it) }
    private val target = File.createTempFile("unduh", ".part")
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .addInterceptor(server.route())
        .build()

    @After
    fun tearDown() {
        server.close()
        target.delete()
    }

    private suspend fun download() = runSuspendCatching {
        AudioFileDownloader { client }.download("https://rr1---sn-test.googlevideo.com/a?clen=${audio.size}", emptyMap(), target) {}
    }

    @Test
    fun droppingConnection_finishesIntact() = runBlocking {
        server.roundTripMs = 50L
        server.cutEveryBytes = 90_000
        download().getOrThrow()
        assertArrayEquals(audio, target.readBytes())
    }

    @Test
    fun switchingNetwork_finishesIntact() = runBlocking {
        server.bytesPerSecond = 800_000
        launch(Dispatchers.IO) {
            delay(1_000L)
            server.switchNetwork()
        }
        download().getOrThrow()
        assertArrayEquals(audio, target.readBytes())
    }

    @Test
    fun longSilence_finishesIntactOnceTheSignalReturns() = runBlocking {
        server.bytesPerSecond = 800_000
        launch(Dispatchers.IO) {
            delay(1_000L)
            server.isSilent = true
            delay(12_000L)
            server.isSilent = false
        }
        val result = download()
        assertTrue("${result.exceptionOrNull()}", result.isSuccess)
        assertArrayEquals(audio, target.readBytes())
    }
}
