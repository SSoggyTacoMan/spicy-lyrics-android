package com.tx24.spicyplayer.wear.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ComplicationTest {
    @Test
    fun `the manifest names its types as watch faces know them`() {
        // The system's own names, which aren't all those of the classes: a picture is ICON.
        val known = setOf(
            "SHORT_TEXT", "LONG_TEXT", "RANGED_VALUE", "ICON", "SMALL_IMAGE", "LARGE_IMAGE", "GOAL_PROGRESS", "WEIGHTED_ELEMENTS",
        )
        val types = Regex("SUPPORTED_TYPES\"\\s+android:value=\"([^\"]+)\"").find(File("src/main/AndroidManifest.xml").readText())!!
            .groupValues[1].split(",")
        assertTrue("$types", known.containsAll(types))
    }
}
