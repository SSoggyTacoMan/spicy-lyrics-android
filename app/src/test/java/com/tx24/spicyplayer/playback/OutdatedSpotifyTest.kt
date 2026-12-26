package com.tx24.spicyplayer.playback

import org.junit.Assert.assertFalse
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
}
