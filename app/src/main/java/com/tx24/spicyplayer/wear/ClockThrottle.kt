package com.tx24.spicyplayer.wear

/**
 * Which of the holder's clock readings the watch needs. While the watch app is open the reading
 * goes as a message; the stored DataItem, which costs a Bluetooth sync of its own, only has to
 * serve the tile and the next launch, so it's written when the song, play state or speed changes,
 * on a seek, and now and then in between.
 */
internal class ClockThrottle {
    enum class Send { NOTHING, LIVE, LIVE_AND_STORED }

    private var key: String? = null
    private var positionMs = 0L
    private var atMs = 0L
    private var speed = 0f
    private var playing = false
    private var storedAtMs = 0L

    /** The next reading is sent and stored, whatever it says. */
    fun reset() {
        key = null
    }

    fun offer(key: String, positionMs: Long, speed: Float, playing: Boolean, nowMs: Long): Send {
        val changed = key != this.key || playing != this.playing || speed != this.speed
        val expected = this.positionMs + if (this.playing) ((nowMs - atMs) * this.speed).toLong() else 0L
        val jumped = !changed && kotlin.math.abs(positionMs - expected) > JUMP_MS
        if (!changed && !jumped && kotlin.math.abs(positionMs - this.positionMs) < DRIFT_MS && nowMs - atMs < MIN_GAP_MS) return Send.NOTHING
        this.key = key
        this.positionMs = positionMs
        this.atMs = nowMs
        this.speed = speed
        this.playing = playing
        if (!changed && !jumped && nowMs - storedAtMs < STORE_EVERY_MS) return Send.LIVE
        storedAtMs = nowMs
        return Send.LIVE_AND_STORED
    }

    private companion object {
        /** A reading that moved less than this goes at most every [MIN_GAP_MS]. */
        const val DRIFT_MS = 40L
        const val MIN_GAP_MS = 4_000L
        /** Further than this from where the last reading ran to is a seek. */
        const val JUMP_MS = 1_000L
        /** The tile trusts a stored clock for ten minutes; this keeps it well inside that. */
        const val STORE_EVERY_MS = 60_000L
    }
}
