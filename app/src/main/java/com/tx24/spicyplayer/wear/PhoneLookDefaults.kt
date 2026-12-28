package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.FontChoice
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TextSize
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WatchLook
import kotlin.math.abs

/**
 * The watch's look as the phone's own settings suggest it. Read from the stored `ui` preferences
 * rather than their defaults: a setting nobody has touched on the phone says nothing about the
 * wrist, so it's left to the watch's own default. No Android code.
 */
internal object PhoneLookDefaults {
    /** The `ui` settings this reads: a change to another needs nothing sent. */
    val KEYS = setOf(
        "romanize", "romanizationMode", "translationMode", "rendererStyle", "minimalLyricsMode", "lyricsSizePortrait",
        "lyricsFont", "systemFont", "glow", "backgroundType", "staticBackground", "touchHaptics", "keepScreenOn",
        "smoothScrolling",
        // The font file itself, which a look with the phone's font goes with.
        "customFontFile", "customFontName",
    )

    /** [canSendFont]: a font is picked and small enough to send. */
    fun of(ui: Map<String, *>, canSendFont: Boolean): WatchLook = WatchLook()
        .with(LookSettings.romanizationMode, romanization(ui))
        .with(
            LookSettings.translationMode,
            when (ui["translationMode"]) {
                "UnderLine" -> TranslationMode.Under
                "Replace" -> TranslationMode.Replace
                else -> null
            },
        )
        .with(LookSettings.motionStyle, MotionStyle.entries.firstOrNull { it.name == ui["rendererStyle"] })
        .with(LookSettings.fadePrevious, ui["minimalLyricsMode"] as? Boolean)
        .with(LookSettings.glow, ui["glow"] as? Boolean)
        .with(LookSettings.textSize, (ui["lyricsSizePortrait"] as? Int)?.let { percent -> TextSize.entries.minBy { abs(it.scale - percent / 100f) } })
        .with(
            LookSettings.font,
            when (ui["lyricsFont"]) {
                "Default" -> FontChoice.Bundled
                "System" -> FontChoice.System
                "Custom" -> FontChoice.Phone.takeIf { canSendFont }
                // Before there was a choice of font there was a switch for the system's.
                null -> FontChoice.System.takeIf { ui["systemFont"] == true }
                else -> null
            },
        )
        .with(
            LookSettings.background,
            when (ui["backgroundType"]) {
                "Default", "Legacy" -> BackgroundStyle.Kawarp
                "Auto", "ArtistHeader", "CoverArt" -> BackgroundStyle.Cover
                "Color", "Custom" -> BackgroundStyle.Song
                else -> null
            },
        )
        .with(LookSettings.motion, (ui["staticBackground"] as? Boolean)?.not())
        .with(LookSettings.haptics, ui["touchHaptics"] as? Boolean)
        .with(LookSettings.keepScreenOn, ui["keepScreenOn"] as? Boolean)
        .with(LookSettings.smoothScrolling, ui["smoothScrolling"] as? Boolean)

    private fun romanization(ui: Map<String, *>): RomanizationMode? {
        if (ui["romanize"] == false) return RomanizationMode.Off
        return when (ui["romanizationMode"]) {
            "UnderLine" -> RomanizationMode.Under
            "Replace" -> RomanizationMode.Replace
            else -> if (ui["romanize"] == true) RomanizationMode.Under else null
        }
    }
}
