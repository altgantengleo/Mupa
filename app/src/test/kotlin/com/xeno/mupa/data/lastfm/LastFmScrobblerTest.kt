package com.xeno.mupa.data.lastfm

import com.xeno.mupa.core.model.Track
import kotlinx.coroutines.runBlocking
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class LastFmScrobblerTest {

    private class MemoryVault : LastFmVault {
        override var sessionKey: String? = null
        override var pendingToken: String? = null
        override var username: String = ""
        override var scrobbleEnabled: Boolean = true
    }

    private val sent = java.util.concurrent.CopyOnWriteArrayList<Map<String, String>>()
    private var answer: (Map<String, String>) -> String = { "{}" }
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val form = chain.request().body as FormBody
        val params = (0 until form.size).associate { form.name(it) to form.value(it) }
        sent += params
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(answer(params).toResponseBody("application/json".toMediaType())).build()
    }.build()
    private val vault = MemoryVault()
    private val pending = File(kotlin.io.path.createTempDirectory("lastfm").toFile(), "pending.json")
    private val song = Track(id = "1", title = "Bertaut", artistName = "Nadin Amizah", durationMs = 200_000L)

    private fun scrobbler() = LastFmScrobbler(client, vault, pending, "key", "secret")

    private fun signedIn() = scrobbler().let {
        vault.sessionKey = "sk"
        vault.username = "budi"
        scrobbler()
    }

    @Test
    fun signatureSortsParametersAndEndsWithSecret() {
        // md5("api_keyxmethodauth.getSessiontokenysecret")
        val expected = java.security.MessageDigest.getInstance("MD5")
            .digest("api_keyxmethodauth.getSessiontokenysecret".toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals(expected, LastFmScrobbler.sign(mapOf("token" to "y", "method" to "auth.getSession", "api_key" to "x"), "secret"))
    }

    @Test
    fun signInWaitsForApprovalThenConnects() = runBlocking {
        val lastFm = scrobbler()
        answer = { if (it["method"] == "auth.getToken") """{"token":"tok"}""" else """{"error":14,"message":"Not authorized"}""" }
        assertTrue(lastFm.startSignIn().getOrThrow().endsWith("token=tok"))
        assertTrue(lastFm.finishSignIn().isFailure)
        assertTrue(lastFm.state.value.isWaitingForApproval)

        answer = { """{"session":{"name":"budi","key":"sk"}}""" }
        assertEquals("budi", lastFm.finishSignIn().getOrThrow())
        assertTrue(lastFm.state.value.isConnected)
        assertFalse(lastFm.state.value.isWaitingForApproval)
    }

    @Test
    fun offlineListensAreSentWithTheNextOne() = runBlocking {
        val lastFm = signedIn()
        answer = { throw IOException("offline") }
        lastFm.scrobble(song, 100L, 200)!!.join()
        assertTrue(pending.exists())

        answer = { "{}" }
        lastFm.scrobble(song.copy(title = "Sorai"), 400L, 200)!!.join()
        assertEquals("Bertaut", sent.last()["track[0]"])
        assertEquals("100", sent.last()["timestamp[0]"])
        assertEquals("Sorai", sent.last()["track[1]"])
        assertFalse(pending.exists())
    }

    @Test
    fun rejectedListensAreDroppedButExpiredSessionKeepsThem() = runBlocking {
        val lastFm = signedIn()
        answer = { """{"error":6,"message":"Invalid parameters"}""" }
        lastFm.scrobble(song, 100L, 200)!!.join()
        assertFalse(pending.exists())

        answer = { """{"error":9,"message":"Invalid session key"}""" }
        lastFm.scrobble(song, 100L, 200)!!.join()
        assertTrue(pending.exists())
        assertFalse(lastFm.state.value.isConnected)
    }

    @Test
    fun nothingIsSentWhenOffSignedOutOrTooShort() {
        assertNull(scrobbler().scrobble(song, 1L, 200))
        val lastFm = signedIn()
        assertNull(lastFm.scrobble(song, 1L, 30))
        lastFm.setScrobbleEnabled(false)
        assertNull(lastFm.scrobble(song, 1L, 200))
        assertNull(lastFm.nowPlaying(song))
        assertTrue(sent.isEmpty())
    }
}
