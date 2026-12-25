package com.xeno.mupa.playback

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream

class MupaResilientBitmapLoaderCapTest {

    @Test
    fun readBytesCappedReturnsExactBytesWithinLimit() {
        val payload = ByteArray(1024) { (it % 251).toByte() }
        val result = readBytesCapped(ByteArrayInputStream(payload), maxBytes = 1024)
        assertArrayEquals(payload, result)
    }

    @Test
    fun readBytesCappedRejectsOversizedStream() {
        val payload = ByteArray(1025) { 42 }
        val result = readBytesCapped(ByteArrayInputStream(payload), maxBytes = 1024)
        assertNull("Stream exceeding cap must return null without allocating unbounded memory", result)
    }

    @Test
    fun readBytesCappedRejectsNonPositiveLimitAndHandlesEmptyStream() {
        assertNull(readBytesCapped(ByteArrayInputStream(ByteArray(4)), maxBytes = 0))
        val empty = readBytesCapped(ByteArrayInputStream(ByteArray(0)), maxBytes = 128)
        assertArrayEquals(ByteArray(0), empty)
    }
}
