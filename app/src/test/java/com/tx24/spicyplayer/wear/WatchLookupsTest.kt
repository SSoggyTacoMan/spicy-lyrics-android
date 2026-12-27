package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearLine
import com.tx24.spicyplayer.wear.proto.WearLookupRequest
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchLookupsTest {
    /** Every lookup asked of the sources, in order, answered by the test. */
    private val asked = mutableListOf<Pair<WearLookupRequest, CompletableDeferred<WearLyrics>>>()
    private val cancelled = mutableListOf<String>()
    private val replies = mutableListOf<Triple<String, String, WearStatus>>()
    private val lookups = WatchLookups(
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
        keep = 2,
        resolve = { request ->
            val answer = CompletableDeferred<WearLyrics>()
            asked += request to answer
            try {
                answer.await()
            } catch (gone: kotlinx.coroutines.CancellationException) {
                cancelled += request.title
                throw gone
            }
        },
        reply = { node, answer -> replies += Triple(node, answer.key.removePrefix("watch:").substringBefore('\u001f'), answer.status) },
    )

    private fun song(title: String, romanize: Boolean = true, retry: Boolean = false) =
        WearLookupRequest(title, "Artist", 200_000, romanize = romanize, retry = retry)

    private fun answer(index: Int, status: WearStatus = WearStatus.READY, failure: WearFailure? = null) {
        val (request, deferred) = asked[index]
        deferred.complete(WearLyrics(request.key, status, lines = listOf(WearLine(0, 1, emptyList())), failure = failure))
    }

    private fun takeReplies() = replies.toList().also { replies.clear() }

    @Test
    fun `the watch hears it's being looked up, then the answer`() {
        lookups.ask("w1", song("One"))
        assertEquals(listOf(Triple("w1", "One", WearStatus.LOOKING)), takeReplies())
        answer(0)
        assertEquals(listOf(Triple("w1", "One", WearStatus.READY)), takeReplies())
    }

    @Test
    fun `asking again while it runs makes one lookup, answered to every watch`() {
        lookups.ask("w1", song("One"))
        lookups.ask("w1", song("One"))
        lookups.ask("w2", song("One"))
        assertEquals(1, asked.size)
        takeReplies()
        answer(0)
        assertEquals(listOf("w1", "w2"), takeReplies().map { it.first })
    }

    @Test
    fun `a new song replaces the one before`() {
        lookups.ask("w1", song("One"))
        lookups.ask("w1", song("Two"))
        assertEquals(listOf("One"), cancelled)
        takeReplies()
        answer(0)
        assertTrue(takeReplies().isEmpty())
        answer(1)
        assertEquals(listOf(Triple("w1", "Two", WearStatus.READY)), takeReplies())
    }

    @Test
    fun `a lookup another watch waits for survives one leaving`() {
        lookups.ask("w1", song("One"))
        lookups.ask("w2", song("One"))
        lookups.forget("w1")
        assertTrue(cancelled.isEmpty())
        takeReplies()
        answer(0)
        assertEquals(listOf("w2"), takeReplies().map { it.first })
    }

    @Test
    fun `a watch that closes cancels its lookup`() {
        lookups.ask("w1", song("One"))
        lookups.forget("w1")
        assertEquals(listOf("One"), cancelled)
        // Asked again, it starts over.
        lookups.ask("w1", song("One"))
        assertEquals(2, asked.size)
    }

    @Test
    fun `answers are kept, the oldest going first`() {
        listOf("One", "Two", "Three").forEachIndexed { i, title ->
            lookups.ask("w1", song(title))
            answer(i, if (i == 1) WearStatus.NO_LYRICS else WearStatus.READY)
        }
        takeReplies()
        lookups.ask("w1", song("Two"))
        assertEquals(listOf(Triple("w1", "Two", WearStatus.NO_LYRICS)), takeReplies())
        assertEquals(3, asked.size)
        lookups.ask("w1", song("One"))
        assertEquals(4, asked.size)
    }

    @Test
    fun `failures aren't kept, and a retry goes past a kept answer`() {
        lookups.ask("w1", song("One"))
        answer(0, WearStatus.FAILED, WearFailure(WearFailureReason.OFFLINE))
        lookups.ask("w1", song("One"))
        assertEquals(2, asked.size)
        answer(1, WearStatus.NO_LYRICS)
        lookups.ask("w1", song("One", retry = true))
        assertEquals(3, asked.size)
        assertTrue(asked[2].first.retry)
    }

    @Test
    fun `a lookup that breaks is answered as failed, and can be asked again`() {
        for (error in listOf(IllegalStateException("bad reply"), java.util.concurrent.CancellationException("Task is already canceled"))) {
            asked.clear()
            lookups.ask("w1", song("One"))
            takeReplies()
            asked[0].second.completeExceptionally(error)
            assertEquals(listOf(Triple("w1", "One", WearStatus.FAILED)), takeReplies())
            lookups.ask("w1", song("One"))
            assertEquals(2, asked.size)
            lookups.forget("w1")
        }
    }

    @Test
    fun `romanized and plain answers are apart`() {
        lookups.ask("w1", song("One"))
        answer(0)
        lookups.ask("w1", song("One", romanize = false))
        assertEquals(2, asked.size)
    }

    @Test
    fun `switched off, everything stops and nothing is kept`() {
        lookups.ask("w1", song("One"))
        answer(0)
        lookups.ask("w1", song("Two"))
        lookups.clear()
        assertEquals(listOf("Two"), cancelled)
        lookups.ask("w1", song("One"))
        assertEquals(3, asked.size)
    }
}
