package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchStateTest {
    private val galaxy = WatchNode("a1", "Galaxy Watch6")
    private val pixel = WatchNode("b2", "Pixel Watch")

    private fun state(vararg events: WatchEvent) = events.fold(WatchState()) { state, event -> state.reduce(event) }
    private fun found(nodes: List<WatchNode>, appNodes: List<WatchNode> = emptyList()) = WatchEvent.Found(nodes, appNodes, 1_000L)
    private fun hello(node: WatchNode, atMs: Long = 0L, version: Int = WearProtocol.VERSION) = WatchEvent.Hello(node.id, version, atMs, 5_000L + atMs)

    @Test
    fun `nothing around is no watch found`() {
        assertEquals(WatchStatus.NoWatchFound, state().status)
        assertEquals(WatchStatus.NoWatchFound, state(found(emptyList())).status)
        assertNull(state(found(emptyList())).lastSeen)
    }

    @Test
    fun `a watch without the app, with it closed, and with it open`() {
        assertEquals(WatchStatus.WatchConnectedNoApp, state(found(listOf(galaxy))).status)
        val closed = state(found(listOf(galaxy), listOf(galaxy)))
        assertEquals(WatchStatus.WatchAppFoundClosed, closed.status)
        assertEquals(SeenWatch("a1", "Galaxy Watch6", 1_000L), closed.lastSeen)
        val open = closed.reduce(hello(galaxy))
        assertEquals(WatchStatus.Connected, open.status)
        assertEquals(galaxy, open.watch)
        assertEquals(WatchStatus.WatchAppFoundClosed, open.reduce(WatchEvent.Bye(galaxy.id)).status)
    }

    @Test
    fun `an app that has gone isn't remembered as found`() {
        val gone = state(found(listOf(galaxy), listOf(galaxy)), found(emptyList()))
        assertEquals(WatchStatus.NoWatchFound, gone.status)
        assertNull(gone.watch)
        // Only its name stays, to say which watch it was.
        assertEquals("Galaxy Watch6", gone.lastSeen?.name)
        val restored = state(WatchEvent.Restored(SeenWatch("a1", "Galaxy Watch6", 10L)))
        assertEquals(WatchStatus.NoWatchFound, restored.status)
        assertFalse(restored.watchOpen)
    }

    @Test
    fun `the capability alone leaves the connected watches as they were`() {
        val both = state(found(listOf(galaxy)), WatchEvent.Found(nodes = null, appNodes = listOf(galaxy), atWallMs = 2_000L))
        assertEquals(listOf(galaxy), both.nodes)
        assertEquals(WatchStatus.WatchAppFoundClosed, both.status)
    }

    @Test
    fun `heartbeats keep the app open and silence closes it`() {
        val open = state(hello(galaxy, atMs = 1_000L))
        assertEquals(1_000L + WearProtocol.OPEN_FOR_MS, open.nextExpiryAtMs)
        assertTrue(open.reduce(WatchEvent.Expire(1_000L + WearProtocol.OPEN_FOR_MS - 1L)).watchOpen)
        assertFalse(open.reduce(WatchEvent.Expire(1_000L + WearProtocol.OPEN_FOR_MS)).watchOpen)
        val pinged = open.reduce(WatchEvent.Heard(galaxy.id, 19_000L, 24_000L))
        assertTrue(pinged.reduce(WatchEvent.Expire(1_000L + WearProtocol.OPEN_FOR_MS)).watchOpen)
        assertEquals(24_000L, pinged.lastSeen?.atWallMs)
        assertNull(state().nextExpiryAtMs)
    }

    @Test
    fun `one watch closing leaves the other open`() {
        val two = state(found(listOf(galaxy, pixel), listOf(galaxy, pixel)), hello(galaxy, 0L), hello(pixel, 30_000L))
        assertEquals(WearProtocol.OPEN_FOR_MS, two.nextExpiryAtMs)
        val one = two.reduce(WatchEvent.Bye(galaxy.id))
        assertTrue(one.watchOpen)
        assertEquals(pixel, one.watch)
        val expired = two.reduce(WatchEvent.Expire(WearProtocol.OPEN_FOR_MS))
        assertEquals(setOf(pixel.id), expired.open.keys)
        assertEquals(30_000L + WearProtocol.OPEN_FOR_MS, expired.nextExpiryAtMs)
    }

    @Test
    fun `a closed app with the song on the watch face keeps it current, for a while`() {
        val closed = state(hello(galaxy)).reduce(WatchEvent.Bye(galaxy.id, keepUntilMs = 100_000L))
        assertFalse(closed.watchOpen)
        assertTrue(closed.songWanted)
        assertTrue(closed.queueNodes.isEmpty())
        assertEquals(100_000L, closed.nextExpiryAtMs)
        assertTrue(closed.reduce(WatchEvent.Expire(99_999L)).songWanted)
        assertFalse(closed.reduce(WatchEvent.Expire(100_000L)).songWanted)
        // Opened again it's just open, and a plain goodbye ends it.
        val again = closed.reduce(hello(galaxy))
        assertTrue(again.kept.isEmpty())
        assertFalse(again.reduce(WatchEvent.Bye(galaxy.id)).songWanted)
        assertFalse(closed.reduce(WatchEvent.Enabled(false)).songWanted)
    }

    @Test
    fun `switched off, nothing is open however often the watch asks`() {
        val off = state(found(listOf(galaxy), listOf(galaxy)), hello(galaxy), WatchEvent.Enabled(false))
        assertEquals(WatchStatus.Disabled, off.status)
        assertFalse(off.watchOpen)
        assertFalse(off.reduce(hello(galaxy)).watchOpen)
        assertFalse(off.reduce(WatchEvent.Heard(galaxy.id, 0L, 0L)).watchOpen)
        assertEquals(WatchStatus.WatchAppFoundClosed, off.reduce(WatchEvent.Enabled(true)).status)
    }

    @Test
    fun `missing notification access comes before the connection`() {
        val open = state(hello(galaxy), WatchEvent.Access(false))
        assertEquals(WatchStatus.NeedsNotificationAccess, open.status)
        assertEquals(WatchStatus.Connected, open.reduce(WatchEvent.Access(true)).status)
        assertEquals(WatchStatus.Disabled, open.reduce(WatchEvent.Enabled(false)).status)
    }

    @Test
    fun `a failed send shows while the watch is open, until one goes`() {
        val failed = state(hello(galaxy), WatchEvent.Failed(WatchError.SEND))
        assertEquals(WatchStatus.Error, failed.status)
        val song = SentSong("Midnight City", "M83", 9_000L)
        val sent = failed.reduce(WatchEvent.Sent(9_000L, song))
        assertEquals(WatchStatus.Connected, sent.status)
        assertEquals(song, sent.lastSong)
        // A clock after it is a sync, not a song.
        val clock = sent.reduce(WatchEvent.Sent(13_000L))
        assertEquals(13_000L, clock.lastSyncAtWallMs)
        assertEquals(song, clock.lastSong)
        // With the app closed, a send that didn't go isn't news.
        assertEquals(WatchStatus.NoWatchFound, failed.reduce(WatchEvent.Bye(galaxy.id)).status)
    }

    @Test
    fun `sending again clears a failed send, and only that`() {
        val failed = state(hello(galaxy), WatchEvent.Failed(WatchError.SEND))
        assertEquals(WatchStatus.Connected, failed.reduce(WatchEvent.Resending).status)
        assertEquals(WatchStatus.Error, failed.reduce(WatchEvent.Resending).reduce(WatchEvent.Failed(WatchError.SEND)).status)
        assertEquals(WatchError.QUERY, state(WatchEvent.Failed(WatchError.QUERY), WatchEvent.Resending).error)
    }

    @Test
    fun `a failed query is an error only when nothing else is known`() {
        assertEquals(WatchStatus.Error, state(WatchEvent.Checking, WatchEvent.Failed(WatchError.QUERY)).status)
        assertEquals(WatchStatus.Error, state(WatchEvent.Failed(WatchError.NO_DATA_LAYER)).status)
        val known = state(found(listOf(galaxy), listOf(galaxy)), WatchEvent.Checking, WatchEvent.Failed(WatchError.QUERY))
        assertEquals(WatchStatus.WatchAppFoundClosed, known.status)
        assertFalse(known.checking)
        // The next answer clears it.
        assertEquals(WatchStatus.NoWatchFound, state(WatchEvent.Failed(WatchError.QUERY), found(emptyList())).status)
        assertTrue(state(WatchEvent.Checking).checking)
        assertFalse(state(WatchEvent.Checking, found(emptyList())).checking)
    }

    @Test
    fun `an app of another version is noticed`() {
        assertFalse(state().protocolDiffers)
        assertFalse(state(hello(galaxy)).protocolDiffers)
        assertTrue(state(hello(galaxy, version = 0)).protocolDiffers)
        assertTrue(state(hello(galaxy, version = WearProtocol.VERSION + 1)).protocolDiffers)
    }

    @Test
    fun `each open watch is sent what its own version reads`() {
        val wants = WatchEvent.Hello(galaxy.id, WearProtocol.EXTRAS, 0L, 5_000L, WearCommand.WANTS_ENERGY)
        val both = state(wants, hello(pixel, version = WearProtocol.EXTRAS - 1))
        assertEquals(setOf(galaxy.id), both.extrasNodes)
        assertTrue(both.wantsEnergy)
        val left = both.reduce(WatchEvent.Bye(galaxy.id))
        assertTrue(left.extrasNodes.isEmpty())
        assertFalse(left.wantsEnergy)
        assertTrue(both.reduce(WatchEvent.Expire(WearProtocol.OPEN_FOR_MS)).hellos.isEmpty())
        assertTrue(both.reduce(WatchEvent.Enabled(false)).extrasNodes.isEmpty())
    }

    @Test
    fun `a watch heard from before it's found gets its name later`() {
        val heard = state(hello(galaxy))
        assertEquals("", heard.lastSeen?.name)
        assertEquals("Galaxy Watch6", heard.reduce(found(listOf(pixel, galaxy))).lastSeen?.name)
    }
}
