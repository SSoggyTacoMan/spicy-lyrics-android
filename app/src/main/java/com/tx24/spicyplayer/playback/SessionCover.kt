package com.tx24.spicyplayer.playback

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.os.Build
import kotlinx.coroutines.delay

/**
 * The song's cover as the player sent it, largest first. Null when it sent none, or only [coverUri].
 *
 * Spotify puts an empty bitmap in the cover's place for a moment while it decodes the real one. Taken
 * for a cover, it slides in and flashes the background black, so where there's a [coverUri] to go by
 * a bitmap with nothing on it is left out.
 */
internal fun MediaMetadata.coverBitmap(): Bitmap? =
    sentBitmap()?.takeUnless { coverUri() != null && it.isEmptyPicture() }

private fun MediaMetadata.sentBitmap(): Bitmap? = getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
    ?: getBitmap(MediaMetadata.METADATA_KEY_ART)
    ?: getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    ?: description?.iconBitmap

private fun Bitmap.isEmptyPicture(): Boolean {
    if (isRecycled) return true
    // A hardware bitmap's pixels can't be read where they are.
    val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE
    val readable = (if (hardware) copy(Bitmap.Config.ARGB_8888, false) else this) ?: return false
    return oneColour(readable.width, readable.height, readable::getPixel).also { if (hardware) readable.recycle() }
}

/** Whether a picture is the same colour at every point of a grid laid over it. */
internal inline fun oneColour(width: Int, height: Int, pixel: (Int, Int) -> Int): Boolean {
    if (width <= 0 || height <= 0) return true
    val first = pixel(0, 0)
    for (row in 0 until COVER_GRID) for (column in 0 until COVER_GRID) {
        if (pixel(column * (width - 1) / (COVER_GRID - 1), row * (height - 1) / (COVER_GRID - 1)) != first) return false
    }
    return true
}

internal const val COVER_GRID = 12

/** Where the player says the song's cover is. Players often send this first and the picture later, or never. */
internal fun MediaMetadata.coverUri(): String? = getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
    ?: getString(MediaMetadata.METADATA_KEY_ART_URI)
    ?: getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
    ?: description?.iconUri?.toString()

/**
 * Asking for a cover until it's there: a connection that is still coming back after the screen
 * was off, or a player that hasn't written its file yet, fails the first time and not the next.
 */
internal object CoverRetry {
    private val WAITS_MS = longArrayOf(500, 1_000, 2_000, 4_000, 8_000, 15_000, 30_000)

    /** What [load] gives, asked again after each wait; null once they've all passed. Cancel it when the song changes. */
    suspend fun <T : Any> load(wait: suspend (Long) -> Unit = { delay(it) }, load: suspend () -> T?): T? {
        load()?.let { return it }
        for (ms in WAITS_MS) {
            wait(ms)
            load()?.let { return it }
        }
        return null
    }
}
