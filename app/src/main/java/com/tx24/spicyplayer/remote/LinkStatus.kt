package com.tx24.spicyplayer.remote

internal enum class LinkTone { Info, Success, Warning, Danger }

/** How the connection stands, in words: a short title and what it means or what to do. */
internal class LinkStatus(val tone: LinkTone, val title: String, val description: String)

/** What Settings says about this; null before anything was set up. [clock] writes a time of day. */
internal fun RemoteLink.status(clock: (Long) -> String): LinkStatus? = when (this) {
    RemoteLink.NotSetUp -> null
    RemoteLink.Waiting -> LinkStatus(
        LinkTone.Info, "Waiting for Spotify",
        "Finish in your browser and you'll come back here. If it says INVALID_CLIENT, check your Client ID and redirect link.",
    )
    RemoteLink.Declined -> LinkStatus(LinkTone.Warning, "Not connected", "Spotify wasn't given permission. Nothing was saved.")
    is RemoteLink.Failed -> LinkStatus(
        LinkTone.Warning, "Not connected",
        when (why) {
            SignInFailure.Unfinished -> "Spotify didn't finish the sign-in. Nothing was saved."
            SignInFailure.Offline -> "Spotify couldn't be reached to finish the sign-in. Check your internet."
            SignInFailure.NoBrowser -> "Signing in needs a browser, and none opened. Install or turn on a browser first."
        },
    )
    is RemoteLink.Connected -> LinkStatus(
        LinkTone.Success,
        if (song == null || device.isBlank()) "Connected" else "${if (playing) "Following" else "Paused on"} $device",
        when {
            checking -> "Checking what's playing…"
            song == null -> NOTHING_PLAYING
            else -> "Spotify Connect · $song" + if (artist.isBlank()) "" else " by $artist"
        },
    )
    RemoteLink.Expired -> LinkStatus(
        LinkTone.Warning, "Sign in again",
        "Your Spotify sign-in ended. This happens every 6 months, or when you remove the app in Spotify.",
    )
    RemoteLink.Offline -> LinkStatus(LinkTone.Warning, "Can't reach Spotify", "Check your internet. It keeps trying, and you stay signed in.")
    is RemoteLink.Paused -> LinkStatus(
        LinkTone.Warning, "Paused until ${clock(untilMs)}", "Spotify's request limit was reached. It starts again by itself.",
    )
    RemoteLink.Refused -> LinkStatus(
        LinkTone.Danger, "Spotify refused this account",
        "Add it under User Management in the dashboard. The app's owner also needs Premium.",
    )
    RemoteLink.BadClient -> LinkStatus(
        LinkTone.Danger, "Spotify doesn't know this Client ID",
        "Its app may be gone from the dashboard. Disconnect, then connect with another Client ID.",
    )
}

/**
 * What the lyrics screen says in place of lyrics while no song is on: a title and an explanation.
 * Null when Spotify Connect has nothing to do with it.
 */
internal fun RemoteLink.idleNotice(clock: (Long) -> String): Pair<String, String>? = when (this) {
    is RemoteLink.Connected -> if (song == null && !checking) "Waiting for a song" to NOTHING_PLAYING else null
    RemoteLink.Offline -> status(clock)?.let { it.title to it.description }
    is RemoteLink.Paused -> status(clock)?.let { "Lyrics paused until ${clock(untilMs)}" to it.description }
    RemoteLink.Expired -> "Sign in to Spotify again" to "Your Spotify sign-in ended. $IN_SETTINGS"
    RemoteLink.Refused, RemoteLink.BadClient -> status(clock)?.let { it.title to "Lyrics can't follow your other devices until that's fixed. $IN_SETTINGS" }
    RemoteLink.NotSetUp, RemoteLink.Waiting, RemoteLink.Declined, is RemoteLink.Failed -> null
}

private const val NOTHING_PLAYING = "Nothing is playing. Start a song in Spotify on any device."
private const val IN_SETTINGS = "See Settings › Advanced › Spotify on other devices."
