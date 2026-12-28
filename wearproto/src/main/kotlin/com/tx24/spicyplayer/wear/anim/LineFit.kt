package com.tx24.spicyplayer.wear.anim

/**
 * How much smaller than the chosen size a long line is drawn. A line first steps down a little to
 * save a row, and past that it wraps onto more rows: it's never drawn too small to read.
 */
object LineFit {
    /** A size to try, against the chosen one, and the rows a line may take there. */
    private class Step(val factor: Float, val rows: Int)

    private val STEPS = listOf(Step(1f, 2), Step(0.92f, 2), Step(0.92f, 3), Step(0.84f, 4), Step(0.76f, Int.MAX_VALUE))

    /** The smallest text a line steps down to, in sp. */
    const val MIN_SP = 14f

    /** The factor for a line drawn at [sizeSp], where [rowsAt] says how many rows it takes at a factor. */
    fun factor(sizeSp: Float, rowsAt: (Float) -> Int): Float {
        val floor = (MIN_SP / sizeSp.coerceAtLeast(1f)).coerceAtMost(1f)
        var tried = -1f
        var rows = 0
        for (step in STEPS) {
            val factor = maxOf(step.factor, floor)
            if (factor != tried) {
                rows = rowsAt(factor)
                tried = factor
            }
            if (rows <= step.rows) return factor
        }
        return tried
    }
}
