package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PictureHoldTest {
    private val hold = PictureHold<String>(4_000L)

    @Test
    fun `the last song's picture stays until the next one's comes`() {
        assertEquals("a", hold.show("one", "a", 0L))
        assertEquals("a", hold.show("two", null, 60_000L))
        assertEquals(4_000L, hold.remainingMs(null, 60_000L))
        assertEquals("a", hold.show("two", null, 63_900L))
        assertEquals("b", hold.show("two", "b", 63_950L))
        assertNull(hold.remainingMs("b", 63_950L))
    }

    @Test
    fun `a song with no picture goes without after a while, and skipping on waits anew`() {
        hold.show("one", "a", 0L)
        assertEquals("a", hold.show("two", null, 1_000L))
        assertEquals("a", hold.show("three", null, 4_500L))
        assertNull(hold.show("three", null, 8_500L))
        assertNull(hold.show("four", null, 9_000L))
        assertNull(hold.remainingMs(null, 9_000L))
    }

    @Test
    fun `nothing playing shows nothing`() {
        hold.show("one", "a", 0L)
        assertNull(hold.show(null, null, 10L))
    }
}
