package com.tx24.spicyplayer.wear.anim

/**
 * When the lyrics screen names a song: the one that's on for a moment as it starts or the screen
 * opens, and the one after it in its last half minute.
 */
object SongStrips {
    /** How long the song's name stays over the clock. */
    const val INTRO_MS = 3_600L
    /** How long before the end the next song is named. */
    const val NEXT_BEFORE_END_MS = 30_000L
    /** Shorter songs would name the next one for most of their length. */
    const val SHORTEST_SONG_MS = 75_000L

    fun nextShown(positionMs: Long, durationMs: Long, playing: Boolean, introducing: Boolean): Boolean {
        if (introducing) return true
        if (!playing || durationMs < SHORTEST_SONG_MS) return false
        return durationMs - positionMs in 0..NEXT_BEFORE_END_MS
    }
}
