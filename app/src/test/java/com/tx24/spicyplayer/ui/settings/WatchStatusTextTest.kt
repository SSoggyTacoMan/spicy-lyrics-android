package com.tx24.spicyplayer.ui.settings

import com.tx24.spicyplayer.wear.SeenWatch
import com.tx24.spicyplayer.wear.SentSong
import com.tx24.spicyplayer.wear.WatchError
import com.tx24.spicyplayer.wear.WatchLooks
import com.tx24.spicyplayer.wear.WatchNode
import com.tx24.spicyplayer.wear.WatchState
import com.tx24.spicyplayer.wear.WatchStatus
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.WatchLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchStatusTextTest {
    private val watch = WatchNode("a1b2c3", "Galaxy Watch6")
    private val now = 1_000_000_000L
    private val open = WatchState(
        nodes = listOf(watch), appNodes = listOf(watch), open = mapOf(watch.id to 0L), protocolVersion = WearProtocol.VERSION,
        lastSeen = SeenWatch(watch.id, watch.name, now - 20_000L),
        lastSong = SentSong("Midnight City", "M83", now - 120_000L), lastSyncAtWallMs = now - 4_000L,
    )

    /** One state for each status the page can show. */
    private val states = mapOf(
        WatchStatus.Disabled to open.copy(enabled = false),
        WatchStatus.NeedsNotificationAccess to open.copy(notificationAccess = false),
        WatchStatus.Connected to open,
        WatchStatus.WatchAppFoundClosed to open.copy(open = emptyMap()),
        WatchStatus.WatchConnectedNoApp to WatchState(nodes = listOf(watch)),
        WatchStatus.NoWatchFound to WatchState(),
        WatchStatus.Error to WatchState(error = WatchError.QUERY),
    )

    @Test
    fun `every state has words of its own`() {
        assertEquals(WatchStatus.entries.toSet(), states.keys)
        states.forEach { (status, state) -> assertEquals(status, state.status) }
        assertEquals(states.size, states.values.map(WatchStatusText::title).toSet().size)
        assertEquals(states.size, states.values.map(WatchStatusText::body).toSet().size)
        assertEquals(states.size, states.values.map(WatchStatusText::summary).toSet().size)
        states.values.forEach { assertTrue(WatchStatusText.body(it), WatchStatusText.body(it).endsWith(".")) }
    }

    @Test
    fun `the watch is named where it's known`() {
        assertTrue("Galaxy Watch6" in WatchStatusText.body(open))
        assertTrue("your watch" in WatchStatusText.body(WatchState(open = mapOf("x" to 0L))))
        assertTrue(WatchStatusText.body(WatchState(nodes = listOf(WatchNode("x", "")))).startsWith("Your watch is connected"))
        assertTrue(WatchStatusText.body(WatchState(lastSeen = open.lastSeen)).endsWith("Last seen: Galaxy Watch6."))
    }

    @Test
    fun `the song and the last sync show only where they still mean something`() {
        assertEquals("Midnight City · M83, sent just now", WatchStatusText.activity(open, now))
        assertEquals("Sent just now", WatchStatusText.activity(open.copy(lastSong = null), now))
        assertNull(WatchStatusText.activity(open.copy(lastSong = null, lastSyncAtWallMs = null), now))
        assertNull(WatchStatusText.activity(open.copy(enabled = false), now))
    }

    @Test
    fun `what keeps the look from reaching the watch is said`() {
        val look = WatchLooks.State()
        assertNull(WatchStatusText.lookNote(open, look))
        assertNull(WatchStatusText.lookNote(open.copy(open = emptyMap(), protocolVersion = 1), look))
        assertTrue("Update the watch app" in WatchStatusText.lookNote(open.copy(protocolVersion = 1), look)!!)
        val stillOnly = open.copy(helloFlags = WearCommand.NO_SHADER)
        assertTrue("still cover" in WatchStatusText.lookNote(stillOnly, look)!!)
        assertNull(WatchStatusText.lookNote(stillOnly, look.copy(picked = WatchLook().with(LookSettings.background, BackgroundStyle.Black))))
    }

    @Test
    fun `an app of another version is told which one to update`() {
        assertNull(WatchStatusText.versionNote(open))
        assertTrue("older" in WatchStatusText.versionNote(open.copy(protocolVersion = 0))!!)
        assertTrue("newer" in WatchStatusText.versionNote(open.copy(protocolVersion = WearProtocol.VERSION + 1))!!)
        assertNull(WatchStatusText.versionNote(open.copy(protocolVersion = 0, open = emptyMap())))
    }

    @Test
    fun `the debug info has the state and no device ID or song`() {
        val report = WatchStatusText.report(open.copy(error = WatchError.SEND), romanization = true, nowWallMs = now)
            .joinToString("\n") { (label, value) -> "$label: $value" }
        assertEquals(
            """
            Status: Error (last error: SEND)
            Connected devices: 1, 1 with the watch app, 1 with it open
            Protocol: phone ${WearProtocol.VERSION}, watch ${WearProtocol.VERSION}
            Last seen: Galaxy Watch6, 20 s ago
            Last song sent: 2 min ago
            Last sync: just now
            Romanized for the watch: yes
            """.trimIndent(),
            report,
        )
        val never = WatchStatusText.report(WatchState(), romanization = false, nowWallMs = now).toMap()
        assertEquals("NoWatchFound", never["Status"])
        assertEquals("never", never["Last seen"])
        assertEquals("phone ${WearProtocol.VERSION}, watch not heard yet", never["Protocol"])
    }

    @Test
    fun `the steps go in order and end once the watch is open`() {
        assertEquals(WatchStep.Access, WatchStatusText.waitingOn(states.getValue(WatchStatus.NeedsNotificationAccess)))
        assertEquals(WatchStep.Watch, WatchStatusText.waitingOn(states.getValue(WatchStatus.NoWatchFound)))
        assertEquals(WatchStep.App, WatchStatusText.waitingOn(states.getValue(WatchStatus.WatchConnectedNoApp)))
        assertEquals(WatchStep.Open, WatchStatusText.waitingOn(states.getValue(WatchStatus.WatchAppFoundClosed)))
        listOf(WatchStatus.Connected, WatchStatus.Disabled, WatchStatus.Error).forEach { assertNull(WatchStatusText.waitingOn(states.getValue(it))) }
    }

    @Test
    fun `every state has something to do, and the way on comes first`() {
        states.forEach { (status, state) -> assertTrue("$status", WatchStatusText.actions(state).isNotEmpty()) }
        assertEquals(WatchAction.TurnOn, WatchStatusText.actions(states.getValue(WatchStatus.Disabled)).first())
        assertEquals(WatchAction.OpenOnWatch, WatchStatusText.actions(states.getValue(WatchStatus.WatchAppFoundClosed)).first())
        assertEquals(listOf(WatchAction.SendAgain), WatchStatusText.actions(open.copy(error = WatchError.SEND)))
        assertEquals(listOf(WatchAction.CheckAgain), WatchStatusText.actions(states.getValue(WatchStatus.Error)))
    }

    @Test
    fun `a phone that never had a watch isn't told something broke`() {
        val never = WatchState(error = WatchError.NO_DATA_LAYER)
        assertEquals("No watch set up", WatchStatusText.title(never))
        assertEquals("No watch set up", WatchStatusText.summary(never))
        assertEquals(WatchStep.Watch, WatchStatusText.waitingOn(never))
        val had = never.copy(lastSeen = open.lastSeen)
        assertEquals("Couldn't check for a watch", WatchStatusText.title(had))
        assertNull(WatchStatusText.waitingOn(had))
    }

    @Test
    fun `times read as people say them`() {
        assertEquals("just now", WatchStatusText.ago(-5_000L))
        assertEquals("59 s ago", WatchStatusText.ago(59_999L))
        assertEquals("1 min ago", WatchStatusText.ago(60_000L))
        assertEquals("23 h ago", WatchStatusText.ago(86_399_000L))
        assertEquals("yesterday", WatchStatusText.ago(86_400_000L))
        assertEquals("3 days ago", WatchStatusText.ago(3 * 86_400_000L))
    }
}
