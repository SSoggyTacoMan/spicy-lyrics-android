package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearLookupRequest
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Lyrics for songs playing on a watch itself. Each watch follows one song at a time, so its
 * newest request replaces the one before; watches asking for the same song share one lookup, and
 * one nobody waits for any more is cancelled. The last few answers are kept, apart from the
 * phone's own song.
 *
 * Plain Kotlin: [resolve] finds the lyrics and [reply] sends them.
 */
internal class WatchLookups(
    private val scope: CoroutineScope,
    private val keep: Int = 8,
    private val resolve: suspend (WearLookupRequest) -> WearLyrics,
    private val reply: (nodeId: String, answer: WearLyrics) -> Unit,
) {
    private data class Song(val key: String, val romanize: Boolean)
    private class Running(val waiting: MutableSet<String>) {
        lateinit var job: Job
    }

    private val answers = object : LinkedHashMap<Song, WearLyrics>(keep, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Song, WearLyrics>?) = size > keep
    }
    private val running = HashMap<Song, Running>()

    @Synchronized
    fun ask(nodeId: String, request: WearLookupRequest) {
        val song = Song(request.key, request.romanize)
        leave(nodeId, except = song)
        if (request.retry) answers.remove(song)
        answers[song]?.let { return reply(nodeId, it) }
        reply(nodeId, WearLyrics(request.key, WearStatus.LOOKING))
        running[song]?.let {
            it.waiting += nodeId
            return
        }
        val lookup = Running(mutableSetOf(nodeId))
        running[song] = lookup
        lookup.job = scope.launch(start = CoroutineStart.LAZY) { finish(song, lookup, answerTo(request)) }
        lookup.job.start()
    }

    /** A lookup that breaks is a failed one: left unanswered, the song could never be asked for again. */
    private suspend fun answerTo(request: WearLookupRequest): WearLyrics = try {
        resolve(request)
    } catch (error: Exception) {
        currentCoroutineContext().ensureActive()
        WearLyrics(request.key, WearStatus.FAILED, failure = WearFailure(WearFailureReason.UNKNOWN))
    }

    /** The watch closed: nothing it asked for is wanted. */
    @Synchronized
    fun forget(nodeId: String) = leave(nodeId, except = null)

    /** Every lookup stops, and the kept answers go. */
    @Synchronized
    fun clear() {
        running.values.forEach { it.job.cancel() }
        running.clear()
        answers.clear()
    }

    private fun leave(nodeId: String, except: Song?) {
        val left = running.filter { (song, lookup) -> song != except && lookup.waiting.remove(nodeId) && lookup.waiting.isEmpty() }
        left.forEach { (song, lookup) ->
            running.remove(song)
            lookup.job.cancel()
        }
    }

    @Synchronized
    private fun finish(song: Song, lookup: Running, answer: WearLyrics) {
        // Cancelled just as it finished: whoever asked has moved on.
        if (running[song] !== lookup) return
        running.remove(song)
        // A failure isn't kept: the next request tries again.
        if (answer.failure == null && answer.status != WearStatus.FAILED) answers[song] = answer
        lookup.waiting.forEach { reply(it, answer) }
    }
}
