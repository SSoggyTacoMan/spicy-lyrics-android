package com.tx24.spicyplayer.wear.ui.tile

import org.junit.Assert.assertEquals
import org.junit.Test

class TileResourcesTest {
    @Test
    fun `every picture the tile's button names is registered`() {
        assertEquals(
            setOf(LyricsTileService.ICON_PLAY, LyricsTileService.ICON_PAUSE),
            LyricsTileService.tileResources().idToImageMapping.keys,
        )
    }
}
