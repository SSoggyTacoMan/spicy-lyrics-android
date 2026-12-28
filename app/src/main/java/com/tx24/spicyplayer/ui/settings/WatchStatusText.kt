package com.tx24.spicyplayer.ui.settings

import com.tx24.spicyplayer.wear.WatchError
import com.tx24.spicyplayer.wear.WatchLooks
import com.tx24.spicyplayer.wear.WatchState
import com.tx24.spicyplayer.wear.WatchStatus
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.LookSettings

/** What has to be in place before the watch shows lyrics, in the order it's set up. */
internal enum class WatchStep(val label: String) {
    Access("Notification access"),
    Watch("Watch connected"),
    App("Spicy Lyrics on the watch"),
    Open("Open on the watch"),
}

/** What the status card offers to do; the first is the one that gets the watch further. */
internal enum class WatchAction(val label: String) {
    TurnOn("Turn on"),
    NotificationAccess("Open notification access"),
    Bluetooth("Bluetooth"),
    InstallGuide("How to install"),
    OpenOnWatch("Open on the watch"),
    SendAgain("Send again"),
    CheckAgain("Check again"),
}

/** The Watch page's words for a [WatchState]. No Android code, so they're tested on the JVM. */
internal object WatchStatusText {
    /** The step the watch is waiting on; null when that isn't what's wrong: it's all there, switched off, or something failed. */
    fun waitingOn(state: WatchState): WatchStep? = when (state.status) {
        WatchStatus.NeedsNotificationAccess -> WatchStep.Access
        WatchStatus.NoWatchFound -> WatchStep.Watch
        WatchStatus.WatchConnectedNoApp -> WatchStep.App
        WatchStatus.WatchAppFoundClosed -> WatchStep.Open
        WatchStatus.Error -> WatchStep.Watch.takeIf { neverSetUp(state) }
        WatchStatus.Disabled, WatchStatus.Connected -> null
    }

    fun actions(state: WatchState): List<WatchAction> = when (state.status) {
        WatchStatus.Disabled -> listOf(WatchAction.TurnOn)
        WatchStatus.NeedsNotificationAccess -> listOf(WatchAction.NotificationAccess)
        WatchStatus.NoWatchFound -> listOf(WatchAction.Bluetooth, WatchAction.CheckAgain)
        WatchStatus.WatchConnectedNoApp -> listOf(WatchAction.InstallGuide, WatchAction.CheckAgain)
        WatchStatus.WatchAppFoundClosed -> listOf(WatchAction.OpenOnWatch, WatchAction.CheckAgain)
        WatchStatus.Error -> listOf(if (state.error == WatchError.SEND) WatchAction.SendAgain else WatchAction.CheckAgain)
        WatchStatus.Connected -> listOf(WatchAction.CheckAgain)
    }

    /** Play services has no Wear OS part until a watch has been set up: nothing is broken. */
    private fun neverSetUp(state: WatchState): Boolean = state.error == WatchError.NO_DATA_LAYER && state.lastSeen == null

    fun title(state: WatchState): String = when (state.status) {
        WatchStatus.Disabled -> "Off"
        WatchStatus.NeedsNotificationAccess -> "Needs notification access"
        WatchStatus.Connected -> "Connected"
        WatchStatus.WatchAppFoundClosed -> "Watch app closed"
        WatchStatus.WatchConnectedNoApp -> "No watch app yet"
        WatchStatus.NoWatchFound -> "No watch found"
        WatchStatus.Error -> when {
            state.error == WatchError.SEND -> "The watch isn't getting the lyrics"
            neverSetUp(state) -> "No watch set up"
            else -> "Couldn't check for a watch"
        }
    }

    fun body(state: WatchState): String {
        val name = state.watch?.name?.takeIf(String::isNotBlank) ?: "your watch"
        return when (state.status) {
            WatchStatus.Disabled -> "Nothing is sent to the watch, and its app says so."
            WatchStatus.NeedsNotificationAccess ->
                "Spicy Lyrics needs notification access to see what's playing. Without it there's no song to send."
            WatchStatus.Connected -> "$name follows this phone."
            WatchStatus.WatchAppFoundClosed -> "Open Spicy Lyrics on $name, from here or on the watch, and the lyrics follow."
            WatchStatus.WatchConnectedNoApp ->
                "${name.replaceFirstChar(Char::uppercase)} is connected, but no Spicy Lyrics app on it answers. Install the same build as this one."
            WatchStatus.NoWatchFound ->
                "Check that Bluetooth is on and the watch is connected in its own app." +
                    (state.lastSeen?.name?.takeIf(String::isNotBlank)?.let { " Last seen: $it." } ?: "")
            WatchStatus.Error -> when (state.error) {
                WatchError.SEND -> "The last thing sent to $name didn't arrive. Bring it closer to the phone, or reopen the app on it."
                WatchError.NO_DATA_LAYER ->
                    if (neverSetUp(state)) "Pair a Wear OS watch with this phone in the watch's own app first, like Galaxy Wearable or Google Pixel Watch."
                    else "Google Play services on this phone has no Wear OS support right now. Install or update the watch's own app."
                else -> "Google Play services didn't answer. Try again in a moment."
            }
        }
    }

    /** What the two apps being of different versions means; null when they agree. */
    fun versionNote(state: WatchState): String? = when {
        !state.watchOpen || !state.protocolDiffers -> null
        state.protocolVersion!! < WearProtocol.VERSION -> "The watch app is older than this one. Update it too."
        else -> "The watch app is newer than this one. Update this one too."
    }

    /** What keeps the watch from looking as it's shown here; null when nothing does. */
    fun lookNote(state: WatchState, look: WatchLooks.State): String? = when {
        !state.watchOpen || state.protocolVersion == null -> null
        !state.takesExtras -> "Update the watch app to set these from here."
        state.helloFlags and WearCommand.NO_SHADER != 0 && look.look[LookSettings.background] == BackgroundStyle.Kawarp ->
            "This watch shows Kawarp as a still cover."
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
        WatchStatus.Error -> if (neverSetUp(state)) "No watch set up" else "Something's wrong with the connection"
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
