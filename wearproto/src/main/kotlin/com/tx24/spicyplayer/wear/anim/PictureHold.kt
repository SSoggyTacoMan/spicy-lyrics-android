package com.tx24.spicyplayer.wear.anim

/**
 * Keeps a song's picture up after the next song has started, until that one's own has come over
 * Bluetooth: the screen goes from one to the other and never through an empty background. A song
 * whose picture hasn't come in [holdMs] goes without.
 */
class PictureHold<T : Any>(private val holdMs: Long) {
    private var last: T? = null
    private var key: String? = null
    private var sinceMs = 0L

    /** What to show for song [key], whose own picture is [picture] (null: not here yet). */
    fun show(key: String?, picture: T?, nowMs: Long): T? {
        if (key != this.key) {
            this.key = key
            sinceMs = nowMs
        }
        if (picture != null) {
            last = picture
            return picture
        }
        // Nothing plays, or it took too long: the old one is let go of.
        if (key == null || nowMs - sinceMs >= holdMs) last = null
        return last
    }

    /** How long until a picture that's only being held goes; null with none held. */
    fun remainingMs(picture: T?, nowMs: Long): Long? =
        if (picture != null || last == null) null else (holdMs - (nowMs - sinceMs)).coerceAtLeast(0L)
}
