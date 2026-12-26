package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameStatsTest {
    @Test fun `nothing yet`() {
        val stats = FrameStats()
        assertEquals(0L, stats.percentile(95))
        assertEquals("p50 0 ms, p95 0 ms, 0 of 0 slow", stats.summary())
    }

    @Test fun `percentiles and slow frames over the window`() {
        val stats = FrameStats(size = 20)
        repeat(18) { stats.add(16) }
        stats.add(30)
        stats.add(50)
        assertEquals(16L, stats.percentile(50))
        assertEquals(30L, stats.percentile(95))
        assertEquals(2, stats.slow)
        // The oldest leave as new ones come.
        repeat(20) { stats.add(17) }
        assertEquals(20, stats.frames)
        assertEquals(0, stats.slow)
        assertEquals(17L, stats.percentile(95))
    }
}
