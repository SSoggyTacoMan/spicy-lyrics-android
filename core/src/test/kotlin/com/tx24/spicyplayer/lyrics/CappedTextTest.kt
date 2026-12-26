package com.tx24.spicyplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CappedTextTest {
    @Test fun readsWholeWithinTheCapAndRefusesPastIt() {
        assertEquals("héllo", "\uFEFFhéllo".byteInputStream().readTextCapped())
        assertEquals("12345", "12345".byteInputStream().readTextCapped(maxBytes = 5))
        assertNull("123456".byteInputStream().readTextCapped(maxBytes = 5))
    }
}
