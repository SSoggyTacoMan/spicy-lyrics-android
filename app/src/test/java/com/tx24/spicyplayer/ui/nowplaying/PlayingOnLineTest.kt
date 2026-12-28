package com.tx24.spicyplayer.ui.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayingOnLineTest {
    @Test
    fun `the device's text follows the artists' but never gets too small to read`() {
        assertEquals(15f, deviceTextSizeSp(20f))
        assertEquals(11f, deviceTextSizeSp(12f))
    }

    @Test
    fun `it only shows where the bar has room under the song`() {
        // The slimmest header on a tall phone, then the same in a short window.
        assertTrue(deviceLineFits(barHeightSp = 73f, textHeightSp = 42f, artistsSizeSp = 13f))
        assertFalse(deviceLineFits(barHeightSp = 48f, textHeightSp = 42f, artistsSizeSp = 13f))
    }
}
