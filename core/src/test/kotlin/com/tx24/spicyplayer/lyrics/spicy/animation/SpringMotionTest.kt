package com.tx24.spicyplayer.lyrics.spicy.animation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringMotionTest {
    @Test fun `a word that runs on under the next is done filling as the next starts`() {
        val ends = SpringMotion.sweepEnds(longArrayOf(0, 300, 700), longArrayOf(2_000, 2_000, 2_000))
        assertArrayEquals(longArrayOf(300, 700, 2_000), ends)
    }

    @Test fun `words with room between them keep their own ends`() {
        val ends = SpringMotion.sweepEnds(longArrayOf(0, 500), longArrayOf(400, 900))
        assertArrayEquals(longArrayOf(400, 900), ends)
    }

    @Test fun `words that start together are sung together`() {
        val ends = SpringMotion.sweepEnds(longArrayOf(0, 0, 600), longArrayOf(1_000, 400, 900))
        assertArrayEquals(longArrayOf(600, 400, 900), ends)
    }

    @Test fun `the view leads into a line after a pause, and waits out the last word without one`() {
        // A second of room: 300 ms ahead of the next line.
        assertEquals(1_700, SpringMotion.leaveAt(1_000, 2_000, 4_000, leadMs = 300))
        // Straight on: the last word settles first.
        assertEquals(2_000 + SpringMotion.SETTLE_MS, SpringMotion.leaveAt(2_000, 2_000, 4_000, leadMs = 300))
    }

    @Test fun `a line sung over the next holds the view, but not for long`() {
        assertEquals(2_500 + SpringMotion.SETTLE_MS, SpringMotion.leaveAt(2_500, 2_000, 6_000))
        assertEquals(2_000 + SpringMotion.MAX_HOLD_MS, SpringMotion.leaveAt(9_000, 2_000, 6_000))
        assertEquals(2_400, SpringMotion.leaveAt(9_000, 2_000, 2_800))
    }

    @Test fun `the dots rise one after another from rest`() {
        for (dot in 0..2) assertEquals(0f, DotWave.at(0.0, dot), 0f)
        assertTrue(DotWave.at(300.0, 0) > DotWave.at(300.0, 1))
        for (at in 0..5_000 step 16) for (dot in 0..2) assertTrue(DotWave.at(at.toDouble(), dot) in 0f..1f)
    }
}
