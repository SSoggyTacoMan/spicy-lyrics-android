package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LoadingDotsTest {
    @Test fun `a breath starts and ends dark, without a jump where it repeats`() {
        assertEquals(0f, LoadingDots.lit(0, 0), 0.001f)
        assertEquals(1f, LoadingDots.lit(LoadingDots.BREATH_MS / 2, 0), 0.001f)
        for (index in 0 until LoadingDots.COUNT) for (ms in 0L..LoadingDots.BREATH_MS * 2 step 16) {
            val step = abs(LoadingDots.lit(ms + 16, index) - LoadingDots.lit(ms, index))
            assertTrue("dot $index jumps $step at $ms", step < 0.05f)
        }
    }

    @Test fun `each dot follows the one before it`() {
        fun peak(index: Int) = (0L until LoadingDots.BREATH_MS step 4).maxBy { LoadingDots.lit(it, index) }
        assertTrue(peak(0) < peak(1) && peak(1) < peak(2))
    }

    @Test fun `with reduced motion they stand still, and alike`() {
        val lit = (0 until LoadingDots.COUNT).flatMap { i -> listOf(0L, 300L, 1_234L).map { LoadingDots.lit(it, i, still = true) } }
        assertEquals(setOf(0.5f), lit.toSet())
    }
}
