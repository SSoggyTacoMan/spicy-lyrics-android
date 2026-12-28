package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil

class LineFitTest {
    /** Rows for a line [length] full-size rows long. */
    private fun factor(length: Float, sizeSp: Float = 20f) = LineFit.factor(sizeSp) { ceil(length * it).toInt() }

    @Test fun `a line of two rows keeps its size`() = assertEquals(1f, factor(1.9f), 0f)

    @Test fun `a line just over steps down to save the row`() = assertEquals(0.92f, factor(2.1f), 0f)

    @Test fun `a longer line wraps rather than shrinking on`() {
        assertEquals(0.92f, factor(3.1f), 0f)
        assertEquals(0.84f, factor(4.5f), 0f)
        assertEquals(0.76f, factor(12f), 0f)
    }

    @Test fun `no line is drawn under the smallest readable size`() {
        for (size in listOf(12f, 15f, 17f, 20f, 30f)) {
            val drawn = size * factor(20f, size)
            assertTrue("$size drawn at $drawn", drawn >= minOf(size, LineFit.MIN_SP) - 0.01f)
        }
    }
}
