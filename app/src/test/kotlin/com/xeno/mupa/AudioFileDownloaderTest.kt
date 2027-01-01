package com.xeno.mupa

import com.xeno.mupa.data.offline.AudioFileDownloader
import com.xeno.mupa.data.offline.StreamRefusedException
import com.xeno.mupa.streaming.api.runSuspendCatching
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class AudioFileDownloaderTest {
    private val audio = ByteArray(3_000_000) { (it * 31 + it / 977).toByte() }
    private val target = File.createTempFile("unduh", ".part")
    private val starts = CopyOnWriteArrayList<Long>()
    private val url = "https://cdn.example.test/a?clen=${audio.size}"

    @After
    fun tearDown() {
        target.delete()
    }

    /** [serve] mengembalikan isi yang benar-benar dikirim, atau null untuk HTTP 403. */
    private fun downloader(serve: (start: Int, wanted: ByteArray) -> ByteArray?): AudioFileDownloader {
        val client = OkHttpClient.Builder().addInterceptor(
            Interceptor { chain ->
                val (from, to) = chain.request().header("Range")!!.removePrefix("bytes=").split('-').map { it.toInt() }
                starts.add(from.toLong())
                val sent = serve(from, audio.copyOfRange(from, to + 1))
                val answer = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).message("x")
                if (sent == null) {
                    answer.code(403).body("".toResponseBody(null)).build()
                } else {
                    answer.code(206).header("Content-Range", "bytes $from-$to/${audio.size}")
                        .body(Buffer().write(sent).asResponseBody("audio/mp4".toMediaType(), sent.size.toLong())).build()
                }
            },
        ).build()
        return AudioFileDownloader { client }
    }

    @Test
    fun brokenConnection_continuesFromTheLastByte() = runBlocking {
        val cuts = AtomicInteger(0)
        downloader { _, wanted -> if (cuts.getAndIncrement() < 4) wanted.copyOf(wanted.size / 3) else wanted }
            .download(url, emptyMap(), target) {}

        assertArrayEquals(audio, target.readBytes())
        assertEquals("tidak ada byte yang diminta dua kali", starts.size, starts.toSet().size)
    }

    @Test
    fun limitedAddress_reportsWhereItStopped_withoutHammeringIt() = runBlocking {
        val limit = 2_097_152
        val err = runSuspendCatching {
            downloader { from, wanted -> wanted.takeIf { from < limit } }.download(url, emptyMap(), target, workers = 1) {}
        }.exceptionOrNull()

        assertTrue("$err", err is StreamRefusedException)
        assertEquals(2_500_000L, (err as StreamRefusedException).offset)
        assertEquals(1, starts.count { it >= limit })
    }

    @Test
    fun slowDownload_stillShowsMovement() {
        val early = AudioFileDownloader.progressOf(0L, 4_000_000L)
        val after60Kb = AudioFileDownloader.progressOf(60_000L, 4_000_000L)
        assertTrue(after60Kb > early + 0.005f)
        assertTrue(AudioFileDownloader.progressOf(4_000_000L, 4_000_000L) <= 0.98f)
    }
}
