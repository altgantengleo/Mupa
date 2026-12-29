package com.xeno.mupa

import android.content.Context
import android.webkit.CookieManager
import androidx.test.core.app.ApplicationProvider
import com.xeno.mupa.data.pulse.MupaPulseReporter
import com.xeno.mupa.data.spotify.MupaSpotifyAuthStore
import com.xeno.mupa.data.spotify.isSpotifyPlayerUrl
import com.xeno.mupa.data.spotify.isSpotifyUrl
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MupaV831PrivacySecurityTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        MupaPulseReporter.setSharingEnabled(context, false)
        SpotifyAuthConfig.clearSession()
    }

    @Test
    fun pulseSendsNothingUntilUserOptsInAndStopsAfterOptOut() = runBlocking {
        val requests = AtomicInteger(0)
        // Interceptor menjawab sendiri: tes ini tidak pernah menyentuh server sungguhan.
        MupaPulseReporter.attachHttpClient(
            OkHttpClient.Builder().addInterceptor { chain ->
                requests.incrementAndGet()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body("{}".toResponseBody())
                    .build()
            }.build(),
        )

        assertFalse(MupaPulseReporter.isSharingEnabled(context))
        MupaPulseReporter.syncForeground(context, "Nama", null, "Lagu")
        assertEquals(0, requests.get())

        assumeTrue("Build tanpa endpoint Pulse", MupaPulseReporter.isAvailable)
        MupaPulseReporter.setSharingEnabled(context, true)
        MupaPulseReporter.syncForeground(context, "Nama", null, "Lagu")
        assertEquals(1, requests.get())

        MupaPulseReporter.setSharingEnabled(context, false)
        MupaPulseReporter.syncForeground(context, "Nama", null, "Lagu lain")
        assertEquals(1, requests.get())
    }

    @Test
    fun disconnectedSpotifyAccountStaysDisconnectedAfterRestart() {
        val cookies = CookieManager.getInstance()
        cookies.setCookie("https://open.spotify.com", "sp_dc=AQD_test_cookie_value_1234567890")
        MupaSpotifyAuthStore.init(context)
        assertTrue(MupaSpotifyAuthStore.state.value.isSignedIn)

        MupaSpotifyAuthStore.clearSession(context)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertFalse(cookies.getCookie("https://open.spotify.com").orEmpty().contains("sp_dc"))

        // Cookie yang tersisa (mis. proses mati sebelum terhapus) pun tidak boleh menghidupkan sesi.
        cookies.setCookie("https://open.spotify.com", "sp_dc=AQD_test_cookie_value_1234567890")
        MupaSpotifyAuthStore.init(context)
        assertFalse(MupaSpotifyAuthStore.state.value.isSignedIn)
    }

    @Test
    fun lookalikeHostsAreNotTreatedAsSpotify() {
        assertTrue(isSpotifyPlayerUrl("https://open.spotify.com/collection/tracks"))
        assertFalse(isSpotifyPlayerUrl("https://open.spotify.com.evil.test/"))
        assertFalse(isSpotifyPlayerUrl("http://open.spotify.com/"))
        assertTrue(isSpotifyUrl("https://api-partner.spotify.com/pathfinder/v2/query"))
        assertFalse(isSpotifyUrl("https://evilspotify.com/"))
        assertFalse(isSpotifyUrl("https://evil.test/?next=spotify.com"))
    }
}
