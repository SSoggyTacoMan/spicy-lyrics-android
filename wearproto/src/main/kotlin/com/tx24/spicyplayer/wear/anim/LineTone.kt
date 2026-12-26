package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion

/**
 * How bright a line's words are drawn: the phone's own tones, so a line at rest is as dim as the
 * phone's and no dimmer.
 */
object LineTone {
    /** The sung and unsung tones of a line: Bloom lights less of the rest than Spring. */
    fun tones(style: AnimStyle, background: Boolean): Pair<Float, Float> = when (style) {
        AnimStyle.Bloom -> (if (background) BloomMotion.BACKGROUND_LIT else BloomMotion.LIT) to BloomMotion.UNLIT
        AnimStyle.Spring -> if (background) 0.60f to 0.30f else 0.85f to 0.50f
    }

    /**
     * The alpha of a line that isn't being sung. Under Bloom the pose's opacity carries the
     * dimming after a line ends (between its rest and full); under Spring it is the line's own
     * opacity. With sung lines not faded, they stay at their sung tone.
     */
    fun resting(style: AnimStyle, background: Boolean, state: ElementState, opacity: Float, fadePrevious: Boolean): Float {
        val (sung, unsung) = tones(style, background)
        if (!fadePrevious && state == ElementState.Sung) return sung
        return when (style) {
            AnimStyle.Bloom -> {
                val rest = if (background) REST_BACKGROUND else REST_OPACITY
                unsung + (sung - unsung) * ((opacity - rest) / (1f - rest)).coerceIn(0f, 1f)
            }
            AnimStyle.Spring -> (if (state == ElementState.Sung) sung else unsung) * opacity
        }.coerceIn(0f, 1f)
    }
}
