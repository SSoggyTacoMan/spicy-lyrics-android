package com.tx24.spicyplayer.lyrics

import java.io.File
import java.io.RandomAccessFile

/** What a font file's own header says about it, read without loading it. */
object FontTables {
    private const val TAG_TTCF = 0x74746366 // "ttcf"
    private const val TAG_FVAR = 0x66766172 // "fvar"
    private val FONT_TAGS = setOf(0x00010000, 0x4F54544F /* OTTO */, 0x74727565 /* true */, TAG_TTCF)

    /** The weights the lyrics are drawn at. */
    val WEIGHTS = listOf(400, 500, 600, 700, 800, 900)

    /** Whether [file] starts like an OpenType or TrueType font or collection. */
    fun looksLikeFont(file: File): Boolean =
        runCatching { RandomAccessFile(file, "r").use { it.readInt() } in FONT_TAGS }.getOrDefault(false)

    /** Whether the font's table directory lists an `fvar` table. Collections count as static. */
    fun isVariable(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            if (raf.readInt() == TAG_TTCF) return false
            val tables = raf.readUnsignedShort()
            raf.seek(12)
            repeat(tables) {
                if (raf.readInt() == TAG_FVAR) return true
                raf.skipBytes(12)
            }
            false
        }
    }.getOrDefault(false)
}
