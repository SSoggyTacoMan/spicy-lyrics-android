package com.tx24.spicyplayer.wear.data

import com.tx24.spicyplayer.wear.data.WatchRepository.State
import com.tx24.spicyplayer.wear.proto.WearClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The settings screen follows the song, not the clock that ticks every 120 ms. */
class WatchRepositoryStateTest {
    private fun clock(positionMs: Long) = WearClock(
        key = "song",
        positionMs = positionMs,
        atPhoneMs = positionMs,
        phoneWallMs = 0L,
        speed = 1f,
        playing = true,
        canSeek = true,
        seq = positionMs,
    )

    @Test
    fun `forSettings ignores the clock and command errors`() {
        val a = State(connected = true, phoneKnown = true, clock = clock(1_000), commandError = "no")
        val b = a.copy(clock = clock(2_000), commandError = null)

        assertNotEquals(a, b)
        assertEquals(a.forSettings(), b.forSettings())
        assertNull(a.forSettings().clock)
        assertNull(a.forSettings().commandError)
    }

    @Test
    fun `forSettings keeps what the settings page shows`() {
        val state = State(connected = true, phoneOff = true, watchAccess = true, phoneKnown = true)
        val shown = state.forSettings()

        assertEquals(true, shown.connected)
        assertEquals(true, shown.phoneOff)
        assertEquals(true, shown.watchAccess)
        assertEquals(true, shown.phoneKnown)
    }
}
