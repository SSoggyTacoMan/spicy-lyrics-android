package com.tx24.spicyplayer.wear.anim

/**
 * Where ambient text sits on screens that ask for burn-in protection: moved a few dp on every
 * ambient update (about a minute apart), so no pixel is lit by the same edge for long.
 */
object AmbientShift {
    private val STEPS = listOf(0 to 0, 4 to -4, -4 to 4, 4 to 4, -4 to -4)

    /** The (x, y) offset in dp for ambient update number [update]. */
    fun offsetDp(update: Int): Pair<Int, Int> = STEPS[Math.floorMod(update, STEPS.size)]
}
