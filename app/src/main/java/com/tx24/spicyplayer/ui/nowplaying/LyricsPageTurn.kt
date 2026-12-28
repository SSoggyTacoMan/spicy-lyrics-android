package com.tx24.spicyplayer.ui.nowplaying

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.translation.TranslationResult

/** Everything a song's lyrics are drawn from, kept together so a song on its way out keeps its own. */
internal data class LyricsPage(
    /** The song's own key; null when none plays. */
    val song: String?,
    val lyrics: LyricsState,
    val translation: TranslationResult? = null,
    val romanize: Boolean = false,
    val romanizationCredit: String? = null,
)

/**
 * Which lyrics are on screen while songs change. A new song's don't replace the last one's at
 * once: those stay, held still at the moment they were left, and fade out ([leaving]); then the
 * newest page fades in. A song that comes straight back (a player opening a new session, a skip
 * and back) just stays.
 */
internal class LyricsPageTurn(first: LyricsPage) {
    var page by mutableStateOf(first)
        private set

    /** The last song's lyrics are on their way out. */
    var leaving by mutableStateOf(false)
        private set

    /** How visible the page is, 0..1. */
    var alpha by mutableFloatStateOf(if (first.lyrics is LyricsState.Ready) 1f else 0f)

    /** The song's time when it was left. */
    private var heldMs = 0L
    private var next = first

    fun offer(incoming: LyricsPage) {
        next = incoming
        when {
            incoming.song == page.song -> {
                // Lyrics after the loading page fade in; anything else about a song changes in place.
                if (page.lyrics !is LyricsState.Ready && incoming.lyrics is LyricsState.Ready) alpha = 0f
                if (page != incoming) page = incoming
                leaving = false
            }
            page.lyrics is LyricsState.Ready -> leaving = true
            else -> show(incoming)
        }
    }

    /** The old page is gone: the newest one takes its place, still unseen. */
    fun turned() {
        if (leaving) show(next)
    }

    /** The lyrics' time: the song's own [nowMs] while it's the one playing ([live]), else where it was left. */
    fun timeMs(live: String?, nowMs: () -> Long): Long {
        if (live == page.song) heldMs = nowMs()
        return heldMs
    }

    private fun show(incoming: LyricsPage) {
        leaving = false
        alpha = 0f
        page = incoming
    }

    companion object {
        const val OUT_MS = 260
        const val IN_MS = 320
        /** How long a lookup may take before the loading page shows: most are quicker. */
        const val SKELETON_AFTER_MS = 700L
        /** How long no song has to play before that's said: players close one session before the next. */
        const val IDLE_AFTER_MS = 700L
    }
}
