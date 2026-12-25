package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.ClockThrottle.Send
import org.junit.Assert.assertEquals
import org.junit.Test

class ClockThrottleTest {
    private val throttle = ClockThrottle()

    private fun offer(positionMs: Long, nowMs: Long, playing: Boolean = true, key: String = "a", speed: Float = 1f) =
        throttle.offer(key, positionMs, speed, playing, nowMs)

    @Test fun steadyPlaybackIsOnlyStoredNowAndThen() {
        assertEquals(Send.LIVE_AND_STORED, offer(0, 1_000))
        assertEquals(Send.LIVE, offer(3_000, 4_000))
        assertEquals(Send.LIVE, offer(13_000, 14_000))
        assertEquals(Send.LIVE_AND_STORED, offer(60_000, 61_000))
    }

    @Test fun aChangeOfSongPlayStateOrSpeedIsStored() {
        offer(0, 1_000)
        assertEquals(Send.LIVE_AND_STORED, offer(1_000, 2_000, playing = false))
        assertEquals(Send.LIVE_AND_STORED, offer(1_000, 2_100))
        assertEquals(Send.LIVE_AND_STORED, offer(1_100, 2_200, speed = 1.25f))
        assertEquals(Send.LIVE_AND_STORED, offer(0, 2_300, key = "b", speed = 1.25f))
    }

    @Test fun aSeekIsStoredAndAnUnmovedReadingIsDropped() {
        offer(0, 1_000)
        assertEquals(Send.LIVE_AND_STORED, offer(45_000, 2_000))
        assertEquals(Send.LIVE_AND_STORED, offer(10_000, 3_000))
        offer(10_000, 4_000, playing = false)
        assertEquals(Send.NOTHING, offer(10_000, 5_000, playing = false))
        throttle.reset()
        assertEquals(Send.LIVE_AND_STORED, offer(10_000, 5_100, playing = false))
    }
}
