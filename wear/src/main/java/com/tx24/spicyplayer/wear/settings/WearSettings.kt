package com.tx24.spicyplayer.wear.settings

import android.content.Context
import android.content.SharedPreferences
import com.tx24.spicyplayer.wear.anim.PowerMode
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

/** How big the words are drawn. [scale] multiplies the size the screen would give them. */
internal enum class TextSize(val label: String, val scale: Float) {
    Small("Small", 0.82f),
    Medium("Medium", 1f),
    Large("Large", 1.16f),
    Huge("Huge", 1.32f),
    Giant("Giant", 1.5f),
}

internal enum class Alignment(val label: String) {
    Start("Left"),
    Center("Centred"),
    End("Right"),
}

internal enum class BackgroundStyle(val label: String) {
    /** The phone's Kawarp background, run on the watch from a still of the cover. */
    Kawarp("Kawarp"),
    Cover("Still cover"),
    Song("Song colours"),
    Black("Black"),
}

/** How much room a line leaves under it before the next one. */
internal enum class LineSpacing(val label: String, val scale: Float) {
    Compact("Compact", 0.62f),
    Normal("Normal", 0.88f),
    Airy("Airy", 1.15f),
}

/** How many lines show at once: the one being sung, and how many around it. */
internal enum class LinesShown(val label: String, val beside: Int) {
    One("Just the line", 0),
    Three("Three lines", 1),
    Five("Five lines", 2),
}

/** How much of the motion the watch draws: all of it, all but the halos, or none. */
internal enum class EffectLevel(val label: String) {
    Full("Full"),
    Lite("Lite"),
    None("None"),
}

/** Which of the phone's renderers the watch follows. */
/** Where the app's one bright colour comes from. */
internal enum class AccentStyle(val label: String) {
    Song("Song's colours"),
    Watch("Watch theme"),
    Mono("Monochrome"),
}

internal enum class MotionStyle(val label: String) {
    Bloom("Bloom"),
    Spring("Spring"),
}

/** Where the pronunciation goes, if it is shown at all. */
internal enum class RomanizationMode(val label: String) {
    Off("Off"),
    Under("Under each line"),
    Replace("Replace the line"),
}

internal enum class TranslationMode(val label: String) {
    Off("Off"),
    Under("Under each line"),
    Replace("Replace the line"),
}

/** How wide the lyric column is: a narrower column wraps sooner and reads larger. */
internal enum class LineWidth(val label: String, val scale: Float) {
    Narrow("Narrow", 0.88f),
    Normal("Normal", 1f),
    Wide("Wide", 1.1f),
}

/** Which typeface the lyrics are drawn in: the bundled one, or the watch's own. */
internal enum class FontChoice(val label: String) {
    Bundled("Spicy"),
    System("System"),
}

/** How far the background steps back from the words. */
internal enum class BackgroundDim(val label: String, val alpha: Float) {
    Subtle("Subtle", 0.30f),
    Normal("Normal", 0.42f),
    Strong("Strong", 0.56f),
}

/** What a new install starts with; the settings screen marks the rows that differ. */
internal object Defaults {
    val textSize = TextSize.Medium
    val alignment = Alignment.Center
    val background = BackgroundStyle.Kawarp
    val effects = EffectLevel.Full
    val motionStyle = MotionStyle.Bloom
    val accent = AccentStyle.Song
    val lineSpacing = LineSpacing.Normal
    val linesShown = LinesShown.Three
    val lineWidth = LineWidth.Normal
    val font = FontChoice.Bundled
    val backgroundDim = BackgroundDim.Normal
    val romanizationMode = RomanizationMode.Under
    val translationMode = TranslationMode.Under
    const val backgroundVocals = true
    const val interludeDots = true
    const val glow = true
    const val distanceBlur = false
    const val fadePrevious = true
    const val keepScreenOn = true
    const val tapToSeek = true
    const val haptics = true
    const val delayMs = 0
    val powerMode = PowerMode.Smooth
    const val motion = true
    const val followFontScale = false
}

/**
 * The watch's own display settings, in the watch's SharedPreferences so they survive the phone
 * being away. Every value is Compose state as well as a preference: a change made on the settings
 * screen redraws the lyrics screen behind it, without either activity being recreated.
 *
 * One instance per process ([of]), because the settings screen and the lyrics screen are separate
 * activities that must see the same values.
 */
internal class WearSettings private constructor(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("wear_settings", 0)

    var textSize by enumPref("text_size", Defaults.textSize)
    var alignment by enumPref("alignment", Defaults.alignment)
    var background by enumPref("background", Defaults.background)
    var effects by enumPref("effects", Defaults.effects)
    var motionStyle by enumPref("motion_style", Defaults.motionStyle)
    var accent by enumPref("accent", Defaults.accent)
    var lineSpacing by enumPref("line_spacing", Defaults.lineSpacing)
    var linesShown by enumPref("lines_shown", Defaults.linesShown)
    var lineWidth by enumPref("line_width", Defaults.lineWidth)
    var font by enumPref("font", Defaults.font)
    var backgroundDim by enumPref("background_dim", Defaults.backgroundDim)
    var romanizationMode by enumPref("romanization_mode", Defaults.romanizationMode)
    var translationMode by enumPref("translation_mode", Defaults.translationMode)
    var backgroundVocals by boolPref("background_vocals", Defaults.backgroundVocals)
    var interludeDots by boolPref("interlude_dots", Defaults.interludeDots)
    var glow by boolPref("glow", Defaults.glow)
    var distanceBlur by boolPref("distance_blur", Defaults.distanceBlur)
    var fadePrevious by boolPref("fade_previous", Defaults.fadePrevious)
    var keepScreenOn by boolPref("keep_screen_on", Defaults.keepScreenOn)
    var tapToSeek by boolPref("tap_to_seek", Defaults.tapToSeek)
    var haptics by boolPref("haptics", Defaults.haptics)
    /** The watch's own lyric delay, on top of the phone's: positive shows the lyrics earlier. */
    var delayMs by intPref("delay_ms", Defaults.delayMs)
    var powerMode by enumPref("power_mode", Defaults.powerMode)
    /** The lyrics grow and shrink with the watch's font size, as the rest of the app does. */
    var followFontScale by boolPref("follow_font_scale", Defaults.followFontScale)
    /** The one-time note about tapping and holding the lyrics has been shown. */
    var hinted by boolPref("hinted", false)
    /** A song has been shown once, so the first-run checklist is done with. */
    var onboarded by boolPref("onboarded", false)
    /** The background drifts slowly. Off is still, for battery. */
    var motion by boolPref("motion", Defaults.motion)

    /**
     * The watch asks for less movement (its "Remove animations" accessibility setting, or its
     * battery saver). Not kept: what the settings say comes back when the watch stops asking.
     */
    var reducedMotion by mutableStateOf(false)

    /** How much motion is drawn: [effects], unless the watch asks for none. */
    val shownEffects: EffectLevel get() = if (reducedMotion) EffectLevel.None else effects

    /** Whether the background moves: [motion], unless the watch asks for less or saves power. */
    val shownMotion: Boolean get() = motion && !reducedMotion && powerMode.backdropFps > 0

    init {
        // The first builds stored romanization and translation as plain switches; carry those
        // choices into the display modes the settings screen now offers.
        if (!prefs.contains("romanization_mode") && prefs.contains("romanization")) {
            romanizationMode = if (prefs.getBoolean("romanization", true)) RomanizationMode.Under else RomanizationMode.Off
        }
        if (!prefs.contains("translation_mode") && prefs.contains("translation")) {
            translationMode = if (prefs.getBoolean("translation", true)) TranslationMode.Under else TranslationMode.Off
        }
    }

    /** Puts every setting back the way it was on a new install. */
    fun reset() {
        textSize = Defaults.textSize
        alignment = Defaults.alignment
        background = Defaults.background
        effects = Defaults.effects
        motionStyle = Defaults.motionStyle
        accent = Defaults.accent
        lineSpacing = Defaults.lineSpacing
        linesShown = Defaults.linesShown
        lineWidth = Defaults.lineWidth
        font = Defaults.font
        backgroundDim = Defaults.backgroundDim
        romanizationMode = Defaults.romanizationMode
        translationMode = Defaults.translationMode
        backgroundVocals = Defaults.backgroundVocals
        interludeDots = Defaults.interludeDots
        glow = Defaults.glow
        distanceBlur = Defaults.distanceBlur
        fadePrevious = Defaults.fadePrevious
        keepScreenOn = Defaults.keepScreenOn
        tapToSeek = Defaults.tapToSeek
        haptics = Defaults.haptics
        delayMs = Defaults.delayMs
        powerMode = Defaults.powerMode
        motion = Defaults.motion
        followFontScale = Defaults.followFontScale
    }

    private fun boolPref(key: String, fallback: Boolean) = object : StatePref<Boolean>() {
        override fun load() = prefs.getBoolean(key, fallback)
        override fun save(value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    }

    private fun intPref(key: String, fallback: Int) = object : StatePref<Int>() {
        override fun load() = prefs.getInt(key, fallback)
        override fun save(value: Int) { prefs.edit().putInt(key, value).apply() }
    }

    private inline fun <reified T : Enum<T>> enumPref(key: String, fallback: T) = object : StatePref<T>() {
        override fun load(): T {
            val name = prefs.getString(key, null) ?: return fallback
            return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
        }

        override fun save(value: T) { prefs.edit().putString(key, value.name).apply() }
    }

    /** A preference that is also a Compose state, loaded once and written through on every change. */
    private abstract class StatePref<T> : kotlin.properties.ReadWriteProperty<Any?, T> {
        private val state: MutableState<T> by lazy { mutableStateOf(load()) }

        abstract fun load(): T
        abstract fun save(value: T)

        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = state.value

        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) {
            state.value = value
            save(value)
        }
    }

    companion object {
        @Volatile private var instance: WearSettings? = null

        fun of(context: Context): WearSettings = instance ?: synchronized(this) {
            instance ?: WearSettings(context.applicationContext).also { instance = it }
        }
    }
}
