package com.xeno.mupa.streaming.api

import com.xeno.mupa.core.model.quietly
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resumeWithException

/**
 * Non-blocking OkHttp [Call] execution bridged cleanly to Kotlin Coroutines.
 *
 * - Immediately cancels the underlying OkHttp [Call] when the coroutine is cancelled.
 * - Closes [Response] inside the cancellation handler if cancellation races with [Callback.onResponse],
 *   preventing socket/body resource leaks.
 */
suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation {
        quietly { cancel() }
    }
    enqueue(
        object : Callback {
            override fun onResponse(call: Call, response: Response) {
                continuation.resume(response) { _, res, _ ->
                    quietly { res.close() }
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                if (!continuation.isCancelled) {
                    continuation.resumeWithException(e)
                }
            }
        },
    )
}

/**
 * Coroutine-safe equivalent of [runCatching] that never swallows [CancellationException].
 */
inline fun <T> runSuspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (ce: CancellationException) {
    throw ce
} catch (t: Throwable) {
    Result.failure(t)
}
