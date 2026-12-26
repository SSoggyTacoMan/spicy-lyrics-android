package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingEaseTest {
    @Test fun `playing is followed exactly`() {
        val ring = RingEase()
        for (frame in 0 until 100) {
            val progress = 0.2f + frame * 0.0001f
            assertEquals(progress, ring.value(progress, frame * 16L), 0f)
        }
    }

    @Test fun `a seek eases across and lands`() {
        val ring = RingEase()
        ring.value(0.2f, 0)
        assertEquals(0.2f, ring.value(0.8f, 16), 1e-4f)
        val half = ring.value(0.8f, 166)
        assertTrue("$half", half > 0.5f && half < 0.8f)
        assertEquals(0.8f, ring.value(0.8f, 16 + RingEase.DURATION_MS), 1e-4f)
        assertEquals(0.8001f, ring.value(0.8001f, 400), 0f)
    }

    @Test fun `a second seek starts from where the ring is`() {
        val ring = RingEase()
        ring.value(0.0f, 0)
        ring.value(1.0f, 16)
        val mid = ring.value(1.0f, 100)
        assertEquals(mid, ring.value(0.5f, 100), 1e-4f)
        assertEquals(0.5f, ring.value(0.5f, 500), 1e-4f)
    }
}
