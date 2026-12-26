package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The watch stops drawing a paused song after [WearAnimator.settleFrames] still frames: by then
 * the poses must have stopped moving, or the screen would freeze half way through a motion.
 */
class PausedFramesTest {
    private val words = (0 until 4).map { AnimSpan(it * 500L, it * 500L + 400) }
    private val rows = listOf(
        AnimLine(0, 0, 2_000, words, geometry = words.indices.map {
            AnimWordGeometry(it * 90f, 80f, 0, it == 0, it == 3, 4, FloatArray(0), FloatArray(0), 90f)
        }),
        AnimLine(1, 4_000, 6_000, words.map { AnimSpan(it.startMs + 4_000, it.endMs + 4_000) }),
    )

    private fun numbers(poses: List<LinePose>) = poses.flatMap { line ->
        listOf(line.opacity, line.scale, line.blur, line.fill, line.glow) +
            line.words.flatMap { listOf(it.fill, it.scale * 100f, it.lift * 100f, it.glow * 100f) }
    }

    @Test fun `a paused song stands still once its frames have settled`() {
        for (style in AnimStyle.entries) {
            // Paused mid-word, just after a line, and in a gap.
            for (position in listOf(700L, 2_050L, 3_000L, 4_600L)) {
                val animator = WearAnimator()
                animator.step(rows, position - 2_000, 0.016f, Motion.Full, style, 40f)
                var last = emptyList<Float>()
                repeat(WearAnimator.settleFrames(style)) { last = numbers(animator.step(rows, position, 0.016f, Motion.Full, style, 40f)) }
                repeat(60) {
                    val next = numbers(animator.step(rows, position, 0.016f, Motion.Full, style, 40f))
                    val moved = next.zip(last).maxOf { (a, b) -> abs(a - b) }
                    assertTrue("$style at $position still moves by $moved", moved < 0.5f)
                    last = next
                }
            }
        }
    }
}
