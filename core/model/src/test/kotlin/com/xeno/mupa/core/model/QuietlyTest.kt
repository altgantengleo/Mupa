package com.xeno.mupa.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class QuietlyTest {
    @Test
    fun failureIsIgnoredAndTheRestStillRuns() {
        val steps = mutableListOf<String>()
        quietly {
            steps += "mulai"
            error("gagal")
        }
        quietly { throw OutOfMemoryError("juga diabaikan") }
        steps += "lanjut"
        assertEquals(listOf("mulai", "lanjut"), steps)
    }

    @Test
    fun returnInsideTheBlockLeavesTheFunction() {
        fun firstEven(numbers: List<Int>): Int? {
            quietly { numbers.forEach { if (it % 2 == 0) return it } }
            return null
        }
        assertEquals(4, firstEven(listOf(3, 4, 6)))
        assertEquals(null, firstEven(listOf(3, 5)))
    }
}
