package com.tx24.spicyplayer.playback

import android.graphics.Bitmap
import android.media.MediaMetadata
import kotlinx.coroutines.delay

/** The song's cover as the player sent it, largest first. Null when it sent none, or only [coverUri]. */
internal fun MediaMetadata.coverBitmap(): Bitmap? = getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
    ?: getBitmap(MediaMetadata.METADATA_KEY_ART)
    ?: getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    ?: description?.iconBitmap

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
