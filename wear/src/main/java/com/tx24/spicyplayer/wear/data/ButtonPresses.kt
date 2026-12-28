package com.tx24.spicyplayer.wear.data

import com.tx24.spicyplayer.wear.proto.WearCommandType

/**
 * Presses of a watch's spare side button, read as a headset's: one plays or pauses, two skip to the
 * next song, three go back one. Only buttons the system leaves to apps get here; a Galaxy Watch
 * keeps both of its own.
 */
internal class ButtonPresses {
    private var presses = 0
    private var lastMs = 0L

    /** A press at [atMs]; [settled] is due [WAIT_MS] later, unless another press comes first. */
    fun press(atMs: Long) {
        presses = if (atMs - lastMs < WAIT_MS) (presses + 1).coerceAtMost(3) else 1
        lastMs = atMs
    }

    /** What the presses meant, once they're over; null when there were none. */
    fun settled(): WearCommandType? = when (presses.also { presses = 0 }) {
        0 -> null
        1 -> WearCommandType.PLAY_PAUSE
        2 -> WearCommandType.NEXT
        else -> WearCommandType.PREVIOUS
    }

    companion object {
        /** The longest pause between two presses that belong together. */
        const val WAIT_MS = 350L
    }
}
