package com.xeno.mupa.playback

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Lagu yang dimulai tanpa internet tetap mendapat sampulnya begitu internet kembali. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MupaResilientBitmapLoaderRetryTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val calls = AtomicInteger()

    @Volatile private var online = false

    @Volatile private var status = 200

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        calls.incrementAndGet()
        if (!online) throw UnknownHostException("tanpa internet")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("")
            .body(ByteArray(64) { 1 }.toResponseBody("image/jpeg".toMediaType())).build()
    }.build()
    private val loader = MupaResilientBitmapLoader(RuntimeEnvironment.getApplication(), client, scope)

    @After fun close() = scope.cancel()

    private fun load(song: String) = loader.loadBitmap(Uri.parse("https://sampul.test/$song.jpg"))

    private fun waitFor(check: () -> Boolean) {
        val end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!check() && System.nanoTime() < end) Thread.sleep(10)
        assertTrue(check())
    }

    @Test
    fun coverArrivesOnceTheNetworkIsBack() {
        val session = load("a")
        val notification = load("a")
        waitFor { calls.get() == 1 }
        Thread.sleep(100)
        assertFalse(session.isDone)

        online = true
        loader.onNetworkBack()
        // Lebih cepat dari jeda pertama, jadi benar karena kabar internet kembali.
        assertNotNull(session.get(1, TimeUnit.SECONDS))
        assertNotNull(notification.get(1, TimeUnit.SECONDS))
        assertEquals("dua peminta, satu unduhan", 2, calls.get())
    }

    @Test
    fun waitingStopsWhenTheSongChanges() {
        val old = load("a")
        waitFor { calls.get() == 1 }
        Thread.sleep(100)
        load("b")
        assertThrows(ExecutionException::class.java) { old.get(1, TimeUnit.SECONDS) }
    }

    @Test
    fun missingCoverIsNotRetried() {
        online = true
        status = 404
        assertThrows(ExecutionException::class.java) { load("a").get(1, TimeUnit.SECONDS) }
        assertEquals(1, calls.get())
    }
}
