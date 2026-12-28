package com.tx24.spicyplayer.ui.nowplaying

import com.tx24.spicyplayer.lyrics.LyricsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPageTurnTest {
    private fun lyrics(from: String) = LyricsState.Ready(emptyList(), source = null, maker = null, uploader = null, songwriters = emptyList(), provider = from)

    private val ready = LyricsPage("a", lyrics("test"))
    private val loading = LyricsPage("b", LyricsState.Loading)
    private val nextReady = LyricsPage("b", lyrics("test"))

    @Test
    fun `the last song's lyrics stay until they have faded, then the newest page comes in`() {
        val turn = LyricsPageTurn(ready)
        turn.offer(loading)
        assertTrue(turn.leaving)
        assertEquals(ready, turn.page)
        // The new lyrics are in before the old ones are gone: no loading page in between.
        turn.offer(nextReady)
        assertEquals(ready, turn.page)
        turn.turned()
        assertEquals(nextReady, turn.page)
        assertEquals(0f, turn.alpha)
        assertFalse(turn.leaving)
    }

    @Test
    fun `lyrics on their way out hold still`() {
        val turn = LyricsPageTurn(ready)
        assertEquals(90_000L, turn.timeMs("a") { 90_000L })
        turn.offer(loading)
        assertEquals(90_000L, turn.timeMs("b") { 12L })
        turn.turned()
        assertEquals(12L, turn.timeMs("b") { 12L })
    }

    @Test
    fun `a song that comes straight back stays`() {
        val turn = LyricsPageTurn(ready)
        turn.offer(LyricsPage(null, LyricsState.Idle))
        assertTrue(turn.leaving)
        turn.offer(ready)
        assertFalse(turn.leaving)
        assertEquals(ready, turn.page)
        assertEquals(1f, turn.alpha)
    }

    @Test
    fun `a better pick for the same song swaps in place`() {
        val turn = LyricsPageTurn(ready)
        val better = ready.copy(lyrics = lyrics("better"))
        turn.offer(better)
        assertEquals(better, turn.page)
        assertEquals(1f, turn.alpha)
    }

    @Test
    fun `lyrics that arrive on the loading page fade in`() {
        val turn = LyricsPageTurn(loading)
        turn.alpha = 1f
        turn.offer(nextReady)
        assertEquals(nextReady, turn.page)
        assertEquals(0f, turn.alpha)
    }
}
