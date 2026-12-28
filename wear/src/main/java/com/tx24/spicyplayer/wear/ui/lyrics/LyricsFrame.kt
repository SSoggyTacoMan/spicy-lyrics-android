package com.tx24.spicyplayer.wear.ui.lyrics

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tx24.spicyplayer.lyrics.spicy.animation.SpringMotion
import com.tx24.spicyplayer.wear.anim.AnimStyle
import com.tx24.spicyplayer.wear.anim.ElementState
import com.tx24.spicyplayer.wear.anim.LinePose
import com.tx24.spicyplayer.wear.anim.ManualScroll
import com.tx24.spicyplayer.wear.data.Diagnostics
import com.tx24.spicyplayer.wear.anim.QualityGovernor
import com.tx24.spicyplayer.wear.anim.Motion
import com.tx24.spicyplayer.wear.anim.RippleScroll
import com.tx24.spicyplayer.wear.anim.WearAnimator
import kotlin.math.abs

/**
 * What the screen keeps between frames, and the one place a frame is stepped: the animator, the
 * scroll, and the hand's own scroll, all moved on by [tick] from the page's single frame clock.
 *
 * [poses] is filled in place by the animator and [posesVersion] ticks up every frame, so the
 * canvas redraws without a whole-song list being allocated each time.
 */
internal class LyricsFrame(val style: AnimStyle) {
    val animator = WearAnimator()
    /** Where the lyrics sit on screen: the song's own ripple, a row at a time. */
    val scroll = RippleScroll()
    /** The crown's or a finger's own scroll: bounded, with momentum, snapping to lines. */
    val manual = ManualScroll()
    /** The row the scroll last aimed at, so a new line starts a new move and nothing restarts it. */
    var scrollRow = -1
    /** Sheds halos, then background frames, when frames keep running long. */
    val quality = QualityGovernor()
    /** [QualityGovernor.level], as state: what the screen draws follows it. */
    var level by mutableIntStateOf(0)
        private set
    private var lastPositionMs = Long.MIN_VALUE
    private var stillFrames = 0
    private var lastFrameMs = 0L

    /** Filled in place by the animator every frame. */
    val poses = ArrayList<LinePose>()
    /** Ticked every frame, so the canvas redraws as the words do. */
    var posesVersion by mutableIntStateOf(0)
        private set
    var nowMs = 0L
        private set
    var viewport = 1f
    /** The row the hand's scroll last snapped to, for the crown's tick. */
    var snappedRow = -1
        private set

    /** The lyrics are being scrolled by hand, so the song's row may not be the one on screen. */
    val browsing: Boolean get() = manual.holding(nowMs)

    /** Nothing is moving: the song is paused or between words, the scroll has settled, no finger. */
    val quiet: Boolean get() = standing && !browsing && stillFrames > WearAnimator.settleFrames(style) && appearing >= 1f

    /** When the column was last put on another line in one step, with motion off. */
    private var cutAtMs = 0L

    /** 0..1: with motion off a new line fades in where it stands, rather than the screen changing in a frame. */
    val appearing: Float get() = ((nowMs - cutAtMs) / CUT_FADE_MS).coerceIn(0f, 1f)

    /**
     * One frame with the transport up over the lyrics: the ring's clock ticks (so the ring and
     * the seconds redraw), but no word is posed: the lyrics are hidden, and posing them would
     * be most of a watch's frame budget for nothing.
     */
    fun tickChrome(nowMs: Long) {
        this.nowMs = nowMs
        lastFrameMs = nowMs
        posesVersion++
    }

    /** Called while asleep: anything that should start the frames again clears the count. */
    fun wakeIfMoved(positionMs: Long) {
        if (positionMs != lastPositionMs || browsing) {
            lastPositionMs = positionMs
            stillFrames = 0
            standing = false
        }
    }

    private var standing = false

    /** A new layout (a new song): open on the line being sung rather than the top of the song. */
    fun openOn(layout: LyricsLayout, positionMs: Long) {
        val first = layout.active(positionMs)
        if (first >= 0) scroll.jump(focusFor(layout, layout.rows[first].index))
        scrollRow = -1
        manual.jumpTo(scroll.goal)
        animator.step(layout.animRows, positionMs, 0f, Motion.Full, style, layout.fontPx, true, poses)
        posesVersion++
    }

    /**
     * One frame at [nowMs], with the song at [positionMs]: steps the words, the scroll and the
     * hand's own scroll. Returns the row the hand's scroll snapped to this frame, or -1, so the
     * caller can tick haptically.
     */
    fun tick(
        layout: LyricsLayout,
        positionMs: Long,
        nowMs: Long,
        motion: Motion,
        fadePrevious: Boolean,
        /** Off, a new line fades in where it stands instead of the column moving to it. */
        smooth: Boolean = true,
    ): Int {
        val cuts = motion == Motion.None || !smooth
        val dtMs = if (lastFrameMs == 0L) FRAME_MS else (nowMs - lastFrameMs).coerceIn(1L, MAX_FRAME_MS)
        lastFrameMs = nowMs
        this.nowMs = nowMs
        posesVersion++
        // A seek (the song moved by over a second more than the time did) is taken at once, as
        // the phone does, rather than sliding through the song.
        val seeked = lastPositionMs != Long.MIN_VALUE && abs(positionMs - lastPositionMs - dtMs) > SEEK_MS
        animator.step(layout.animRows, positionMs, dtMs / 1_000f, motion, style, layout.fontPx, fadePrevious, poses)
        track(dtMs, positionMs)
        var ticked = -1
        if (browsing) {
            // The crown or a finger moves the lyrics themselves, with momentum and a snap.
            scroll.jump(manual.value)
            scrollRow = -1
            ticked = manual.tick(nowMs, layout.rows.size, { focusFor(layout, it) })
            if (ticked >= 0) snappedRow = ticked
        } else {
            val active = activeRow(layout, poses, positionMs)
            if (active >= 0) {
                // The next line after the song's place, and the room before it: the move into a
                // line takes longer the more room there is before it, as the phone times it.
                val next = if (style == AnimStyle.Spring) -1
                else layout.rows.indexOfFirst { it is LyricsLayout.Vocal && it.startMs > positionMs }
                val goalRow = if (next >= 0) next else active
                val room = roomBefore(layout, goalRow, positionMs)
                val duration = RippleScroll.durationFor(room)
                // The move starts before the line does, as far ahead as it takes, so the words
                // arrive with the voice rather than after it.
                // With no move the change is one step, so it waits for the line to be over.
                val lead = !cuts && next >= 0 && layout.rows[next].startMs - positionMs <= minOf(duration, room.toFloat())
                val goal = when {
                    // Spring leaves a line once its last word has settled, ahead of the next if there's room.
                    style == AnimStyle.Spring -> springRow(layout, positionMs, if (cuts) 0L else SPRING_LEAD_MS).takeIf { it >= 0 } ?: active
                    lead -> next
                    else -> active
                }
                val target = focusFor(layout, goal)
                val current = scroll.offset(goal, nowMs)
                // A seek or a new song: taken at once, so the whole song doesn't slide past. With
                // motion or smooth scrolling off, every line change is.
                if (cuts || seeked || abs(target - current) > viewport * JUMP_VIEWPORTS) {
                    if (cuts && !seeked && abs(target - current) > 1f) cutAtMs = nowMs
                    scroll.jump(target)
                    scrollRow = -1
                } else if (goal != scrollRow) {
                    if (style == AnimStyle.Spring) scroll.glide(current, target, goal, nowMs)
                    else scroll.start(current, target, goal, nowMs, duration)
                    scrollRow = goal
                }
            }
            // A crown or finger that takes over starts from where the column is now.
            manual.follow(scroll.offset(maxOf(scroll.target, 0), nowMs))
        }
        return ticked
    }

    /** A frame went by: measures how long they take and how much is moving. */
    private fun track(dtMs: Long, positionMs: Long) {
        if (positionMs == lastPositionMs) stillFrames++ else {
            lastPositionMs = positionMs
            stillFrames = 0
        }
        standing = stillFrames > 0 && scroll.settled(nowMs) && !browsing
        quality.onFrame(dtMs)
        level = quality.level
        Diagnostics.frames.add(dtMs)
        Diagnostics.qualityLevel = quality.level
    }

    companion object {
        const val FRAME_MS = 16L
        private const val CUT_FADE_MS = 260f
        /** How faint the lines start after a step to another. */
        const val CUT_FROM = 0.25f
        /** A jump in the song this far past the time that went by is a seek. */
        const val SEEK_MS = 1_000L
        /** How far ahead of a line Spring sets off for it, when the line before is over. */
        const val SPRING_LEAD_MS = 320L
        const val MAX_FRAME_MS = 100L
        /** Beyond this much screen the scroll jumps rather than gliding. */
        const val JUMP_VIEWPORTS = 1.2f
    }
}

/** The silence before [row] starts, which decides how long the move into it takes. */
internal fun roomBefore(layout: LyricsLayout, row: Int, positionMs: Long): Long {
    for (i in row - 1 downTo 0) {
        val previous = layout.rows.getOrNull(i) ?: break
        if (previous is LyricsLayout.Vocal) {
            return (layout.rows[row].startMs - previous.endMs).coerceAtLeast(0L)
        }
    }
    return (layout.rows.getOrNull(row)?.startMs ?: 0L).coerceAtLeast(0L)
}

/** The scroll at which [row] sits where the eye is: its middle, or for a break a little under it. */
internal fun focusFor(layout: LyricsLayout, row: Int): Float {
    val entry = layout.rows.getOrNull(row) ?: return 0f
    return layout.tops.getOrElse(row) { 0f } + (entry.heightPx - entry.gapPx) / 2f + entry.eyePx
}

/**
 * The row Spring's view is on at [positionMs]: a line keeps it until its last word has filled and
 * settled, then the next one takes it, [leadMs] before it starts where there's room.
 */
internal fun springRow(layout: LyricsLayout, positionMs: Long, leadMs: Long): Int {
    val at = layout.active(positionMs)
    val row = layout.rows.getOrNull(at) ?: return -1
    val previous = layout.rows.getOrNull(at - 1)
    if (previous != null && positionMs < SpringMotion.leaveAt(previous.endMs, row.startMs, row.endMs)) return at - 1
    val next = layout.rows.getOrNull(at + 1) ?: return at
    return if (positionMs >= SpringMotion.leaveAt(row.endMs, next.startMs, next.endMs, leadMs)) at + 1 else at
}

/** The row being sung, or the nearest row when the song is between lines. */
internal fun activeRow(layout: LyricsLayout, poses: List<LinePose>, positionMs: Long): Int {
    val index = poses.indexOfFirst { it.state == ElementState.Active }
    if (index >= 0) return layout.animRows.getOrNull(index)?.row ?: -1
    val nearest = layout.active(positionMs)
    return if (nearest >= 0) layout.rows[nearest].index else -1
}

/** The row's own words as one line of text, for the screen reader. */
internal fun lineTextAt(layout: LyricsLayout, row: Int): String {
    val vocal = layout.rows.getOrNull(row) as? LyricsLayout.Vocal ?: return ""
    return vocal.lead.text.trim()
}

/** The row at [y] on the screen, for a tap. */
internal fun rowAt(layout: LyricsLayout, scroll: RippleScroll, y: Float, viewport: Float, focus: Float, nowMs: Long): Int {
    val focusY = viewport * focus
    for (row in layout.rows) {
        val content = row.heightPx - row.gapPx
        val centre = focusY - scroll.offset(row.index, nowMs) + layout.tops[row.index] + content / 2f
        if (y >= centre - content / 2f && y <= centre + content / 2f) return row.index
    }
    return -1
}
