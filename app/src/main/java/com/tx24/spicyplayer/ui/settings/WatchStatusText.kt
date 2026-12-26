package com.tx24.spicyplayer.ui.settings

import com.tx24.spicyplayer.wear.WatchError
import com.tx24.spicyplayer.wear.WatchLooks
import com.tx24.spicyplayer.wear.WatchState
import com.tx24.spicyplayer.wear.WatchStatus
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.LookSettings

/** The Watch page's words for a [WatchState]. No Android code, so they're tested on the JVM. */
internal object WatchStatusText {
    fun title(state: WatchState): String = when (state.status) {
        WatchStatus.Disabled -> "Off"
        WatchStatus.NeedsNotificationAccess -> "Needs notification access"
        WatchStatus.Connected -> "Connected"
        WatchStatus.WatchAppFoundClosed -> "Watch app closed"
        WatchStatus.WatchConnectedNoApp -> "No watch app yet"
        WatchStatus.NoWatchFound -> "No watch found"
        WatchStatus.Error -> if (state.error == WatchError.SEND) "The watch isn't getting the lyrics" else "Couldn't check for a watch"
    }

    fun body(state: WatchState): String {
        val name = state.watch?.name?.takeIf(String::isNotBlank) ?: "your watch"
        return when (state.status) {
            WatchStatus.Disabled -> "Nothing is sent to the watch, and its app says so."
            WatchStatus.NeedsNotificationAccess ->
                "Spicy Lyrics needs notification access to see what's playing. Without it there's no song to send."
            WatchStatus.Connected -> "Spicy Lyrics is open on $name and follows this phone."
            WatchStatus.WatchAppFoundClosed -> "Open Spicy Lyrics on $name and the lyrics follow."
            WatchStatus.WatchConnectedNoApp ->
                "${name.replaceFirstChar(Char::uppercase)} is connected, but no Spicy Lyrics app on it answers. Install the watch app that " +
                    "matches this one: the same build, signed with the same key."
            WatchStatus.NoWatchFound ->
                "Check that Bluetooth is on and the watch is connected in its own app." +
                    (state.lastSeen?.name?.takeIf(String::isNotBlank)?.let { " Last seen: $it." } ?: "")
            WatchStatus.Error -> when (state.error) {
                WatchError.SEND -> "The last thing sent to $name didn't arrive. Bring it closer to the phone, or reopen the app on it."
                WatchError.NO_DATA_LAYER -> "Google Play services on this phone has no Wear OS support right now. Install or update the watch's own app."
                else -> "Google Play services didn't answer. Try again in a moment."
            }
        }
    }

    /** What the two apps being of different versions means; null when they agree. */
    fun versionNote(state: WatchState): String? = when {
        !state.watchOpen || !state.protocolDiffers -> null
        state.protocolVersion!! < WearProtocol.VERSION -> "The watch app is older than this one. Update it too: until then it gets the lyrics but not what's newer."
        else -> "The watch app is newer than this one. Update this one too."
    }

    /** What there is to know about the look reaching the watch as it's shown here; null when it does. */
    fun lookNote(state: WatchState, look: WatchLooks.State): String? = when {
        !state.watchOpen -> null
        !state.takesExtras -> "The watch app is too old to take its look from the phone. Update it."
        state.helloFlags and WearCommand.NO_SHADER != 0 && look.look[LookSettings.background] == BackgroundStyle.Kawarp ->
            "This watch can't run the flowing background: it shows the blurred cover instead, drifting slowly."
        state.helloFlags and WearCommand.LOOK_NOT_FOLLOWED != 0 -> "The watch is set not to follow the phone. Send to watch still works."
        state.ownSettings > 0 && look.follow ->
            "${state.ownSettings} ${if (state.ownSettings == 1) "setting was" else "settings were"} changed on the watch and ${if (state.ownSettings == 1) "stays" else "stay"} that way. Send to watch replaces ${if (state.ownSettings == 1) "it" else "them"}."
        else -> null
    }

    /** The song and when the watch last got anything; null before there's been either. */
    fun activity(state: WatchState, nowWallMs: Long): String? {
        if (state.status != WatchStatus.Connected && state.status != WatchStatus.WatchAppFoundClosed) return null
        val song = state.lastSong?.let { "${it.title} · ${it.artist}" }
        val sync = state.lastSyncAtWallMs?.let { "sent ${ago(nowWallMs - it)}" }
        return listOfNotNull(song, sync).joinToString(", ").ifEmpty { null }?.replaceFirstChar(Char::uppercase)
    }

    /** The one-line summary on Settings → Device. */
    fun summary(state: WatchState): String = when (state.status) {
        WatchStatus.Disabled -> "Off"
        WatchStatus.NeedsNotificationAccess -> "Needs notification access"
        WatchStatus.Connected -> "Lyrics on ${state.watch?.name?.takeIf(String::isNotBlank) ?: "your wrist"} now"
        WatchStatus.WatchAppFoundClosed -> "Found, the watch app is closed"
        WatchStatus.WatchConnectedNoApp -> "Watch connected, no watch app on it"
        WatchStatus.NoWatchFound -> "No watch found"
        WatchStatus.Error -> "Something's wrong with the connection"
    }

    /** For the copied debug info: the state in full, without the watch's ID. */
    fun report(state: WatchState, romanization: Boolean, nowWallMs: Long): List<Pair<String, String>> {
        val version = when (val version = state.protocolVersion) {
            null -> "not heard yet"
            0 -> "from before versions"
            else -> "$version"
        }
        return listOf(
            "Status" to state.status.name + (state.error?.let { " (last error: $it)" } ?: ""),
            "Connected devices" to "${state.nodes.size}, ${state.appNodes.size} with the watch app, ${state.open.size} with it open",
            "Protocol" to "phone ${WearProtocol.VERSION}, watch $version",
            "Last seen" to (state.lastSeen?.let { "${it.name.ifBlank { "unnamed" }}, ${ago(nowWallMs - it.atWallMs)}" } ?: "never"),
            "Last song sent" to (state.lastSong?.let { ago(nowWallMs - it.atWallMs) } ?: "none"),
            "Last sync" to (state.lastSyncAtWallMs?.let { ago(nowWallMs - it) } ?: "none"),
            "Romanized for the watch" to if (romanization) "yes" else "no",
        )
    }

    fun ago(ms: Long): String {
        val seconds = ms.coerceAtLeast(0L) / 1_000L
        return when {
            seconds < 10 -> "just now"
            seconds < 60 -> "$seconds s ago"
            seconds < 3_600 -> "${seconds / 60} min ago"
            seconds < 86_400 -> "${seconds / 3_600} h ago"
            else -> (seconds / 86_400).let { if (it == 1L) "yesterday" else "$it days ago" }
        }
    }
}
