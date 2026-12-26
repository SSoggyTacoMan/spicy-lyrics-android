package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToLong

/**
 * Golden poses pinned to the phone's LyricsAnimator/BloomMotion values, so a change to the
 * watch's renderer that drifts from the phone shows up as a failing number.
 */
class GoldenPoseTest {
    private fun word(startMs: Long, endMs: Long) = AnimSpan(startMs, endMs)

    private fun step(
        animator: WearAnimator,
        rows: List<AnimLine>,
        position: Long,
        style: AnimStyle = AnimStyle.Bloom,
        motion: Motion = Motion.Full,
        textPx: Float = 40f,
    ) = animator.step(rows, position, 0.016f, motion, style, textPx)

    private fun geometry(
        x: Float = 0f,
        width: Float = 100f,
        row: Int = 0,
        rowStart: Boolean = true,
        rowEnd: Boolean = true,
        letters: Int = 5,
        letterX: FloatArray = FloatArray(0),
        letterW: FloatArray = FloatArray(0),
        spanWidth: Float = width,
    ) = AnimWordGeometry(x, width, row, rowStart, rowEnd, letters, letterX, letterW, spanWidth)

    @Test fun `bloom whole words only lift, on the phone's lift spring`() {
        val rows = listOf(AnimLine(0, 0, 4_000, listOf(word(0, 2_000)), geometry = listOf(geometry())))
        val animator = WearAnimator()
        for (at in listOf(100L, 500L, 1_200L)) {
            val pose = step(animator, rows, at).first().words[0]
            assertEquals("scale at $at", 1f, pose.scale, 1e-5f)
            assertEquals("glow at $at", 0f, pose.glow, 1e-5f)
            val expected = (-BloomMotion.LIFT_EM * BloomMotion.lift((at - BloomMotion.POSITION_SHIFT_MS).toDouble())).toFloat()
            assertEquals("lift at $at", expected, pose.lift, 1e-4f)
        }
    }

    @Test fun `bloom words settle back down after their line ends`() {
        val rows = listOf(AnimLine(0, 0, 2_000, listOf(word(0, 2_000)), geometry = listOf(geometry())))
        val animator = WearAnimator()
        val atEnd = step(animator, rows, (2_000.0 + BloomMotion.POSITION_SHIFT_MS).roundToLong()).first().words[0]
        assertTrue(atEnd.lift < -0.05f)
        // 1 s after the line ends, the lift has eased back toward the line's rest.
        val settled = step(animator, rows, (3_000.0 + BloomMotion.POSITION_SHIFT_MS).roundToLong()).first().words[0]
        assertEquals(0f, settled.lift, 0.002f)
    }

    @Test fun `a held word keeps easing back on its flame instead of vanishing`() {
        val letterSpans = listOf(listOf(AnimSpan(0, 1_000), AnimSpan(1_000, 4_000)))
        val geometry = listOf(
            geometry(
                x = 0f, width = 150f, letters = 5,
                letterX = floatArrayOf(0f, 75f), letterW = floatArrayOf(75f, 75f), spanWidth = 150f,
            ),
        )
        val rows = listOf(AnimLine(0, 0, 4_000, listOf(word(0, 4_000)), letters = letterSpans, geometry = geometry))
        val animator = WearAnimator()
        // 500 ms after the word ends, its letters are still there, easing down.
        val after = step(animator, rows, 4_500).first().words[0]
        assertEquals(2, after.letters.size)
        assertTrue("glow eases back: ${after.letters[0].glow}", after.letters[0].glow in 0f..BloomMotion.GLOW_ALPHA)
        val shifted = (4_500.0 - BloomMotion.POSITION_SHIFT_MS).roundToLong()
        val liftLeft = 1.0 - BloomMotion.lift((shifted - 4_000L).toDouble())
        val expectedY = (BloomMotion.flame((shifted - 0L).toDouble(), 4_000, 2,
            floatArrayOf(75f / 40f, 75f / 40f)).y(0) * liftLeft).toFloat()
        assertEquals(expectedY, after.letters[0].yEm, 1e-4f)
    }

    @Test fun `a word sung in several syllables swells as one run`() {
        // "wa" 0–1000 then "ter" 1000–3000, attached (no space): one held word, four letters.
        val part1 = AnimLine(
            row = 0, startMs = 0, endMs = 3_000,
            words = listOf(word(0, 1_000), word(1_000, 3_000)),
            letters = listOf(
                listOf(AnimSpan(0, 500), AnimSpan(500, 1_000)),
                listOf(AnimSpan(1_000, 2_000), AnimSpan(2_000, 3_000)),
            ),
            geometry = listOf(
                geometry(x = 0f, width = 50f, rowEnd = false, letters = 2,
                    letterX = floatArrayOf(0f, 25f), letterW = floatArrayOf(25f, 25f), spanWidth = 50f),
                geometry(x = 50f, width = 50f, rowStart = false, rowEnd = true, letters = 2,
                    letterX = floatArrayOf(0f, 25f), letterW = floatArrayOf(25f, 25f), spanWidth = 50f),
            ),
            attached = listOf(false, true),
            text = listOf("wa", "ter"),
        )
        val animator = WearAnimator()
        val poses = step(animator, listOf(part1), 1_500).first().words
        val whole = BloomMotion.flame(
            elapsed = 1_500.0 - BloomMotion.POSITION_SHIFT_MS,
            duration = 3_000,
            count = 4,
            widthsEm = FloatArray(4) { 25f / 40f },
        )
        assertEquals(whole.scale(0), poses[0].letters[0].scale, 1e-4f)
        assertEquals(whole.scale(2), poses[1].letters[0].scale, 1e-4f)
        assertEquals(whole.x(2), poses[1].letters[0].xEm, 1e-4f)
        // The first part is still alight while the second is sung (one run, not two flames).
        val later = step(animator, listOf(part1), 2_200).first().words
        assertTrue("first part still alight: ${later[0].letters[0].glow}", later[0].letters[0].glow > 0.01f)
        assertTrue("letters keep their run's push: ${later[0].letters[0].scale}", later[0].letters[0].scale > 1f)
    }

    @Test fun `a wrapped row keeps one strip with the spaces in it`() {
        // Two words on different rows: the strip keeps the real gap in the first box.
        val gap = 40f
        val rows = listOf(
            AnimLine(
                row = 0, startMs = 0, endMs = 4_000,
                words = listOf(word(0, 1_000), word(1_000, 2_000)),
                geometry = listOf(
                    geometry(x = 0f, width = 100f, row = 0, rowStart = true, rowEnd = true, letters = 5, spanWidth = 100f + gap),
                    geometry(x = 100f + gap, width = 100f, row = 1, rowStart = true, rowEnd = true, letters = 5, spanWidth = 100f),
                ),
            ),
        )
        val pose = step(WearAnimator(), rows, 1_000).first().words
        // By the end of the first word the edge has crossed the word and its trailing space.
        assertEquals(100f, pose[0].fill, 0.01f)
        // The next row starts dim until its own time comes.
        assertEquals(-50f, pose[1].fill, 0.01f)
        val second = step(WearAnimator(), rows, 1_500).first().words
        assertTrue("second row filling: ${second[1].fill}", second[1].fill > -40f && second[1].fill < 100f)
    }

    @Test fun `break dots use the phone's close timing once, not twice`() {
        // A break already ends 500 ms before the next line; its duration is the shortened one.
        val duration = 5_000L
        val dots = AnimLine(
            row = 0, startMs = 10_000, endMs = 10_000 + duration,
            dots = listOf(word(10_000, 11_000), word(11_000, 12_000), word(12_000, 13_000)),
        )
        val animator = WearAnimator()
        for (elapsed in listOf(2_000L, 4_600L, 4_900L, 5_100L)) {
            val pose = step(animator, listOf(dots), 10_000 + elapsed).first()
            val shifted = ((10_000 + elapsed) - BloomMotion.POSITION_SHIFT_MS).roundToLong() - 10_000L
            // The phone with the full interlude duration (500 ms longer) and its 500 ms lead-out.
            val phoneGroup = BloomMotion.dotGroup(shifted.toDouble(), duration + 500, 500)
            val phoneLit = BloomMotion.dotOpacity(shifted.toDouble(), duration + 500, 0, 3, 500) * phoneGroup.opacity
            assertEquals("group at $elapsed", phoneGroup.scale, pose.scale, 1e-3f)
            assertEquals("dot at $elapsed", phoneLit, pose.dots[0].lit, 1e-3f)
        }
        val beforeEnd = step(animator, listOf(dots), 10_000 + 4_900).first()
        assertEquals(0.94f, beforeEnd.dots.maxOf { it.lit }, 0.02f)
        val gone = step(animator, listOf(dots), 10_000 + duration + 300).first()
        assertEquals(0f, gone.dots.maxOf { it.lit }, 0.01f)
    }

    @Test fun `bloom sweep edge uses 0_882 em and the 33_5 ms shift`() {
        assertEquals(0.882f, BloomMotion.FADE_EM, 1e-6f)
        val rows = listOf(AnimLine(0, 0, 2_000, listOf(word(0, 2_000)), geometry = listOf(geometry())))
        val animator = WearAnimator()
        // At 33 ms the word has not started in the shifted clock.
        assertEquals(-50f, step(animator, rows, 33).first().words[0].fill, 0.01f)
        // Just past the shift, the fill is the phone's own sweep value for a 40 px line's fade.
        val at = 1_000L
        val shifted = (at - BloomMotion.POSITION_SHIFT_MS).roundToLong()
        val fade = BloomMotion.FADE_EM * 40f
        val span = BloomMotion.Span(0f, 100f, BloomMotion.reach(5, split = false, rowEnd = true), rowStart = true, rowEnd = true)
        val edge = BloomMotion.sweepEdges(arrayOf(span), longArrayOf(0), longArrayOf(2_000), fade, shifted.toDouble())[0]
        val expected = BloomMotion.gradientPosition(edge, 0f, 100f, fade)
        assertEquals(expected, step(animator, rows, at).first().words[0].fill, 0.01f)
    }

    @Test fun `spring line opacity ramps on the phone's 200 ms easing`() {
        val rows = listOf(AnimLine(0, 0, 2_000, listOf(word(0, 2_000))))
        val animator = WearAnimator()
        animator.step(rows, -1_000, 0.016f, Motion.Full, AnimStyle.Spring)
        val ramp = animator.step(rows, 100, 0.1f, Motion.Full, AnimStyle.Spring).first()
        assertTrue("ramping: ${ramp.opacity}", ramp.opacity in 0.51f..1f)
        assertEquals(1f, animator.step(rows, 100, 0.1f, Motion.Full, AnimStyle.Spring).first().opacity, 0.01f)
    }

    @Test fun `bloom holds a sung line bright for its dim delay`() {
        val rows = listOf(AnimLine(0, 0, 2_000, listOf(word(0, 2_000)), geometry = listOf(geometry())))
        val animator = WearAnimator()
        fun at(elapsedAfterEnd: Long) =
            step(animator, rows, (2_000.0 + elapsedAfterEnd + BloomMotion.POSITION_SHIFT_MS).roundToLong()).first().opacity
        // 250 ms delay, then 350 ms back to the 0.34 resting tone.
        assertEquals(1f, at(100), 0.01f)
        val mid = at(250 + 175)
        assertTrue("mid-dim $mid", mid in 0.5f..0.9f)
        assertEquals(0.34f, at(250 + 350), 0.01f)
    }

    @Test fun `bloom background lines rest dimmer than lead lines`() {
        val bg = listOf(AnimLine(0, 0, 1_000, listOf(word(0, 1_000)), geometry = listOf(geometry()), background = true))
        val lead = listOf(AnimLine(0, 0, 1_000, listOf(word(0, 1_000)), geometry = listOf(geometry())))
        val animator = WearAnimator()
        assertEquals(0.24f, step(animator, bg, -500).first().opacity, 0.01f)
        assertEquals(0.34f, step(animator, lead, -500).first().opacity, 0.01f)
    }

    @Test fun `only a held word swells, as the phone judges it`() {
        fun swells(endMs: Long, text: String, background: Boolean = false): Boolean {
            val letters = text.indices.map { AnimSpan(it * endMs / text.length, (it + 1) * endMs / text.length) }
            val g = geometry(width = 100f, letters = text.length,
                letterX = FloatArray(text.length) { it * 100f / text.length }, letterW = FloatArray(text.length) { 100f / text.length })
            val line = AnimLine(0, 0, endMs, listOf(word(0, endMs)), letters = listOf(letters), geometry = listOf(g),
                background = background, text = listOf(text))
            val pose = step(WearAnimator(), listOf(line), endMs / 2).first().words[0]
            return pose.letters.isNotEmpty()
        }
        assertTrue(swells(2_000, "love"))
        assertTrue("under a second", !swells(900, "love"))
        assertTrue("eight letters", !swells(2_000, "sunshine"))
        assertTrue("a background vocal", !swells(2_000, "love", background = true))
        assertTrue("right to left", !swells(2_000, "שלום"))
    }
}
