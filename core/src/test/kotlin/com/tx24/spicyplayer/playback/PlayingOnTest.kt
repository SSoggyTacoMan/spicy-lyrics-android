package com.tx24.spicyplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayingOnTest {
    @Test
    fun `the player's own word for the device wins`() {
        assertEquals(PlayingOn("Kitchen", PlayingOnKind.OTHER, remote = true), PlayingOn.remote("Kitchen", "Listening on MacBook Air"))
    }

    @Test
    fun `a line that says where it plays gives the name, another line gives nothing`() {
        assertEquals(PlayingOn("MacBook Air", PlayingOnKind.COMPUTER, remote = true), PlayingOn.remote(null, "Listening on MacBook Air"))
        assertEquals("Living Room TV", PlayingOn.remote(" ", "Playing on  Living Room TV ")?.name)
        assertEquals("Woonkamer", PlayingOn.remote(null, "Luistert op Woonkamer")?.name)
        assertNull(PlayingOn.remote(null, "Discovery (Deluxe)"))
        assertNull(PlayingOn.remote(null, "Playing on "))
        assertNull(PlayingOn.remote(null, null))
    }

    @Test
    fun `the kind is told from the name`() {
        mapOf(
            "MacBook Air" to PlayingOnKind.COMPUTER, "Galaxy Buds3 Pro" to PlayingOnKind.HEADPHONES, "WH-1000XM5" to PlayingOnKind.HEADPHONES,
            "Sonos Move" to PlayingOnKind.SPEAKER, "BRAVIA 4K" to PlayingOnKind.TV, "My BMW" to PlayingOnKind.CAR, "Pixel 9" to PlayingOnKind.PHONE,
            "Headphones" to PlayingOnKind.HEADPHONES, "Bedroom" to PlayingOnKind.OTHER,
        ).forEach { (name, kind) -> assertEquals(name, kind, PlayingOn.kindOf(name)) }
    }

    @Test
    fun `a long name is one short line`() {
        val long = PlayingOn.named("a".repeat(200))!!
        assertEquals(PlayingOn.MAX_NAME, long.name.length)
        assertNull(PlayingOn.named("  "))
    }
}
