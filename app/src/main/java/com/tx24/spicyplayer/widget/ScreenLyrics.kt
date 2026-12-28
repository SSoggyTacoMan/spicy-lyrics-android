package com.tx24.spicyplayer.widget

/**
 * The last lyrics the lyrics screen handed over, and the song they're for. They are kept while
 * nothing follows the music: the screen hands a song over once, so a watch that closes and opens
 * again during that song would otherwise wait for lyrics that never come a second time.
 */
internal class ScreenLyrics<T : Any> {
    private var key: String? = null
    private var lyrics: T? = null

    fun keep(key: String, lyrics: T) {
        this.key = key
        this.lyrics = lyrics
    }

    fun of(key: String): T? = lyrics.takeIf { this.key == key }
}
