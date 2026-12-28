package com.tx24.spicyplayer.wear.data

import com.tx24.spicyplayer.wear.proto.WearCommandType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ButtonPressesTest {
    private val button = ButtonPresses()

    private fun pressed(vararg atMs: Long): WearCommandType? {
        atMs.forEach(button::press)
        return button.settled()
    }

    @Test
    fun `one press plays, two skip on, three go back`() {
        assertEquals(WearCommandType.PLAY_PAUSE, pressed(1_000L))
        assertEquals(WearCommandType.NEXT, pressed(5_000L, 5_200L))
        assertEquals(WearCommandType.PREVIOUS, pressed(9_000L, 9_200L, 9_400L))
        assertEquals(WearCommandType.PREVIOUS, pressed(15_000L, 15_100L, 15_200L, 15_300L))
    }

    @Test
    fun `presses far apart are separate`() {
        assertEquals(WearCommandType.PLAY_PAUSE, pressed(1_000L, 2_000L))
        assertNull(button.settled())
    }
}
