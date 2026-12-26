package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class AccentContrastTest {
    /** WCAG AA for text on the watch's black, whatever the cover's colour is. */
    @Test fun `every cover colour gives a readable accent`() {
        val steps = (0..255 step 15).toList()
        var worst = 21f
        var worstColor = 0
        for (r in steps) for (g in steps) for (b in steps) {
            val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            val contrast = (songAccent(listOf(argb)).luminance() + 0.05f) / 0.05f
            if (contrast < worst) {
                worst = contrast
                worstColor = argb
            }
        }
        assertTrue("contrast $worst for ${Integer.toHexString(worstColor)}", worst >= 4.5f)
    }
}
