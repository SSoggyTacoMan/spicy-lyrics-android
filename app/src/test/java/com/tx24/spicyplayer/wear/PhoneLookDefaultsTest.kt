package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.network.data.ProviderAttempt
import com.tx24.spicyplayer.network.data.ProviderAttemptOutcome
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.FontChoice
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TextSize
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WatchLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PhoneLookDefaultsTest {
    private fun of(vararg ui: Pair<String, Any>, font: Boolean = false) = PhoneLookDefaults.of(mapOf(*ui), canSendFont = font)

    @Test
    fun `a phone nobody has set up says nothing about the watch`() {
        assertEquals(WatchLook(), of("introDone" to true, "appIcon" to "Pride"))
    }

    @Test
    fun `what was chosen on the phone carries over`() {
        val look = of(
            "romanize" to true, "romanizationMode" to "Replace", "translationMode" to "UnderLine", "rendererStyle" to "Spring",
            "lyricsSizePortrait" to 130, "backgroundType" to "CoverArt", "staticBackground" to true, "touchHaptics" to false,
        )
        assertEquals(RomanizationMode.Replace, look[LookSettings.romanizationMode])
        assertEquals(TranslationMode.Under, look[LookSettings.translationMode])
        assertEquals(MotionStyle.Spring, look[LookSettings.motionStyle])
        assertEquals(TextSize.Huge, look[LookSettings.textSize])
        assertEquals(BackgroundStyle.Cover, look[LookSettings.background])
        assertEquals(false, look[LookSettings.motion])
        assertEquals(false, look[LookSettings.haptics])
    }

    @Test
    fun `romanization switched off wins over where it would go`() {
        assertEquals(RomanizationMode.Off, of("romanize" to false, "romanizationMode" to "Replace")[LookSettings.romanizationMode])
    }

    @Test
    fun `the phone's font goes only when it can be sent`() {
        assertEquals(FontChoice.Phone, of("lyricsFont" to "Custom", font = true)[LookSettings.font])
        assertFalse(of("lyricsFont" to "Custom", font = false).has(LookSettings.font))
        assertEquals(FontChoice.System, of("lyricsFont" to "System")[LookSettings.font])
        // The switch from before there was a choice, until one is made.
        assertEquals(FontChoice.System, of("systemFont" to true)[LookSettings.font])
        assertEquals(FontChoice.Bundled, of("systemFont" to true, "lyricsFont" to "Default")[LookSettings.font])
    }

    @Test
    fun `a value of another type or an unknown name is as good as unset`() {
        assertEquals(WatchLook(), of("romanize" to "yes", "lyricsSizePortrait" to "big", "rendererStyle" to "Wobble", "backgroundType" to 3))
    }

    @Test
    fun `the settings read are the ones whose change is noticed`() {
        val read = mutableSetOf<String>()
        val spy = object : AbstractMap<String, Any>() {
            override val entries: Set<Map.Entry<String, Any>> = emptySet()
            override fun get(key: String): Any? = null.also { read += key }
        }
        PhoneLookDefaults.of(spy, canSendFont = true)
        assertEquals(emptySet<String>(), read - PhoneLookDefaults.KEYS)
    }

    @Test
    fun `a lookup counts the sources it asked, not the ones left out`() {
        fun attempt(outcome: ProviderAttemptOutcome) = ProviderAttempt("s", outcome)
        val attempts = listOf(
            ProviderAttemptOutcome.MISS, ProviderAttemptOutcome.PENDING, ProviderAttemptOutcome.PENDING,
            ProviderAttemptOutcome.DISABLED, ProviderAttemptOutcome.SKIPPED, ProviderAttemptOutcome.COOLING_DOWN,
        ).map(::attempt)
        assertEquals(1 to 3, WatchPayloads.sources(attempts))
    }
}
