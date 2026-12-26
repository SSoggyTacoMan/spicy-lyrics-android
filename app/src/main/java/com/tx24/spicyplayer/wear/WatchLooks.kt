package com.tx24.spicyplayer.wear

import android.content.Context
import android.content.SharedPreferences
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
 * How the watch should look, decided on the phone: what the phone's own settings suggest
 * ([PhoneLookDefaults]), under what's picked for the watch on Settings → Device → Watch. Kept in the
 * `wear_look` store, on the device. Main thread.
 */
internal class WatchLooks(private val context: Context, private val onChange: () -> Unit) {
    /**
     * [fromPhone]: what the phone's settings suggest; [picked]: what was chosen for the watch.
     * [fontName]: the font picked on the phone, if any; [fontTooBig]: it can't be sent.
     */
    data class State(
        val fromPhone: WatchLook = WatchLook(),
        val picked: WatchLook = WatchLook(),
        val follow: Boolean = true,
        val replacedAt: Long = 0L,
        val fontName: String? = null,
        val fontTooBig: Boolean = false,
    ) {
        val look: WatchLook get() = fromPhone.plus(picked)
        val sent: PhoneLook get() = PhoneLook(look, follow, replacedAt)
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

    fun <T : Any> pick(setting: LookSetting<T>, value: T?) {
        val picked = state.value.picked.with(setting, value)
        prefs.edit().apply { if (value == null) remove(setting.key) else putString(setting.key, setting.encode(value)) }.apply()
        change(state.value.copy(picked = picked))
    }

    fun setFollow(follow: Boolean) {
        prefs.edit().putBoolean(FOLLOW, follow).apply()
        change(state.value.copy(follow = follow))
    }

    /** "Send to watch": the watch takes this look in full, over what was changed on it. */
    fun replace() {
        val at = maxOf(System.currentTimeMillis(), state.value.replacedAt + 1L)
        prefs.edit().putLong(REPLACED_AT, at).apply()
        change(state.value.copy(replacedAt = at))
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
            follow = stored[FOLLOW] as? Boolean ?: true,
            replacedAt = stored[REPLACED_AT] as? Long ?: 0L,
            fontName = file?.let { (ui.all["customFontName"] as? String)?.takeIf(String::isNotBlank) ?: "Custom font" },
            fontTooBig = file != null && !sendable,
        )
    }

    private companion object {
        const val FOLLOW = "follow"
        const val REPLACED_AT = "replacedAt"
    }
}
