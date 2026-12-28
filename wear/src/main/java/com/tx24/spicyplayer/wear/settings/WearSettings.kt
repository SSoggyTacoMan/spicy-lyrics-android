package com.tx24.spicyplayer.wear.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.tx24.spicyplayer.wear.proto.WearCodec
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

/** What a new install starts with; the settings screen marks the rows that differ. */
internal object Defaults {
    val textSize = LookSettings.textSize.default
    val alignment = LookSettings.alignment.default
    val background = LookSettings.background.default
    val effects = LookSettings.effects.default
    val motionStyle = LookSettings.motionStyle.default
    val accent = LookSettings.accent.default
    val lineSpacing = LookSettings.lineSpacing.default
    val linesShown = LookSettings.linesShown.default
    val lineWidth = LookSettings.lineWidth.default
    val font = LookSettings.font.default
    val backgroundDim = LookSettings.backgroundDim.default
    val romanizationMode = LookSettings.romanizationMode.default
    val translationMode = LookSettings.translationMode.default
    val backgroundVocals = LookSettings.backgroundVocals.default
    val interludeDots = LookSettings.interludeDots.default
    val glow = LookSettings.glow.default
    val distanceBlur = LookSettings.distanceBlur.default
    val fadePrevious = LookSettings.fadePrevious.default
    val keepScreenOn = LookSettings.keepScreenOn.default
    val tapToSeek = LookSettings.tapToSeek.default
    val haptics = LookSettings.haptics.default
    val delayMs = LookSettings.delayMs.default
    val powerMode = LookSettings.powerMode.default
    val motion = LookSettings.motion.default
    val followFontScale = LookSettings.followFontScale.default
    val smoothScrolling = LookSettings.smoothScrolling.default
    val songStrip = LookSettings.songStrip.default
    val onWatchFace = LookSettings.onWatchFace.default
    val nextStrip = LookSettings.nextStrip.default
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
    /** The settings the phone can set too, by key; first, so it exists when they register. */
    private val looks = HashMap<String, LookPref<*>>()

    var textSize by look(LookSettings.textSize)
    var alignment by look(LookSettings.alignment)
    var background by look(LookSettings.background)
    var effects by look(LookSettings.effects)
    var motionStyle by look(LookSettings.motionStyle)
    var accent by look(LookSettings.accent)
    var lineSpacing by look(LookSettings.lineSpacing)
    var linesShown by look(LookSettings.linesShown)
    var lineWidth by look(LookSettings.lineWidth)
    var font by look(LookSettings.font)
    var backgroundDim by look(LookSettings.backgroundDim)
    var romanizationMode by look(LookSettings.romanizationMode)
    var translationMode by look(LookSettings.translationMode)
    var backgroundVocals by look(LookSettings.backgroundVocals)
    var interludeDots by look(LookSettings.interludeDots)
    var glow by look(LookSettings.glow)
    var distanceBlur by look(LookSettings.distanceBlur)
    var fadePrevious by look(LookSettings.fadePrevious)
    var keepScreenOn by look(LookSettings.keepScreenOn)
    var tapToSeek by look(LookSettings.tapToSeek)
    /** The lyrics glide from line to line; off, each line fades in where it stands. */
    var smoothScrolling by look(LookSettings.smoothScrolling)
    /** The song's name and cover over the lyrics for a moment as it starts. */
    var songStrip by look(LookSettings.songStrip)
    var onWatchFace by look(LookSettings.onWatchFace)
    /** What plays next over the lyrics as the song ends. */
    var nextStrip by look(LookSettings.nextStrip)
    var haptics by look(LookSettings.haptics)
    /** The watch's own lyric delay, on top of the phone's: positive shows the lyrics earlier. */
    var delayMs by look(LookSettings.delayMs)
    var powerMode by look(LookSettings.powerMode)
    /** The lyrics grow and shrink with the watch's font size, as the rest of the app does. */
    var followFontScale by look(LookSettings.followFontScale)
    /** The one-time note about tapping and holding the lyrics has been shown. */
    var hinted by boolPref("hinted", false)
    /** A song has been shown once, so the first-run checklist is done with. */
    var onboarded by boolPref("onboarded", false)
    /** The background drifts slowly. Off is still, for battery. */
    var motion by look(LookSettings.motion)

    /**
     * The watch asks for less movement (its "Remove animations" accessibility setting, or its
     * battery saver). Not kept: what the settings say comes back when the watch stops asking.
     */
    var reducedMotion by mutableStateOf(false)

    /** How much motion is drawn: [effects], unless the watch asks for none. */
    val shownEffects: EffectLevel get() = if (reducedMotion) EffectLevel.None else effects

    /** Whether the background moves: [motion], unless the watch asks for less or saves power. */
    val shownMotion: Boolean get() = motion && !reducedMotion && powerMode.backdropFps > 0

    /** What's followed of the phone's look, and what was changed here instead. */
    var sync by mutableStateOf(readSync())
        private set

    /** The phone's last look, kept so the watch can go back to it with the phone away. */
    private var phoneLook: PhoneLook? = prefs.getString(PHONE_LOOK, null)
        ?.let { runCatching { WearCodec.decodeLook(Base64.decode(it, Base64.NO_WRAP)) }.getOrNull() }

    /** Whether a phone has ever sent its look: one that's too old has none to follow. */
    var phoneHasLook by mutableStateOf(phoneLook != null)
        private set

    /** The file of the font the phone sent, by name in [PhoneFont]'s folder; blank for none. */
    var phoneFont by object : StatePref<String>() {
        override fun load() = prefs.getString("phone_font", null).orEmpty()
        override fun save(value: String) { prefs.edit().putString("phone_font", value).apply() }
    }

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

    /** Every shared setting as it is now, for the phone to show. Reads Compose state. */
    fun look(): WatchLook = WatchLook(looks.mapValues { (_, pref) -> pref.text() })

    /** Takes [phone]'s look up, as far as the watch follows it. */
    fun takeFromPhone(phone: PhoneLook) {
        prefs.edit().putString(PHONE_LOOK, Base64.encodeToString(WearCodec.encodeLook(phone), Base64.NO_WRAP)).apply()
        phoneLook = phone
        phoneHasLook = true
        carryOut(sync.take(phone))
    }

    /** Back to the phone's look in everything, whatever was changed here. */
    fun followPhone() {
        keep(sync.followAgain())
        phoneLook?.let { carryOut(sync.take(it)) }
    }

    fun stopFollowingPhone() = keep(sync.stopFollowing())

    private fun carryOut(step: LookSync.Step) {
        step.values.forEach { (key, value) -> looks[key]?.take(value) }
        step.defaults.forEach { looks[it]?.take(null) }
        keep(step.next)
    }

    private fun keep(next: LookSync) {
        if (next == sync) return
        sync = next
        prefs.edit()
            .putStringSet("look_own", next.own)
            .putStringSet("look_from_phone", next.fromPhone)
            .putBoolean("look_follows", next.follows)
            .putBoolean("look_started", next.started)
            .putLong("look_replaced_at", next.replacedAt)
            .putLong("look_picked_at", next.pickedAt)
            .apply()
    }

    private fun readSync(): LookSync {
        // A build from before there was a look to follow: what was changed on it stays as it is.
        val own = prefs.getStringSet("look_own", null)
            ?: return LookSync.forExisting(looks.filterValues { it.changed() }.keys)
        return LookSync(
            own = own.toSet(),
            fromPhone = prefs.getStringSet("look_from_phone", null).orEmpty().toSet(),
            follows = prefs.getBoolean("look_follows", true),
            started = prefs.getBoolean("look_started", false),
            replacedAt = prefs.getLong("look_replaced_at", 0L),
            pickedAt = prefs.getLong("look_picked_at", 0L),
        )
    }

    /** Puts every setting back the way it was on a new install, which starts from the phone's look. */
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
        smoothScrolling = Defaults.smoothScrolling
        songStrip = Defaults.songStrip
        onWatchFace = Defaults.onWatchFace
        nextStrip = Defaults.nextStrip
        keep(LookSync(follows = sync.follows, replacedAt = sync.replacedAt, pickedAt = sync.pickedAt))
        phoneLook?.let { carryOut(sync.take(it)) }
    }

    private fun boolPref(key: String, fallback: Boolean) = object : StatePref<Boolean>() {
        override fun load() = prefs.getBoolean(key, fallback)
        override fun save(value: Boolean) { prefs.edit().putBoolean(key, value).apply() }
    }

    private fun <T : Any> look(setting: LookSetting<T>) = LookPref(setting).also { looks[setting.key] = it }

    /** A setting the phone can set too: changed here, it's the watch's own from then on. */
    private inner class LookPref<T : Any>(private val setting: LookSetting<T>) : StatePref<T>() {
        // Stored as they always were: switches and the delay as such, choices by name.
        @Suppress("UNCHECKED_CAST")
        override fun load(): T = runCatching {
            when (val fallback = setting.default) {
                is Boolean -> prefs.getBoolean(setting.key, fallback) as T
                is Int -> prefs.getInt(setting.key, fallback) as T
                else -> prefs.getString(setting.key, null)?.let(setting::decode)
            }
        }.getOrNull() ?: setting.default

        override fun save(value: T) {
            prefs.edit().apply {
                when (value) {
                    is Boolean -> putBoolean(setting.key, value)
                    is Int -> putInt(setting.key, value)
                    else -> putString(setting.key, setting.encode(value))
                }
            }.apply()
        }

        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) {
            if (value == getValue(thisRef, property)) return
            super.setValue(thisRef, property, value)
            keep(sync.changed(setting.key))
        }

        /** The phone's [text], or the default for null. */
        fun take(text: String?) = set(text?.let(setting::decode) ?: setting.default)

        fun text(): String = setting.encode(get())

        fun changed(): Boolean = prefs.contains(setting.key) && get() != setting.default
    }

    /** A preference that is also a Compose state, loaded once and written through on every change. */
    private abstract class StatePref<T : Any> : kotlin.properties.ReadWriteProperty<Any?, T> {
        private val state: MutableState<T> by lazy { mutableStateOf(load()) }

        abstract fun load(): T
        abstract fun save(value: T)

        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = state.value

        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: T) = set(value)

        fun get(): T = state.value

        fun set(value: T) {
            state.value = value
            save(value)
        }
    }

    companion object {
        private const val PHONE_LOOK = "look_phone"

        @Volatile private var instance: WearSettings? = null

        fun of(context: Context): WearSettings = instance ?: synchronized(this) {
            instance ?: WearSettings(context.applicationContext).also { instance = it }
        }
    }
}
