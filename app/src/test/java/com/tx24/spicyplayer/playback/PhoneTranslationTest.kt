package com.tx24.spicyplayer.playback

import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.TimedLine
import com.tx24.spicyplayer.lyrics.TimedWord
import com.tx24.spicyplayer.translation.TranslationKey
import com.tx24.spicyplayer.translation.TranslationOrigin
import com.tx24.spicyplayer.translation.TranslationProvider
import com.tx24.spicyplayer.translation.TranslationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneTranslationTest {
    private val lyrics = LyricsState.Ready(
        lines = listOf(line("Hola", "Hi"), line("la la", "own"), line("mundo", null)),
        source = null,
        maker = null,
        uploader = null,
        songwriters = emptyList(),
    )

    private fun line(text: String, translation: String?) =
        TimedLine(0, 900, listOf(TimedWord(text, 0, 900, false)), translation = translation)

    private fun result(vararg texts: String?) = TranslationResult(
        key = TranslationKey("hash", "en", TranslationProvider.Google, null, false),
        detectedLanguage = "es",
        texts = texts.toList(),
        origins = texts.map { it?.let { TranslationOrigin.Google } },
    )

    @Test
    fun `the screen's translation replaces the lyrics' own, line by line`() {
        val translated = lyrics.withTranslation(result("*Hello*", null, "world"))
        assertEquals(listOf("Hello", null, "world"), translated.lines.map { it.translation })
        assertEquals(lyrics.lines.map { it.words }, translated.lines.map { it.words })
    }

    @Test
    fun `no translation, or one for other lines, leaves the lyrics as they are`() {
        assertSame(lyrics, lyrics.withTranslation(null))
        assertSame(lyrics, lyrics.withTranslation(result("one")))
    }
}
