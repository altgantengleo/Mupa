package com.xeno.mupa

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.decode.BitmapFactoryDecoder
import coil3.disk.DiskCache
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.xeno.mupa.data.artwork.coverFetcher
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Path.Companion.toOkioPath
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CoverFetcherTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val downloads = AtomicInteger()

    @Volatile
    private var status = 200
    private val cover = ByteArrayOutputStream().also {
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }.compress(Bitmap.CompressFormat.PNG, 100, it)
    }.toByteArray()

    private val server = OkHttpClient.Builder().addInterceptor { chain ->
        downloads.incrementAndGet()
        Thread.sleep(150)
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status).message("-")
            .body(cover.toResponseBody("image/png".toMediaType())).build()
    }.build()

    private val loader by lazy {
        ImageLoader.Builder(context)
            .components {
                add(BitmapFactoryDecoder.Factory())
                add(coverFetcher { server })
            }
            .memoryCache(null)
            .diskCache { DiskCache.Builder().directory(folder.root.toOkioPath()).maxSizeBytes(1_000_000L).build() }
            .build()
    }

    private suspend fun load(size: Int) =
        loader.execute(ImageRequest.Builder(context).data("https://cdn.example/sampul.png").size(size).build())

    @After
    fun close() = loader.shutdown()

    @Test
    fun oneCoverInFourPlaces_isDownloadedOnce() = runBlocking {
        val results = listOf(16, 32, 48, 64).map { async { load(it) } }.awaitAll()
        assertTrue(results.all { it is SuccessResult })
        assertEquals(1, downloads.get())
    }

    @Test
    fun aCoverThatWasMissingOnce_isTriedAgain() = runBlocking {
        status = 404
        assertTrue(load(32) is ErrorResult)
        status = 200
        assertTrue(load(32) is SuccessResult)
        assertTrue(load(32) is SuccessResult)
        assertEquals(2, downloads.get())
    }
}
