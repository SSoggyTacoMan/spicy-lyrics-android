package com.tx24.spicyplayer.wear.ui.lyrics

import com.tx24.spicyplayer.wear.proto.WearLine
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearWord
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

/** A song is measured once, however often the phone says its lyrics. */
class LyricsStageTest {
    private fun lyrics(key: String = "song", word: String = "hello") = WearLyrics(
        key = key,
        status = WearStatus.READY,
        lines = listOf(WearLine(startMs = 0L, endMs = 1_000L, words = listOf(WearWord(text = word, startMs = 0L, endMs = 1_000L, attached = false)))),
    )

    @Test
    fun `the same lyrics said again keep their timeline`() {
        val stage = LyricsStage()
        val first = stage.timeline(lyrics(), backgroundVocals = true)
        assertSame(first, stage.timeline(lyrics(), backgroundVocals = true))
        assertSame(first, stage.timeline(lyrics(), backgroundVocals = true))
    }

    @Test
    fun `other words or another song get their own`() {
        val stage = LyricsStage()
        val first = stage.timeline(lyrics(), backgroundVocals = true)
        val corrected = stage.timeline(lyrics(word = "hallo"), backgroundVocals = true)
        assertNotSame(first, corrected)
        assertNotSame(corrected, stage.timeline(lyrics(key = "next", word = "hallo"), backgroundVocals = true))
    }
}
