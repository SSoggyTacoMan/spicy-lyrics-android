package com.tx24.spicyplayer.wear.anim

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Seeking with the play button held: the finger turns round the screen, or the crown clicks, and
 * the song goes to [targetMs] when it's let go. The hold itself only opens the dial, so the finger
 * can lift and take its time. Turning is relative: where the finger starts means nothing, how far
 * round it goes does, one turn for the whole song.
 */
class SeekDial(private val durationMs: Long, startMs: Long, nowMs: Long) {
    /** What to do after a touch, or a while without one. */
    enum class Next { WAIT, SEEK, LEAVE }

    var targetMs: Long = startMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        private set
    val fraction: Float get() = if (durationMs > 0L) targetMs.toFloat() / durationMs else 0f

    private val from = targetMs
    /** The finger's last direction, in turns; null near the centre, where it has none. */
    private var angle: Float? = null
    private var turnedByFinger = false
    private var turnedByCrown = false
    /** The finger that opened the dial hasn't lifted yet. */
    private var opening = true
    private var down = true
    private var touchedAtMs = nowMs
    /** The target between milliseconds, so slow turning still adds up. */
    private var exact = targetMs.toDouble()

    /** A finger comes down on the open dial. */
    fun press(nowMs: Long) {
        down = true
        angle = null
        turnedByFinger = false
        touchedAtMs = nowMs
    }

    /** The finger is [x], [y] from the centre of a screen [radius] wide. */
    fun point(x: Float, y: Float, radius: Float, nowMs: Long) {
        touchedAtMs = nowMs
        if (hypot(x, y) < radius * DEAD_CENTRE) {
            angle = null
            return
        }
        val now = (atan2(y, x) / TURN).toFloat()
        angle?.let { last ->
            var turn = now - last
            if (turn > 0.5f) turn -= 1f else if (turn < -0.5f) turn += 1f
            if (turn != 0f) {
                turnedByFinger = true
                moveTo(exact + turn.toDouble() * durationMs)
            }
        }
        angle = now
    }

    /** The finger is on the ring itself, [share] of the way round. */
    fun put(share: Float, nowMs: Long) {
        touchedAtMs = nowMs
        turnedByFinger = true
        moveTo(share.toDouble() * durationMs)
    }

    /** The crown clicks [steps] on (or back). */
    fun step(steps: Int, nowMs: Long) {
        touchedAtMs = nowMs
        turnedByCrown = true
        moveTo(exact + steps.toDouble() * STEP_MS)
    }

    /** The finger lifts: a turn seeks, a tap takes what the crown chose, and the opening hold waits. */
    fun lift(nowMs: Long): Next {
        down = false
        touchedAtMs = nowMs
        val opened = opening
        opening = false
        return when {
            turnedByFinger -> Next.SEEK
            opened -> Next.WAIT
            targetMs != from -> Next.SEEK
            else -> Next.LEAVE
        }
    }

    /** With nothing touched for a while: the crown's choice is taken, an unused dial closes. */
    fun idle(nowMs: Long): Next {
        val still = nowMs - touchedAtMs
        return when {
            down -> Next.WAIT
            turnedByCrown -> if (still >= CROWN_SETTLE_MS) Next.SEEK else Next.WAIT
            still >= UNUSED_MS -> Next.LEAVE
            else -> Next.WAIT
        }
    }

    private fun moveTo(ms: Double) {
        exact = ms.coerceIn(0.0, durationMs.coerceAtLeast(0L).toDouble())
        targetMs = exact.toLong()
    }

    companion object {
        /** One click of the crown. */
        const val STEP_MS = 1_000L
        const val CROWN_SETTLE_MS = 1_500L
        const val UNUSED_MS = 5_000L
        /** Nearer the centre than this share of the radius a finger points nowhere. */
        const val DEAD_CENTRE = 0.28f
        private const val TURN = 2.0 * Math.PI
    }
}
