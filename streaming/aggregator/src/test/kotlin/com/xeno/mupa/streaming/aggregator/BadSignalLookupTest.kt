package com.xeno.mupa.streaming.aggregator

import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import com.xeno.mupa.streaming.innertube.InnerTubeProvider
import com.xeno.mupa.testing.BadSignalServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Mencari alamat lagu lewat sinyal jelek, dengan batas waktu yang sama seperti di aplikasi. */
class BadSignalLookupTest {
    private val youtube = BadSignalServer { request ->
        when {
            request.path.endsWith("/visitor_id") -> BadSignalServer.json("""{"responseContext":{"visitorData":"v"}}""")
            request.path.endsWith("/search") -> BadSignalServer.json(SEARCH)
            request.path.endsWith("/player") -> BadSignalServer.json(PLAYER)
            request.path.endsWith("/videoplayback") -> BadSignalServer.audio(AUDIO, request)
            else -> BadSignalServer.Answer(404, ByteArray(0))
        }
    }

    // Sama dengan AppModule.provideOkHttpClient.
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(24, 45, TimeUnit.SECONDS))
        .addInterceptor(youtube.route())
        .build()
    private val provider = InnerTubeProvider(client)
    private val registry = ProviderRegistry(listOf(provider))

    @Before
    fun setUp() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
    }

    @After
    fun tearDown() = youtube.close()

    private suspend fun lookup(id: String = "deezer:1") =
        registry.resolve(StreamLookupRequest(trackId = id, title = "Evaluasi", artistName = "Hindia", durationMs = 214_000L), forceRefresh = true)

    private fun describe(result: Result<*>) = "${result.exceptionOrNull()} sesudah ${youtube.requests.map { "${it.path.substringAfterLast('/')}@${it.atMs - youtube.requests[0].atMs}" }}"

    @Test
    fun `high latency still finds the song on the first try`() = runBlocking {
        youtube.roundTripMs = 700L
        val result = lookup()
        assertTrue(describe(result), result.isSuccess)
    }

    @Test
    fun `very high latency finds the song within two tries`() = runBlocking {
        youtube.roundTripMs = 1_200L
        val first = lookup()
        val result = if (first.isSuccess) first else lookup()
        assertTrue("${describe(first)} lalu ${describe(result)}", result.isSuccess)
    }

    @Test
    fun `a slow link still finds the song`() = runBlocking {
        youtube.roundTripMs = 300L
        youtube.bytesPerSecond = 12_000
        val result = lookup()
        assertTrue(describe(result), result.isSuccess)
    }

    @Test
    fun `signal that comes back in the middle of a lookup is used`() = runBlocking {
        youtube.isSilent = true
        launch {
            delay(3_000L)
            youtube.isSilent = false
        }
        val result = lookup()
        assertTrue(describe(result), result.isSuccess)
    }

    @Test
    fun `failures while the signal was dead do not block the song afterwards`() = runBlocking {
        youtube.isSilent = true
        List(3) { async { lookup("deezer:$it") } }.awaitAll().forEach { assertTrue(it.isFailure) }
        youtube.isSilent = false
        val result = lookup()
        assertTrue(describe(result), result.isSuccess)
    }

    @Test
    fun `switching network does not wait for the old connections`() = runBlocking {
        assertTrue(lookup().isSuccess)
        youtube.switchNetwork()
        client.connectionPool.evictAll()
        provider.onNetworkHandover()
        val start = System.nanoTime()
        val result = lookup("deezer:2")
        val tookMs = (System.nanoTime() - start) / 1_000_000L
        assertTrue(describe(result), result.isSuccess)
        assertTrue("butuh $tookMs ms", tookMs < 2_000L)
    }

    private companion object {
        val AUDIO = ByteArray(3_000_000) { (it * 31).toByte() }

        private fun column(vararg runs: String) =
            """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${runs.joinToString(",") { """{"text":"$it"}""" }}]}}}"""

        // Jawaban pencarian asli sekitar 20 KB sesudah dikompres.
        val SEARCH = """{"pad":"${"x".repeat(20_000)}","contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicShelfRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"dQw4w9WgXcQ"},
            "flexColumns":[${column("Evaluasi")},${column("Hindia", " • ", "3:34")}]}}]}}]}}}}]}}}"""

        val PLAYER = """{"playabilityStatus":{"status":"OK"},"videoDetails":{"title":"Evaluasi","author":"Hindia","lengthSeconds":"214"},
            "streamingData":{"expiresInSeconds":"18000","adaptiveFormats":[{"itag":140,"mimeType":"audio/mp4","bitrate":130000,
            "url":"https://rr1---sn-test.googlevideo.com/videoplayback?clen=${AUDIO.size}"}]}}"""
    }
}
