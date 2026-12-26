package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class AmbientShiftTest {
    @Test fun `each update moves the text, a little, and comes round again`() {
        val steps = (0..10).map(AmbientShift::offsetDp)
        steps.zipWithNext().forEach { (a, b) -> assertNotEquals(a, b) }
        assertTrue(steps.all { (x, y) -> abs(x) <= 4 && abs(y) <= 4 })
        assertEquals(steps[0], AmbientShift.offsetDp(5))
        assertEquals(AmbientShift.offsetDp(4), AmbientShift.offsetDp(-1))
    }
}
