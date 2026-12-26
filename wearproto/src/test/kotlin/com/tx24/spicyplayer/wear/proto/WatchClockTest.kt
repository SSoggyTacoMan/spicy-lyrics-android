package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchClockTest {
    private fun clock(position: Long, atPhone: Long, playing: Boolean = true, seq: Long = 0) =
        WearClock("k", position, atPhone, 0L, 1f, playing, true, seq)

    @Test fun pingPicksShortestRoundTrip() {
        val sync = ClockSync()
        // Phone is 10_000 ahead. First ping slow and lopsided, second fast.
        sync.onPong(sentWatchMs = 0, phoneMs = 10_400, receivedWatchMs = 500)
        sync.onPong(sentWatchMs = 1_000, phoneMs = 11_020, receivedWatchMs = 1_040)
        assertEquals(10_000L, sync.offsetMs)
        assertEquals(40L, sync.bestRttMs)
    }

    @Test fun followsThePhone() {
        val watch = WatchClock()
        watch.update(clock(5_000, atPhone = 20_000), offset = 10_000, nowMs = 10_000)
        assertEquals(5_000L, watch.positionAt(10_000))
        assertEquals(6_500L, watch.positionAt(11_500))
    }

    @Test fun smallDriftEasesIn() {
        val watch = WatchClock()
        watch.update(clock(5_000, atPhone = 20_000), offset = 10_000, nowMs = 10_000)
        // Phone says we're 100 ms behind.
        watch.update(clock(6_100, atPhone = 21_000, seq = 1), offset = 10_000, nowMs = 11_000)
        assertEquals(6_000L, watch.positionAt(11_000))
        val mid = watch.positionAt(11_175)
        assertTrue("$mid", mid in 6_220..6_230)
        assertEquals(6_100L + 400, watch.positionAt(11_400))
    }

    @Test fun seekSnaps() {
        val watch = WatchClock()
        watch.update(clock(5_000, atPhone = 20_000), offset = 10_000, nowMs = 10_000)
        watch.update(clock(60_000, atPhone = 21_000, seq = 1), offset = 10_000, nowMs = 11_000)
        assertEquals(60_000L, watch.positionAt(11_000))
    }

    @Test fun pausedHolds() {
        val watch = WatchClock()
        watch.update(clock(5_000, atPhone = 20_000, playing = false), offset = 10_000, nowMs = 10_000)
        assertEquals(5_000L, watch.positionAt(30_000))
    }

    @Test fun anOlderStampDoesNotSupersede() {
        fun stamped(at: Long, seq: Long, boot: Long = 1_000_000L, key: String = "k") = WearClock(key, 0L, at, boot + at, 1f, true, true, seq)
        val current = stamped(50_000, seq = 9)
        assertTrue(current.supersedes(null))
        assertTrue(stamped(54_000, seq = 10).supersedes(current))
        assertTrue(!stamped(46_000, seq = 8).supersedes(current))
        // The same clock by its other road, and one stamped in the same millisecond.
        assertTrue(!current.supersedes(current))
        assertTrue(stamped(50_000, seq = 10).supersedes(current))
        // The phone app restarted: its count starts over, its boot clock doesn't.
        assertTrue(stamped(60_000, seq = 1).supersedes(current))
        // The last song's clock, late.
        assertTrue(!stamped(49_000, seq = 8, key = "old").supersedes(current))
        // The phone rebooted: a small boot clock, but a later wall clock.
        assertTrue(stamped(5_000, seq = 1, boot = 9_000_000L).supersedes(current))
        assertTrue(!current.supersedes(stamped(5_000, seq = 1, boot = 9_000_000L)))
    }

    @Test fun anOpenWatchOutlivesAMissedHeartbeat() {
        assertTrue(WearProtocol.OPEN_FOR_MS > 2 * WearProtocol.HEARTBEAT_MS)
        // And a watch from before the shorter heartbeat, which pings every 30 s.
        assertTrue(WearProtocol.OPEN_FOR_MS > 30_000L)
    }
}
