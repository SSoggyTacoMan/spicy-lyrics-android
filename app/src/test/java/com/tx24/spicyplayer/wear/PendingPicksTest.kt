package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.settings.WatchLook
import org.junit.Assert.assertEquals
import org.junit.Test

class PendingPicksTest {
    private fun look(vararg values: Pair<String, String>) = WatchLook(mapOf(*values))

    @Test
    fun `a report from before the pick doesn't undo it`() {
        val picks = PendingPicks(holdMs = 4_000L)
        picks.set(mapOf("background" to "Black"), nowMs = 1_000L)
        assertEquals(look("background" to "Black", "glow" to "true"), picks.over(look("background" to "Cover", "glow" to "true"), 1_200L))
    }

    @Test
    fun `once the watch agrees, what's changed on it counts`() {
        val picks = PendingPicks(holdMs = 4_000L)
        picks.set(mapOf("background" to "Black"), nowMs = 1_000L)
        picks.over(look("background" to "Black"), 1_500L)
        assertEquals(look("background" to "Song"), picks.over(look("background" to "Song"), 1_600L))
    }

    @Test
    fun `a pick the watch never took is let go`() {
        val picks = PendingPicks(holdMs = 4_000L)
        picks.set(mapOf("background" to "Black"), nowMs = 1_000L)
        assertEquals(look("background" to "Cover"), picks.over(look("background" to "Cover"), 5_000L))
    }
}
