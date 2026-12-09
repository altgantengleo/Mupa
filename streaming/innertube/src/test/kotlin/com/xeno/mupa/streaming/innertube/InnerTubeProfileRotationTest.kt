package com.xeno.mupa.streaming.innertube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class InnerTubeProfileRotationTest {

    @Test
    fun rotateStreamProfileMovesStalledProfileToBackOfWalkOrder() {
        val provider = InnerTubeProvider()
        val initialOrder = provider.buildProfileWalkOrder()
        assertEquals("visionos", initialOrder.first().id)

        provider.rotateStreamProfile()
        val rotatedOrder = provider.buildProfileWalkOrder()
        assertNotEquals("visionos", rotatedOrder.first().id)
        assertEquals("ipados", rotatedOrder.first().id)
        assertEquals("visionos", rotatedOrder.last().id)
    }
}
