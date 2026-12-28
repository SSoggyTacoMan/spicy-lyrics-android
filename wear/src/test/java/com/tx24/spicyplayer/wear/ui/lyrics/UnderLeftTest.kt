package com.tx24.spicyplayer.wear.ui.lyrics

import androidx.compose.ui.text.style.TextAlign
import org.junit.Assert.assertEquals
import org.junit.Test

/** A translation or a romanization hangs under its line the way the line itself is aligned. */
class UnderLeftTest {
    /** In a column of 300 from 50, a line 200 wide that starts at 100. */
    private fun at(underWidth: Int, align: TextAlign, rtl: Boolean = false) =
        underLeft(100f, 200, underWidth, align, rtl, left = 50f, columnWidth = 300f)

    @Test
    fun `a centred line has it under its middle, narrower or wider`() {
        assertEquals(150f, at(100, TextAlign.Center), 0f)
        assertEquals(75f, at(250, TextAlign.Center), 0f)
    }

    @Test
    fun `a line to one side shares that edge`() {
        assertEquals(100f, at(100, TextAlign.Start), 0f)
        assertEquals(200f, at(100, TextAlign.End), 0f)
    }

    @Test
    fun `a line that reads right to left starts at its right`() {
        assertEquals(200f, at(100, TextAlign.Start, rtl = true), 0f)
        assertEquals(100f, at(100, TextAlign.End, rtl = true), 0f)
        assertEquals(150f, at(100, TextAlign.Center, rtl = true), 0f)
    }

    @Test
    fun `it never leaves the column`() {
        assertEquals(50f, at(300, TextAlign.Start), 0f)
        assertEquals(50f, at(300, TextAlign.End), 0f)
        assertEquals(80f, underLeft(200f, 100, 270, TextAlign.Start, rtl = false, left = 50f, columnWidth = 300f), 0f)
    }
}
