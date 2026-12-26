package com.tx24.spicyplayer.wear.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class AtomicWriteTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `a write replaces the file and leaves nothing else behind`() {
        val file = folder.root.resolve("track")
        file.replaceWith { it.write("one".toByteArray()) }
        file.replaceWith { it.write("two".toByteArray()) }
        assertEquals("two", file.readText())
        assertEquals(listOf("track"), folder.root.list()!!.toList())
    }

    @Test
    fun `a write that fails part way keeps the old file`() {
        val file = folder.root.resolve("lyrics")
        file.writeText("whole")
        val failed = runCatching {
            file.replaceWith {
                it.write("ha".toByteArray())
                throw IOException("cut off")
            }
        }
        assertTrue(failed.isFailure)
        assertEquals("whole", file.readText())
        assertEquals(listOf("lyrics"), folder.root.list()!!.toList())
    }
}
