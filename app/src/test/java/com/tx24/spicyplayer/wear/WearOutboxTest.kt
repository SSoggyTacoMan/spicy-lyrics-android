package com.tx24.spicyplayer.wear

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class WearOutboxTest {
    private val sent = mutableListOf<String>()
    private val failed = mutableListOf<String>()
    private val outbox = WearOutbox(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)) { slot, _ -> failed += slot }

    @Test
    fun `one goes at a time, and a waiting clock gives way to a newer one behind the song`() {
        val link = CompletableDeferred<Unit>()
        outbox.post("clock") { link.await(); sent += "clock 1" }
        outbox.post("clock") { sent += "clock 2" }
        outbox.post("track") { sent += "track" }
        outbox.post("lyrics") { sent += "lyrics" }
        outbox.post("clock") { sent += "clock 3" }
        assertEquals(emptyList<String>(), sent)
        link.complete(Unit)
        assertEquals(listOf("clock 1", "track", "lyrics", "clock 3"), sent)
    }

    @Test
    fun `a failure is reported and the rest still goes`() {
        val link = CompletableDeferred<Unit>()
        outbox.post("track") { link.await(); throw IOException("out of reach") }
        outbox.post("lyrics") { sent += "lyrics" }
        link.complete(Unit)
        assertEquals(listOf("track"), failed)
        assertEquals(listOf("lyrics"), sent)
        // It carries on after running dry, too.
        outbox.post("clock") { sent += "clock" }
        assertEquals(listOf("lyrics", "clock"), sent)
    }

    @Test
    fun `a call Play services cancelled is a failure like any other`() {
        // Tasks.await throws this for a cancelled task, which isn't this worker being cancelled.
        val link = CompletableDeferred<Unit>()
        outbox.post("track") { link.await(); throw java.util.concurrent.CancellationException("Task is already canceled") }
        link.complete(Unit)
        assertEquals(listOf("track"), failed)
        outbox.post("lyrics") { sent += "lyrics" }
        assertEquals(listOf("lyrics"), sent)
    }

    @Test
    fun `cleared, only what's under way goes`() {
        val link = CompletableDeferred<Unit>()
        outbox.post("track") { link.await(); sent += "track" }
        outbox.post("clock") { sent += "clock" }
        outbox.clear()
        link.complete(Unit)
        assertEquals(listOf("track"), sent)
    }

    // ---- ClockGate -----------------------------------------------------------------------------

    private val gate = ClockGate()
    private fun at(ms: Long, position: Long = ms, key: String = "a", speed: Float = 1f, playing: Boolean = true) =
        gate.next(key, position, ms, speed, playing, canSeek = true)

    @Test
    fun `a song running as expected is sent every few seconds and stored more rarely`() {
        assertEquals(ClockGate.Send(store = true), at(0))
        assertNull(at(1_000))
        assertNull(at(3_999))
        assertEquals(ClockGate.Send(store = false), at(4_000))
        assertNull(at(5_000))
        for (ms in 8_000L until 30_000L step 4_000L) assertEquals(ClockGate.Send(store = false), at(ms))
        assertEquals(ClockGate.Send(store = true), at(32_000))
        assertEquals(ClockGate.Send(store = false), at(36_000))
    }

    @Test
    fun `a pause, a seek and a new song go at once and are stored`() {
        at(0)
        assertEquals(ClockGate.Send(store = true), at(500, playing = false))
        // Paused, the song stands still, which isn't drift.
        assertNull(at(2_000, position = 500, playing = false))
        assertEquals(ClockGate.Send(store = true), at(2_100, position = 500))
        assertEquals(ClockGate.Send(store = true), at(2_200, position = 60_000))
        assertEquals(ClockGate.Send(store = true), at(2_300, position = 0, key = "b"))
        assertEquals(ClockGate.Send(store = true), at(2_400, position = 100, key = "b", speed = 1.5f))
        assertNull(at(3_400, position = 1_600, key = "b", speed = 1.5f))
    }

    @Test
    fun `a small correction is sent but not stored`() {
        at(0)
        assertNull(at(1_000, position = 1_030))
        assertEquals(ClockGate.Send(store = false), at(1_100, position = 1_200))
    }

    @Test
    fun `after a reset the next report goes whatever it says`() {
        at(0)
        assertNull(at(100))
        gate.reset()
        assertEquals(ClockGate.Send(store = true), at(200))
    }
}
