package com.tx24.spicyplayer.wear

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * One send at a time, in the order they were asked for. A send still waiting is replaced by a
 * newer one in the same slot, so a slow link gets the song's latest clock and not every one it
 * missed. Safe from any thread; the sends run in [scope].
 */
internal class WearOutbox(private val scope: CoroutineScope, private val onFailure: (slot: String, error: Exception) -> Unit) {
    private val waiting = LinkedHashMap<String, suspend () -> Unit>()
    private var worker: Job? = null

    @Synchronized
    fun post(slot: String, send: suspend () -> Unit) {
        // To the back of the line: a new song's clock mustn't arrive before the song.
        waiting.remove(slot)
        waiting[slot] = send
        if (worker == null) worker = scope.launch { drain() }
    }

    /** Drops what hasn't been sent. */
    @Synchronized
    fun clear() = waiting.clear()

    private suspend fun drain() {
        while (true) {
            val (slot, send) = next() ?: return
            try {
                send()
            } catch (error: Exception) {
                // A cancelled Play services call throws a cancellation too: only this worker's own ends it.
                currentCoroutineContext().ensureActive()
                onFailure(slot, error)
            }
        }
    }

    @Synchronized
    private fun next(): Pair<String, suspend () -> Unit>? {
        val slot = waiting.keys.firstOrNull() ?: run {
            worker = null
            return null
        }
        return slot to waiting.remove(slot)!!
    }
}

/**
 * Which of the player's position reports are worth sending. The watch runs the song on by
 * itself, so it needs a new one when the song changes, stops, starts or jumps, and now and then
 * to stay in step. The stored copy (a DataItem, for the tile and the next launch) costs a write
 * and a sync on both devices, so it goes only for the changes and every [ITEM_EVERY_MS].
 */
internal class ClockGate {
    /** [store]: write the DataItem too. */
    data class Send(val store: Boolean)

    private data class Last(val key: String, val positionMs: Long, val atMs: Long, val speed: Float, val playing: Boolean, val canSeek: Boolean)

    private var last: Last? = null
    private var storedAtMs = Long.MIN_VALUE

    /** What to do with the song at [positionMs] at [atMs]; null for nothing. */
    fun next(key: String, positionMs: Long, atMs: Long, speed: Float, playing: Boolean, canSeek: Boolean): Send? {
        val before = last?.takeIf { it.key == key && it.speed == speed && it.playing == playing && it.canSeek == canSeek }
        val expected = before?.let { it.positionMs + if (playing) ((atMs - it.atMs) * speed).toLong() else 0L }
        val drift = if (expected == null) Long.MAX_VALUE else abs(positionMs - expected)
        if (before != null && drift < DRIFT_MS && atMs - before.atMs < MESSAGE_EVERY_MS) return null
        last = Last(key, positionMs, atMs, speed, playing, canSeek)
        val store = drift >= JUMP_MS || storedAtMs == Long.MIN_VALUE || atMs - storedAtMs >= ITEM_EVERY_MS
        if (store) storedAtMs = atMs
        return Send(store)
    }

    /** The next report goes whatever it says. */
    fun reset() {
        last = null
        storedAtMs = Long.MIN_VALUE
    }

    companion object {
        const val MESSAGE_EVERY_MS = 4_000L
        const val ITEM_EVERY_MS = 30_000L
        const val DRIFT_MS = 40L
        /** The watch eases a smaller correction in and takes this one at once: a seek. */
        const val JUMP_MS = 400L
    }
}
