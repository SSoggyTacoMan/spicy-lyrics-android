package com.tx24.spicyplayer.playback

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverRetryTest {
    private val waits = ArrayList<Long>()

    @Test
    fun `a cover that is there is asked for once`() = runBlocking {
        assertEquals("cover", CoverRetry.load({ waits += it }) { "cover" })
        assertTrue(waits.isEmpty())
    }

    @Test
    fun `a cover that fails is asked for again, each time after a longer wait`() = runBlocking {
        var asked = 0
        assertEquals("cover", CoverRetry.load({ waits += it }) { "cover".takeIf { ++asked == 4 } })
        assertEquals(4, asked)
        assertEquals(waits.sorted(), waits)
        assertEquals(3, waits.size)
    }

    @Test
    fun `it gives up in the end`() = runBlocking {
        var asked = 0
        assertNull(CoverRetry.load<String>({ waits += it }) { asked++; null })
        assertEquals(waits.size + 1, asked)
        assertTrue(waits.sum() in 30_000..120_000)
    }
}
