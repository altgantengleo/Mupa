package com.xeno.mupa.streaming.api

import okhttp3.Protocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MupaHttpLanesTest {

    private val app = MupaHttpLanes.app(isFast = true, maxRequests = 64, maxPerHost = 12).build()
    private val lookup = MupaHttpLanes.songLookup(app).build()
    private val player = MupaHttpLanes.player().build()
    private val downloads = MupaHttpLanes.downloads(app).build()
    private val images = MupaHttpLanes.images(app, isBoosted = false).build()

    @Test
    fun `no lane waits in the queue of another lane`() {
        val queues = listOf(app, lookup, player, downloads, images).map { it.dispatcher }
        assertEquals(queues.size, queues.distinct().size)
    }

    @Test
    fun `address and probe requests stay in the lookup lane`() {
        val address = MupaHttpLanes.songAddress(lookup).build()
        val probe = MupaHttpLanes.songProbe(lookup).build()
        assertEquals(lookup.dispatcher, address.dispatcher)
        assertEquals(lookup.dispatcher, probe.dispatcher)
        assertNotSame(app.dispatcher, address.dispatcher)
    }

    @Test
    fun `long transfers have no total limit but stop when nothing arrives`() {
        listOf(player, downloads).forEach {
            assertEquals(0, it.callTimeoutMillis)
            assertTrue(it.readTimeoutMillis > 0)
        }
    }

    @Test
    fun `player recovery is the only one that retries playback`() {
        assertFalse(player.retryOnConnectionFailure)
        assertTrue(downloads.retryOnConnectionFailure)
        assertEquals(listOf(Protocol.HTTP_1_1), downloads.protocols)
    }

    @Test
    fun `every lane asks for IPv4 first`() {
        listOf(app, lookup, player, downloads, images).forEach { assertEquals(MupaIpv4PreferredDns, it.dns) }
    }
}
