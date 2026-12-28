package com.tx24.spicyplayer.wear.settings

/**
 * How the look's choices become sizes, as shares of the watch's screen: used by the watch to lay
 * the lyrics out and by the phone to show how they will look.
 */
object LookMetrics {
    /** The sung line's text size as a share of the screen's diameter. One line on its own can take the screen; three share it. */
    fun textShare(look: WatchLook): Float = textShare(look[LookSettings.linesShown], look[LookSettings.textSize])

    fun textShare(lines: LinesShown, size: TextSize): Float = (if (lines == LinesShown.One) 0.118f else 0.086f) * size.scale

    /** The lyric column's width as a share of the diameter, before it's kept inside the circle. */
    fun columnShare(lines: LinesShown, width: LineWidth): Float = CONTENT_SHARE * width.scale * if (lines.beside == 0) 1.06f else 1f

    /** The lines around the sung one are drawn this much smaller, and this much fainter. */
    const val NEIGHBOUR_SCALE = 0.88f
    const val NEIGHBOUR_FADE = 0.55f
    /** A romanization or translation under a line, against the line's own size. */
    const val UNDER_SCALE = 0.58f
    private const val CONTENT_SHARE = 0.80f
}
