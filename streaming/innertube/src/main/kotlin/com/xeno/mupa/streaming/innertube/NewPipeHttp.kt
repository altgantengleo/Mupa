package com.xeno.mupa.streaming.innertube

import com.xeno.mupa.core.model.quietly
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

internal class NewPipeCallTracker(
    val reqCount: AtomicInteger? = null,
) {
    @Volatile
    var isCancelled: Boolean = false
        private set

    private val activeCalls = CopyOnWriteArrayList<Call>()

    fun register(call: Call) {
        activeCalls.add(call)
        if (isCancelled) {
            quietly { call.cancel() }
        }
    }

    fun unregister(call: Call) {
        activeCalls.remove(call)
    }

    fun cancelAll() {
        isCancelled = true
        for (call in activeCalls) {
            quietly { call.cancel() }
        }
        activeCalls.clear()
    }
}

internal class OkHttpNewPipeDownloader(
    initialClient: OkHttpClient,
) : Downloader() {
    @Volatile
    private var client: OkHttpClient = initialClient

    fun updateClient(newClient: OkHttpClient) {
        client = newClient
    }

    override fun execute(request: NpRequest): NpResponse {
        val tracker = NewPipeFallback.activeNewPipeTracker.get()
        if (Thread.currentThread().isInterrupted || tracker?.isCancelled == true) {
            throw IOException("NewPipe request dibatalkan")
        }
        tracker?.reqCount?.incrementAndGet()
        val builder = Request.Builder().url(request.url())
        request.headers().forEach { (key, values) ->
            values.forEach { value -> builder.addHeader(key, value) }
        }
        val bodyBytes = request.dataToSend()
        when (request.httpMethod()) {
            "POST" -> builder.post((bodyBytes ?: ByteArray(0)).toRequestBody(null))
            "HEAD" -> builder.head()
            else -> builder.get()
        }
        val call = client.newCall(builder.build())
        tracker?.register(call)
        return try {
            if (Thread.currentThread().isInterrupted || tracker?.isCancelled == true) {
                call.cancel()
                throw IOException("NewPipe request dibatalkan")
            }
            call.execute().use { resp ->
                NpResponse(
                    resp.code,
                    resp.message,
                    resp.headers.toMultimap(),
                    resp.body?.string(),
                    resp.request.url.toString(),
                )
            }
        } finally {
            tracker?.unregister(call)
        }
    }
}
