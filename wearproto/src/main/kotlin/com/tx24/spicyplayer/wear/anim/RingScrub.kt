package com.tx24.spicyplayer.wear.anim

import kotlin.math.floor

/** Follows a finger round the transport's ring. */
object RingScrub {
    /**
     * Where the finger is, in turns from the top, having been at [at] and now pointing at [angle]
     * (0..1). It goes the short way round, so past the top it carries on under 0 or over 1 rather
     * than leaping to the song's other end: kept within 0..1, it waits there until it comes back.
     */
    fun follow(at: Float, angle: Float): Float {
        val turn = angle - (at - floor(at))
        return at + if (turn > 0.5f) turn - 1f else if (turn < -0.5f) turn + 1f else turn
    }
}
