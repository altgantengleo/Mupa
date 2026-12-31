package com.xeno.mupa.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MupaBrowseIdTest {

    @Test
    fun idsSurviveSeparatorsAndUris() {
        listOf(
            MupaBrowseId.Root,
            MupaBrowseId.Folder("playlist/a:b c"),
            MupaBrowseId.Song("search/lagu: baru & lama", "content://media/external/audio/12"),
        ).forEach { assertEquals(it, MupaBrowseId.parse(it.encode())) }
    }

    @Test
    fun plainTrackIdsAndBrokenIdsAreNotBrowseIds() {
        listOf("dQw4w9WgXcQ", "", "mupa:song:only-folder", "mupa:folder:", "mupa:song:a:%zz").forEach {
            assertNull(it, MupaBrowseId.parse(it))
        }
    }

    @Test
    fun pagesAreCappedAndNeverOverflow() {
        val list = (0 until 1_200).toList()
        assertEquals(500, list.browsePage(0, Int.MAX_VALUE).size)
        assertEquals((20 until 30).toList(), list.browsePage(2, 10))
        assertEquals(200, list.browsePage(2, 500).size)
        assertEquals(emptyList<Int>(), list.browsePage(Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(emptyList<Int>(), list.browsePage(-1, 10))
    }
}
