package com.tx24.spicyplayer.playback

import com.tx24.spicyplayer.remote.Following
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OutdatedSpotifyTest {
    @Test fun spotifyPlayingOnThisPhoneCounts() = assertFalse(outdatedSpotify(relayed = false, active = true, sameSong = false))

    @Test fun anOldSongLeftPausedDoesNot() = assertTrue(outdatedSpotify(relayed = false, active = false, sameSong = false))

    @Test fun theSongJustPausedOnThisPhoneCounts() = assertFalse(outdatedSpotify(relayed = false, active = false, sameSong = true))

    @Test fun aMirrorOfAnotherDeviceNeverDoes() {
        assertTrue(outdatedSpotify(relayed = true, active = true, sameSong = true))
        assertTrue(outdatedSpotify(relayed = true, active = false, sameSong = false))
    }

    @Test fun aSongPausedHereWaitsForTheServersToCatchUp() =
        assertEquals(8_000L, catchUpGraceMs("com.spotify.music", relayed = false, songId = "a", servers = Following("a")))

    @Test fun otherwiseTheUsualGraceApplies() {
        assertNull(catchUpGraceMs("com.spotify.music", relayed = false, songId = "a", servers = Following("b")))
        assertNull(catchUpGraceMs("com.spotify.music", relayed = false, songId = null, servers = Following(null)))
        assertNull(catchUpGraceMs("com.spotify.music", relayed = false, songId = "a", servers = null))
        assertNull(catchUpGraceMs("com.spotify.music", relayed = true, songId = "a", servers = Following("a")))
        assertNull(catchUpGraceMs("other.player", relayed = false, songId = "a", servers = Following("a")))
    }

    @Test fun onlyTheAppsOwnRemoteSessionIsItsBridge() {
        val own = "com.tx24.spicyplayer.next.remote"
        assertTrue(isOwnBridge(own, own, relayed = true))
        assertFalse(isOwnBridge(own, own, relayed = false))
        assertFalse(isOwnBridge("com.spotify.music", own, relayed = true))
        assertFalse(isOwnBridge(null, own, relayed = true))
    }
}
