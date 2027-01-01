package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.streaming.api.StreamLookupRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class PlaybackLaneTest {

    /** Sinyal jelek: semua jalur ke server terisi permintaan Beranda yang menggantung. */
    @Test
    fun `song lookup does not wait behind stuck home requests`() = runBlocking {
        val perHost = 6
        val homeStuck = CountDownLatch(perHost)
        val signalBack = CountDownLatch(1)
        val lookupSent = CountDownLatch(1)
        val network = Interceptor { chain ->
            when {
                chain.request().url.encodedPath.endsWith("/browse") -> {
                    homeStuck.countDown()
                    signalBack.await(20, TimeUnit.SECONDS)
                }
                chain.request().url.encodedPath.endsWith("/search") -> lookupSent.countDown()
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body("{}".toResponseBody("application/json".toMediaType())).build()
        }
        val provider = InnerTubeProvider(
            OkHttpClient.Builder()
                .dispatcher(Dispatcher().apply { maxRequestsPerHost = perHost })
                .addInterceptor(network)
                .build(),
        )
        val home = List(perHost) { async(Dispatchers.IO) { provider.getPublicPlaylistTracks("PL$it") } }
        assertTrue(homeStuck.await(10, TimeUnit.SECONDS))
        val play = launch(Dispatchers.IO) {
            provider.resolveAudio(StreamLookupRequest(trackId = "deezer:1", title = "Evaluasi", artistName = "Hindia"))
        }
        try {
            assertTrue("pencarian lagu ikut mengantre", lookupSent.await(4, TimeUnit.SECONDS))
        } finally {
            signalBack.countDown()
            play.cancel()
            home.awaitAll()
        }
    }
}
