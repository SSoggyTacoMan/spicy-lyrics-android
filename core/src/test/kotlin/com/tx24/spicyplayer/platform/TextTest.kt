package com.tx24.spicyplayer.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class TextTest {
    @Test
    fun `a cut never halves an emoji`() {
        assertEquals("ab", "ab\uD83C\uDFA7cd".cutTo(3))
        assertEquals("ab\uD83C\uDFA7", "ab\uD83C\uDFA7cd".cutTo(4))
        assertEquals("ab\uD83C\uDFA7", "ab\uD83C\uDFA7".cutTo(4))
        assertEquals("abc", "abcd".cutTo(3))
        assertEquals("", "abcd".cutTo(0))
    }
}
