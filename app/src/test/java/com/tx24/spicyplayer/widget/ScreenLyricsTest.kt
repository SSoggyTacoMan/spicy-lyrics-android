package com.tx24.spicyplayer.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScreenLyricsTest {
    @Test
    fun `a song's lyrics are there again each time it's followed anew`() {
        val screen = ScreenLyrics<String>()
        screen.keep("a", "words")
        assertEquals("words", screen.of("a"))
        assertEquals("words", screen.of("a"))
    }

    @Test
    fun `another song gets none of them`() {
        val screen = ScreenLyrics<String>()
        assertNull(screen.of("a"))
        screen.keep("a", "words")
        assertNull(screen.of("b"))
    }

    @Test
    fun `they end with the song, picked for one play as they may be`() {
        val screen = ScreenLyrics<String>()
        screen.keep("a", "words")
        assertNull(screen.of("b"))
        assertNull(screen.of("a"))
    }

    @Test
    fun `the newest are the ones kept`() {
        val screen = ScreenLyrics<String>()
        screen.keep("a", "words")
        screen.keep("a", "better words")
        assertEquals("better words", screen.of("a"))
        screen.keep("b", "others")
        assertNull(screen.of("a"))
    }
}
