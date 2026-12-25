package com.tx24.spicyplayer.network.data

import java.time.Duration
import java.time.Instant

/**
 * When a song is asked for again on its own because a source queued it (it's busy finding the
 * lyrics), so they arrive without anyone pressing Try again. Only while a queued source ranks
 * above the pick, and only a few times per lookup.
 */
object QueuedRetry {
    const val MAX_TRIES = 5
    private const val FIRST_MS = 4_000L
    private const val MIN_MS = 3_000L
    private const val MAX_MS = 30_000L

    /**
     * The wait before try [tries] + 1, or null to stop. [attempts] are in ranked order and [pick]
     * is the source whose lyrics show (null when none do).
     */
    fun delayMs(attempts: List<ProviderAttempt>, pick: String?, tries: Int, now: Instant): Long? {
        if (tries >= MAX_TRIES) return null
        val queued = attempts.takeWhile { it.sourceId != pick }.filter { it.outcome == ProviderAttemptOutcome.QUEUED }
        if (queued.isEmpty()) return null
        // The source's own "retry after" when it gave one, else backing off.
        val asked = queued.mapNotNull { it.retryAt }.minOrNull()?.let { Duration.between(now, it).toMillis() }
        return (asked ?: (FIRST_MS shl tries)).coerceIn(MIN_MS, MAX_MS)
    }
}
