package com.tx24.spicyplayer.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueCoversTest {
    @Test
    fun `only named hosts out on the web are asked for a cover`() {
        listOf("i.scdn.co", "lh3.googleusercontent.com").forEach { assertTrue(it, QueueCovers.isPublicHost(it)) }
        listOf(null, "", "localhost", "router", "192.168.1.1", "127.0.0.1", "[::1]", "::1", "nas.local", "metadata.google.internal", "printer.lan.")
            .forEach { assertFalse("$it", QueueCovers.isPublicHost(it)) }
    }
}
