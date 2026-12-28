package com.tx24.spicyplayer.wear.settings

import com.tx24.spicyplayer.wear.anim.PowerMode

/** How big the words are drawn. [scale] multiplies the size the screen would give them. */
enum class TextSize(val label: String, val scale: Float) {
    Small("Small", 0.82f),
    Medium("Medium", 1f),
    Large("Large", 1.16f),
    Huge("Huge", 1.32f),
    Giant("Giant", 1.5f),
}

enum class Alignment(val label: String) {
    Start("Left"),
    Center("Centred"),
    End("Right"),
}

enum class BackgroundStyle(val label: String) {
    /** The phone's Kawarp background, run on the watch from a still of the cover. */
    Kawarp("Kawarp"),
    Cover("Still cover"),
    Song("Song colours"),
    Black("Black"),
}

/** How much room a line leaves under it before the next one. */
enum class LineSpacing(val label: String, val scale: Float) {
    Compact("Compact", 0.72f),
    Normal("Normal", 1.05f),
    Airy("Airy", 1.4f),
}

/** How many lines show at once: the one being sung, and how many around it. */
enum class LinesShown(val label: String, val beside: Int) {
    One("Just the line", 0),
    Three("Three lines", 1),
    Five("Five lines", 2),
}

/** How much of the motion the watch draws: all of it, all but the halos, or none. */
enum class EffectLevel(val label: String) {
    Full("Full"),
    Lite("Lite"),
    None("None"),
}

/** Which of the phone's renderers the watch follows. */
enum class MotionStyle(val label: String) {
    Bloom("Bloom"),
    Spring("Spring"),
}

/** Where the pronunciation goes, if it is shown at all. */
enum class RomanizationMode(val label: String) {
    Off("Off"),
    Under("Under each line"),
    Replace("Replace the line"),
}

enum class TranslationMode(val label: String) {
    Off("Off"),
    Under("Under each line"),
    Replace("Replace the line"),
}

/** How wide the lyric column is: a narrower column wraps sooner and reads larger. */
enum class LineWidth(val label: String, val scale: Float) {
    Narrow("Narrow", 0.88f),
    Normal("Normal", 1f),
    Wide("Wide", 1.1f),
}

/** Which typeface the lyrics are drawn in. */
enum class FontChoice(val label: String) {
    Bundled("Spicy"),
    /** The watch's own. */
    System("System"),
    /** The font picked on the phone, sent over; [Bundled] until it has come. */
    Phone("From phone"),
}

/** Where the app's one bright colour comes from. */
enum class AccentStyle(val label: String) {
    Song("Song's colours"),
    Watch("Watch theme"),
    Mono("Monochrome"),
}

/** How far the background steps back from the words. */
enum class BackgroundDim(val label: String, val alpha: Float) {
    Subtle("Subtle", 0.30f),
    Normal("Normal", 0.42f),
    Strong("Strong", 0.56f),
}

/**
 * A setting the phone can set for the watch: [key] is the watch's own preference key and names it
 * on the wire, [default] what a new install starts with. Values travel as text, so a build that
 * doesn't know a setting, or one of its values, leaves it alone.
 */
class LookSetting<T : Any> internal constructor(
    val key: String,
    val default: T,
    private val write: (T) -> String,
    private val read: (String) -> T?,
) {
    val encodedDefault: String get() = write(default)
    fun encode(value: T): String = write(value)
    /** Null for a value this build doesn't know. */
    fun decode(text: String): T? = read(text)
}

/** Every setting the phone and the watch share. The lyric delay is the watch's own nudge, on top of the phone's. */
object LookSettings {
    val textSize = choice("text_size", TextSize.Medium)
    val alignment = choice("alignment", Alignment.Center)
    val lineWidth = choice("line_width", LineWidth.Normal)
    val lineSpacing = choice("line_spacing", LineSpacing.Normal)
    val linesShown = choice("lines_shown", LinesShown.Three)
    val font = choice("font", FontChoice.Bundled)
    val motionStyle = choice("motion_style", MotionStyle.Bloom)
    val effects = choice("effects", EffectLevel.Full)
    val glow = switch("glow", true)
    val fadePrevious = switch("fade_previous", true)
    val interludeDots = switch("interlude_dots", true)
    val romanizationMode = choice("romanization_mode", RomanizationMode.Under)
    val translationMode = choice("translation_mode", TranslationMode.Under)
    val backgroundVocals = switch("background_vocals", true)
    val background = choice("background", BackgroundStyle.Kawarp)
    val backgroundDim = choice("background_dim", BackgroundDim.Normal)
    val motion = switch("motion", true)
    val delayMs = LookSetting("delay_ms", 0, Int::toString) { it.toIntOrNull()?.takeIf { ms -> ms in DELAY_RANGE } }
    val accent = choice("accent", AccentStyle.Song)
    val distanceBlur = switch("distance_blur", false)
    val followFontScale = switch("follow_font_scale", false)
    val powerMode = choice("power_mode", PowerMode.Smooth)
    val tapToSeek = switch("tap_to_seek", true)
    val haptics = switch("haptics", true)
    val keepScreenOn = switch("keep_screen_on", true)
    /** The lyrics glide from line to line; off, each line fades in where it stands. */
    val smoothScrolling = switch("smooth_scrolling", true)
    /** The song's name and cover, over the lyrics for a moment as it starts. */
    val songStrip = switch("song_strip", true)
    /** What plays next, over the lyrics as the song ends. */
    val nextStrip = switch("next_strip", true)
    /** Keeps a way back to the lyrics on the watch face while a song plays. */
    val onWatchFace = switch("on_watch_face", true)

    val DELAY_RANGE get() = -1_000..1_000

    val all: List<LookSetting<*>> = listOf(
        textSize, alignment, lineWidth, lineSpacing, linesShown, font, motionStyle, effects, glow, fadePrevious, interludeDots,
        romanizationMode, translationMode, backgroundVocals, background, backgroundDim, motion, delayMs, haptics, keepScreenOn,
        accent, distanceBlur, followFontScale, powerMode, tapToSeek, smoothScrolling, songStrip, nextStrip, onWatchFace,
    )

    fun byKey(key: String): LookSetting<*>? = all.firstOrNull { it.key == key }

    private inline fun <reified T : Enum<T>> choice(key: String, default: T) =
        LookSetting(key, default, { it.name }) { text -> enumValues<T>().firstOrNull { it.name == text } }

    private fun switch(key: String, default: Boolean) = LookSetting(key, default, Boolean::toString, String::toBooleanStrictOrNull)
}

/** Values for some of the [LookSettings], by key; one that isn't there is the watch's default. */
data class WatchLook(val values: Map<String, String> = emptyMap()) {
    operator fun <T : Any> get(setting: LookSetting<T>): T = values[setting.key]?.let(setting::decode) ?: setting.default

    fun has(setting: LookSetting<*>): Boolean = setting.key in values

    /** With [setting] at [value], or without it for null. */
    fun <T : Any> with(setting: LookSetting<T>, value: T?): WatchLook =
        WatchLook(if (value == null) values - setting.key else values + (setting.key to setting.encode(value)))

    /** This, with [over]'s values in place of its own. */
    fun plus(over: WatchLook): WatchLook = WatchLook(values + over.values)
}
