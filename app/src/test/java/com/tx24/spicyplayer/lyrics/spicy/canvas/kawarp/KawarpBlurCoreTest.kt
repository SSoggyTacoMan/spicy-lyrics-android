package com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class KawarpBlurCoreTest {
    /** A cover-like frame: a few flat blocks of colour with noise over them. */
    private fun frame(w: Int, h: Int): FloatArray {
        val random = Random(7)
        val blocks = FloatArray(4 * 4 * 3) { random.nextFloat() }
        return FloatArray(w * h * 4) { i ->
            val x = i / 4 % w
            val y = i / 4 / w
            if (i % 4 == 3) 1f else (blocks[(y * 4 / h * 4 + x * 4 / w) * 3 + i % 4] * 0.8f + random.nextFloat() * 0.2f)
        }
    }

    @Test
    fun `a video frame blurred small looks like the reference`() {
        for ((w, h) in listOf(64 to 64, 48 to 64)) {
            val src = frame(w, h)
            for (passes in listOf(3, 4, 6, 8, 13)) {
                val reference = KawarpBlurCore.halved(KawarpBlurCore.process(src, w, h, passes, floatArrayOf(0f, 0f, 0f), 0f))
                val small = KawarpBlurCore.processVideo(src, w, h, passes)
                var worst = 0f
                for (i in reference.indices) worst = maxOf(worst, abs(reference[i] - small[i]))
                assertTrue("${w}x$h, $passes passes: off by $worst", worst < if (passes < 6) 0.06f else 0.02f)
            }
        }
    }

    @Test
    fun `the passes at half the size spread as far`() {
        // The default strength: five passes for eight.
        assertEquals(List(5) { 1f }, KawarpBlurCore.videoPasses(8))
        val four = KawarpBlurCore.videoPasses(4)
        assertEquals(3, four.size)
        assertEquals(0.385f, four.last(), 0.01f)
        assertTrue((1..40).map { KawarpBlurCore.videoPasses(it).sum() }.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `a weak blur keeps the full size`() {
        val src = frame(64, 64)
        for (passes in 1..2) {
            assertArrayEquals(KawarpBlurCore.process(src, 64, 64, passes, floatArrayOf(0f, 0f, 0f), 0f), KawarpBlurCore.processVideo(src, 64, 64, passes), 0f)
        }
    }

    @Test
    fun `an even picture stays as it is`() {
        val grey = FloatArray(64 * 64 * 4) { if (it % 4 == 3) 1f else 0.5f }
        KawarpBlurCore.processVideo(grey, 64, 64, 8).forEachIndexed { i, v -> assertEquals(if (i % 4 == 3) 1f else 0.5f, v, 1e-5f) }
    }
}
