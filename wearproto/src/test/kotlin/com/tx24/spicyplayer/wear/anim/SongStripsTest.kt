package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongStripsTest {
    @Test fun `the next song is named near the end, and only while playing`() {
        assertFalse(SongStrips.nextShown(100_000L, 200_000L, playing = true, introducing = false))
        assertTrue(SongStrips.nextShown(175_000L, 200_000L, playing = true, introducing = false))
        assertFalse(SongStrips.nextShown(175_000L, 200_000L, playing = false, introducing = false))
    }

    @Test fun `and with the song's own name as it starts`() =
        assertTrue(SongStrips.nextShown(0L, 200_000L, playing = false, introducing = true))

    @Test fun `a jingle or a stream doesn't name it for its whole length`() {
        assertFalse(SongStrips.nextShown(20_000L, 40_000L, playing = true, introducing = false))
        assertFalse(SongStrips.nextShown(20_000L, 0L, playing = true, introducing = false))
    }
}
