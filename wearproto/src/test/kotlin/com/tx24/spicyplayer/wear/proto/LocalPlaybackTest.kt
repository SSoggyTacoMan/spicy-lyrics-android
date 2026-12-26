package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalPlaybackTest {
    private fun session(
        id: String,
        playing: Boolean,
        updatedAtMs: Long = 1_000,
        title: String = "Song $id",
        artist: String = "Artist",
        packageName: String = "com.spotify.music",
    ) = WatchSession(
        id = id, packageName = packageName, playerName = "Spotify",
        title = title, artist = artist, album = "", durationMs = 200_000,
        playing = playing, positionMs = 10_000, updatedAtMs = updatedAtMs, speed = 1f, canSeek = true,
    )

    @Test fun noSessionsFollowsThePhone() {
        assertEquals(LocalPlayback.Pick(WatchSource.PHONE, null), LocalPlayback.pick(emptyList(), null, phonePlaying = false))
    }

    @Test fun aPlayingWatchSessionBeatsThePhone() {
        val watch = session("a", playing = true)
        val pick = LocalPlayback.pick(listOf(watch), null, phonePlaying = true)
        assertEquals(WatchSource.WATCH, pick.source)
        assertEquals(watch, pick.session)
    }

    @Test fun thePhonesMirroredSessionIsNeverFollowedAsTheWatchs() {
        LocalPlayback.PHONE_MIRRORS.forEach { mirror ->
            val mirrored = session("m", playing = true, packageName = mirror)
            assertEquals(LocalPlayback.Pick(WatchSource.PHONE, null), LocalPlayback.pick(listOf(mirrored), null, phonePlaying = false))
            assertEquals(LocalPlayback.Pick(WatchSource.PHONE, null), LocalPlayback.pick(listOf(mirrored), "m", phonePlaying = false))
        }
        val own = session("a", playing = true)
        val mirrored = session("m", playing = true, updatedAtMs = 9_000, packageName = "com.samsung.android.wearable.media.sessions")
        assertEquals(own, LocalPlayback.pick(listOf(mirrored, own), null, phonePlaying = true).session)
    }

    @Test fun aPausedWatchSessionNotFollowedLeavesThePhone() {
        val pick = LocalPlayback.pick(listOf(session("a", playing = false)), null, phonePlaying = false)
        assertEquals(WatchSource.PHONE, pick.source)
    }

    @Test fun theFollowedWatchSessionHoldsWhilePausedAndThePhoneIsQuiet() {
        val paused = session("a", playing = false)
        val pick = LocalPlayback.pick(listOf(paused), "a", phonePlaying = false)
        assertEquals(WatchSource.WATCH, pick.source)
        assertEquals(paused, pick.session)
    }

    @Test fun thePhonePlayingTakesOverFromAPausedWatchSession() {
        val pick = LocalPlayback.pick(listOf(session("a", playing = false)), "a", phonePlaying = true)
        assertEquals(WatchSource.PHONE, pick.source)
        assertNull(pick.session)
    }

    @Test fun theFollowedOneWinsAmongSeveralPlaying() {
        val followed = session("a", playing = true, updatedAtMs = 100)
        val newer = session("b", playing = true, updatedAtMs = 900)
        assertEquals(followed, LocalPlayback.pick(listOf(newer, followed), "a", phonePlaying = false).session)
        assertEquals(newer, LocalPlayback.pick(listOf(followed, newer), null, phonePlaying = false).session)
    }

    @Test fun aGoneSessionFallsBackToThePhone() {
        val pick = LocalPlayback.pick(listOf(session("b", playing = false)), "a", phonePlaying = false)
        assertEquals(WatchSource.PHONE, pick.source)
    }

    @Test fun keyIsTheLookupKeyOrNullWithoutNames() {
        assertEquals(WearLookup.key("Song a", "Artist"), session("a", true).key)
        assertNull(session("a", true, artist = " ").key)
        assertNull(session("a", true, title = "").key)
    }

    @Test fun trackCarriesTheSessionsSong() {
        val track = session("a", true).track()
        assertEquals(WearLookup.key("Song a", "Artist"), track.key)
        assertEquals("Spotify", track.playerName)
        assertEquals(200_000L, track.durationMs)
    }

    @Test fun localClockRunsOnTheWatchsOwnTime() {
        val clock = WatchClock()
        // Reported at 10 s when the watch's clock read 1 s; with no offset, 500 ms later it's at 10.5 s.
        clock.update(session("a", playing = true, updatedAtMs = 1_000).clock(seq = 1), offset = 0L, nowMs = 1_000)
        assertEquals(10_500L, clock.positionAt(1_500))
    }

    @Test fun pausedLocalClockHolds() {
        val clock = WatchClock()
        clock.update(session("a", playing = false, updatedAtMs = 1_000).clock(seq = 1), offset = 0L, nowMs = 1_000)
        assertEquals(10_000L, clock.positionAt(60_000))
        assertEquals(0f, session("a", playing = false).clock(1).speed)
    }

    @Test fun aSmallLocalCorrectionIsEased() {
        val clock = WatchClock()
        clock.update(session("a", playing = true, updatedAtMs = 0).clock(1), 0L, 0L)
        // The next report puts the song 100 ms behind where the clock had it.
        val next = session("a", playing = true, updatedAtMs = 1_000).copy(positionMs = 10_900).clock(2)
        clock.update(next, 0L, 1_000)
        assertEquals(11_000L, clock.positionAt(1_000))
        assertEquals(10_900L + 350L, clock.positionAt(1_350))
    }

    @Test fun unknownPositionStartsAtZero() {
        assertEquals(0L, session("a", true).copy(positionMs = -1).clock(1).positionMs)
    }
}
