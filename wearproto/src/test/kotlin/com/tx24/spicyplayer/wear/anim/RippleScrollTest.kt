package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RippleScrollTest {
    @Test fun jumpIsWhole() {
        val ripple = RippleScroll()
        ripple.jump(120f)
        assertEquals(120f, ripple.offset(0, 0), 0.01f)
        assertEquals(120f, ripple.offset(9, 0), 0.01f)
        assertTrue(ripple.settled(0))
    }

    @Test fun rowsBelowSetOffLater() {
        val ripple = RippleScroll()
        ripple.jump(0f)
        // The line at row 2 is sung; the move is 500 ms.
        ripple.start(0f, 100f, targetRow = 2, nowMs = 1_000, durationMs = 500f)
        // At 200 ms the line itself is well on its way, while two rows below has just started.
        val line = ripple.offset(2, 1_200)
        val below = ripple.offset(4, 1_200)
        assertTrue("line=$line below=$below", line > below)
        assertTrue("line=$line", line in 30f..100f)
        assertTrue("below=$below", below in 20f..100f)
        // At the very start the line has set off while the rows below it haven't moved at all.
        assertTrue(ripple.offset(2, 1_010) > 0f)
        assertEquals(0f, ripple.offset(4, 1_010), 0.01f)
        // Rows above go with the line.
        assertEquals(line, ripple.offset(1, 1_200), 0.01f)
    }

    @Test fun settlesOnTheGoal() {
        val ripple = RippleScroll()
        ripple.jump(0f)
        ripple.start(0f, 100f, targetRow = 1, nowMs = 0, durationMs = 500f)
        assertFalse(ripple.settled(300))
        assertTrue(ripple.settled(1_000))
        assertEquals(100f, ripple.offset(6, 1_000), 0.01f)
    }

    @Test fun durationFollowsTheRoom() {
        assertEquals(RippleScroll.MIN_MS, RippleScroll.durationFor(0), 0.01f)
        assertEquals(RippleScroll.MAX_MS, RippleScroll.durationFor(5_000), 0.01f)
        val mid = RippleScroll.durationFor(475)
        assertTrue("mid=$mid", mid > RippleScroll.MIN_MS && mid < RippleScroll.MAX_MS)
    }

    @Test fun `spring glides the whole column at once, longer the further it goes`() {
        val ripple = RippleScroll()
        ripple.jump(0f)
        // 144 px of a 56 px line's lyrics: 12 frames of 60, 200 ms.
        ripple.glide(0f, 144f, targetRow = 1, nowMs = 0, scale = 1f)
        assertEquals(ripple.offset(1, 100), ripple.offset(6, 100), 0.01f)
        // Front-loaded: most of the way by half time.
        assertTrue("${ripple.offset(1, 100)}", ripple.offset(1, 100) > 0.75f * 144f)
        assertFalse(ripple.settled(150))
        assertTrue(ripple.settled(200))
        assertEquals(144f, ripple.offset(3, 200), 0.01f)
    }

    @Test fun `spring's glide is measured in the lyrics' own size and capped at a second and a half`() {
        val half = RippleScroll().apply { jump(0f); glide(0f, 72f, 1, 0, scale = 0.5f) }
        assertTrue(!half.settled(199) && half.settled(200))
        val far = RippleScroll().apply { jump(0f); glide(0f, 100_000f, 1, 0, scale = 1f) }
        assertTrue(!far.settled(1_499) && far.settled(1_500))
    }

    @Test fun `a ripple after a glide ripples again`() {
        val ripple = RippleScroll()
        ripple.glide(0f, 100f, 1, 0, 1f)
        ripple.start(100f, 200f, targetRow = 2, nowMs = 2_000, durationMs = 500f)
        assertTrue(ripple.offset(2, 2_100) > ripple.offset(5, 2_100))
    }
}
