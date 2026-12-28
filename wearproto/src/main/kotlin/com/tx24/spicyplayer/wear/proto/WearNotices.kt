package com.tx24.spicyplayer.wear.proto

import com.tx24.spicyplayer.lyrics.NoticeKind

/** A headline and a line under it, short enough for a watch. */
data class WearNotice(val title: String, val body: String)

/**
 * What the watch says when there are no lyrics. The headlines are the phone's own
 * ([NoticeKind.title]); the phone's explanations are too long for a watch, so what to do about it
 * is said here in one line.
 */
object WearNotices {
    fun of(failure: WearFailure): WearNotice = WearNotice(
        failure.reason.notice.title,
        when (failure.reason) {
            WearFailureReason.NO_SOURCES -> "Turn one on in Settings → Sources on your phone."
            WearFailureReason.OFFLINE -> "Your phone needs the internet for this song. Reconnect it, then tap Ask again."
            WearFailureReason.RATE_LIMITED -> "Wait a few seconds, then tap Ask again."
            WearFailureReason.SERVER_ERROR -> "Tap Ask again in a moment."
            WearFailureReason.UNAVAILABLE -> "The sources aren't responding. Tap Ask again in a minute."
            WearFailureReason.UNKNOWN_TRACK -> "Skip to the next song and back."
            WearFailureReason.RENDER_FAILED -> "Tap Ask again, or pick another source on your phone."
            WearFailureReason.UNKNOWN -> "Tap Ask again."
        },
    )

    fun noLyrics(title: String, artist: String) = WearNotice(NoticeKind.NoLyrics.title, "$title · $artist")

    /** The watch is switched off in the phone's settings. */
    val switchedOff = WearNotice("Turned off on your phone", "Turn on Settings → Watch there.")

    /** Why a tap on the transport did nothing. */
    fun of(refusal: WearRefusal): String = when (refusal) {
        WearRefusal.DISABLED -> switchedOff.title
        WearRefusal.NO_ACCESS -> "Your phone needs notification access"
        WearRefusal.NO_PLAYER -> "Nothing is playing on your phone"
        WearRefusal.CANT_SEEK -> "This player doesn't allow seeking"
        WearRefusal.FIXED_VOLUME -> "This player sets its own volume"
        WearRefusal.CANT_JUMP -> "This player doesn't skip to a song"
        WearRefusal.CANT_SEARCH -> "This player can't be searched"
        WearRefusal.CANT_CHOOSE_DEVICE -> "Pick a device on your phone"
        WearRefusal.UNKNOWN -> "Your phone couldn't do that"
    }

    /** The two apps being of different versions ([phone]'s null: not heard yet); null when they agree. */
    fun version(phone: Int?): WearNotice? = when {
        phone == null || phone == WearProtocol.VERSION -> null
        phone < WearProtocol.VERSION -> WearNotice("Update the phone app", "It's older than this watch app, so some of it won't work.")
        else -> WearNotice("Update this watch app", "The phone app is newer, so some of it won't work.")
    }

    /** How a lookup is getting on, short enough for the line under "Looking for lyrics"; null for nothing to say. */
    fun progress(progress: WearProgress): String? = when (progress.step) {
        WearLookupStep.SAVED -> "Checking your phone\u2026"
        WearLookupStep.SOURCES -> if (progress.total > 1) "Asked ${progress.total} sources, ${progress.done} answered" else "Asking the sources\u2026"
        WearLookupStep.PREPARING -> "Found, getting it ready\u2026"
        WearLookupStep.TRANSLATING, WearLookupStep.DONE -> null
    }

    /** What the player has next; null where it doesn't say. */
    fun next(player: WearPlayer?): String? = player?.nextTitle?.takeIf { it.isNotBlank() }
        ?.let { title -> "Next: $title" + player.nextArtist?.takeIf { it.isNotBlank() }?.let { " \u00b7 $it" }.orEmpty() }

    /** The level after a turn of the crown, or which way it went for a phone that doesn't say. */
    fun volume(player: WearPlayer?, up: Boolean): String {
        if (player == null) return if (up) "Volume up" else "Volume down"
        val share = player.volumeShare ?: return of(WearRefusal.FIXED_VOLUME)
        return if (share <= 0f) "Muted" else "Volume ${Math.round(share * 100)}%"
    }

    /** How long ago the phone was last heard, in words. */
    fun ago(ageMs: Long): String = when {
        ageMs < 60_000L -> "just now"
        ageMs < 3_600_000L -> "${ageMs / 60_000L} min ago"
        ageMs < 86_400_000L -> "${ageMs / 3_600_000L} h ago"
        else -> "over a day ago"
    }

    const val OUT_OF_REACH = "Your phone is out of reach"
    const val NO_ANSWER = "Your phone didn't answer"
}
