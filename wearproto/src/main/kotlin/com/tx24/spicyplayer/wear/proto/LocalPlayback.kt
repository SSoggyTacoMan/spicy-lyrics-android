package com.tx24.spicyplayer.wear.proto

/** Which player the watch follows: the phone's, or one playing on the watch itself. */
enum class WatchSource { PHONE, WATCH }

/**
 * A media session on the watch itself (e.g. Spotify for Wear OS), as its `MediaController`
 * reports it. [positionMs] was true at [updatedAtMs] on the watch's `elapsedRealtime`; a negative
 * position is unknown.
 */
data class WatchSession(
    val id: String,
    val packageName: String,
    val playerName: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val playing: Boolean,
    val positionMs: Long,
    val updatedAtMs: Long,
    val speed: Float,
    val canSeek: Boolean,
) {
    /** The lyrics key the phone answers a LOOKUP under, or null when the player doesn't name the song. */
    val key: String? get() = if (title.isBlank() || artist.isBlank()) null else WearLookup.key(title, artist)

    fun track(colors: List<Int> = emptyList()): WearTrack = WearTrack(
        key = key ?: WearLookup.key(title, artist),
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        playerPackage = packageName,
        playerName = playerName,
        colors = colors,
    )

    /**
     * The session's position as a [WearClock] stamped on the watch's own clock, so [WatchClock]
     * reads it with an offset of 0 and eases small corrections exactly as it does the phone's.
     */
    fun clock(seq: Long): WearClock = WearClock(
        key = key ?: WearLookup.key(title, artist),
        positionMs = positionMs.coerceAtLeast(0L),
        atPhoneMs = updatedAtMs,
        phoneWallMs = 0L,
        speed = if (playing) speed.takeIf { it > 0f } ?: 1f else 0f,
        playing = playing,
        canSeek = canSeek,
        seq = seq,
    )
}

/**
 * Picks the source: a session playing on the watch wins over the phone; otherwise the phone.
 * A watch session that was being followed and is now paused stays followed while the phone isn't
 * playing either, so the transport can start it again; once the phone plays, the phone wins.
 *
 * The watch's own copy of the phone's player (the media controls Wear OS and Galaxy watches
 * mirror from the phone) is never a watch session: that song is the phone's, and the phone's
 * feed has it with better timing.
 */
object LocalPlayback {
    data class Pick(val source: WatchSource, val session: WatchSession?)

    /** Packages that mirror the phone's media session onto the watch. */
    val PHONE_MIRRORS = setOf(
        "com.samsung.android.wearable.media.sessions",
        "com.google.android.wearable.media.sessions",
    )

    /** Whether [session] plays on the watch itself rather than mirroring the phone. */
    fun onWatch(session: WatchSession): Boolean = session.packageName !in PHONE_MIRRORS

    fun pick(
        sessions: List<WatchSession>,
        followedId: String?,
        phonePlaying: Boolean,
    ): Pick {
        val own = sessions.filter(::onWatch)
        val playing = own.filter { it.playing }
        // Among several playing, the one followed already, then the one that reported last.
        val best = playing.firstOrNull { it.id == followedId } ?: playing.maxByOrNull { it.updatedAtMs }
        if (best != null) return Pick(WatchSource.WATCH, best)
        val held = own.firstOrNull { it.id == followedId }
        if (held != null && !phonePlaying) return Pick(WatchSource.WATCH, held)
        return Pick(WatchSource.PHONE, null)
    }
}
