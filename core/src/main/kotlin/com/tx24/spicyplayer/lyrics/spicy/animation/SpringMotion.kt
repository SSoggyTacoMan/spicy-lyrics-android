package com.tx24.spicyplayer.lyrics.spicy.animation

import kotlin.math.PI
import kotlin.math.sin

/**
 * What the phone's and the watch's Spring renderers agree on: how far a word swells, when its fill
 * ends, and when the view leaves a line for the next.
 */
object SpringMotion {
    /** A word waits at its full size, so the gaps between words stay as they were laid out. */
    const val REST_SCALE = 1f
    /** How far a word swells as it's sung, 0.6 of the way through it. */
    const val PEAK_SCALE = 1.04f
    const val PEAK_AT = 0.6f

    /** A word keeps at least this long to fill, however soon the next one starts. */
    private const val MIN_SWEEP_MS = 60L

    /** How long after a line's last word the view stays on it, for the word to settle. */
    const val SETTLE_MS = 160L
    /** The view waits for a line at most this far into the next, or half of a shorter one. */
    const val MAX_HOLD_MS = 900L

    /**
     * When each word's fill ends. Some sources let a word run on under the ones after it, which
     * filled and swelled half a line at once; a word's fill is done by the time a later one
     * starts. Words that start together are sung together and keep their own ends.
     */
    fun sweepEnds(starts: LongArray, ends: LongArray): LongArray = LongArray(starts.size) { i ->
        var end = ends[i]
        for (j in i + 1 until starts.size) {
            if (starts[j] <= starts[i]) continue
            end = minOf(end, maxOf(starts[j], starts[i] + MIN_SWEEP_MS))
            break
        }
        maxOf(end, starts[i])
    }

    /**
     * When the view moves from a line whose singing ends at [sungEndMs] to the next, sung from
     * [nextStartMs] to [nextEndMs]: [leadMs] ahead of it where there's room, but not before the
     * last word has finished and settled, and never so late that the next line is half over.
     */
    fun leaveAt(sungEndMs: Long, nextStartMs: Long, nextEndMs: Long, leadMs: Long = 0L): Long {
        val earliest = nextStartMs - leadMs
        val latest = nextStartMs + minOf(MAX_HOLD_MS, (nextEndMs - nextStartMs).coerceAtLeast(0L) / 2)
        return minOf(maxOf(earliest, sungEndMs + SETTLE_MS), latest)
    }
}

/** The slow wave that runs along a break's dots, so a long one reads as waiting, not as over. */
object DotWave {
    private const val PERIOD_MS = 1_800.0
    /** How much later each dot rises than the one before it, as a share of the period. */
    private const val STEP = 0.16
    /** How much a dot grows at the top of the wave. */
    const val GROW = 0.14f

    /** 0..1: where dot [index] is on the wave [elapsedMs] into the break, starting from rest. */
    fun at(elapsedMs: Double, index: Int): Float {
        val turn = elapsedMs / PERIOD_MS - index * STEP
        if (turn <= 0.0) return 0f
        val wave = sin(turn * 2 * PI).coerceAtLeast(0.0)
        return (wave * wave).toFloat()
    }
}
