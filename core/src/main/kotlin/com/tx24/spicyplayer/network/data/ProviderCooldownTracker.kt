package com.tx24.spicyplayer.network.data

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** In-memory cooldown gate. A Room-backed implementation can replace it without provider changes. */
@Singleton
class ProviderCooldownTracker @Inject constructor() {
    /** [down]: it rests for not answering, not because it asked to be left alone. */
    private data class Rest(val until: Instant, val reason: String?, val down: Boolean = false)
    private val deadlines = ConcurrentHashMap<String, Rest>()

    fun record(sourceId: String, retryAt: Instant, reason: String? = null) = rest(sourceId, Rest(retryAt, reason))

    private fun rest(sourceId: String, rest: Rest) {
        deadlines.merge(sourceId, rest) { current, proposed ->
            if (proposed.until > current.until) proposed else current
        }
    }

    fun retryAt(sourceId: String, now: Instant = Instant.now()): Instant? {
        val rest = deadlines[sourceId] ?: return null
        if (!rest.until.isAfter(now)) {
            deadlines.remove(sourceId, rest)
            return null
        }
        return rest.until
    }

    /** Why [sourceId] is resting, when its refusal said. */
    fun reason(sourceId: String): String? = deadlines[sourceId]?.reason

    /** How often in a row each source has failed to answer at all. */
    private val failures = ConcurrentHashMap<String, Int>()

    /**
     * [sourceId] is down: it couldn't be reached, or only had a server error to give. It rests a
     * little, longer each time in a row, so songs don't all wait for it. The next answer from it
     * ends that ([answered]).
     */
    fun down(sourceId: String, now: Instant, reason: String? = null) {
        val times = failures.merge(sourceId, 1, Int::plus) ?: 1
        val rest = DOWN_REST.multipliedBy(1L shl (times - 1).coerceAtMost(MAX_DOUBLINGS))
        rest(sourceId, Rest(now.plus(rest), reason, down = true))
    }

    fun answered(sourceId: String) {
        failures.remove(sourceId)
    }

    /** The sources resting only for being down may be asked again now: someone asked for it. */
    fun retryDown() {
        failures.clear()
        deadlines.forEach { (id, rest) -> if (rest.down) deadlines.remove(id, rest) }
    }

    fun clear(sourceId: String) {
        deadlines.remove(sourceId)
        failures.remove(sourceId)
    }

    fun clearAll() {
        deadlines.clear()
        failures.clear()
    }

    fun activeDeadlines(now: Instant = Instant.now()): Map<String, Instant> =
        deadlines.mapValues { it.value.until }.filterValues { it.isAfter(now) }

    private companion object {
        val DOWN_REST: Duration = Duration.ofMinutes(1)
        /** Up to eight minutes. */
        const val MAX_DOUBLINGS = 3
    }
}

object RetryAfterParser {
    private val defaultDelay = Duration.ofSeconds(60)
    private val minimumDelay = Duration.ofSeconds(1)
    private val maximumDelay = Duration.ofHours(24)

    /** Supports RFC delta-seconds and RFC 1123 HTTP dates, with bounded fallback. */
    fun deadline(
        value: String?,
        now: Instant = Instant.now(Clock.systemUTC()),
    ): Instant {
        val requestedDelay = value
            ?.trim()
            ?.takeIf(String::isNotEmpty)
            ?.let { parseDelay(it, now) }
            ?: defaultDelay
        return now.plus(requestedDelay.coerceIn(minimumDelay, maximumDelay))
    }

    private fun parseDelay(value: String, now: Instant): Duration? {
        value.toLongOrNull()?.let { seconds ->
            return if (seconds < 0) minimumDelay else Duration.ofSeconds(seconds)
        }

        return try {
            Duration.between(
                now,
                ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant(),
            )
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun Duration.coerceIn(minimum: Duration, maximum: Duration): Duration = when {
        this < minimum -> minimum
        this > maximum -> maximum
        else -> this
    }
}
