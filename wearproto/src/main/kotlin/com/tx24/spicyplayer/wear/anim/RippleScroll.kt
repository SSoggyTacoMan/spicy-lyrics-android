package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.animation.BezierEase
import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.lyrics.spicy.animation.Ease

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The phone's scroll into the next line, for a watch: the list moves on one curve while the rows
 * *below* the line being sung set off a few milliseconds later each, so the column bends into
 * place rather than sliding as a block.
 *
 * The move takes 480–750 ms depending on the room before the line, on the phone's own
 * cubic-bezier(0.4, 0.1, 0, 1); rows at and above the line go at once, each row below waits
 * 25/44/56/63 ms. A jump (a seek, a new song) is taken whole.
 */
class RippleScroll {
    private var from = 0f
    private var to = 0f
    /** The row the scroll is heading for, -1 for none. */
    var target: Int = -1
        private set
    private var startedMs = 0L
    private var durationMs = 0f
    private var jumped = true
    /** Rows set off one after another (Bloom); false moves them as one block (Spring). */
    private var rippling = true
    private var ease: Ease = BloomMotion.SCROLL_EASE

    /** Where the scroll is for [row] at [nowMs]: the same for every row when not moving. */
    fun offset(row: Int, nowMs: Long): Float {
        if (jumped || durationMs <= 0f) return to
        val delay = if (!rippling || target < 0) 0L else rowDelayMs(row - target)
        val elapsed = nowMs - startedMs - delay
        if (elapsed <= 0L) return from
        if (elapsed >= durationMs) return to
        val u = ease.at((elapsed / durationMs).toFloat())
        return from + (to - from) * u
    }

    /** True once every row has reached the goal. */
    fun settled(nowMs: Long): Boolean =
        jumped || durationMs <= 0f || nowMs - startedMs >= durationMs + if (rippling) ROW_DELAYS_MS.last() else 0L

    /** The move to [goal], started now, taking [durationMs] (clamped to what the phone uses). */
    fun start(fromValue: Float, goal: Float, targetRow: Int, nowMs: Long, durationMs: Float) {
        if (abs(goal - fromValue) < 0.01f && targetRow == target) return
        move(fromValue, goal, targetRow, nowMs, durationMs.coerceIn(MIN_MS, MAX_MS), rippling = true, BloomMotion.SCROLL_EASE)
    }

    /**
     * The phone's Spring scroll to [goal]: the whole column as one block on a front-loaded curve,
     * longer the further it goes. [scale] is the watch's px per px of the phone's 56 px lyrics,
     * which is what the phone measures the distance in.
     */
    fun glide(fromValue: Float, goal: Float, targetRow: Int, nowMs: Long, scale: Float) {
        if (abs(goal - fromValue) < 0.01f && targetRow == target) return
        val frames = sqrt(abs(goal - fromValue) / scale.coerceAtLeast(0.01f)).coerceAtMost(MAX_GLIDE_FRAMES)
        move(fromValue, goal, targetRow, nowMs, frames / 60f * 1_000f, rippling = false, GLIDE_EASE)
    }

    private fun move(fromValue: Float, goal: Float, targetRow: Int, nowMs: Long, durationMs: Float, rippling: Boolean, ease: Ease) {
        from = fromValue
        to = goal
        target = targetRow
        startedMs = nowMs
        this.durationMs = durationMs
        this.rippling = rippling
        this.ease = ease
        jumped = false
    }

    /** Taken whole: a seek, a new song, or the crown being turned. */
    fun jump(value: Float) {
        from = value
        to = value
        durationMs = 0f
        jumped = true
        target = -1
    }

    /** The value the rows are heading for. */
    val goal: Float get() = to

    companion object {
        const val MIN_MS = 480f
        const val MAX_MS = 750f
        private const val MAX_GLIDE_FRAMES = 90f
        private val GLIDE_EASE = BezierEase(0.4f, 0f, 0f, 1f)
        private val ROW_DELAYS_MS = longArrayOf(0L, 25L, 44L, 56L, 63L)

        /** How long a row [below] the line waits before it sets off. */
        fun rowDelayMs(below: Int): Long =
            if (below <= 0) 0L else ROW_DELAYS_MS[minOf(below, ROW_DELAYS_MS.size - 1)]

        /**
         * The move's length from the room before the next line: straight on from the one before
         * is the quickest, a long instrumental the slowest, as the phone times it.
         */
        fun durationFor(roomMs: Long): Float {
            val gap = roomMs.coerceIn(200L, 750L)
            val share = (gap - 200f) / 550f
            return MIN_MS + (MAX_MS - MIN_MS) * share
        }
    }
}
