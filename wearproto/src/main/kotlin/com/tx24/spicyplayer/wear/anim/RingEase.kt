package com.tx24.spicyplayer.wear.anim

import kotlin.math.abs

/**
 * The progress ring's shown value: it follows the song exactly, except that a jump (a seek) is
 * eased over [DURATION_MS] instead of snapping across.
 */
class RingEase {
    private var shown = Float.NaN
    private var from = 0f
    private var startedMs = -1L
    private var target = 0f

    /** The finger has the ring: it is where the finger is, with nothing to ease afterwards. */
    fun snap(progress: Float): Float {
        shown = progress
        target = progress
        startedMs = -1L
        return progress
    }

    fun value(progress: Float, nowMs: Long): Float {
        if (shown.isNaN()) shown = progress
        if (abs(progress - target) > JUMP && abs(progress - shown) > JUMP) {
            from = shown
            startedMs = nowMs
        }
        target = progress
        shown = if (startedMs < 0L) progress else {
            val u = ((nowMs - startedMs) / DURATION_MS.toFloat()).coerceIn(0f, 1f)
            if (u >= 1f) startedMs = -1L
            val eased = 1f - (1f - u) * (1f - u) * (1f - u)
            from + (progress - from) * eased
        }
        return shown
    }

    companion object {
        const val DURATION_MS = 300L
        /** A change bigger than this share of the song in one frame is a seek. */
        private const val JUMP = 0.01f
    }
}
