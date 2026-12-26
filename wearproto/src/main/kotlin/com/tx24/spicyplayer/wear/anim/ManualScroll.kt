package com.tx24.spicyplayer.wear.anim

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The lyrics scrolled by hand (the crown or a drag): the column's own offset, with the limits
 * kept, a little momentum after the finger or crown stops, a snap to the nearest line once it
 * settles, and a tick for every line crossed so the crown can click.
 *
 * [min] and [max] bound the offset: the first and last rows can reach the eye. A finger or the
 * crown can pull a little past them, at half speed, and the column springs back when let go.
 * Plain Kotlin, so it's tested with `:wearproto:test`.
 */
class ManualScroll(initial: Float = 0f) {
    /** The column's limits: the first and last rows' focus offsets, so it can't go into empty space. */
    var min = Float.NEGATIVE_INFINITY
    var max = Float.POSITIVE_INFINITY

    /** Where the column is now, in px. */
    var value = initial.coerceIn(min, max)
        private set
    /** True while a finger or the crown has it. */
    var active = false
        private set
    private var velocity = 0f
    private var lastEventMs = 0L
    private var lastTickRow = Int.MIN_VALUE

    /** The lyrics stay where the hand left them this long after the last event. */
    fun holding(nowMs: Long): Boolean = lastEventMs != 0L && nowMs - lastEventMs < HOLD_MS

    /** A scroll event of [deltaPx] at [nowMs]: moves the column and keeps some speed. */
    fun onScroll(deltaPx: Float, nowMs: Long) {
        active = true
        lastEventMs = nowMs
        // Past either end the column resists, as the phone's does.
        val past = value < min || value > max || value + deltaPx < min || value + deltaPx > max
        value = if (past) rubber(value, deltaPx) else value + deltaPx
        // A running average of the recent speed, in px/ms.
        velocity = velocity * 0.6f + (deltaPx / FRAME_MS) * 0.4f
    }

    fun release() {
        active = false
    }

    private fun rubber(from: Float, delta: Float): Float {
        // The part of the move up to the end goes whole; the rest at half speed, and no further
        // than [OVERSCROLL_PX].
        val next = from + delta
        val end = if (delta > 0f) max else min
        val inside = if (delta > 0f) minOf(next, maxOf(from, end)) else maxOf(next, minOf(from, end))
        val beyond = (next - inside) * RESISTANCE
        return (inside + beyond).coerceIn(min - OVERSCROLL_PX, max + OVERSCROLL_PX)
    }

    /**
     * The song moved the column to [value] while no hand is on it: a scroll by hand starts from
     * here, not from wherever it was last left.
     */
    fun follow(value: Float) {
        this.value = value
        velocity = 0f
    }

    /** The row nearest the eye at [value], for the snap and the ticks: [focusAt] maps a row to the offset that puts it there. */
    fun nearestRow(rowCount: Int, focusAt: (Int) -> Float): Int {
        if (rowCount <= 0) return -1
        var best = 0
        var bestDistance = Float.MAX_VALUE
        for (row in 0 until rowCount) {
            val distance = abs(focusAt(row) - value)
            if (distance < bestDistance) {
                bestDistance = distance
                best = row
            }
        }
        return best
    }

    /**
     * One frame at [nowMs]: coasts on the momentum while the crown is still moving, then snaps
     * to [snap] (the nearest row's offset) once it has settled. Returns the row snapped to, or -1,
     * so the caller can tick haptically when it changes.
     */
    fun tick(nowMs: Long, rowCount: Int, focusAt: (Int) -> Float, snap: Boolean = true): Int {
        if (active) return -1
        val bound = value.coerceIn(min, max)
        if (value != bound) {
            // Sprung back from past an end, then snapped as anywhere else.
            velocity = 0f
            value += (bound - value) * RETURN_EASE
            if (abs(bound - value) < SNAP_EPS) value = bound
            return -1
        }
        val sinceEvent = nowMs - lastEventMs
        if (abs(velocity) > MIN_VELOCITY && sinceEvent < COAST_MAX_MS) {
            // The crown's speed carries on for a moment, decaying.
            value = (value + velocity * FRAME_MS).coerceIn(min, max)
            velocity *= FRICTION
            if (abs(velocity) <= MIN_VELOCITY) velocity = 0f
            return -1
        }
        velocity = 0f
        if (!snap) return -1
        val row = nearestRow(rowCount, focusAt)
        val target = focusAt(row)
        if (abs(target - value) < SNAP_EPS) {
            value = target
            return -1
        }
        // Ease toward the line's place; when it lands, report it once.
        value += (target - value) * SNAP_EASE
        if (abs(target - value) < SNAP_EPS) {
            value = target
            if (row != lastTickRow) {
                lastTickRow = row
                return row
            }
        }
        return -1
    }

    /** A tick for every row crossed while scrubbing, for the crown's click. */
    fun crossedRow(rowCount: Int, focusAt: (Int) -> Float): Int {
        val row = nearestRow(rowCount, focusAt)
        if (row != lastTickRow) {
            lastTickRow = row
            return row
        }
        return -1
    }

    fun jumpTo(value: Float) {
        this.value = value.coerceIn(min, max)
        velocity = 0f
        active = false
    }

    companion object {
        /** The lyrics stay where the hand left them this long after the last event. */
        const val HOLD_MS = 4_000L
        /** How long after the last event the crown's speed may carry on. */
        const val COAST_MAX_MS = 300L
        private const val FRAME_MS = 16L
        private const val MIN_VELOCITY = 0.02f
        private const val FRICTION = 0.90f
        private const val SNAP_EPS = 0.5f
        private const val SNAP_EASE = 0.18f
        /** How much of a pull past an end moves the column, and the furthest it goes. */
        private const val RESISTANCE = 0.5f
        const val OVERSCROLL_PX = 60f
        /** The share of the way back to the end each frame: the phone's 12 per second at 60 fps. */
        private const val RETURN_EASE = 0.2f
    }
}
