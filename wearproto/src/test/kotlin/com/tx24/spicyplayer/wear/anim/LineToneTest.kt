package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineToneTest {
    private fun line(background: Boolean = false) = listOf(
        AnimLine(0, 1_000, 2_000, listOf(AnimSpan(1_000, 2_000)), background = background),
    )

    private fun alpha(style: AnimStyle, position: Long, background: Boolean = false, fadePrevious: Boolean = true): Float {
        val animator = WearAnimator()
        val lines = line(background)
        var pose = animator.step(lines, position, 0.1f, Motion.Full, style, fadePrevious = fadePrevious)[0]
        repeat(10) { pose = animator.step(lines, position, 0.1f, Motion.Full, style, fadePrevious = fadePrevious)[0] }
        return LineTone.resting(style, background, pose.state, pose.opacity, fadePrevious)
    }

    @Test fun `a bloom line at rest is as dim as the phone's, before and after it is sung`() {
        for (background in listOf(false, true)) {
            assertEquals(BloomMotion.UNLIT, alpha(AnimStyle.Bloom, 0, background), 1e-4f)
            assertEquals(BloomMotion.UNLIT, alpha(AnimStyle.Bloom, 5_000, background), 1e-4f)
        }
    }

    @Test fun `a bloom line that just ended is between its lit tone and rest`() {
        val dimming = alpha(AnimStyle.Bloom, 2_000 + BloomMotion.DIM_DELAY_MS + BloomMotion.DIM_MS / 2L)
        assertTrue("$dimming", dimming > BloomMotion.UNLIT + 0.1f && dimming < BloomMotion.LIT - 0.1f)
    }

    @Test fun `spring lines rest at the phone's tone times its line opacity`() {
        assertEquals(0.50f * 0.51f, alpha(AnimStyle.Spring, 0), 1e-3f)
        assertEquals(0.85f * 0.497f, alpha(AnimStyle.Spring, 5_000), 1e-3f)
    }

    @Test fun `with sung lines not faded they keep their sung tone`() {
        assertEquals(BloomMotion.LIT, alpha(AnimStyle.Bloom, 5_000, fadePrevious = false), 1e-4f)
        assertEquals(BloomMotion.BACKGROUND_LIT, alpha(AnimStyle.Bloom, 5_000, background = true, fadePrevious = false), 1e-4f)
        assertEquals(0.85f, alpha(AnimStyle.Spring, 5_000, fadePrevious = false), 1e-4f)
    }
}
