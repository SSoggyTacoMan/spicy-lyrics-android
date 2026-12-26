package com.tx24.spicyplayer.lyrics

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** No lyrics file comes near this; one past it is something else and isn't read into memory. */
const val MAX_LYRICS_FILE_BYTES = 4 * 1024 * 1024

/** The stream's UTF-8 text without a byte-order mark, or null past [maxBytes]. */
fun InputStream.readTextCapped(maxBytes: Int = MAX_LYRICS_FILE_BYTES): String? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val read = read(buffer)
        if (read < 0) return out.toString(Charsets.UTF_8.name()).removePrefix("\uFEFF")
        if (out.size() + read > maxBytes) return null
        out.write(buffer, 0, read)
    }
}
