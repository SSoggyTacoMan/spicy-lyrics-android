package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.parser.RtlDetector

/** Which way a word of a line reads, which is the way its fill sweeps. */
object WordDirection {
    /**
     * True when [word] reads right to left: by its own letters, or, when it has none that say
     * (punctuation, numbers), by the [line] around it.
     */
    fun isRtl(word: String, line: String): Boolean {
        if (RtlDetector.isRtl(word)) return true
        val leftToRight = word.any { Character.getDirectionality(it) == Character.DIRECTIONALITY_LEFT_TO_RIGHT }
        return !leftToRight && RtlDetector.isRtl(line)
    }
}
