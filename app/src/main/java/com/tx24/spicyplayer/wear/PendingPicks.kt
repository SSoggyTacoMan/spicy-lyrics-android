package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.settings.WatchLook

/**
 * Settings picked on the phone that the watch hasn't confirmed. The watch reports its settings as
 * they change, and a report on its way while something was picked here still has the old value: for
 * [holdMs] what was picked stands over it. A report that agrees settles the pick, and what is
 * changed on the watch after that counts at once. No Android code.
 */
internal class PendingPicks(private val holdMs: Long = 4_000L) {
    private data class Pick(val value: String, val atMs: Long)

    private val picks = HashMap<String, Pick>()

    fun set(values: Map<String, String>, nowMs: Long) {
        values.forEach { (key, value) -> picks[key] = Pick(value, nowMs) }
    }

    /** [reported] by the watch, with what it can't have heard of yet put over it. */
    fun over(reported: WatchLook, nowMs: Long): WatchLook {
        picks.entries.removeAll { (key, pick) -> nowMs - pick.atMs >= holdMs || reported.values[key] == pick.value }
        return if (picks.isEmpty()) reported else reported.plus(WatchLook(picks.mapValues { it.value.value }))
    }
}
