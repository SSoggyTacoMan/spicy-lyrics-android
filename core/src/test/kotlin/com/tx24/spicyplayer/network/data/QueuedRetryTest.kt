package com.tx24.spicyplayer.network.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueuedRetryTest {
    private val now = Instant.parse("2026-01-01T00:00:00Z")
    private fun queued(id: String, retryAt: Instant? = null) =
        ProviderAttempt(id, ProviderAttemptOutcome.QUEUED, retryAt = retryAt)
    private fun miss(id: String) = ProviderAttempt(id, ProviderAttemptOutcome.MISS)

    @Test fun backsOffThenStops() {
        val attempts = listOf(queued("a"))
        assertEquals(
            listOf(4_000L, 8_000L, 16_000L, 30_000L, 30_000L, null),
            (0..QueuedRetry.MAX_TRIES).map { QueuedRetry.delayMs(attempts, null, it, now) },
        )
    }

    @Test fun theSourcesOwnRetryAfterIsKeptWithinBounds() {
        assertEquals(10_000L, QueuedRetry.delayMs(listOf(queued("a", now.plusSeconds(10))), null, 0, now))
        assertEquals(3_000L, QueuedRetry.delayMs(listOf(queued("a", now.minusSeconds(5))), null, 0, now))
        assertEquals(30_000L, QueuedRetry.delayMs(listOf(queued("a", now.plusSeconds(600))), null, 0, now))
    }

    @Test fun onlyAQueuedSourceAboveThePickIsWaitedFor() {
        assertNull(QueuedRetry.delayMs(listOf(miss("a"), queued("b")), "a", 0, now))
        assertEquals(4_000L, QueuedRetry.delayMs(listOf(queued("a"), miss("b")), "b", 0, now))
        assertNull(QueuedRetry.delayMs(listOf(miss("a")), null, 0, now))
    }
}
