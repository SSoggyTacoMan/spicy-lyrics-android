package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WearAnimatorTest {
    private fun word(startMs: Long, endMs: Long) = AnimSpan(startMs, endMs)

    private fun line(row: Int, startMs: Long, endMs: Long, vararg words: AnimSpan) =
        AnimLine(row = row, startMs = startMs, endMs = endMs, words = words.toList())

    private fun break_(row: Int, startMs: Long, endMs: Long) = AnimLine(
        row = row,
        startMs = startMs,
        endMs = endMs,
        dots = listOf(word(startMs, startMs + 200), word(startMs + 200, startMs + 400), word(startMs + 400, startMs + 600)),
    )

    /** [frames] frames of sixteen milliseconds at [positionMs]. */
    private fun WearAnimator.playFor(
        rows: List<AnimLine>,
        positionMs: Long,
        frames: Int,
        motion: Motion = Motion.Full,
    ): List<LinePose> {
        var poses = step(rows, positionMs, 0.016f, motion)
        repeat(frames - 1) { poses = step(rows, positionMs, 0.016f, motion) }
        return poses
    }

    @Test fun `a word's fill sweeps through its own width as it is sung`() {
        val rows = listOf(line(0, 0, 4_000, word(0, 2_000)))
        val animator = WearAnimator()
        val early = animator.playFor(rows, 100, 1)[0].words[0].fill
        val middle = animator.playFor(rows, 1_000, 1)[0].words[0].fill
        val sung = animator.playFor(rows, 2_000, 1)[0].words[0].fill
        assertTrue("early $early", early in -20f..0f)
        assertTrue("middle $middle sits between", middle in 20f..80f)
        assertEquals(100f, sung, 0.01f)
    }

    @Test fun `a sung word swells, rises, glows and comes back to rest`() {
        val rows = listOf(line(0, 0, 2_000, word(0, 1_000)))
        val animator = WearAnimator()
        var peak = 0f
        var lift = 0f
        for (frame in 0..80) {
            val pose = animator.step(rows, 500 + frame * 12L, 0.012f, Motion.Full)[0].words[0]
            if (pose.glow > peak) peak = pose.glow
            if (pose.lift < lift) lift = pose.lift
        }
        assertTrue("glow peaked at $peak", peak > 0.5f)
        assertTrue("lift reached $lift", lift < -0.005f)

        var rest = animator.step(rows, 9_000, 0.016f, Motion.Full)[0].words[0]
        repeat(300) { rest = animator.step(rows, 9_000, 0.016f, Motion.Full)[0].words[0] }
        assertEquals(1f, rest.scale, 0.01f)
        assertEquals(0f, rest.lift, 0.01f)
        assertEquals(0f, rest.glow, 0.01f)
        assertEquals(100f, rest.fill, 0.01f)
    }

    @Test fun `a line dims once it has been sung`() {
        val rows = listOf(line(0, 0, 2_000, word(0, 2_000)))
        val animator = WearAnimator()
        assertEquals(1f, animator.playFor(rows, 1_000, 1)[0].opacity, 0.001f)
        val sung = animator.playFor(rows, 3_000, 20)[0].opacity
        assertEquals(ElementState.Sung, animator.playFor(rows, 3_000, 1)[0].state)
        assertTrue("opacity $sung", sung in 0.49f..0.5f)

        val ahead = animator.playFor(rows, -1L, 20)
        assertTrue("a line still to come is dimmer than the song", ahead[0].opacity < 0.6f)
    }

    @Test fun `the lines around the song blur the further they are from it`() {
        val rows = listOf(
            line(0, 0, 1_000, word(0, 1_000)),
            line(1, 1_000, 2_000, word(1_000, 2_000)),
            line(2, 2_000, 3_000, word(2_000, 3_000)),
            line(3, 3_000, 4_000, word(3_000, 4_000)),
        )
        val poses = WearAnimator().playFor(rows, 1_500, 1)
        assertEquals(0f, poses[1].blur, 0.001f)
        assertTrue(poses[2].blur > poses[1].blur)
        assertTrue(poses[3].blur > poses[2].blur)
    }

    @Test fun `a break's dots are dark until the singing stops and close after it`() {
        val rows = listOf(break_(0, 10_000, 11_000))
        val animator = WearAnimator()
        assertEquals(0f, animator.playFor(rows, 5_000, 1)[0].opacity, 0.001f)

        val during = animator.playFor(rows, 10_300, 20)[0]
        assertEquals(1f, during.opacity, 0.01f)
        assertTrue("the first dot is lit", during.dots[0].lit > 0.6f)
        assertTrue("the group is open", during.scale > 0.9f)

        val after = animator.playFor(rows, 11_500, 30)[0]
        assertTrue("the dots have gone", after.opacity < 0.05f)
    }

    @Test fun `with motion turned off a break's dots light and fade without growing`() {
        val rows = listOf(break_(0, 10_000, 11_000))
        for (style in AnimStyle.entries) {
            val animator = WearAnimator()
            var seen = 0
            for (at in 9_800L..11_600L step 16L) {
                val pose = animator.step(rows, at, 0.016f, Motion.None, style)[0]
                if (pose.opacity <= 0.05f) continue
                seen++
                assertEquals("$style at $at", 1f, pose.scale, 0f)
                pose.dots.forEach { assertEquals("$style at $at", 0f, it.glow, 0f) }
            }
            assertTrue("$style shows its dots", seen > 20)
        }
    }

    @Test fun `going back over a sung line starts it over`() {
        val rows = listOf(line(0, 10_000, 12_000, word(10_000, 12_000)))
        val animator = WearAnimator()
        val sung = animator.playFor(rows, 14_000, 60)[0].words[0]
        assertEquals(1f, sung.scale, 0.01f)

        val back = animator.playFor(rows, 1_000, 1)[0].words[0]
        assertEquals(-20f, back.fill, 0.001f)
        assertEquals(1f, back.scale, 0.01f)
    }

    @Test fun `words that run on under the next still fill one at a time`() {
        val rows = listOf(line(0, 0, 3_000, word(0, 3_000), word(1_000, 3_000), word(2_000, 3_000)))
        for (motion in listOf(Motion.Full, Motion.None)) {
            val animator = WearAnimator()
            for (at in 0L..3_000L step 16L) {
                val filling = animator.step(rows, at, 0.016f, motion)[0].words.count { it.fill > -20f && it.fill < 100f }
                assertTrue("$motion at $at: $filling words filling", filling <= 1)
            }
        }
    }

    @Test fun `a word's swell is over by the time the line has moved on`() {
        val rows = listOf(line(0, 0, 1_200, *Array(4) { word(it * 300L, it * 300L + 300L) }))
        val animator = WearAnimator()
        for (at in 0L..1_900L step 16L) {
            val poses = animator.step(rows, at, 0.016f, Motion.Full)[0].words
            assertTrue("at $at", poses.count { it.scale > 1.015f } <= 2)
        }
        assertTrue(animator.step(rows, 1_900, 0.016f, Motion.Full)[0].words.all { it.still })
    }

    @Test fun `with motion turned off, a word fills in place`() {
        val rows = listOf(line(0, 0, 2_000, word(0, 1_000)), line(1, 5_000, 6_000, word(5_000, 5_500)))
        val animator = WearAnimator()
        val before = animator.playFor(rows, 500, 4, Motion.None)[0].words[0]
        assertEquals(1f, before.scale, 0f)
        assertEquals(0f, before.lift, 0f)
        assertEquals(0f, before.glow, 0f)
        // Half sung, half filled: lit whole at once, every word would flash.
        assertEquals(40f, before.fill, 5f)
        // A word still to come stays dark.
        assertTrue(animator.playFor(rows, 500, 4, Motion.None)[1].words[0].fill <= -20f)
        assertEquals(1f, animator.playFor(rows, 500, 60, Motion.None)[0].opacity, 0.01f)
        assertEquals(1f, animator.playFor(rows, 500, 4, Motion.None)[0].scale, 0f)
        val later = animator.playFor(rows, 3_000, 60, Motion.None)[0]
        assertEquals(ElementState.Sung, later.state)
        assertTrue("opacity ${later.opacity}", later.opacity < 0.6f)
        assertEquals(1f, later.scale, 0f)
    }

    @Test fun `with motion turned off nothing switches in a frame`() {
        val rows = listOf(line(0, 0, 2_000, word(0, 1_000), word(1_000, 2_000)), line(1, 2_000, 4_000, word(2_000, 4_000)))
        for (style in AnimStyle.entries) {
            val animator = WearAnimator()
            var last: List<LinePose>? = null
            for (at in 0L..5_000L step 16L) {
                val poses = animator.step(rows, at, 0.016f, Motion.None, style).toList()
                last?.forEachIndexed { i, before ->
                    assertTrue("$style line $i at $at", kotlin.math.abs(poses[i].opacity - before.opacity) < 0.15f)
                    before.words.forEachIndexed { w, word -> assertTrue("$style word $w at $at", kotlin.math.abs(poses[i].words[w].fill - word.fill) < 15f) }
                }
                last = poses
            }
        }
    }

    @Test fun `the pose list is reused when one is given`() {
        val rows = List(200) { line(it, it * 4_000L, it * 4_000L + 3_000L, word(it * 4_000L, it * 4_000L + 2_000L)) }
        val animator = WearAnimator()
        val out = ArrayList<LinePose>()
        val first = animator.step(rows, 1_000, 0.016f, Motion.Full, out = out)
        assertTrue(first === out)
        assertEquals(rows.size, out.size)
        val second = animator.step(rows, 1_016, 0.016f, Motion.Full, out = out)
        assertTrue(second === out)
        assertEquals(rows.size, out.size)
        // Rows far from the song share one pose rather than each getting their own.
        assertTrue(out[100] === out[150])
    }

    @Test fun `with motion off, rows far from the song share one pose too`() {
        val rows = List(200) { line(it, it * 4_000L, it * 4_000L + 3_000L, word(it * 4_000L, it * 4_000L + 2_000L)) }
        val animator = WearAnimator()
        val poses = animator.step(rows, 1_000, 0.016f, Motion.None)
        assertEquals(rows.size, poses.size)
        assertTrue(poses[100] === poses[150])
        // The rows near the song still get their own poses.
        assertTrue(poses[0] !== poses[1])
    }

}
