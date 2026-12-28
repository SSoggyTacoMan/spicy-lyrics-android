package com.tx24.spicyplayer.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCoverTest {
    @Test
    fun `a bitmap with nothing drawn on it is one colour`() {
        assertTrue(oneColour(840, 840) { _, _ -> 0 })
        assertTrue(oneColour(300, 300) { _, _ -> 0xFF000000.toInt() })
        assertTrue(oneColour(1, 1) { _, _ -> 7 })
        assertTrue(oneColour(0, 0) { _, _ -> error("no pixels") })
    }

    @Test
    fun `a picture isn't, even a dark one with little on it`() {
        assertFalse(oneColour(300, 300) { x, y -> x * y })
        // A black cover with a mark in the middle a fifth of its size.
        assertFalse(oneColour(640, 640) { x, y -> if (x in 256..384 && y in 256..384) -1 else 0 })
        assertFalse(oneColour(640, 640) { x, y -> if (x == 639 && y == 639) -1 else 0 })
    }
}
