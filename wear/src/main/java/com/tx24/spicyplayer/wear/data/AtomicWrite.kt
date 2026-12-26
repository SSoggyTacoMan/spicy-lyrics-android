package com.tx24.spicyplayer.wear.data

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Writes a cache file in one step: the tile, the complication and the next launch read these from
 * other threads, and a process killed half way through must leave the old file, not half of one.
 */
internal fun File.replaceWith(write: (OutputStream) -> Unit) {
    val temp = File.createTempFile(name, ".tmp", parentFile)
    try {
        FileOutputStream(temp).use(write)
        Files.move(temp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        // Already gone once moved.
        Files.deleteIfExists(temp.toPath())
    }
}
