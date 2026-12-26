package com.tx24.spicyplayer.wear.anim

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordDirectionTest {
    @Test fun `words read their own way`() {
        assertTrue(WordDirection.isRtl("שלום", "שלום world"))
        assertTrue(WordDirection.isRtl("مرحبا", "مرحبا"))
        assertFalse(WordDirection.isRtl("world", "שלום world"))
        assertFalse(WordDirection.isRtl("hello", "hello"))
    }

    @Test fun `a word with no direction of its own takes the line's`() {
        assertTrue(WordDirection.isRtl("...", "שלום ..."))
        assertTrue(WordDirection.isRtl("2", "שלום 2"))
        assertFalse(WordDirection.isRtl("...", "hello ..."))
    }
}
