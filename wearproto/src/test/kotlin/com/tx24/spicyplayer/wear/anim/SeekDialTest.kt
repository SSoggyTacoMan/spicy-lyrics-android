package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.wear.anim.SeekDial.Next
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SeekDialTest {
    private val song = 240_000L
    private fun dial(at: Long = 60_000L) = SeekDial(song, at, nowMs = 0L)

    /** Turns the finger from [from] to [to] turns, at [reach] of the radius. */
    private fun SeekDial.turn(from: Double, to: Double, reach: Double = 0.8, nowMs: Long = 100L) {
        for (i in 0..40) {
            val a = (from + (to - from) * i / 40) * 2 * PI
            point((cos(a) * 100 * reach).toFloat(), (sin(a) * 100 * reach).toFloat(), 100f, nowMs)
        }
    }

    @Test fun `the hold that opens it can lift without seeking`() {
        val dial = dial()
        dial.point(3f, 2f, 100f, 50L)
        assertEquals(Next.WAIT, dial.lift(100L))
        assertEquals(60_000L, dial.targetMs)
    }

    @Test fun `a quarter turn is a quarter of the song, wherever it starts`() {
        for (start in listOf(0.0, 0.3, 0.9)) {
            val dial = dial()
            dial.turn(start, start + 0.25)
            assertEquals(120_000.0, dial.targetMs.toDouble(), 50.0)
            assertEquals(Next.SEEK, dial.lift(200L))
        }
    }

    @Test fun `turning back goes back`() {
        val dial = dial()
        dial.turn(0.5, 0.375)
        assertEquals(30_000.0, dial.targetMs.toDouble(), 50.0)
    }

    @Test fun `it stops at the ends and answers at once when turned the other way`() {
        val dial = dial(230_000L)
        dial.turn(0.0, 0.5)
        assertEquals(song, dial.targetMs)
        dial.turn(0.5, 0.375)
        assertEquals(210_000.0, dial.targetMs.toDouble(), 50.0)
    }

    @Test fun `a finger near the centre points nowhere`() {
        val dial = dial()
        dial.turn(0.0, 0.5, reach = 0.1)
        assertEquals(60_000L, dial.targetMs)
    }

    @Test fun `crossing the centre doesn't count as half a turn`() {
        val dial = dial()
        for (x in 80 downTo -80 step 4) dial.point(x.toFloat(), 0.5f, 100f, 100L)
        assertEquals(60_000.0, dial.targetMs.toDouble(), 2_000.0)
    }

    @Test fun `the crown steps seconds and is taken once left alone`() {
        val dial = dial()
        dial.lift(100L)
        dial.step(5, 1_000L)
        dial.step(-2, 1_200L)
        assertEquals(63_000L, dial.targetMs)
        assertEquals(Next.WAIT, dial.idle(1_200L + SeekDial.CROWN_SETTLE_MS - 1))
        assertEquals(Next.SEEK, dial.idle(1_200L + SeekDial.CROWN_SETTLE_MS))
    }

    @Test fun `a tap takes the crown's choice, and closes an unused dial`() {
        val turned = dial().apply { lift(100L); step(5, 200L); press(300L) }
        assertEquals(Next.SEEK, turned.lift(350L))
        val unused = dial().apply { lift(100L); press(300L) }
        assertEquals(Next.LEAVE, unused.lift(350L))
    }

    @Test fun `opened and let go at once, as a screen reader does, it waits for the crown`() {
        val dial = dial()
        assertEquals(Next.WAIT, dial.lift(0L))
        assertEquals(Next.WAIT, dial.idle(100L))
        dial.step(10, 200L)
        assertEquals(Next.SEEK, dial.idle(200L + SeekDial.CROWN_SETTLE_MS))
        assertEquals(70_000L, dial.targetMs)
    }

    @Test fun `left alone it closes, but never under a finger`() {
        val dial = dial()
        assertEquals(Next.WAIT, dial.idle(60_000L))
        dial.lift(60_000L)
        assertEquals(Next.LEAVE, dial.idle(60_000L + SeekDial.UNUSED_MS))
    }

    @Test fun `a song without a length has nowhere to go`() {
        val dial = SeekDial(0L, 5_000L, 0L)
        dial.step(3, 10L)
        assertEquals(0L, dial.targetMs)
        assertTrue(dial.fraction == 0f)
    }
}
