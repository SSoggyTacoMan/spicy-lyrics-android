package com.tx24.spicyplayer.wear

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import com.tx24.spicyplayer.ui.settings.LyricsFontFile
import com.tx24.spicyplayer.wear.proto.WearFont
import com.tx24.spicyplayer.wear.settings.LookSetting
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.PhoneLook
import com.tx24.spicyplayer.wear.settings.WatchLook
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * The watch's settings, shown and set on the phone: what the watch has, what was picked for it on
 * Settings → Watch, and what the phone's own settings suggest ([PhoneLookDefaults]). Kept in
 * the `wear_look` store, on the device. Main thread.
 */
internal class WatchLooks(private val context: Context, private val onChange: () -> Unit) {
    /**
     * [fromPhone]: what the phone's settings suggest; [picked]: what was chosen for the watch, and
     * when. [onWatch]: what the watch last said it has, with what was picked since. [fontName]: the
     * font picked on the phone, if any; [fontTooBig]: it can't be sent.
     */
    data class State(
        val fromPhone: WatchLook = WatchLook(),
        val picked: WatchLook = WatchLook(),
        val pickedAt: Map<String, Long> = emptyMap(),
        val onWatch: WatchLook? = null,
        val follow: Boolean = true,
        val replacedAt: Long = 0L,
        val fontName: String? = null,
        /** The font's own file: another font may have the same name. */
        val fontFile: String = "",
        val fontTooBig: Boolean = false,
    ) {
        /** The watch's own settings where it has told them, else what it would start with. */
        val look: WatchLook get() = onWatch ?: fromPhone.plus(picked)
        /** After everything told so far, even if the phone's clock was put back. */
        fun nextTime(): Long = maxOf(System.currentTimeMillis(), (pickedAt.values.maxOrNull() ?: 0L) + 1L, replacedAt + 1L)

        val sent: PhoneLook get() = PhoneLook(fromPhone.plus(picked), follow, replacedAt, pickedAt)
    }

    private val prefs = context.getSharedPreferences("wear_look", 0)
    private val ui = context.getSharedPreferences("ui", 0)
    private val mutableState = MutableStateFlow(read())
    val state: StateFlow<State> = mutableState.asStateFlow()

    // Held here: SharedPreferences keeps its listeners weakly.
    private val uiListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        // Null: the whole store was cleared.
        if (key == null || key in PhoneLookDefaults.KEYS) refresh()
    }.also(ui::registerOnSharedPreferenceChangeListener)

    /** The phone's font, where one is picked. */
    val fontFile: File? get() = LyricsFontFile.file(context, (ui.all["customFontFile"] as? String).orEmpty())

    /** What was just set here, and when: a report from before the watch heard of it doesn't undo it. */
    private val pending = PendingPicks()

    /** Sets [setting] on the watch, now or once it's back. */
    fun <T : Any> pick(setting: LookSetting<T>, value: T) {
        val now = state.value
        val at = now.nextTime()
        val onWatch = now.onWatch?.with(setting, value)
        prefs.edit().putString(setting.key, setting.encode(value)).putLong(AT + setting.key, at).apply()
        pending.set(mapOf(setting.key to setting.encode(value)), SystemClock.elapsedRealtime())
        saveOnWatch(onWatch)
        change(now.copy(picked = now.picked.with(setting, value), pickedAt = now.pickedAt + (setting.key to at), onWatch = onWatch))
    }

    /** The watch's settings, as it tells them on opening and as they change there. */
    fun onWatch(look: WatchLook) {
        val told = pending.over(look, SystemClock.elapsedRealtime())
        saveOnWatch(told)
        // Nothing to send back: it's what the watch has.
        mutableState.value = state.value.copy(onWatch = told)
    }

    private fun saveOnWatch(look: WatchLook?) {
        if (look != null) prefs.edit().putStringSet(ON_WATCH, look.values.map { "${it.key}=${it.value}" }.toSet()).apply()
    }

    fun setFollow(follow: Boolean) {
        prefs.edit().putBoolean(FOLLOW, follow).apply()
        change(state.value.copy(follow = follow))
    }

    /** "Match this phone": every setting goes back to what the phone's own suggest, or its default. */
    fun matchPhone() {
        val now = state.value
        val at = now.nextTime()
        val onWatch = now.onWatch?.let { WatchLook(LookSettings.all.associate { it.key to it.encodedDefault }).plus(now.fromPhone) }
        prefs.edit().apply {
            now.picked.values.keys.forEach { remove(it).remove(AT + it) }
            putLong(REPLACED_AT, at)
        }.apply()
        onWatch?.let { pending.set(it.values, SystemClock.elapsedRealtime()) }
        saveOnWatch(onWatch)
        change(now.copy(picked = WatchLook(), pickedAt = emptyMap(), replacedAt = at, onWatch = onWatch))
    }

    private fun refresh() = change(read())

    private fun change(next: State) {
        if (next == mutableState.value) return
        mutableState.value = next
        onChange()
    }

    private fun read(): State {
        val stored = prefs.all
        val file = fontFile
        val sendable = file != null && file.length() in 1..WearFont.MAX_BYTES
        return State(
            fromPhone = PhoneLookDefaults.of(ui.all, canSendFont = sendable),
            picked = WatchLook(LookSettings.all.mapNotNull { s -> (stored[s.key] as? String)?.takeIf { s.decode(it) != null }?.let { s.key to it } }.toMap()),
            pickedAt = LookSettings.all.mapNotNull { s -> (stored[AT + s.key] as? Long)?.let { s.key to it } }.toMap(),
            onWatch = (stored[ON_WATCH] as? Set<*>)?.mapNotNull { (it as? String)?.split('=', limit = 2)?.takeIf { p -> p.size == 2 }?.let { (k, v) -> k to v } }
                ?.toMap()?.let(::WatchLook),
            follow = stored[FOLLOW] as? Boolean ?: true,
            replacedAt = stored[REPLACED_AT] as? Long ?: 0L,
            fontName = file?.let { (ui.all["customFontName"] as? String)?.takeIf(String::isNotBlank) ?: "Custom font" },
            fontFile = file?.name.orEmpty(),
            fontTooBig = file != null && !sendable,
        )
    }

    private companion object {
        const val FOLLOW = "follow"
        const val REPLACED_AT = "replacedAt"
        const val ON_WATCH = "onWatch"
        /** Before a setting's key: when it was picked. */
        const val AT = "at."
    }
}
