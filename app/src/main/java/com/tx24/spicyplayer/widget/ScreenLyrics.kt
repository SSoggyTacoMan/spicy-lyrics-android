package com.tx24.spicyplayer.widget

/**
 * The last lyrics the lyrics screen handed over, and the song they're for. They are kept while
 * nothing follows the music: the screen hands a song over once, so a watch that closes and opens
 * again during that song would otherwise wait for lyrics that never come a second time. Another
 * song playing ends them: they may be ones the listener picked for that one play.
 */
internal class ScreenLyrics<T : Any> {
    private var key: String? = null
    private var lyrics: T? = null

    fun keep(key: String, lyrics: T) {
        this.key = key
        this.lyrics = lyrics
    }

    /** The lyrics kept for song [key], which is playing now. */
    fun of(key: String): T? {
        if (this.key != key) lyrics = null
        return lyrics
    }
}
