package com.tx24.spicyplayer.wear.anim

import kotlin.math.PI
import kotlin.math.cos

/**
 * The three dots that stand in for lyrics still on their way, on the phone and the watch: the dots
 * of a break in the song, breathing one after another. They say nothing else; what has gone wrong
 * is a notice's to say.
 */
object LoadingDots {
    const val COUNT = 3
    /** One breath. */
    const val BREATH_MS = 1_800L
    /** How far each dot is behind the one before it, in breaths. */
    private const val LAG = 0.15f
    /** Lyrics that come sooner than this come without dots before them. */
    const val AFTER_MS = 450L
    /** Longer than this and it isn't loading, it's stuck: a notice takes over, with a way to try again. */
    const val STUCK_AFTER_MS = 30_000L

    /** How lit dot [index] is [elapsedMs] in, 0..1; halfway for all where nothing should move ([still]). */
    fun lit(elapsedMs: Long, index: Int, still: Boolean = false): Float {
        if (still) return 0.5f
        val breath = (elapsedMs % BREATH_MS).toFloat() / BREATH_MS - index * LAG
        return (0.5 - 0.5 * cos(2 * PI * breath)).toFloat()
    }

    fun alpha(lit: Float) = 0.22f + 0.58f * lit

    fun scale(lit: Float) = 0.86f + 0.14f * lit
}
