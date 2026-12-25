package com.xeno.mupa.streaming.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Timeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class OkHttpCoroutineExtTest {

    private class FakeCall(
        private val onEnqueue: (Call, Callback) -> Unit,
    ) : Call {
        val cancelled = AtomicBoolean(false)
        private val req = Request.Builder().url("https://example.com/test").build()

        override fun request(): Request = req
        override fun execute(): Response = error("Blocking execute() must not be used")
        override fun enqueue(responseCallback: Callback) = onEnqueue(this, responseCallback)
        override fun cancel() {
            cancelled.set(true)
        }

        override fun isExecuted(): Boolean = true
        override fun isCanceled(): Boolean = cancelled.get()
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = this
    }

    private fun fakeResponse(request: Request, onClose: () -> Unit = {}): Response {
        val body = object : okhttp3.ResponseBody() {
            override fun contentType() = "text/plain".toMediaType()
            override fun contentLength() = 2L
            override fun source() = okio.Buffer().writeUtf8("ok")
            override fun close() {
                onClose()
                super.close()
            }
        }
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(body)
            .build()
    }

    @Test
    fun awaitResponseReturnsSuccessfulResponse() = runBlocking {
        val call = FakeCall { c, cb ->
            cb.onResponse(c, fakeResponse(c.request()))
        }
        val body = call.awaitResponse().use { it.body?.string() }
        assertEquals("ok", body)
    }

    @Test
    fun awaitResponsePropagatesIoException() = runBlocking {
        val call = FakeCall { c, cb ->
            cb.onFailure(c, IOException("boom"))
        }
        try {
            call.awaitResponse()
            fail("Expected IOException")
        } catch (io: IOException) {
            assertEquals("boom", io.message)
        }
    }

    @Test
    fun awaitResponseCancelsCallAndClosesLateResponseOnCancellation() = runBlocking {
        var capturedCallback: Callback? = null
        val call = FakeCall { _, cb ->
            capturedCallback = cb
        }
        val job = async {
            call.awaitResponse()
        }
        delay(20L)
        job.cancel()
        runCatching { job.await() }
        assertTrue("Expected OkHttp Call.cancel() on coroutine cancellation", call.cancelled.get())

        val closed = AtomicBoolean(false)
        capturedCallback?.onResponse(call, fakeResponse(call.request()) { closed.set(true) })
        assertTrue("Late response after cancellation must be closed to avoid leaks", closed.get())
    }

    @Test
    fun runSuspendCatchingRethrowsCancellationException() {
        var caughtCancel = false
        try {
            runSuspendCatching {
                throw CancellationException("cancelled")
            }
        } catch (_: CancellationException) {
            caughtCancel = true
        }
        assertTrue("runSuspendCatching must never swallow CancellationException", caughtCancel)

        val errResult = runSuspendCatching {
            throw IOException("network error")
        }
        assertTrue(errResult.isFailure)
        assertTrue(errResult.exceptionOrNull() is IOException)
    }
}
