package com.tx24.spicyplayer.wear.anim

/** How much the watch spends on looks, chosen in its settings. */
enum class PowerMode(val backdropFps: Int, val halos: Boolean) {
    /** Everything on. */
    Smooth(24, halos = true),
    /** A slower background; the words are unchanged. */
    Balanced(16, halos = true),
    /** A still background and no halos; the words still move. */
    Battery(0, halos = false),
}

/**
 * Sheds looks while frames run long, one step at a time, and takes them back once they've been
 * on time for a while: first the halos, then background frames, then the background's motion.
 * Fed every drawn frame's time.
 */
class QualityGovernor {
    /** 0 is everything on; [MAX_LEVEL] the least. */
    var level = 0
        private set
    private var slow = 0
    private var onTime = 0

    val halos: Boolean get() = level < 1

    /** Distance blur goes with the background's motion, the last things to go. */
    val blur: Boolean get() = level < MAX_LEVEL

    /** The background's frame rate under this level and [mode]; 0 holds it still. */
    fun backdropFps(mode: PowerMode): Int = minOf(mode.backdropFps, LEVEL_FPS[level])

    fun onFrame(frameMs: Long) {
        if (frameMs > SLOW_MS) {
            slow++
            onTime = 0
        } else {
            onTime++
            // An occasional long frame is forgiven by the ones on time around it.
            if (slow > 0 && onTime % FORGIVE_EVERY == 0) slow--
        }
        if (slow >= STEP_DOWN_AFTER && level < MAX_LEVEL) {
            level++
            slow = 0
            onTime = 0
        } else if (onTime >= STEP_UP_AFTER && level > 0) {
            level--
            slow = 0
            onTime = 0
        }
    }

    companion object {
        const val MAX_LEVEL = 4
        /** A frame longer than this missed its turn at 60 Hz. */
        const val SLOW_MS = 21L
        /** Long frames, net of forgiveness, before the next thing goes. */
        const val STEP_DOWN_AFTER = 45
        private const val FORGIVE_EVERY = 4
        /** Frames on time, about ten seconds of them, before something comes back. */
        const val STEP_UP_AFTER = 600
        private val LEVEL_FPS = intArrayOf(24, 24, 20, 16, 0)
    }
}
