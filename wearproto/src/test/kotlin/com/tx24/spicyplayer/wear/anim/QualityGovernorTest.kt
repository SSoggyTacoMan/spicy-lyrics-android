package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityGovernorTest {
    private val governor = QualityGovernor()
    private fun frames(count: Int, ms: Long) = repeat(count) { governor.onFrame(ms) }

    @Test fun `frames on time change nothing, at 60 Hz too`() {
        frames(5_000, 17)
        assertEquals(0, governor.level)
        assertEquals(24, governor.backdropFps(PowerMode.Smooth))
    }

    @Test fun `long frames shed one thing at a time, halos first, the blur last`() {
        val seen = mutableListOf<Triple<Boolean, Int, Boolean>>()
        repeat(QualityGovernor.MAX_LEVEL) {
            frames(QualityGovernor.STEP_DOWN_AFTER, 40)
            seen += Triple(governor.halos, governor.backdropFps(PowerMode.Smooth), governor.blur)
        }
        assertEquals(
            listOf(Triple(false, 24, true), Triple(false, 20, true), Triple(false, 16, true), Triple(false, 0, false)),
            seen,
        )
        frames(1_000, 40)
        assertEquals(QualityGovernor.MAX_LEVEL, governor.level)
    }

    @Test fun `a quiet while takes one thing back at a time`() {
        frames(2 * QualityGovernor.STEP_DOWN_AFTER, 40)
        assertEquals(2, governor.level)
        frames(QualityGovernor.STEP_UP_AFTER - 1, 16)
        assertEquals(2, governor.level)
        frames(1, 16)
        assertEquals(1, governor.level)
        frames(QualityGovernor.STEP_UP_AFTER, 16)
        assertTrue(governor.halos)
    }

    @Test fun `a long frame now and then is forgiven`() {
        repeat(2_000) { governor.onFrame(if (it % 10 == 0) 40 else 16) }
        assertEquals(0, governor.level)
    }

    @Test fun `power modes cap the background whatever the frames`() {
        assertEquals(16, governor.backdropFps(PowerMode.Balanced))
        assertEquals(0, governor.backdropFps(PowerMode.Battery))
        assertFalse(PowerMode.Battery.halos)
        frames(3 * QualityGovernor.STEP_DOWN_AFTER, 40)
        assertEquals(16, governor.backdropFps(PowerMode.Balanced))
    }
}
