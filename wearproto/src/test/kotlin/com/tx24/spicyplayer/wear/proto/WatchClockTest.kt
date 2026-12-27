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

    @Test fun `a phone that restarted is measured afresh`() {
        val sync = ClockSync()
        fun heard(atPhone: Long, wall: Long, watch: Long) = sync.onWallClock(WearClock("k", 0L, atPhone, wall, 1f, true, true, 0), watch, wall)
        heard(atPhone = 5_000_000, wall = 100_000_000, watch = 1_000_000)
        sync.onPong(sentWatchMs = 1_000_000, phoneMs = 5_000_010, receivedWatchMs = 1_000_020)
        assertEquals(4_000_000L, sync.offsetMs)
        // Two minutes on, the phone has been up for one: its clock starts from nothing.
        heard(atPhone = 60_000, wall = 100_120_000, watch = 1_120_000)
        assertEquals(-1_060_000L, sync.offsetMs)
        // Its first ping is slower than the ones before the restart, and still the one that counts.
        sync.onPong(sentWatchMs = 1_130_000, phoneMs = 70_100, receivedWatchMs = 1_130_200)
        assertEquals(-1_060_000L, sync.offsetMs)
        assertEquals(200L, sync.bestRttMs)
    }

    @Test fun `setting the phone's clock keeps what the pings measured`() {
        val sync = ClockSync()
        fun heard(atPhone: Long, wall: Long, watch: Long) = sync.onWallClock(WearClock("k", 0L, atPhone, wall, 1f, true, true, 0), watch, 100_000_000L + watch)
        heard(atPhone = 5_000_000, wall = 100_000_000, watch = 1_000_000)
        sync.onPong(sentWatchMs = 1_000_000, phoneMs = 5_000_010, receivedWatchMs = 1_000_020)
        // A minute on, and an hour ahead: the phone never restarted.
        heard(atPhone = 5_060_000, wall = 103_660_000, watch = 1_060_000)
        assertEquals(4_000_000L, sync.offsetMs)
        assertTrue(sync.measured)
    }

    @Test fun `a clock from before the phone restarted, read late, changes nothing`() {
        val sync = ClockSync()
        fun heard(atPhone: Long, wall: Long) = sync.onWallClock(WearClock("k", 0L, atPhone, wall, 1f, true, true, 0), 1_000_000L, 100_000_000L)
        heard(atPhone = 60_000, wall = 100_000_000)
        // Not measured yet, and then measured: neither gives way to the watch's kept copy.
        heard(atPhone = 5_000_000, wall = 99_000_000)
        assertEquals(-940_000L, sync.offsetMs)
        sync.onPong(sentWatchMs = 1_000_000, phoneMs = 60_010, receivedWatchMs = 1_000_020)
        heard(atPhone = 30_000, wall = 99_000_000)
        assertEquals(-940_000L, sync.offsetMs)
        assertTrue(sync.measured)
    }

    @Test fun `an answer held up from an earlier ping doesn't move the clock`() {
        val sync = ClockSync()
        sync.onPong(sentWatchMs = 0, phoneMs = 10_030, receivedWatchMs = 60)
        // Stamped 5 s ago and matched to a ping that left 4 ms before it came: the best round trip of all.
        sync.onPong(sentWatchMs = 18_000, phoneMs = 23_000, receivedWatchMs = 18_004)
        assertEquals(10_000L, sync.offsetMs)
        sync.onPong(sentWatchMs = 36_000, phoneMs = 46_025, receivedWatchMs = 36_050)
        assertEquals(10_000L, sync.offsetMs)
    }

    @Test fun `two answers that agree outweigh the ones before`() {
        val sync = ClockSync()
        sync.onPong(sentWatchMs = 0, phoneMs = 5_002, receivedWatchMs = 4)
        sync.onPong(sentWatchMs = 18_000, phoneMs = 28_030, receivedWatchMs = 18_060)
        assertEquals(5_000L, sync.offsetMs)
        sync.onPong(sentWatchMs = 36_000, phoneMs = 46_035, receivedWatchMs = 36_070)
        assertEquals(10_000L, sync.offsetMs)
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
