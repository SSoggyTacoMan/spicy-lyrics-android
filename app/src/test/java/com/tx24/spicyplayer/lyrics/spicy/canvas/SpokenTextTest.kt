package com.tx24.spicyplayer.lyrics.spicy.canvas

import com.tx24.spicyplayer.lyrics.spicy.models.Word
import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenTextTest {
    private val words = listOf(
        Word("Hel", 0, 1, romanizedText = "a"),
        Word("lo", 1, 2, isPartOfWord = true, romanizedText = "b"),
        Word("there", 2, 3),
    )

    @Test fun syllablesJoinAndWordsAreSpaced() {
        assertEquals("Hello there", spokenText(words, romanized = false))
    }

    @Test fun theRomanizationShownIsRead() {
        assertEquals("ab there", spokenText(words, romanized = true))
    }
}
