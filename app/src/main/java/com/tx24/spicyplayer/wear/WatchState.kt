package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearProtocol

/** A device on the Wear OS Data Layer. */
internal data class WatchNode(val id: String, val name: String)

/** The last watch heard from, kept across restarts only to be named on the settings page. */
internal data class SeenWatch(val id: String, val name: String, val atWallMs: Long)

/** What a watch says of itself on opening: its [WearProtocol.VERSION] and its HELLO flags. */
internal data class WatchHello(val version: Int, val flags: Int)

/** The last song that reached the Data Layer. */
internal data class SentSong(val title: String, val artist: String, val atWallMs: Long)

/** What last went wrong with the Data Layer. */
internal enum class WatchError {
    /** Google Play services has no Wear OS support here, or none at all. */
    NO_DATA_LAYER,
    /** Asking which watches there are failed. */
    QUERY,
    /** Something sent to the watch didn't go. */
    SEND,
}

/** What the settings page says, one at a time ([WatchState.status]). */
internal enum class WatchStatus {
    Disabled, NeedsNotificationAccess, Connected, WatchAppFoundClosed, WatchConnectedNoApp, NoWatchFound, Error,
}

/**
 * Everything the phone knows about the watch, as it is now: only [lastSeen] outlives the
 * process, and nothing is decided by it. Changed by [reduce] alone, so it's tested on the JVM.
 */
internal data class WatchState(
    val enabled: Boolean = true,
    val notificationAccess: Boolean = true,
    /** Devices connected right now, the app on them or not. */
    val nodes: List<WatchNode> = emptyList(),
    /** The ones that can be reached and advertise the watch app. */
    val appNodes: List<WatchNode> = emptyList(),
    /** Watches whose app is open, by node ID, and when each was last heard (the phone's elapsed ms). */
    val open: Map<String, Long> = emptyMap(),
    /** Watches whose app closed with the song still on their watch face, and until when it's kept current. */
    val kept: Map<String, Long> = emptyMap(),
    /** The [WearProtocol.VERSION] of the last watch that said hello; null before one has. */
    val protocolVersion: Int? = null,
    /** What that watch said of itself ([WearCommand]'s HELLO flags). */
    val helloFlags: Int = 0,
    /** What each open watch said in its hello, by node ID: two watches may run different versions. */
    val hellos: Map<String, WatchHello> = emptyMap(),
    val lastSeen: SeenWatch? = null,
    val lastSong: SentSong? = null,
    /** When something last reached the Data Layer. */
    val lastSyncAtWallMs: Long? = null,
    val error: WatchError? = null,
    /** Asking Play services which watches there are. */
    val checking: Boolean = false,
) {
    val watchOpen: Boolean get() = open.isNotEmpty()

    /** The watch to name: the open one, else one with the app, else any that's connected. */
    val watch: WatchNode?
        get() = open.keys.firstNotNullOfOrNull(::nodeOf) ?: appNodes.firstOrNull() ?: nodes.firstOrNull()

    /** The watch reads what [WearProtocol.EXTRAS] added. */
    val takesExtras: Boolean get() = (protocolVersion ?: 0) >= WearProtocol.EXTRAS

    /** The open watches that read what [WearProtocol.EXTRAS] added. */
    val extrasNodes: Set<String> get() = nodesFrom(WearProtocol.EXTRAS)

    /** The open watches that show the player's queue ([WearProtocol.QUEUE]). */
    val queueNodes: Set<String> get() = nodesFrom(WearProtocol.QUEUE)

    private fun nodesFrom(version: Int): Set<String> = open.keys.filterTo(LinkedHashSet()) { (hellos[it]?.version ?: 0) >= version }

    /** An open watch's background moves with the music. */
    val wantsEnergy: Boolean get() = extrasNodes.any { (hellos[it]?.flags ?: 0) and WearCommand.WANTS_ENERGY != 0 }

    /** The watch's app is from before this phone app, or after it. */
    val protocolDiffers: Boolean get() = protocolVersion != null && protocolVersion != WearProtocol.VERSION

    val status: WatchStatus
        get() = when {
            !enabled -> WatchStatus.Disabled
            !notificationAccess -> WatchStatus.NeedsNotificationAccess
            // Being heard from says the watch is there, but not that it gets what it's sent.
            error == WatchError.SEND && watchOpen -> WatchStatus.Error
            watchOpen -> WatchStatus.Connected
            appNodes.isNotEmpty() -> WatchStatus.WatchAppFoundClosed
            nodes.isNotEmpty() -> WatchStatus.WatchConnectedNoApp
            error == WatchError.QUERY || error == WatchError.NO_DATA_LAYER -> WatchStatus.Error
            else -> WatchStatus.NoWatchFound
        }

    fun nodeOf(id: String): WatchNode? = appNodes.firstOrNull { it.id == id } ?: nodes.firstOrNull { it.id == id }

    /** A watch shows the song: its app is open, or it's on the watch face. */
    val songWanted: Boolean get() = watchOpen || kept.isNotEmpty()

    /** When the open watch that has been quiet the longest counts as closed, or a kept song is let go; null with neither. */
    val nextExpiryAtMs: Long? get() = (open.values.map { it + WearProtocol.OPEN_FOR_MS } + kept.values).minOrNull()
}

internal sealed interface WatchEvent {
    data class Enabled(val on: Boolean) : WatchEvent
    data class Access(val granted: Boolean) : WatchEvent
    data object Checking : WatchEvent
    /** What Play services answered; null [nodes] or [appNodes]: that part wasn't asked. */
    data class Found(val nodes: List<WatchNode>?, val appNodes: List<WatchNode>?, val atWallMs: Long) : WatchEvent
    data class Hello(val nodeId: String, val protocolVersion: Int, val atMs: Long, val atWallMs: Long, val flags: Int = 0) : WatchEvent
    /** A heartbeat, or any other message from an open watch app. */
    data class Heard(val nodeId: String, val atMs: Long, val atWallMs: Long) : WatchEvent
    /** [keepUntilMs]: the song stays on its watch face, at most until then. */
    data class Bye(val nodeId: String, val keepUntilMs: Long? = null) : WatchEvent
    /** Time has passed: watches quiet for too long are closed. */
    data class Expire(val nowMs: Long) : WatchEvent
    /** Something reached the Data Layer; [song] when it was one. */
    data class Sent(val atWallMs: Long, val song: SentSong? = null) : WatchEvent
    data class Failed(val error: WatchError) : WatchEvent
    /** What didn't go is being sent again: it's wrong once more only if that fails too. */
    data object Resending : WatchEvent
    data class Restored(val lastSeen: SeenWatch?) : WatchEvent
}

internal fun WatchState.reduce(event: WatchEvent): WatchState = when (event) {
    is WatchEvent.Enabled ->
        if (event.on) copy(enabled = true) else copy(enabled = false, open = emptyMap(), kept = emptyMap(), hellos = emptyMap(), error = null, checking = false)
    is WatchEvent.Access -> copy(notificationAccess = event.granted)
    WatchEvent.Checking -> copy(checking = true)
    is WatchEvent.Found -> {
        val found = copy(
            nodes = event.nodes ?: nodes,
            appNodes = event.appNodes ?: appNodes,
            checking = false,
            error = error.takeIf { it == WatchError.SEND },
        )
        // An app that can be reached was seen now; the names of the watches heard from come from here too.
        val seen = found.appNodes.firstOrNull { it.id in open } ?: found.appNodes.firstOrNull()
            ?: found.nodes.firstOrNull { it.id in open }
        if (seen == null) found else found.copy(lastSeen = SeenWatch(seen.id, seen.name, event.atWallMs))
    }
    is WatchEvent.Hello -> heard(event.nodeId, event.atMs, event.atWallMs).let { state ->
        val hello = WatchHello(event.protocolVersion, event.flags)
        state.copy(
            protocolVersion = event.protocolVersion,
            helloFlags = event.flags,
            hellos = if (event.nodeId in state.open) state.hellos + (event.nodeId to hello) else state.hellos,
        )
    }
    is WatchEvent.Heard -> heard(event.nodeId, event.atMs, event.atWallMs)
    is WatchEvent.Bye -> copy(
        open = open - event.nodeId,
        hellos = hellos - event.nodeId,
        kept = if (enabled && event.keepUntilMs != null) kept + (event.nodeId to event.keepUntilMs) else kept - event.nodeId,
    )
    is WatchEvent.Expire -> {
        val live = open.filterValues { event.nowMs - it < WearProtocol.OPEN_FOR_MS }
        val stillKept = kept.filterValues { event.nowMs < it }
        if (live.size == open.size && stillKept.size == kept.size) this
        else copy(open = live, hellos = hellos.filterKeys { it in live }, kept = stillKept)
    }
    is WatchEvent.Sent -> copy(
        lastSyncAtWallMs = event.atWallMs,
        lastSong = event.song ?: lastSong,
        error = error.takeIf { it != WatchError.SEND && it != WatchError.NO_DATA_LAYER },
    )
    is WatchEvent.Failed -> copy(error = event.error, checking = false)
    WatchEvent.Resending -> copy(error = error.takeIf { it != WatchError.SEND })
    is WatchEvent.Restored -> if (lastSeen != null) this else copy(lastSeen = event.lastSeen)
}

private fun WatchState.heard(nodeId: String, atMs: Long, atWallMs: Long): WatchState {
    // Switched off, no watch counts as open however often it asks.
    if (!enabled) return this
    val name = nodeOf(nodeId)?.name ?: lastSeen?.takeIf { it.id == nodeId }?.name.orEmpty()
    return copy(open = open + (nodeId to atMs), kept = kept - nodeId, lastSeen = SeenWatch(nodeId, name, atWallMs))
}
