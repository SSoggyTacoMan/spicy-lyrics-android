package com.tx24.spicyplayer.wear

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.network.data.LyricsLookupRequest
import com.tx24.spicyplayer.network.data.TrackNameCleaner
import com.tx24.spicyplayer.wear.proto.WearClock
import com.tx24.spicyplayer.wear.proto.WearCodec
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearEnergy
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFont
import com.tx24.spicyplayer.wear.proto.WearLookupRequest
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearPaths
import com.tx24.spicyplayer.wear.proto.WearPlayer
import com.tx24.spicyplayer.wear.proto.WearProgress
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.proto.WearQueue
import com.tx24.spicyplayer.wear.proto.WearRefusal
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearTrack
import com.tx24.spicyplayer.widget.BackgroundLyrics
import com.tx24.spicyplayer.widget.NowPlayingHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * The phone half of the watch bridge: writes the song, its lyrics and the clock to the Wear OS
 * Data Layer, and hands the watch's commands to [WatchFeed].
 *
 * The song and its lyrics go as DataItems, which wait for the watch when it isn't connected; the
 * clock and the answers go as Messages, which want to be neither queued nor replayed. Nothing is
 * written until a watch app has said hello, and it stops once every one has said bye or has been
 * quiet for [WearProtocol.OPEN_FOR_MS], so a phone with no watch pays nothing. A watch that keeps
 * the song on its watch face gets the DataItems alone for a while longer.
 *
 * What's known about the watch is [state]. Main thread, except the sends: those are packed and
 * made one at a time in [outbox].
 */
internal object WearBridge : WatchFeed {
    private const val TAG = "SpicyWear"
    private const val PREFS = "wear_bridge"
    private const val ENABLED = "enabled"
    private const val ROMANIZATION = "romanization"
    private const val SEEN_ID = "seenId"
    private const val SEEN_NAME = "seenName"
    private const val SEEN_AT = "seenAt"
    /** A call to Play services that hasn't come back in this long has failed: the next send goes. */
    private const val CALL_TIMEOUT_S = 15L
    private const val TRANSLATION_WAIT_MS = 4_000L
    private const val COVER_PX = 420
    private const val BACKDROP_PX = 180

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val outbox = WearOutbox(scope, ::sendFailed)
    private val clockGate = ClockGate()

    private val mutableState = MutableStateFlow(WatchState())
    val state: StateFlow<WatchState> = mutableState.asStateFlow()

    @Volatile private var context: Context? = null
    private var feed: WatchFeed? = null
    private var capabilityListener: CapabilityClient.OnCapabilityChangedListener? = null

    /** The watch shows lyrics romanized, so the phone romanizes them. */
    @Volatile var romanization = true
        private set

    val enabled: Boolean get() = state.value.enabled

    /** Whether a watch app is open. */
    val watchOpen: Boolean get() = state.value.watchOpen

    /** Whether the bridge wants the player followed: for an open watch app, or one with the song on its watch face. */
    val wanted: Boolean get() = context != null && state.value.let { it.enabled && it.songWanted }

    /** An open watch shows the queue, and there's none to send it. */
    val lacksQueue: Boolean get() = queue == null && state.value.queueNodes.isNotEmpty()

    /** How the watch should look, as decided here; made by [init]. */
    lateinit var looks: WatchLooks
        private set
    /** The font last handed to the Data Layer in this process: its path, or "" for none. */
    private var sentFont: String? = null
    private var player: WearPlayer? = null
    private var energy: WearEnergy? = null
    private var queue: WearQueue? = null

    private var track: PreparedTrack? = null
    private var lyrics: PreparedLyrics? = null
    private var clockSeq = 0L
    /** Sent with the DataItems: a new one makes the watch hear of a payload that hasn't changed. */
    @Volatile private var stamp = 0L

    /** Called as the app process starts, as notification access comes, and when the settings change. */
    fun init(context: Context) {
        val app = context.applicationContext
        if (this.context == null) {
            this.context = app
            val prefs = app.getSharedPreferences(PREFS, 0)
            romanization = prefs.getBoolean(ROMANIZATION, true)
            looks = WatchLooks(app, ::sendLook)
            change(WatchEvent.Enabled(prefs.getBoolean(ENABLED, true)))
            change(
                WatchEvent.Restored(
                    prefs.getString(SEEN_ID, null)?.let { SeenWatch(it, prefs.getString(SEEN_NAME, null).orEmpty(), prefs.getLong(SEEN_AT, 0L)) },
                ),
            )
            stamp = System.currentTimeMillis()
        }
        readAccess()
        if (enabled) listen(app)
    }

    /** Whether the phone may read its players' sessions, which the watch's song comes from. */
    fun readAccess() {
        val app = context ?: return
        change(WatchEvent.Access(app.packageName in NotificationManagerCompat.getEnabledListenerPackages(app)))
    }

    /** Asks Play services again which watches there are ("Check again", and with the page open). */
    fun refresh() {
        readAccess()
        if (enabled) findWatches()
    }

    /** "Send again": the song, its lyrics and the clock once more, after something didn't go. */
    fun resend() {
        val app = context ?: return
        change(WatchEvent.Resending)
        refresh()
        if (wanted) republish(app)
    }

    /** "Open on the watch": starts the watch app from here. [onDone] hears whether the watch took it; main thread. */
    fun openOnWatch(onDone: (Boolean) -> Unit) {
        val app = context ?: return onDone(false)
        val node = state.value.appNodes.firstOrNull()?.id ?: return onDone(false)
        scope.launch {
            val started = runCatching {
                // The watch opens only links from the phone; its app's own scheme is the shared application ID.
                val link = Intent(Intent.ACTION_VIEW, Uri.parse("${app.packageName}://open")).addCategory(Intent.CATEGORY_BROWSABLE)
                RemoteActivityHelper(app).startRemoteActivity(link, node).get(CALL_TIMEOUT_S, TimeUnit.SECONDS)
            }.onFailure { Log.w(TAG, "couldn't open the watch app", it) }.isSuccess
            main.post { onDone(started) }
        }
    }

    fun setEnabled(value: Boolean) {
        val app = context ?: return
        if (value == enabled) return
        app.getSharedPreferences(PREFS, 0).edit().putBoolean(ENABLED, value).apply()
        val heard = state.value.open.keys
        change(WatchEvent.Enabled(value))
        if (value) {
            // A watch left open meanwhile says it's switched off: tell it the phone answers again.
            listen(app, greet = true)
            return
        }
        capabilityListener?.let { listener ->
            capabilityListener = null
            runCatching { Wearable.getCapabilityClient(app).removeListener(listener) }
        }
        outbox.clear()
        // It may have been waiting there.
        sentFont = null
        lookups.clear()
        heard.forEach { answer(it, WearCommand.nack(WearCommandType.HELLO, WearRefusal.DISABLED)) }
        NowPlayingHolder.stopUnlessWatched()
    }

    fun setRomanization(value: Boolean) {
        if (value == romanization) return
        romanization = value
        context?.getSharedPreferences(PREFS, 0)?.edit()?.putBoolean(ROMANIZATION, value)?.apply()
        if (wanted) onRomanization?.invoke()
    }

    // ---- Which watches there are -------------------------------------------------------------

    private fun listen(app: Context, greet: Boolean = false) {
        if (capabilityListener != null) return
        val listener = CapabilityClient.OnCapabilityChangedListener { info ->
            val before = state.value.appNodes.map { it.id }.toSet()
            change(WatchEvent.Found(nodes = null, appNodes = info.nodes.orEmpty().map(::node), atWallMs = System.currentTimeMillis()))
            // Back in reach: it may have missed what was sent as Messages meanwhile.
            if (wanted && state.value.open.keys.any { it !in before && state.value.nodeOf(it) != null }) republish(app)
            findWatches()
        }
        capabilityListener = listener
        runCatching { Wearable.getCapabilityClient(app).addListener(listener, WearPaths.WATCH_CAPABILITY) }
            .onFailure { Log.w(TAG, "no Wearable capability client", it) }
        findWatches(greet)
    }

    /** [greet]: say hello to the ones with the app. */
    private fun findWatches(greet: Boolean = false) {
        val app = context ?: return
        change(WatchEvent.Checking)
        scope.launch {
            try {
                val nodes = await(Wearable.getNodeClient(app).connectedNodes).map(::node)
                val withApp = await(
                    Wearable.getCapabilityClient(app).getCapability(WearPaths.WATCH_CAPABILITY, CapabilityClient.FILTER_REACHABLE),
                ).nodes.map(::node)
                change(WatchEvent.Found(nodes, withApp, System.currentTimeMillis()))
                if (greet && enabled) withApp.forEach { answer(it.id, hello()) }
            } catch (error: Exception) {
                Log.w(TAG, "couldn't ask which watches there are", error)
                change(WatchEvent.Failed(errorOf(error, WatchError.QUERY)))
            }
        }
    }

    private fun node(node: Node) = WatchNode(node.id, node.displayName)

    /** Moves [state] on, and keeps the last watch seen. Any thread. */
    private fun change(event: WatchEvent) {
        val before = state.value.lastSeen
        val now = mutableState.updateAndGet { it.reduce(event) }
        val seen = now.lastSeen
        if (seen != null && (before == null || seen.id != before.id || seen.name != before.name || seen.atWallMs - before.atWallMs > SEEN_EVERY_MS)) {
            context?.getSharedPreferences(PREFS, 0)?.edit()
                ?.putString(SEEN_ID, seen.id)?.putString(SEEN_NAME, seen.name)?.putLong(SEEN_AT, seen.atWallMs)?.apply()
        }
    }

    private const val SEEN_EVERY_MS = 5 * 60_000L

    private val expire = Runnable {
        change(WatchEvent.Expire(SystemClock.elapsedRealtime()))
        // No widget either: nothing needs the player followed now.
        if (!wanted) NowPlayingHolder.stopUnlessWatched()
        scheduleExpiry()
    }

    private fun scheduleExpiry() {
        main.removeCallbacks(expire)
        val at = state.value.nextExpiryAtMs ?: return
        main.postDelayed(expire, (at - SystemClock.elapsedRealtime()).coerceAtLeast(0L) + 1L)
    }

    // ---- The holder --------------------------------------------------------------------------

    /** Whether [feed] is the one attached: attaching again would send everything again. */
    fun attached(feed: WatchFeed): Boolean = this.feed === feed

    /** The holder follows the player: it hands over the song, the lyrics and the clock. */
    fun attach(feed: WatchFeed) {
        this.feed = feed
        forgetSong()
    }

    /** The holder stopped: forget the song with it. */
    fun detach(feed: WatchFeed) {
        if (this.feed !== feed) return
        this.feed = null
        forgetSong()
    }

    private fun forgetSong() {
        track = null
        lyrics = null
        player = null
        energy = null
        queue = null
        clockGate.reset()
    }

    /** The holder takes up a change of [romanization]. */
    var onRomanization: (() -> Unit)? = null

    /** The holder looks the song up again: past the cache for "Try again", else only what failed or was never asked. */
    var onLookUpAgain: ((force: Boolean) -> Unit)? = null

    // ---- The watch app's messages ------------------------------------------------------------

    /** [payload] from the watch app on [nodeId]. Main thread. */
    fun onMessage(context: Context, nodeId: String, path: String, payload: ByteArray) {
        init(context)
        if (path == WearPaths.LOOKUP) {
            WearCodec.decodeLookup(payload)?.let { onLookup(nodeId, it) } ?: Log.w(TAG, "unreadable lookup")
            return
        }
        if (path == WearPaths.LOOK) {
            WearCodec.decodeWatchLook(payload)?.let(looks::onWatch)
            return
        }
        val command = WearCodec.decodeCommand(payload) ?: run {
            Log.w(TAG, "unreadable command on $path")
            return
        }
        when (command.type) {
            WearCommandType.BYE -> {
                val keep = command.flags and WearCommand.KEEPS_SONG != 0
                change(WatchEvent.Bye(nodeId, if (keep) SystemClock.elapsedRealtime() + WearProtocol.KEEP_FOR_MS else null))
                scheduleExpiry()
                lookups.forget(nodeId)
                NowPlayingHolder.stopUnlessWatched()
            }
            // A watch app built between the two ways of asking sends the names in the command.
            WearCommandType.LOOKUP -> onLookup(
                nodeId, WearLookupRequest(command.title.orEmpty(), command.artist.orEmpty(), command.arg, romanize = romanization),
            )
            // The phone's own answers: nothing for it to do.
            WearCommandType.PONG, WearCommandType.ACK, WearCommandType.NACK -> Unit
            else -> if (enabled) onCommand(context, nodeId, command) else answer(nodeId, WearCommand.nack(command.type, WearRefusal.DISABLED))
        }
    }

    private fun onCommand(context: Context, nodeId: String, command: WearCommand) {
        val reopened = nodeId !in state.value.open
        val now = SystemClock.elapsedRealtime()
        val wall = System.currentTimeMillis()
        if (command.type == WearCommandType.HELLO) {
            change(WatchEvent.Hello(nodeId, command.arg.toInt(), now, wall, command.flags))
            setRomanization(command.flags and WearCommand.WANTS_ROMANIZATION != 0)
            answer(nodeId, hello())
            sendLook()
        } else {
            change(WatchEvent.Heard(nodeId, now, wall))
            // Heard from with the app just started here: a hello has it say what it is and wants.
            if (reopened) answer(nodeId, hello())
        }
        scheduleExpiry()
        if (state.value.nodeOf(nodeId) == null) findWatches()
        // The holder first: with the app just woken, the command below needs its player.
        val opened = reopened || command.type == WearCommandType.HELLO
        if (opened || command.type == WearCommandType.RETRY) republish(context) else NowPlayingHolder.startForWatch(context)
        if (opened) onLookUpAgain?.invoke(false)
        when (command.type) {
            WearCommandType.HELLO, WearCommandType.PING -> Unit
            WearCommandType.RETRY -> {
                onLookUpAgain?.invoke(true)
                answer(nodeId, WearCommand.ack(command.type))
            }
            else -> {
                val feed = feed
                val refusal = if (feed == null) WearRefusal.NO_PLAYER else feed.onCommand(command)
                answer(nodeId, if (refusal == null) WearCommand.ack(command.type) else WearCommand.nack(command.type, refusal))
            }
        }
    }

    private fun hello() = WearCommand(WearCommandType.HELLO, arg = WearProtocol.VERSION.toLong())

    // ---- LOOKUP: lyrics for a song playing on the watch itself -------------------------------

    private var background: BackgroundLyrics? = null

    /**
     * Looked up as the widget would ([BackgroundLyrics]: the Lyrics Manager, the song's chosen
     * source, the disk cache, the sources), and answered with `/spicy/lyrics` Messages. Not the
     * DataItem, so the phone song's lyrics stay put.
     */
    private val lookups = WatchLookups(
        scope = scope,
        resolve = { request ->
            val lookup = background ?: BackgroundLyrics(context!!).also { background = it }
            // Cleaned as the phone's own songs are, so both find the same saved and cached lyrics.
            val names = TrackNameCleaner.clean(request.title, request.artist)
            val asked = LyricsLookupRequest(
                artist = names.artist,
                title = names.title,
                album = request.album,
                durationSeconds = (request.durationMs / 1_000L).toInt(),
            )
            var result = lookup.lookUp(asked, request.romanize, force = request.retry, onStep = { step, done, total ->
                onProgress(WearProgress(request.key, step, done, total))
            })
            (result as? BackgroundLyrics.Result.Found)?.let { found ->
                // The lyrics aren't held up for a slow translator.
                withTimeoutOrNull(TRANSLATION_WAIT_MS) { lookup.translated(asked, found, request.title, request.artist) }?.let { result = found.copy(lyrics = it) }
            }
            WatchPayloads.answer(request.key, result, request.romanize)
        },
        reply = { nodeId, answer ->
            // One slot per watch: it follows one song, so an answer overtaken by a newer one is stale.
            outbox.post("lookup:$nodeId") { sendMessage(nodeId, WearPaths.LYRICS, WearCodec.encodeLyrics(answer)) }
        },
    )

    private fun onLookup(nodeId: String, request: WearLookupRequest) {
        if (!enabled) return answer(nodeId, WearCommand.nack(WearCommandType.LOOKUP, WearRefusal.DISABLED))
        Log.i(TAG, "watch asked for its own song's lyrics")
        if (request.title.isBlank() || request.artist.isBlank()) {
            val answer = WatchPayloads.failed(request.key, com.tx24.spicyplayer.lyrics.NoticeKind.UnknownTrack)
            outbox.post("lookup:$nodeId") { sendMessage(nodeId, WearPaths.LYRICS, WearCodec.encodeLyrics(answer)) }
            return
        }
        lookups.ask(nodeId, request)
    }

    // ---- WatchFeed, from the holder ---------------------------------------------------------

    /** A song's cover and background, packed the first time they're sent and kept while they stay the same. */
    private class Pictures(val cover: Bitmap?, val backdrop: Bitmap?) {
        val coverJpeg: ByteArray? by lazy { cover?.let { jpeg(it, COVER_PX) } }
        val backdropJpeg: ByteArray? by lazy { backdrop?.let { jpeg(it, BACKDROP_PX) } }
    }

    private class PreparedTrack(val track: WearTrack, val pictures: Pictures) {
        /** The [stamp] it last went under. */
        var sentStamp = 0L
        val payload: ByteArray by lazy { WearCodec.encodeTrack(track) }
    }

    /** The lyrics or notice for a song, packed the first time they're sent. */
    private class PreparedLyrics(
        val key: String,
        val lyrics: LyricsState.Ready?,
        val notice: WearStatus?,
        val failure: WearFailure?,
        val romanize: Boolean,
    ) {
        var sentStamp = 0L
        val payload: ByteArray by lazy { WearCodec.encodeLyrics(WatchPayloads.lyrics(key, lyrics, notice, failure, romanize)) }

        fun same(other: PreparedLyrics?) = other != null && key == other.key && lyrics === other.lyrics &&
            notice == other.notice && failure == other.failure && romanize == other.romanize
    }

    override fun onTrack(track: WatchTrack) {
        val next = WearTrack(
            key = track.key,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            playerPackage = track.playerPackage,
            playerName = track.playerName,
            colors = track.colors,
        )
        val before = this.track
        // The watch warps the blurred texture itself; the finished still is for want of one.
        val backdrop = track.watchBackdrop ?: track.backdrop
        val pictures = before?.pictures?.takeIf { it.cover === track.cover && it.backdrop === backdrop } ?: Pictures(track.cover, backdrop)
        if (before != null && before.track == next && before.pictures === pictures) return
        if (before?.track?.key != next.key) clockGate.reset()
        PreparedTrack(next, pictures).also { this.track = it }.let(::send)
    }

    override fun onLyrics(key: String?, lyrics: LyricsState.Ready?, notice: WearStatus?, failure: WearFailure?) {
        // Called with every line that's sung: only a change is packed and sent.
        val next = PreparedLyrics(key.orEmpty(), lyrics, notice, failure, romanization)
        if (next.same(this.lyrics)) return
        this.lyrics = next
        send(next)
    }

    override fun onClock(key: String?, positionMs: Long, atPhoneMs: Long, speed: Float, playing: Boolean, canSeek: Boolean) {
        if (key == null) return
        val send = clockGate.next(key, positionMs, atPhoneMs, speed, playing, canSeek) ?: return
        val clock = WearClock(key, positionMs, atPhoneMs, System.currentTimeMillis(), speed, playing, canSeek, ++clockSeq)
        val nodes = state.value.open.keys
        val bytes by lazy { WearCodec.encodeClock(clock) }
        outbox.post("clock") {
            // One watch out of reach doesn't keep the clock from the others.
            nodes.map { runCatching { sendMessage(it, WearPaths.CLOCK, bytes) } }.firstOrNull { it.isFailure }?.getOrThrow()
        }
        if (send.store) outbox.post("clock item") { putItem(WearPaths.CLOCK) { it.putByteArray(WearPaths.KEY_PAYLOAD, bytes) } }
    }

    override fun onCommand(command: WearCommand): WearRefusal? = null

    override fun onPlayer(player: WearPlayer) {
        if (player == this.player) return
        this.player = player
        tell("player", WearPaths.PLAYER) { WearCodec.encodePlayer(player) }
    }

    override fun onQueue(queue: WearQueue) {
        if (queue == this.queue) return
        this.queue = queue
        send(queue)
    }

    /** The player's queue moved on with no watch to show it: the next one to open is sent the new one. */
    fun forgetQueue() {
        queue = null
    }

    private fun send(queue: WearQueue) = tell("queue", WearPaths.QUEUE, state.value.queueNodes) { WearCodec.encodeQueue(queue) }

    /** Any thread: the watch's own lookups report from theirs. */
    override fun onProgress(progress: WearProgress) = tell("progress", WearPaths.PROGRESS) { WearCodec.encodeProgress(progress) }

    override fun onEnergy(energy: WearEnergy) {
        this.energy = energy
        send(energy)
    }

    /** A Message to every open watch that knows [path]; a newer one in [slot] takes its place in the line. */
    private fun tell(slot: String, path: String, nodes: Set<String> = state.value.extrasNodes, bytes: () -> ByteArray) {
        if (nodes.isEmpty()) return
        outbox.post(slot) {
            val packed = bytes()
            nodes.map { runCatching { sendMessage(it, path, packed) } }.firstOrNull { it.isFailure }?.getOrThrow()
        }
    }

    /**
     * The look, and the font it may need, for a watch that has ever been seen: they wait on the
     * Data Layer, which drops one that's the same as the last. An older watch app leaves them be.
     */
    private fun sendLook() {
        if (context == null || !enabled || state.value.lastSeen == null) return
        val sent = looks.state.value
        outbox.post("look") {
            putItem(WearPaths.SETTINGS, stamped = false) { it.putByteArray(WearPaths.KEY_PAYLOAD, WearCodec.encodeLook(sent.sent)) }
        }
        val file = looks.fontFile?.takeIf { !sent.fontTooBig }
        val font = file?.path.orEmpty()
        if (font == sentFont) return
        sentFont = font
        outbox.post("font") {
            try {
                putItem(WearPaths.FONT, stamped = false) { map ->
                    map.putByteArray(WearPaths.KEY_PAYLOAD, WearCodec.encodeFont(WearFont(if (file == null) "" else sent.fontName.orEmpty(), file?.length() ?: 0L)))
                    file?.let { map.putAsset(WearPaths.KEY_FONT, Asset.createFromBytes(it.readBytes())) }
                }
            } catch (error: Exception) {
                // Tried again with the next hello.
                main.post { if (sentFont == font) sentFont = null }
                throw error
            }
        }
    }

    /** Everything again, for a watch that just opened or came back into reach. */
    private fun republish(context: Context) {
        stamp = maxOf(stamp + 1L, System.currentTimeMillis())
        clockGate.reset()
        // The holder reads the player afresh and hands over what changed, and the clock.
        NowPlayingHolder.startForWatch(context)
        track?.takeIf { it.sentStamp != stamp }?.let(::send)
        lyrics?.takeIf { it.sentStamp != stamp }?.let(::send)
        player?.let { player -> tell("player", WearPaths.PLAYER) { WearCodec.encodePlayer(player) } }
        queue?.let(::send)
        energy?.let(::send)
    }

    private fun send(energy: WearEnergy) {
        if (!wanted || !state.value.wantsEnergy) return
        outbox.post("energy") { putItem(WearPaths.ENERGY, stamped = false) { it.putByteArray(WearPaths.KEY_PAYLOAD, WearCodec.encodeEnergy(energy)) } }
    }

    private fun send(next: PreparedTrack) {
        next.sentStamp = stamp
        outbox.post("track") {
            putItem(WearPaths.TRACK) { map ->
                map.putByteArray(WearPaths.KEY_PAYLOAD, next.payload)
                next.pictures.coverJpeg?.let { map.putAsset(WearPaths.KEY_COVER, Asset.createFromBytes(it)) }
                next.pictures.backdropJpeg?.let { map.putAsset(WearPaths.KEY_BACKDROP, Asset.createFromBytes(it)) }
            }
            val wall = System.currentTimeMillis()
            change(WatchEvent.Sent(wall, SentSong(next.track.title, next.track.artist, wall)))
        }
    }

    private fun send(next: PreparedLyrics) {
        next.sentStamp = stamp
        outbox.post("lyrics") { putItem(WearPaths.LYRICS) { it.putByteArray(WearPaths.KEY_PAYLOAD, next.payload) } }
    }

    // ---- The Data Layer, off the main thread -------------------------------------------------

    private fun answer(nodeId: String, command: WearCommand) =
        outbox.post("answer:$nodeId:${command.type}:${command.arg}") { sendMessage(nodeId, WearPaths.COMMAND, WearCodec.encodeCommand(command)) }

    /** [stamped]: the watch hears of it even if nothing in it changed. */
    private fun putItem(path: String, stamped: Boolean = true, fill: (DataMap) -> Unit) {
        val app = context ?: return
        val request = PutDataMapRequest.create(path).apply {
            fill(dataMap)
            if (stamped) dataMap.putLong(WearPaths.KEY_STAMP, stamp)
        }.asPutDataRequest().setUrgent()
        await(Wearable.getDataClient(app).putDataItem(request))
        change(WatchEvent.Sent(System.currentTimeMillis()))
    }

    private fun sendMessage(nodeId: String, path: String, payload: ByteArray) {
        val app = context ?: return
        await(Wearable.getMessageClient(app).sendMessage(nodeId, path, payload))
        change(WatchEvent.Sent(System.currentTimeMillis()))
    }

    private fun sendFailed(slot: String, error: Exception) {
        Log.w(TAG, "$slot didn't go", error)
        change(WatchEvent.Failed(errorOf(error, WatchError.SEND)))
    }

    private fun <T> await(task: Task<T>): T = Tasks.await(task, CALL_TIMEOUT_S, TimeUnit.SECONDS)

    /** Play services says so when the phone has no Wear OS support, rather than finding no watch. */
    private fun errorOf(error: Throwable, otherwise: WatchError): WatchError {
        val api = generateSequence(error) { it.cause }.filterIsInstance<ApiException>().firstOrNull()
        return when (api?.statusCode) {
            CommonStatusCodes.API_NOT_CONNECTED, ConnectionResult.API_UNAVAILABLE, ConnectionResult.SERVICE_MISSING -> WatchError.NO_DATA_LAYER
            else -> otherwise
        }
    }

    /** The cover as a JPEG of at most [px] on its long side: small enough for the Data Layer. */
    private fun jpeg(source: Bitmap, px: Int): ByteArray? = runCatching {
        val long = maxOf(source.width, source.height)
        val scaled = if (long <= px) source else {
            val scale = px.toFloat() / long
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).toInt().coerceAtLeast(1),
                (source.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        }
        ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }.getOrNull()
}
