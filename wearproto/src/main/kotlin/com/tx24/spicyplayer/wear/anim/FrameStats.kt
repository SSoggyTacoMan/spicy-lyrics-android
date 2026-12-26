package com.tx24.spicyplayer.wear.anim

/** The last [size] frames' times, for the frame probe and the diagnostics. */
class FrameStats(private val size: Int = 240) {
    private val times = LongArray(size)
    private var count = 0
    private var next = 0

    fun add(frameMs: Long) {
        times[next] = frameMs
        next = (next + 1) % size
        if (count < size) count++
    }

    val frames: Int get() = count

    /** Frames that missed their turn at 60 Hz ([QualityGovernor.SLOW_MS]). */
    val slow: Int get() = (0 until count).count { times[it] > QualityGovernor.SLOW_MS }

    /** The frame time [percent] of the window stays within, in ms; 0 with no frames yet. */
    fun percentile(percent: Int): Long {
        if (count == 0) return 0L
        val sorted = times.copyOf(count).also { it.sort() }
        return sorted[((count * percent + 99) / 100 - 1).coerceIn(0, count - 1)]
    }

    fun summary(): String = "p50 ${percentile(50)} ms, p95 ${percentile(95)} ms, $slow of $count slow"
}
