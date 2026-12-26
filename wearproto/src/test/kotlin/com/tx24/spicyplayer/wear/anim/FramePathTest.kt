package com.tx24.spicyplayer.wear.anim

import com.sun.management.ThreadMXBean
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.management.ManagementFactory

/**
 * The animator's share of every frame, over a long synthetic song: its allocations stay small and
 * don't grow, and its time stays far inside a frame. The watch's own numbers come from the watch.
 */
class FramePathTest {
    /** Five minutes: a line every 3 s, eight words each, a held word and a background line now and then. */
    private val song: List<AnimLine> = (0 until 100).flatMap { index ->
        val start = index * 3_000L
        fun line(background: Boolean): AnimLine {
            val words = (0 until 8).map { AnimSpan(start + it * 300L, start + it * 300L + if (it == 7) 1_200 else 280) }
            val letters = words.mapIndexed { i, w ->
                if (i != 7) emptyList() else (0 until 4).map { AnimSpan(w.startMs + it * 300L, w.startMs + (it + 1) * 300L) }
            }
            return AnimLine(
                row = index, startMs = start, endMs = start + 3_000, words = words, letters = letters, background = background,
                geometry = words.indices.map {
                    AnimWordGeometry(it % 4 * 90f, 80f, it / 4, it % 4 == 0, it % 4 == 3, 4,
                        if (it == 7) floatArrayOf(0f, 20f, 40f, 60f) else FloatArray(0),
                        if (it == 7) floatArrayOf(20f, 20f, 20f, 20f) else FloatArray(0), 90f)
                },
                text = words.indices.map { if (it == 7) "love" else "la" },
                attached = words.map { false },
            )
        }
        if (index % 5 == 0) listOf(line(false), line(true)) else listOf(line(false))
    }

    private val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean

    private fun run(animator: WearAnimator, out: MutableList<LinePose>, style: AnimStyle, from: Int, frames: Int) {
        for (frame in from until from + frames) {
            animator.step(song, frame * 16L, 0.016f, Motion.Full, style, 40f, out = out)
        }
    }

    @Test fun `ten thousand frames allocate a steady, small amount each`() {
        for (style in AnimStyle.entries) {
            val animator = WearAnimator()
            val out = ArrayList<LinePose>()
            run(animator, out, style, 0, 2_000)
            val id = Thread.currentThread().id
            fun measure(from: Int): Long {
                val before = threads.getThreadAllocatedBytes(id)
                run(animator, out, style, from, 4_000)
                return (threads.getThreadAllocatedBytes(id) - before) / 4_000
            }
            val early = measure(2_000)
            val late = measure(6_000)
            assertTrue("$style: $late bytes a frame", late < 12_000)
            assertTrue("$style grows: $early then $late", late < early * 3 / 2 + 512)
        }
    }

    @Test fun `a frame's animation takes a small part of its time`() {
        for (style in AnimStyle.entries) {
            val animator = WearAnimator()
            val out = ArrayList<LinePose>()
            run(animator, out, style, 0, 3_000)
            val started = System.nanoTime()
            run(animator, out, style, 3_000, 10_000)
            val perFrameMs = (System.nanoTime() - started) / 10_000 / 1_000_000.0
            // Generous, for a busy CI machine: an algorithm that walks the whole song every word
            // would be far past it.
            assertTrue("$style: $perFrameMs ms a frame", perFrameMs < 0.5)
        }
    }
}
