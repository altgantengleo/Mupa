package com.xeno.mupa

import com.xeno.mupa.data.spotify.SpotifyCapturedSession
import com.xeno.mupa.streaming.api.SpotifyAuthConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaV735SpotifyConnectionTest {

    @After
    fun tearDown() {
        SpotifyAuthConfig.clearSession()
    }

    @Test
    fun anonymousSessionTokenIsRejectedAndRealTokenReplacesIt() {
        val session = SpotifyCapturedSession()
        val anonTok = "anon_token_12345678901234567890"
        val realTok = "real_user_token_1234567890123456"

        session.recordHeader("authorization", "Bearer $anonTok")
        assertEquals(listOf(anonTok), session.bearerTokens())

        // Tandai sebagai anonymous -> harus langsung dibuang dari daftar bearer
        session.recordHeader(
            SpotifyCapturedSession.MUPA_TOKEN_META_HEADER,
            """{"token":"$anonTok","clientId":"cid_123","clientVersion":"1.2.3","anonymous":true}""",
        )
        assertTrue(session.bearerTokens().isEmpty())
        assertEquals("cid_123", session.clientId())
        assertEquals("1.2.3", session.snapshotHeaders()["spotify-app-version"])

        // Token anonim yang sama ditolak jika dikirim ulang lewat header Authorization
        session.recordHeader("authorization", "Bearer $anonTok")
        assertTrue(session.bearerTokens().isEmpty())

        // Token user nyata diterima
        session.recordHeader(
            SpotifyCapturedSession.MUPA_TOKEN_META_HEADER,
            """{"token":"$realTok","clientId":"cid_real","anonymous":false}""",
        )
        assertEquals(listOf(realTok), session.bearerTokens())
        assertEquals("cid_real", session.clientId())
    }

    @Test
    fun spDcCookieEnablesRefreshableSessionEvenWhenAccessTokenExpired() {
        val bearer = "expired_access_token_1234567890123"
        val spDc = "AQD_test_sp_dc_cookie_value_123456"
        SpotifyAuthConfig.updateSession(
            bearer = bearer,
            spDc = spDc,
            clientId = "spotify_web_client_id",
        )
        assertTrue(SpotifyAuthConfig.hasActiveToken())
        assertTrue(SpotifyAuthConfig.hasRefreshableCookie())

        SpotifyAuthConfig.markTokenExpired()
        assertFalse(SpotifyAuthConfig.hasActiveToken())
        assertNull(SpotifyAuthConfig.activeBearerToken())
        // rawBearerToken + sp_dc tetap tersedia agar connectFromSavedSession bisa auto-refresh diam-diam!
        assertEquals(bearer, SpotifyAuthConfig.rawBearerToken())
        assertEquals(spDc, SpotifyAuthConfig.activeSpDcCookie())
        assertTrue(SpotifyAuthConfig.hasSavedSession())
    }

    @Test
    fun spDcCapturedHeaderPersistsAndClearsCleanly() {
        val session = SpotifyCapturedSession()
        val cookie = "AQD_sample_cookie_9876543210"
        session.recordHeader(SpotifyCapturedSession.MUPA_SP_DC_HEADER, cookie)
        assertEquals(cookie, session.spDcCookie())
        session.clear()
        assertNull(session.spDcCookie())
        assertNull(session.clientId())
    }
}
