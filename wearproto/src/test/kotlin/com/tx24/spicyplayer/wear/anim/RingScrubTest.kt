package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class RingScrubTest {
    private fun drag(vararg angles: Float) = angles.drop(1).fold(angles.first(), RingScrub::follow)

    @Test
    fun `it ends where the finger does`() {
        assertEquals(0.4f, drag(0.1f, 0.2f, 0.3f, 0.4f), 1e-5f)
        assertEquals(0.05f, drag(0.6f, 0.3f, 0.05f), 1e-5f)
    }

    @Test
    fun `past the top it stops at the song's end, and comes back from there`() {
        assertEquals(1.05f, drag(0.8f, 0.95f, 0.05f), 1e-5f)
        assertEquals(0.9f, drag(0.8f, 0.95f, 0.05f, 0.9f), 1e-5f)
        assertEquals(-0.1f, drag(0.1f, 0.9f), 1e-5f)
        assertEquals(0.2f, drag(0.1f, 0.9f, 0.2f), 1e-5f)
    }
}
