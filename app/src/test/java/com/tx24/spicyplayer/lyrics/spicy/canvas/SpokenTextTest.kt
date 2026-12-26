package com.tx24.spicyplayer.lyrics.spicy.canvas

import com.tx24.spicyplayer.lyrics.spicy.models.FooterLine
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

    @Test fun creditsReadWithTheirPeople() {
        val maker = FooterLine("Made by @ana", FooterLine.Kind.CONTRIBUTOR)
        assertEquals(
            "Written by: Bo. Community lyrics, Made by @ana",
            spokenCredits(listOf(FooterLine("Written by: Bo", FooterLine.Kind.WRITERS), FooterLine("Community lyrics", FooterLine.Kind.COMMUNITY, parts = listOf(maker)))),
        )
    }

    @Test fun theRomanizationShownIsRead() {
        assertEquals("ab there", spokenText(words, romanized = true))
    }

    @Test fun aLineWithOnlyRomanizationIsReadByIt() {
        val only = listOf(Word("", 0, 1, romanizedText = "sora"), Word("", 1, 2, romanizedText = "wa"))
        assertEquals("sora wa", spokenText(only, romanized = false))
    }
}
