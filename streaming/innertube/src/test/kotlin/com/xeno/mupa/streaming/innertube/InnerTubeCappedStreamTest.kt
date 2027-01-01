package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.streaming.api.StreamLookupRequest
import com.xeno.mupa.streaming.api.VerifiedStreamIdStore
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** googlevideo melayani ~2 MiB pertama lalu HTTP 403 untuk sesi tanpa PO token (lagu berhenti di ~2:09). */
class InnerTubeCappedStreamTest {

    private val probedOffsets = CopyOnWriteArrayList<Pair<String, Long>>()
    private val playerCalls = CopyOnWriteArrayList<String>()

    /** Klien yang URL-nya ditolak setelah byte tertentu. */
    private val capAt = HashMap<String, Long>()

    /** Klien yang menjawab /player dengan status selain OK. */
    private val refusal = HashMap<String, String>()

    @Before
    fun setUp() {
        VerifiedStreamIdStore.clear()
        VerifiedStreamIdStore.detachPersistence()
        for (vr in listOf("vr143", "vr161", "web")) refusal[vr] = BOT_CHECK
    }

    @After
    fun tearDown() {
        VerifiedStreamIdStore.clear()
    }

    @Test
    fun `probe offset lands past the cap only for streams longer than the cap`() {
        val cap = InnerTubeProvider.UNATTESTED_STREAM_CAP_BYTES
        fun offset(clen: Long?, resume: Long = 0L) =
            InnerTubeProvider.streamProbeOffset("https://cdn.example.test/a" + (clen?.let { "?clen=$it" } ?: ""), resume)

        assertEquals(0L, offset(null))
        assertEquals(0L, offset(cap))
        assertEquals(cap + 99L, offset(cap + 100L))
        assertTrue(offset(5_818_745L) > 2_097_414L)
        assertEquals(4_000_000L, offset(5_818_745L, resume = 4_000_000L))
        assertEquals(5_818_744L, offset(5_818_745L, resume = 9_000_000L))
        assertEquals(2_097_289L, offset(null, resume = 2_097_289L))
    }

    @Test
    fun `long song skips capped clients and picks one that serves past 2 MiB`() = runTest {
        capAt["visionos"] = CAP
        capAt["ipados"] = CAP
        val res = newProvider().resolveAudio(request())
        assertEquals("ios", clientOf(res.getOrThrow().url))
    }

    @Test
    fun `capped client stays behind for later songs`() = runTest {
        capAt["visionos"] = CAP
        capAt["ipados"] = CAP
        val provider = newProvider()
        provider.resolveAudio(request()).getOrThrow()
        // Penurunan biasa (45 dtk) sesudahnya tidak boleh memperpendek jeda klien yang dibatasi.
        val order = provider.buildProfileWalkOrder(System.currentTimeMillis() + 60_000L).map { it.id }
        assertTrue("$order", order.indexOf("visionos") > order.indexOf("ios"))
        assertTrue("$order", order.indexOf("ipados") > order.indexOf("ios"))

        playerCalls.clear()
        assertEquals("ios", clientOf(provider.resolveAudio(request("bbbbbbbbbbb")).getOrThrow().url))
        assertEquals(listOf("ios"), playerCalls.toList())
    }

    @Test
    fun `short song does not prove a client for long songs`() = runTest {
        capAt["visionos"] = CAP
        capAt["ipados"] = CAP
        val provider = newProvider()
        assertEquals("visionos", clientOf(provider.resolveAudio(request("shortsong01")).getOrThrow().url))
        assertEquals("ios", clientOf(provider.resolveAudio(request()).getOrThrow().url))
    }

    @Test
    fun `all clients capped still starts the song but never resumes past the cap with the same stream`() = runTest {
        for (c in listOf("visionos", "ipados", "ios")) capAt[c] = CAP
        val provider = newProvider()
        assertTrue(provider.resolveAudio(request()).isSuccess)

        provider.clearPreferredProfile()
        assertFalse(provider.resolveAudio(request().copy(resumeByteOffset = 2_097_289L)).isSuccess)
    }

    /** Unduhan butuh seluruh berkas: alamat terbatas yang masih cukup untuk mulai memutar harus ditolak. */
    @Test
    fun `download never accepts a capped stream and recovers once a client serves everything`() = runTest {
        for (c in listOf("visionos", "ipados", "ios")) capAt[c] = CAP
        val provider = newProvider()
        assertTrue(provider.resolveAudio(request()).isSuccess)
        assertFalse(provider.resolveAudio(request().copy(resumeByteOffset = 1L)).isSuccess)

        capAt.remove("ios")
        assertEquals("ios", clientOf(provider.resolveAudio(request().copy(resumeByteOffset = 1L)).getOrThrow().url))
    }

    @Test
    fun `download of a short song is not held back`() = runTest {
        capAt["visionos"] = CAP
        assertTrue(newProvider().resolveAudio(request("shortsong01").copy(resumeByteOffset = 1L)).isSuccess)
    }

    @Test
    fun `resume verifies the exact refused byte even when the client was proven`() = runTest {
        val provider = newProvider()
        assertEquals("visionos", clientOf(provider.resolveAudio(request()).getOrThrow().url))

        // Keduanya bisa menjadi klien favorit: pemenang race dan pecundangnya sama-sama sempat terbukti.
        capAt["visionos"] = 4_000_000L
        capAt["ipados"] = 4_000_000L
        val resumed = provider.resolveAudio(request().copy(resumeByteOffset = 4_000_000L)).getOrThrow()

        assertEquals("ios", clientOf(resumed.url))
        assertTrue("$probedOffsets", probedOffsets.contains("ios" to 4_000_000L))
    }

    @Test
    fun `resume retries the demoted client when the others call the song unavailable`() = runTest {
        for (c in listOf("ipados", "ios", "vr143", "vr161", "web")) refusal[c] = UNPLAYABLE
        val provider = newProvider()
        assertEquals("visionos", clientOf(provider.resolveAudio(request()).getOrThrow().url))

        provider.clearPreferredProfile()
        val resumed = provider.resolveAudio(request().copy(resumeByteOffset = 2_097_289L))
        assertEquals("visionos", clientOf(resumed.getOrThrow().url))
    }

    private fun request(id: String = "aaaaaaaaaaa") =
        StreamLookupRequest(trackId = id, title = "", artistName = "", durationMs = 355_000L)

    private fun clientOf(url: String): String = url.substringAfter("client=").substringBefore('&')

    private fun newProvider() = InnerTubeProvider(
        httpClient = OkHttpClient.Builder().addInterceptor(Interceptor { answer(it.request()) }).build(),
    )

    private fun answer(req: Request): Response {
        val url = req.url
        val body = req.body?.let { b -> okio.Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()
        return when {
            url.encodedPath.endsWith("/visitor_id") -> respond(req, 200, """{"responseContext":{"visitorData":"v"}}""")
            url.encodedPath.endsWith("/player") -> {
                val client = when {
                    "VISIONOS" in body -> "visionos"
                    "21.03.3" in body -> "ipados"
                    "21.03.1" in body -> "ios"
                    "1.43.32" in body -> "vr143"
                    "1.61.48" in body -> "vr161"
                    else -> "web"
                }
                playerCalls.add(client)
                respond(req, 200, refusal[client] ?: playable(client, if ("shortsong" in body) 1_500_000L else 5_818_745L))
            }
            url.host == "cdn.example.test" -> {
                val client = url.queryParameter("client").orEmpty()
                val start = req.header("Range")!!.substringAfter("bytes=").substringBefore('-').toLong()
                probedOffsets.add(client to start)
                respond(req, if (start >= (capAt[client] ?: Long.MAX_VALUE)) 403 else 206, "ok")
            }
            else -> respond(req, 404, "{}")
        }
    }

    private fun playable(client: String, clen: Long) =
        """
        {"playabilityStatus":{"status":"OK"},
         "videoDetails":{"title":"t","author":"a","lengthSeconds":"355"},
         "streamingData":{"expiresInSeconds":"18000","adaptiveFormats":[
           {"itag":140,"url":"https://cdn.example.test/audio?client=$client&clen=$clen","mimeType":"audio/mp4","bitrate":130000}]}}
        """.trimIndent()

    private fun respond(req: Request, code: Int, body: String): Response =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
            .body(body.toResponseBody("application/json".toMediaType())).build()

    private companion object {
        const val CAP = 2_097_152L
        const val BOT_CHECK = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
        const val UNPLAYABLE = """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"Video unavailable"}}"""
    }
}
