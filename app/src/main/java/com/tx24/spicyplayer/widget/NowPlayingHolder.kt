package com.tx24.spicyplayer.widget

import com.tx24.spicyplayer.playback.remoteDevice
import com.tx24.spicyplayer.remote.SpotifyRemote
import com.tx24.spicyplayer.remote.RemoteLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.KawarpSnapshot
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsCredit
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsFooter
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsProvenance
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.tx24.spicyplayer.LyricsActivity
import com.tx24.spicyplayer.lyrics.LocalLyricsStore
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.NoticeKind
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsType
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.TrackMotion
import com.tx24.spicyplayer.network.data.LyricsLookupRequest
import com.tx24.spicyplayer.network.data.spotify.LocalTrackMetadata
import com.tx24.spicyplayer.network.data.spotify.SharedSpotify
import android.net.Uri
import android.view.KeyEvent
import com.tx24.spicyplayer.playback.AudioOutputProfiles
import com.tx24.spicyplayer.playback.CoverRetry
import com.tx24.spicyplayer.playback.coverBitmap
import com.tx24.spicyplayer.playback.coverUri
import com.tx24.spicyplayer.playback.LyricClock
import com.tx24.spicyplayer.playback.MediaNotificationDevices
import com.tx24.spicyplayer.playback.OutputPicker
import com.tx24.spicyplayer.playback.PlayingOn
import com.tx24.spicyplayer.playback.SessionAccessService
import com.tx24.spicyplayer.playback.SessionStickiness
import com.tx24.spicyplayer.playback.PlayerDelays
import com.tx24.spicyplayer.playback.SongDelays
import com.tx24.spicyplayer.playback.UNNAMED_DEVICE
import com.tx24.spicyplayer.playback.bestSession
import com.tx24.spicyplayer.playback.isOwnBridge
import com.tx24.spicyplayer.playback.lookupRequest
import com.tx24.spicyplayer.playback.lyricPositionMs
import com.tx24.spicyplayer.playback.lyricsKey
import com.tx24.spicyplayer.playback.savedSpotifyId
import com.tx24.spicyplayer.playback.sessionSpotifyId
import com.tx24.spicyplayer.playback.upcomingRequests
import com.tx24.spicyplayer.ui.background.CoverColors
import com.tx24.spicyplayer.wear.WatchFeed
import com.tx24.spicyplayer.wear.WatchTrack
import com.tx24.spicyplayer.wear.WearBridge
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearEnergy
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearLookupStep
import com.tx24.spicyplayer.wear.proto.WearPlayer
import com.tx24.spicyplayer.wear.proto.WearProgress
import com.tx24.spicyplayer.wear.proto.WearQueue
import com.tx24.spicyplayer.wear.proto.WearQueueItem
import com.tx24.spicyplayer.wear.proto.WearRefusal
import com.tx24.spicyplayer.wear.proto.WearStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The playing song and its current line for the home screen widget, kept with the lyrics screen
 * closed. It lives in the app's process, which the system keeps running for the notification
 * listener ([SessionAccessService]) while access is granted, and runs only while a widget is placed.
 *
 * It follows the same session as the lyrics screen ([bestSession]) on a [LyricClock] of its own,
 * and wakes only when the shown line changes, never with the screen off, under the full-size
 * lyrics screen or with the music paused.
 * While the lyrics screen is up, the screen's own pick is used ([offer]); otherwise
 * [BackgroundLyrics] looks the song up, and with the screen off only once it's on again
 * ([ScreenOffLookup]). Main thread only.
 */
internal object NowPlayingHolder {
    private const val WAITING = "Play something to see its lyrics here"
    private const val NO_ACCESS = "Open Spicy Lyrics to allow notification access"
    private const val LOOKING = "Loading lyrics…"
    /** How long the lyrics screen has to offer a song's lyrics before they're looked up without it. */
    private const val SCREEN_WAIT_MS = 12_000L
    private const val NO_LYRICS = "No lyrics for this song"
    private const val LOOKUP_FAILED = "Couldn't load lyrics"
    private const val NO_SONG_INFO = "The player doesn't say what's playing"
    /** The longest the widget sleeps while playing, so a missed report can't leave a line up for long. */
    private const val MAX_SLEEP_MS = 10_000L
    /** How often the widget wakes while playing when a placed one shows the progress bar. */
    private const val PROGRESS_STEP_MS = 3_000L
    private const val SAMPLE_PX = 8
    private const val COVER_PX = 96
    /** A cover loaded from its address: sharp enough for the watch's full-screen picture. */
    private const val COVER_LOAD_PX = 640
    /** How long the watch waits for a new song's cover before it's told the song without. */
    private const val COVER_WAIT_MS = 600L
    /** How long the last song's cover stays when the player sends a song without one. */
    private const val COVER_GRACE_MS = 3_000L
    private const val COVER_RADIUS_PX = 14f
    /** How long the followed session may stay stopped before another playing one takes over, as on the lyrics screen. */
    private const val SESSION_SWITCH_GRACE_MS = 2_000L
    /** Sent by the system as any stream's volume changes. */
    private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    /** How long a song has to stay before its loudness is looked up. */
    private const val ENERGY_SETTLE_MS = 1_500L
    private const val SPOTIFY_PACKAGE = "com.spotify.music"
    /** The furthest the watch may seek in a song of unknown length. */
    private const val MAX_SEEK_MS = 24 * 60 * 60_000L

    private val main = Handler(Looper.getMainLooper())
    private var context: Context? = null
    private var scope: CoroutineScope? = null
    private var lookup: BackgroundLyrics? = null
    private var outputProfiles: AudioOutputProfiles? = null
    private var songDelays: SongDelays? = null
    private var playerDelays: PlayerDelays? = null
    private var sessionManager: MediaSessionManager? = null
    private var controller: MediaController? = null
    private val observedSessions = HashMap<MediaSession.Token, MediaController>()
    private val observedCallbacks = HashMap<MediaSession.Token, MediaController.Callback>()
    private val stickiness = SessionStickiness(SESSION_SWITCH_GRACE_MS)
    /** Looks at the sessions again once the followed one has been stopped for its grace. */
    private val sessionRecheck = Runnable { refreshSessions() }
    private val clock = LyricClock(SystemClock.elapsedRealtime())
    /** A new song whose first report hasn't come yet: the clock takes it outright. */
    private var awaitingReport = false

    private var songKey: String? = null
    private var request: LyricsLookupRequest? = null
    /** The Spotify ID the user set for the song, if any. */
    private var manualSpotifyId: String? = null
    private var title = ""
    private var artist = ""
    private var durationMs = 0L
    private var credit: String? = null
    private var leads: List<WidgetLines.Lead> = emptyList()
    private var synced = false
    /** Shown in place of lyrics while there are none. */
    private var notice: String? = WAITING
    /** Why the lookup behind [notice] failed, for the watch to say. */
    private var failure: WearFailure? = null
    private var art: Bitmap? = null
    /** Where [art] came from, or is being loaded from, when the player gave an address and no picture. */
    private var artUri: String? = null
    /** The song [art] is of: until its own cover is in, a new song has the last one's here. */
    private var artSong: String? = null
    /** The song the player gave no cover for, once that's known. */
    private var coverlessSong: String? = null
    private var backdrop: Bitmap? = null
    private var watchBackdrop: Bitmap? = null
    private var cover: Bitmap? = null
    private var colors: CoverColors? = null
    private var coverJob: Job? = null
    /** The cover's pictures are still being made: the watch waits for them. */
    private var coverPending = false
    /** Whether any placed widget shows romanization, and any the progress bar ([LyricsWidget.wants]). */
    private var wantsRomanization = true
    private var wantsProgress = true
    /** The song's lyrics came from this holder's own lookup without romanization. */
    private var lookedUpPlain = false
    /** What the widget was last sent, for the settings screen's preview. */
    var last: LyricsWidget.Content? = null
        private set
    private var lookupJob: Job? = null
    /** Looks the queue's next songs up for the watch, while nothing else does. */
    private var aheadJob: Job? = null
    /** The lyrics screen is up and picks the lyrics itself. */
    private var appShowing = false
    /** What the screen last offered: for a song this holder hasn't seen yet, or sees again after a stop. */
    private val screenLyrics = ScreenLyrics<Offer>()
    /** The wait for the lyrics screen to offer this song's lyrics. */
    private var screenWait: Job? = null
    /** This holder's own lookup, while its lyrics are the ones shown: the watch may want it translated. */
    private var lookedUp: BackgroundLyrics.Result.Found? = null
    private var translationJob: Job? = null
    /** Nothing is sent with the screen off or under the full-size lyrics screen. */
    private val visibility = WidgetVisibility()
    /** No lookups for songs that change with the screen off: the current one is looked up once it's on. */
    private val screenOffLookup = ScreenOffLookup()
    private var shown: WidgetLines? = null
    /** The lyrics as the renderer got them, for the watch (the widget's [leads] are text only). */
    private var watchLyrics: LyricsState.Ready? = null
    /** The song and length the watch was last handed, and its cover. */
    private var watchTrackKey: Pair<String, Long>? = null
    private var watchArt: Bitmap? = null
    private var watchBehind: Bitmap? = null
    /** What the player's queue has next (title and artist), and the queue item it was read for. */
    private var next: Pair<String, String>? = null
    private var nextAfter: Long? = null
    private var nextFrom: MediaSession.Token? = null
    private var queueJob: Job? = null
    private var devicesJob: Job? = null
    /** Looks up how loud the song is, for the watch's moving background; [energyFor] is the song and length it was asked for. */
    private var energyJob: Job? = null
    private var energyFor: Pair<String, Long>? = null
    private var hearingVolume = false

    /** What the watch asks of the holder: the transport. */
    private val watchFeed = object : WatchFeed {
        override fun onTrack(track: WatchTrack) = Unit
        override fun onLyrics(key: String?, lyrics: LyricsState.Ready?, notice: WearStatus?, failure: WearFailure?) = Unit
        override fun onClock(key: String?, positionMs: Long, atPhoneMs: Long, speed: Float, playing: Boolean, canSeek: Boolean) = Unit
        override fun onCommand(command: WearCommand): WearRefusal? {
            when (val type = command.type) {
                WearCommandType.VOLUME_UP -> if (!adjustVolume(AudioManager.ADJUST_RAISE)) return WearRefusal.FIXED_VOLUME
                WearCommandType.VOLUME_DOWN -> if (!adjustVolume(AudioManager.ADJUST_LOWER)) return WearRefusal.FIXED_VOLUME
                // The watch's "Open on phone" button: bring the phone's lyrics screen up.
                WearCommandType.OPEN_ON_PHONE -> context?.let { app ->
                    runCatching { app.startActivity(Intent(app, LyricsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                else -> {
                    if (sessionManager == null) return WearRefusal.NO_ACCESS
                    val session = controller
                        ?: return if (type == WearCommandType.PLAY_PAUSE && wakePlayer()) null else WearRefusal.NO_PLAYER
                    when (type) {
                        WearCommandType.PLAY_PAUSE -> playPause()
                        WearCommandType.NEXT -> skipNext()
                        WearCommandType.PREVIOUS -> skipPrevious()
                        WearCommandType.SEEK -> {
                            // A player that lists what it takes, and not this (Spotify Free): it would ignore it.
                            val actions = session.playbackState?.actions ?: 0L
                            if (actions != 0L && actions and PlaybackState.ACTION_SEEK_TO == 0L) return WearRefusal.CANT_SEEK
                            seekToLyric(command.arg)
                        }
                        // Sent even when the player doesn't list it (Spotify doesn't): some do it anyway.
                        WearCommandType.PLAY_QUEUE_ITEM -> {
                            if (session.queue.orEmpty().none { it.queueId == command.arg }) return WearRefusal.CANT_JUMP
                            session.transportControls.skipToQueueItem(command.arg)
                        }
                        WearCommandType.PLAY_SEARCH -> {
                            val title = command.title?.takeIf { it.isNotBlank() } ?: return WearRefusal.CANT_SEARCH
                            if (!session.canSearch()) return WearRefusal.CANT_SEARCH
                            session.playSearch(title, command.artist.orEmpty())
                        }
                        WearCommandType.CHOOSE_DEVICE ->
                            if (context?.let { OutputPicker.open(it, session.packageName) } != true) return WearRefusal.CANT_CHOOSE_DEVICE
                        else -> return WearRefusal.UNKNOWN
                    }
                }
            }
            return null
        }
    }

    /** No player is open: the play key goes to the last one that was, which Android starts for it. */
    private fun wakePlayer(): Boolean {
        val audio = context?.getSystemService(AudioManager::class.java) ?: return false
        return runCatching {
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                audio.dispatchMediaKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY))
            }
        }.isSuccess
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { refreshSessions() }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refreshSessions()
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) {
            readNext()
            publishPlayer()
        }
        override fun onAudioInfoChanged(info: MediaController.PlaybackInfo) = publishPlayer()
        override fun onSessionDestroyed() = refreshSessions()
    }

    /** The phone's own volume moved: its keys, or another app. */
    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = publishPlayer()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            visibility.screenOn = intent.action == Intent.ACTION_SCREEN_ON
            if (!visibility.screenOn) {
                main.removeCallbacks(tick)
                return
            }
            catchUp()
            // Only when that didn't find a new song, which is looked up on its own.
            if (screenOffLookup.screenOn() && !appShowing && leads.isEmpty() && lookupJob?.isActive != true) lookUpSong()
        }
    }

    private val tick = Runnable { refreshSessions() }

    /** The lyrics screen in front at full size hides the home screen; in the floating window it doesn't. */
    private val activityCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: Activity) {
            if (activity !is LyricsActivity) return
            val floating = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity.isInPictureInPictureMode
            setAppCovering(!floating)
        }

        override fun onActivityPaused(activity: Activity) {
            if (activity is LyricsActivity) setAppCovering(false)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private fun setAppCovering(covering: Boolean) {
        if (visibility.appCovering == covering) return
        visibility.appCovering = covering
        if (covering) main.removeCallbacks(tick) else catchUp()
    }

    /** Seen again: reads the player afresh (with the screen back on, the cover too) and sends what was missed in full. */
    private fun catchUp() {
        // A cover that couldn't be had is asked for again.
        if (art == null) {
            artUri = null
            coverlessSong = null
        }
        refreshSessions()
        if (visibility.missed) show(full = true)
    }

    /** Whether the screen was wide when the widgets were last drawn ([LyricsWidget.screenDp]). */
    private var wide: Boolean? = null

    /** Turned: each widget is drawn again for its size this way round ([LyricsWidget.sizeDp]). */
    private val configCallbacks = object : ComponentCallbacks {
        override fun onConfigurationChanged(config: Configuration) {
            val app = context ?: return
            val now = LyricsWidget.screenDp(app).let { (width, height) -> width > height }
            if (now == wide) return
            wide = now
            show(full = true)
        }

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }

    val running: Boolean get() = scope != null

    /**
     * Starts following the music if a widget is placed. Again while running, it takes up any
     * changed widget settings and redraws every widget.
     */
    fun start(context: Context) {
        val app = context.applicationContext
        if (running) {
            readWants(app)
            // Started before access was granted: follow the music now that it may be.
            if (sessionManager == null) connect(app) else refreshSessions()
            show(full = true)
            return
        }
        if (!LyricsWidget.placed(app) && !WearBridge.wanted) return
        this.context = app
        readWants(app)
        scope = MainScope()
        lookup = BackgroundLyrics(app)
        outputProfiles = AudioOutputProfiles(app)
        songDelays = SongDelays(app)
        playerDelays = PlayerDelays(app)
        visibility.screenOn = app.getSystemService(PowerManager::class.java)?.isInteractive ?: true
        val screen = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
        ContextCompat.registerReceiver(app, screenReceiver, screen, ContextCompat.RECEIVER_NOT_EXPORTED)
        (app as? Application)?.registerActivityLifecycleCallbacks(activityCallbacks)
        wide = LyricsWidget.screenDp(app).let { (width, height) -> width > height }
        app.registerComponentCallbacks(configCallbacks)
        if (WearBridge.wanted) attachWatch()
        connect(app)
    }

    /** Listens for the players' sessions, or shows that access isn't granted. */
    private fun connect(app: Context) {
        val manager = app.getSystemService(MediaSessionManager::class.java)
        val listener = ComponentName(app, SessionAccessService::class.java)
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsListener, listener, main)
            sessionManager = manager
            follow(manager.getActiveSessions(listener))
        }.onFailure {
            // Access isn't granted: the app asks for it when opened.
            notice = NO_ACCESS
            show(full = true)
        }
    }

    /** Called when the last widget goes or the watch closes: the other may still want the song. */
    fun stopUnlessWatched() {
        if (WearBridge.wanted || LyricsWidget.placed(context ?: return)) return
        stop()
    }

    /** Stops following the music. */
    fun stop() {
        val app = context ?: return
        WearBridge.detach(watchFeed)
        WearBridge.onRomanization = null
        WearBridge.onLookUpAgain = null
        main.removeCallbacks(tick)
        runCatching { app.unregisterReceiver(screenReceiver) }
        if (hearingVolume) runCatching { app.unregisterReceiver(volumeReceiver) }
        hearingVolume = false
        energyFor = null
        (app as? Application)?.unregisterActivityLifecycleCallbacks(activityCallbacks)
        visibility.appCovering = false
        app.unregisterComponentCallbacks(configCallbacks)
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        controller?.unregisterCallback(controllerCallback)
        observedSessions.forEach { (token, session) -> observedCallbacks[token]?.let(session::unregisterCallback) }
        observedSessions.clear()
        observedCallbacks.clear()
        main.removeCallbacks(sessionRecheck)
        stickiness.reset()
        scope?.cancel()
        scope = null
        sessionManager = null
        controller = null
        lookup = null
        context = null
        songKey = null
        watchTrackKey = null
        watchArt = null
        clearSong(WAITING)
        // The cover's pictures are made again on the next start (the job went with the scope),
        // and the watch, whose bridge forgot the song, is told it anew.
        art = null
        artUri = null
        artSong = null
        coverlessSong = null
        takeCover(null)
        coverPending = false
        watchArt = null
        watchBehind = null
        watchTrackKey = null
    }

    /** Whether the lyrics screen is up, picking the lyrics itself; once it isn't, the widget looks songs up. */
    fun setAppShowing(showing: Boolean) {
        appShowing = showing
        // The screen fetches ahead itself.
        if (showing) aheadJob?.cancel()
        if (!showing && running && leads.isEmpty() && lookupJob?.isActive != true) lookUpSong()
    }

    /**
     * The lyrics screen's own [lyrics] for song [key] (by [lyricsKey]), over the widget's lookup.
     * [forWatch] are the same lyrics with the screen's translation.
     */
    fun offer(key: String?, lyrics: LyricsState, forWatch: LyricsState.Ready? = null) {
        if (key == null || (lyrics !is LyricsState.Ready && lyrics !is LyricsState.Error)) return
        val offer = Offer(lyrics, forWatch)
        screenLyrics.keep(key, offer)
        if (!running || key != songKey) return
        take(offer)
        show()
    }

    private class Offer(val lyrics: LyricsState, val forWatch: LyricsState.Ready?)

    private fun take(offer: Offer) {
        take(offer.lyrics)
        if (offer.lyrics !is LyricsState.Ready) return
        lookedUp = null
        translationJob?.cancel()
        watchLyrics = offer.forWatch ?: offer.lyrics
    }

    /** "Translate automatically" for the watch, on lyrics the screen never had. */
    private fun translateForWatch() {
        val found = lookedUp ?: return
        val asked = request ?: return
        val lookup = lookup ?: return
        if (!WearBridge.wanted || watchLyrics !== found.lyrics || translationJob?.isActive == true) return
        translationJob = scope?.launch {
            val translated = lookup.translated(asked, found, title, artist) ?: return@launch
            if (lookedUp !== found) return@launch
            watchLyrics = translated
            show()
        }
    }

    /** The watch is open: it takes the song, the lyrics and the clock as they change. */
    private fun attachWatch() {
        if (WearBridge.attached(watchFeed)) return
        WearBridge.attach(watchFeed)
        WearBridge.onRomanization = {
            romanizeForWatch()
            show()
        }
        WearBridge.onLookUpAgain = ::lookUpAgain
        devicesJob?.cancel()
        devicesJob = scope?.launch { MediaNotificationDevices.names.collect { publishPlayer() } }
        // What it was last handed is forgotten with the bridge's copy.
        watchTrackKey = null
        watchArt = null
        watchBehind = null
        energyFor = null
        nextAfter = null
        context?.takeIf { !hearingVolume }?.let { app ->
            ContextCompat.registerReceiver(app, volumeReceiver, IntentFilter(VOLUME_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
            hearingVolume = true
        }
        romanizeForWatch()
    }

    /** The watch wants romanization, and what's here was looked up without it: again, from the cache. */
    private fun romanizeForWatch() {
        if (WearBridge.romanization && lookedUpPlain && !appShowing) {
            leads = emptyList()
            waitForLyrics()
            lookUpSong()
        }
    }

    /**
     * The watch opened, or its "Try again" was tapped ([force]: past the cached answer). A lookup
     * that failed, or was never made, is made now; one that's running or has lyrics is left alone.
     */
    private fun lookUpAgain(force: Boolean) {
        translateForWatch()
        if (songKey == null || leads.isNotEmpty() || request?.let { it.title.isNotBlank() && it.artist.isNotBlank() } != true) return
        val running = lookupJob?.isActive == true
        // No lookup of its own yet: the lyrics screen is up and making it, or the phone's screen was off.
        val missing = notice == LOOKING && !running && !appShowing
        // "Try again" while it's still looking: that lookup is already the answer.
        if (force && running) return
        if (!force && !missing && (running || failure?.retryable != true)) return
        waitForLyrics()
        lookUpSong(force)
        show()
    }

    private fun waitForLyrics() {
        watchLyrics = null
        notice = LOOKING
        failure = null
        shown = null
    }

    /** The watch app is open: the holder follows the player for it, if it isn't already. */
    fun startForWatch(context: Context) {
        if (!WearBridge.wanted) return
        val app = context.applicationContext
        if (!running) return start(app)
        attachWatch()
        // It says what it reads only now: the queue wasn't kept for it before.
        if (WearBridge.lacksQueue) nextAfter = null
        // Started before access was granted: follow the music now that it may be.
        if (sessionManager == null) connect(app) else update()
    }

    /**
     * The watch's crown turning on the transport, like the volume keys: the player's own volume
     * where it plays elsewhere (Spotify Connect, a cast), else the phone's. False where there's
     * none to turn: the phone's own would change nothing that's heard.
     */
    fun adjustVolume(direction: Int): Boolean {
        if (volume() == null) return false
        runCatching {
            val session = controller
            if (session != null && session.playsElsewhere()) session.adjustVolume(direction, 0)
            else audio()?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        }
        // Where the system tells of the change it's told again; a player elsewhere may take a moment.
        publishPlayer()
        return true
    }

    private fun audio(): AudioManager? = context?.getSystemService(AudioManager::class.java)

    private fun MediaController.playsElsewhere() = playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE

    /** The volume and its highest step, or null where there's none to turn. */
    private fun volume(): Pair<Int, Int>? = runCatching {
        val session = controller
        if (session != null && session.playsElsewhere()) {
            val info = session.playbackInfo
            if (info.volumeControl == android.media.VolumeProvider.VOLUME_CONTROL_FIXED || info.maxVolume <= 0) null
            else info.currentVolume to info.maxVolume
        } else audio()?.takeUnless { it.isVolumeFixed }?.let {
            it.getStreamVolume(AudioManager.STREAM_MUSIC) to it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }
    }.getOrNull()

    /** Spotify lists search but acts on it only for the assistant: a name, a link and a media ID all do nothing. */
    private fun MediaController.canSearch(): Boolean = packageName != SPOTIFY_PACKAGE &&
        (playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_SEARCH != 0L

    /** Has the player find the song itself. With its artist known it's asked for as that song; else as words, as the assistant asks. */
    private fun MediaController.playSearch(title: String, artist: String) {
        val named = Bundle()
        if (artist.isNotBlank()) {
            named.putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
            named.putString(MediaStore.EXTRA_MEDIA_TITLE, title)
            named.putString(MediaStore.EXTRA_MEDIA_ARTIST, artist)
        }
        transportControls.playFromSearch(listOf(title, artist).filter(String::isNotBlank).joinToString(" "), named)
    }

    /** The queue is another process's, so it's read when it or the place in it changes, not on every report. */
    private fun readNext() {
        nextAfter = controller?.playbackState?.activeQueueItemId
        nextFrom = controller?.sessionToken
        if (!WearBridge.wanted) {
            // Read when a watch opens: what it was told before may be long out of date.
            next = null
            nextAfter = null
            forgetQueue()
            return
        }
        val queue = runCatching { controller?.queue }.getOrNull().orEmpty()
        val at = queue.indexOfFirst { it.queueId == nextAfter }
        next = (if (at < 0) null else queue.getOrNull(at + 1))?.description?.let { item ->
            item.title?.toString()?.takeIf(String::isNotBlank)?.let { it to item.subtitle?.toString().orEmpty() }
        }
        if (WearBridge.state.value.queueNodes.isNotEmpty()) sendQueue(queue.drop(at.coerceAtLeast(0)).take(WearQueue.MAX_ITEMS), playing = at >= 0)
        else forgetQueue()
    }

    private fun forgetQueue() {
        queueJob?.cancel()
        WearBridge.forgetQueue()
    }

    /** The queue for the watch: its names at once, and again with the covers once those are read. */
    private fun sendQueue(items: List<MediaSession.QueueItem>, playing: Boolean) {
        val app = context ?: return
        val key = songKey
        val player = controller?.packageName.orEmpty()
        queueJob?.cancel()
        fun queue(covers: Map<String, ByteArray>) = WearQueue.of(
            key,
            items.map { item ->
                val song = item.description
                WearQueueItem(item.queueId, song.title?.toString().orEmpty().ifBlank { "Unknown track" }, song.subtitle?.toString().orEmpty(), covers[QueueCovers.keyOf(song)]?.takeIf { it.isNotEmpty() })
            },
            playing,
        )
        val covers = QueueCovers.known(items.map { it.description })
        WearBridge.onQueue(queue(covers))
        if (items.all { QueueCovers.keyOf(it.description) in covers }) return
        queueJob = scope?.launch {
            val loaded = QueueCovers.load(app, player, items.map { it.description })
            if (songKey == key && loaded.size > covers.size) WearBridge.onQueue(queue(loaded))
        }
    }

    /** Where the music plays, for the line under the song on the watch; null for the phone's own speaker. */
    private fun playingOn(): PlayingOn? {
        val session = controller ?: return null
        if (session.playsElsewhere()) {
            val app = context ?: return UNNAMED_DEVICE
            return remoteDevice(
                session.isOwnBridge(app.packageName),
                (SpotifyRemote.get(app).state.value.link as? RemoteLink.Connected)?.device,
                MediaNotificationDevices.names.value[session.sessionToken],
            )
        }
        return outputProfiles?.currentRoute()?.device
    }

    private fun publishPlayer() {
        if (!WearBridge.wanted) return
        val volume = volume()
        val state = controller?.playbackState?.state
        WearBridge.onPlayer(
            WearPlayer(
                key = songKey,
                volume = volume?.first,
                volumeMax = volume?.second ?: 0,
                buffering = state == PlaybackState.STATE_BUFFERING || state == PlaybackState.STATE_CONNECTING,
                nextTitle = next?.first,
                nextArtist = next?.second,
                device = playingOn(),
                canSearch = controller?.canSearch() == true,
            ),
        )
    }

    /** How loud the song is along its length, from its Spotify analysis, for a watch whose background moves to it. */
    private fun loadEnergy() {
        val app = context ?: return
        val key = songKey ?: return
        val asked = request?.takeIf { it.title.isNotBlank() && it.artist.isNotBlank() } ?: return
        // Players often give a song's length a moment after its name.
        val length = durationMs
        if (energyFor == key to length || length <= 0L || !energyWanted(app)) return
        energyFor = key to length
        energyJob?.cancel()
        energyJob = scope?.launch {
            // Skipping through songs, only the one that stays is looked up.
            delay(ENERGY_SETTLE_MS)
            if (!energyWanted(app)) {
                energyFor = null
                return@launch
            }
            val energy = withContext(Dispatchers.IO) {
                runCatching {
                    val extras = SharedSpotify.extras(app.cacheDir)
                    val track = LocalTrackMetadata(asked.title, asked.artist, asked.album, length)
                    val id = extras.trackIds(track, asked.spotifyTrackId).firstOrNull() ?: return@runCatching null
                    val motion = TrackMotion(extras.audioAnalysis(id) ?: return@runCatching null)
                    WearEnergy.sample(key, length) { ms -> motion.energyAt(ms / 1_000f) }
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
            if (energy != null && songKey == key && durationMs == length) WearBridge.onEnergy(energy)
        }
    }

    /** Where the phone's own background doesn't follow the music, nor does the watch's. */
    private fun energyWanted(app: Context): Boolean = WearBridge.wanted && WearBridge.state.value.wantsEnergy &&
        app.getSharedPreferences("ui", 0).all["beatReactiveBackground"] != false

    /** How the lyrics screen's own lookup for song [key] is getting on: the watch says so while it waits. */
    fun progress(key: String?, step: WearLookupStep, done: Int = 0, total: Int = 0) {
        if (key != null && key == songKey && running && WearBridge.wanted) WearBridge.onProgress(WearProgress(key, step, done, total))
    }

    fun playPause() {
        val session = controller ?: return
        val state = session.playbackState?.state
        // Buffering and skipping are still the song playing: the button should pause it.
        if (state == PlaybackState.STATE_PLAYING || state in com.tx24.spicyplayer.playback.IN_BETWEEN_STATES) {
            session.transportControls.pause()
        } else {
            session.transportControls.play()
        }
    }

    fun skipPrevious() {
        controller?.transportControls?.skipToPrevious()
    }

    fun skipNext() {
        controller?.transportControls?.skipToNext()
    }

    private fun readWants(context: Context) {
        val (romanization, progress) = LyricsWidget.wants(context)
        wantsProgress = progress
        val romanizationOn = romanization && !wantsRomanization
        wantsRomanization = romanization
        // Looked up without it: again, from the cache, now that a widget shows it.
        if (romanizationOn && lookedUpPlain && !appShowing) {
            leads = emptyList()
            lookUpSong()
        }
    }

    private fun refreshSessions() {
        val app = context ?: return
        val manager = sessionManager ?: return
        runCatching { manager.getActiveSessions(ComponentName(app, SessionAccessService::class.java)) }
            .onSuccess(::follow)
            .onFailure { lostAccess() }
    }

    /** Access was taken away: stop following, and connect again when it's back ([start], which the listener calls). */
    private fun lostAccess() {
        main.removeCallbacks(tick)
        main.removeCallbacks(sessionRecheck)
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        sessionManager = null
        controller?.unregisterCallback(controllerCallback)
        controller = null
        observedSessions.forEach { (token, session) -> observedCallbacks[token]?.let(session::unregisterCallback) }
        observedSessions.clear()
        observedCallbacks.clear()
        stickiness.reset()
        songKey = null
        clock.reset(SystemClock.elapsedRealtime())
        clearSong(NO_ACCESS)
        show(full = true)
    }

    private fun follow(sessions: List<MediaController>) {
        // Session-list changes do not report a paused player starting again. Watch every
        // player, just as the main screen does, including those we are not following yet.
        val tokens = sessions.map { it.sessionToken }.toSet()
        (observedSessions.keys - tokens).forEach { token ->
            observedSessions.remove(token)?.let { session -> observedCallbacks.remove(token)?.let(session::unregisterCallback) }
        }
        sessions.forEach { session ->
            val token = session.sessionToken
            if (token !in observedSessions) {
                val callback = object : MediaController.Callback() {
                    override fun onPlaybackStateChanged(state: PlaybackState?) = refreshSessions()
                    override fun onSessionDestroyed() = refreshSessions()
                }
                observedSessions[token] = session
                observedCallbacks[token] = callback
                session.registerCallback(callback, main)
            }
        }
        val now = SystemClock.elapsedRealtime()
        val best = bestSession(sessions, controller?.sessionToken, stickiness, now)
        main.removeCallbacks(sessionRecheck)
        if (best?.sessionToken == controller?.sessionToken) {
            stickiness.remainingMs(now)?.takeIf { it > 0 }?.let { main.postDelayed(sessionRecheck, it + 50L) }
        } else {
            stickiness.reset()
            controller?.unregisterCallback(controllerCallback)
            controller = best
            clock.reset(now)
            awaitingReport = true
            best?.registerCallback(controllerCallback, main)
        }
        update()
    }

    private fun update() {
        val session = controller
        val metadata = session?.metadata
        val key = metadata.lyricsKey()
        if (session == null || metadata == null || key == null) {
            songKey = null
            clock.reset(SystemClock.elapsedRealtime())
            clearSong(if (session == null) WAITING else NO_SONG_INFO)
            show(full = true)
            return
        }
        val newSong = key != songKey
        if (newSong) startSong(key, metadata)
        // Players may publish the duration after the title, or briefly omit it during
        // playback updates. Learn it when available without hiding an existing timeline.
        val reportedDuration = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION)
        val durationChanged = reportedDuration > 0L && reportedDuration != durationMs
        if (durationChanged) durationMs = reportedDuration
        // A manual Spotify ID holds while the song's length agrees, so the length coming late can bring or drop one.
        if (durationChanged && !newSong) recheckSpotifyId(metadata)
        // With the screen off the cover waits: it's read again once the screen is on ([catchUp]).
        if (visibility.screenOn || WearBridge.wanted) refreshCover(metadata)
        val wasPlaying = clock.isPlaying
        report(session, newSong)
        show(full = newSong || durationChanged || wasPlaying != clock.isPlaying)
    }

    private fun startSong(key: String, metadata: MediaMetadata) {
        songKey = key
        clearSong(LOOKING)
        val app = context ?: return
        val manual = metadata.savedSpotifyId(app.getSharedPreferences("spotify_id_overrides", 0))
        val request = metadata.lookupRequest(manual ?: metadata.sessionSpotifyId())
        this.request = request
        manualSpotifyId = manual
        title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty()
        artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L)
        if (request.title.isBlank() || request.artist.isBlank()) {
            noLyrics(NoticeKind.UnknownTrack)
            return
        }
        // Lyrics the screen found stay good once it's gone; a failure of its is tried again here.
        screenLyrics.of(key)?.takeIf { appShowing || it.lyrics is LyricsState.Ready }?.let { offer ->
            take(offer)
            fetchAhead()
            return
        }
        // While the lyrics screen is up it offers its own lyrics, kept even from before a widget
        // was placed ([offer]), so looking up here would only ask the sources twice.
        if (appShowing) waitForScreen() else lookUpSong()
    }

    /** The screen is looking the song up. Should nothing come of it, this holder does it after all. */
    private fun waitForScreen() {
        screenWait?.cancel()
        screenWait = scope?.launch {
            delay(SCREEN_WAIT_MS)
            if (notice == LOOKING && leads.isEmpty() && lookupJob?.isActive != true) lookUpSong()
        }
    }

    private fun recheckSpotifyId(metadata: MediaMetadata) {
        val app = context ?: return
        val manual = metadata.savedSpotifyId(app.getSharedPreferences("spotify_id_overrides", 0))
        if (manual == manualSpotifyId) return
        manualSpotifyId = manual
        request = metadata.lookupRequest(manual ?: metadata.sessionSpotifyId())
        if (!appShowing) lookUpSong()
    }

    private fun lookUpSong(force: Boolean = false) {
        val request = request?.takeIf { it.title.isNotBlank() && it.artist.isNotBlank() } ?: return
        val key = songKey ?: return
        val lookup = lookup ?: return
        // The watch shows the lyrics with the phone in a pocket: its screen being off holds nothing back.
        if (!screenOffLookup.request(visibility.screenOn || WearBridge.watchOpen)) return
        val romanize = wantsRomanization || WearBridge.wanted && WearBridge.romanization
        val manual = manualSpotifyId
        // A translation of the lyrics being looked up again would only come back over them.
        lookedUp = null
        translationJob?.cancel()
        // An older lookup of the same song (before its Spotify ID was known, say) mustn't land over this one.
        lookupJob?.cancel()
        aheadJob?.cancel()
        lookupJob = scope?.launch {
            // The lyrics up are this lookup's own, shown early: a better source's may replace them.
            var early: LyricsState.Ready? = null
            fun current() = songKey == key && (leads.isEmpty() || early != null)
            val result = lookup.lookUp(
                request, romanize, manual, force,
                onStep = { step, done, total -> main.post { if (leads.isEmpty()) progress(key, step, done, total) } },
            ) { found ->
                withContext(Dispatchers.Main) {
                    if (!current()) return@withContext
                    early = found.lyrics
                    take(found.lyrics, stillLooking = true)
                    lookedUpPlain = !romanize
                    show()
                }
            }
            if (!current()) return@launch
            when (result) {
                is BackgroundLyrics.Result.Found -> {
                    if (result.lyrics !== early) take(result.lyrics)
                    lookedUpPlain = !romanize
                    lookedUp = result
                    translateForWatch()
                }
                // What's up stays up.
                BackgroundLyrics.Result.None -> if (early == null) noLyrics(NoticeKind.NoLyrics)
                is BackgroundLyrics.Result.Failed -> if (early == null) noLyrics(result.notice.kind)
            }
            show()
            fetchAhead()
        }
    }

    /**
     * The queue's next songs, into the disk cache, while the watch is open and the lyrics screen
     * isn't up to do it: a song change on the watch then has its lyrics at once.
     */
    private fun fetchAhead() {
        val app = context ?: return
        val lookup = lookup ?: return
        if (appShowing || !WearBridge.watchOpen) return
        val songs = controller?.upcomingRequests(app.getSharedPreferences("spotify_id_overrides", 0)).orEmpty()
        aheadJob?.cancel()
        if (songs.isNotEmpty()) aheadJob = scope?.launch { lookup.fetchAhead(songs) }
    }

    /** [stillLooking]: the lookup that found them goes on, for better ones. */
    private fun take(lyrics: LyricsState, stillLooking: Boolean = false) {
        when (lyrics) {
            is LyricsState.Ready -> {
                if (!stillLooking) lookupJob?.cancel()
                screenOffLookup.clear()
                watchLyrics = lyrics
                leads = WidgetLines.leads(lyrics.lines)
                synced = lyrics.lyricsType != LyricsType.Static
                credit = LyricsFooter(
                    provenance = LyricsProvenance(lyrics.source ?: lyrics.provider),
                    maker = lyrics.maker?.let { LyricsCredit(it.username, it.profileUrl, it.avatarUrl) },
                    uploader = lyrics.uploader?.let { LyricsCredit(it.username, it.profileUrl, it.avatarUrl) },
                ).miniCredit()?.text
                lookedUpPlain = false
                notice = if (leads.isEmpty()) NO_LYRICS else null
                failure = null
            }
            is LyricsState.Error -> if (leads.isEmpty()) noLyrics(lyrics.kind)
            else -> Unit
        }
        shown = null
    }

    /** There are no lyrics, because of [kind]: a short line for the widget, and the reason for the watch. */
    private fun noLyrics(kind: NoticeKind) {
        notice = when (kind) {
            NoticeKind.NoLyrics -> NO_LYRICS
            NoticeKind.UnknownTrack -> NO_SONG_INFO
            // Still on its way: a source queued it, and it's asked again on its own.
            NoticeKind.Queued -> LOOKING
            else -> LOOKUP_FAILED
        }
        failure = WearFailure.of(kind)
    }

    private fun clearSong(notice: String) {
        lookupJob?.cancel()
        screenWait?.cancel()
        screenOffLookup.clear()
        request = null
        title = ""
        artist = ""
        durationMs = 0L
        credit = null
        lookedUpPlain = false
        leads = emptyList()
        synced = false
        watchLyrics = null
        lookedUp = null
        translationJob?.cancel()
        energyJob?.cancel()
        energyFor = null
        next = null
        nextAfter = null
        this.notice = notice
        failure = null
        shown = null
    }

    /** Takes the session's latest position report, as the lyrics screen does but without its corrections for seeks. */
    private fun report(session: MediaController, newSong: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val playback = session.playbackState
        if (playback == null || playback.position < 0L) {
            if (newSong) clock.reset(now)
            return
        }
        val playing = playback.state == PlaybackState.STATE_PLAYING
        val speed = LyricClock.playingSpeed(playing, playback.playbackSpeed)
        val relayed = session.playbackInfo?.playbackType == MediaController.PlaybackInfo.PLAYBACK_TYPE_REMOTE
        val polled = context?.let { session.isOwnBridge(it.packageName) } == true
        val report = LyricClock.Report(playback.state, playing, playback.position, playback.lastPositionUpdateTime, speed, relayed, polled)
        val fresh = clock.isFresh(report)
        if (newSong && !fresh) {
            // The report is the last song's: the new one starts from 0 until the player reports.
            clock.startTrack(now, speed, playing)
            awaitingReport = true
            return
        }
        if (!fresh) return
        clock.onReport(report, now, snap = newSong || awaitingReport)
        awaitingReport = false
    }

    /**
     * Takes up the player's cover when it changes, from its picture or the address it gives
     * instead, and makes its pictures and colours off the main thread (they're drawn and blurred).
     * The last song's stay until they're ready, and for [COVER_GRACE_MS] when the player gives
     * none: it often sends the song a moment before its cover.
     */
    private fun refreshCover(metadata: MediaMetadata) {
        val key = songKey
        val picture = metadata.coverBitmap()
        val uri = if (picture == null) metadata.coverUri() else null
        // Each read of the metadata brings the cover as a new bitmap, so it's compared by its pixels:
        // redoing the pictures each time would redraw the whole widget on every wake.
        val same = when {
            picture != null -> picture === art || art?.let { runCatching { picture.sameAs(it) }.getOrDefault(false) } == true
            // One that couldn't be had is asked for again with the player's next report.
            uri != null -> uri == artUri && (art != null || coverJob?.isActive == true)
            else -> coverlessSong == key
        }
        if (same && picture == null) {
            // Loaded for the song before, off the same album. Still loading, it's this one's when it's in.
            if (coverJob?.isActive != true) artSong = key
            return
        }
        coverJob?.cancel()
        // The watch has been told this song without its cover already, and isn't kept waiting again.
        val again = uri != null && uri == artUri && artSong == key
        artUri = uri
        coverlessSong = key.takeIf { picture == null && uri == null }
        if (same) {
            artSong = key
            coverPending = false
            return
        }
        coverPending = !again
        coverJob = scope?.launch {
            // The watch isn't kept from the song for a cover that takes its time.
            launch {
                delay(COVER_WAIT_MS)
                if (coverPending) {
                    coverPending = false
                    show(full = true)
                }
            }
            val app = context
            val player = controller?.packageName.orEmpty()
            val found = picture
                ?: uri?.takeIf { app != null }?.let { CoverRetry.load { QueueCovers.picture(app!!, player, Uri.parse(it), COVER_LOAD_PX) } }
            if (found == null && uri == null) delay(COVER_GRACE_MS)
            val pictures = found?.let { withContext(Dispatchers.Default) { runCatching { coverPictures(it) }.getOrNull() } }
            // Pictures that couldn't be made are tried again with the player's next report.
            art = found.takeIf { pictures != null }
            artSong = songKey
            takeCover(pictures)
            coverPending = false
            show(full = true)
            coroutineContext.cancelChildren()
        }
    }

    private class CoverPictures(val colors: CoverColors, val backdrop: Bitmap?, val watchBackdrop: Bitmap?, val thumb: Bitmap)

    private fun takeCover(pictures: CoverPictures?) {
        colors = pictures?.colors
        backdrop = pictures?.backdrop
        watchBackdrop = pictures?.watchBackdrop
        cover = pictures?.thumb
    }

    /** The cover's colours (from it shrunk to [SAMPLE_PX]), a still of the background, and a rounded thumbnail. */
    private fun coverPictures(picture: Bitmap): CoverPictures {
        val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && picture.config == Bitmap.Config.HARDWARE
        val readable = if (hardware) picture.copy(Bitmap.Config.ARGB_8888, false) else picture
        val small = Bitmap.createScaledBitmap(readable, SAMPLE_PX, SAMPLE_PX, true)
        val pixels = IntArray(SAMPLE_PX * SAMPLE_PX)
        small.getPixels(pixels, 0, SAMPLE_PX, 0, 0, SAMPLE_PX, SAMPLE_PX)
        val thumb = Bitmap.createBitmap(COVER_PX, COVER_PX, Bitmap.Config.ARGB_8888)
        Canvas(thumb).apply {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            paint.shader = BitmapShader(
                Bitmap.createScaledBitmap(readable, COVER_PX, COVER_PX, true),
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
            drawRoundRect(RectF(0f, 0f, COVER_PX.toFloat(), COVER_PX.toFloat()), COVER_RADIUS_PX, COVER_RADIUS_PX, paint)
        }
        return CoverPictures(
            CoverColors.of(pixels),
            runCatching { KawarpSnapshot.render(readable) }.getOrNull(),
            runCatching { KawarpSnapshot.watchTexture(readable) }.getOrNull(),
            thumb,
        )
    }

    /** Hands the watch the song, its lyrics and where it is, if it's listening. */
    private fun publishToWatch() {
        val app = context ?: return
        if (!WearBridge.wanted) return
        val key = songKey
        // The length counts too: players may publish it after the title.
        // The last song's cover isn't this one's, but its background stays until this one's is in.
        val ownArt = art.takeIf { artSong == key }
        val behind = watchBackdrop ?: backdrop ?: cover
        if (key != null && !coverPending && (key to durationMs != watchTrackKey || !sameArt(ownArt) || behind !== watchBehind)) {
            watchTrackKey = key to durationMs
            watchArt = ownArt
            watchBehind = behind
            val session = controller
            val label = session?.packageName?.let { pkg ->
                runCatching {
                    val info = app.packageManager.getApplicationInfo(pkg, 0)
                    app.packageManager.getApplicationLabel(info).toString()
                }.getOrNull()
            }.orEmpty()
            WearBridge.onTrack(
                WatchTrack(
                    key = key,
                    title = title,
                    artist = artist,
                    album = metadataAlbum(session),
                    durationMs = durationMs,
                    playerPackage = session?.packageName.orEmpty(),
                    playerName = label.ifEmpty { session?.packageName.orEmpty() },
                    cover = ownArt,
                    backdrop = backdrop ?: cover,
                    watchBackdrop = watchBackdrop,
                    colors = colors?.let { listOf(it.minContrast, it.highContrast, it.higherContrast) }.orEmpty(),
                ),
            )
        }
        val status = when (notice) {
            NO_ACCESS -> WearStatus.NO_ACCESS
            WAITING -> WearStatus.WAITING
            NO_SONG_INFO -> WearStatus.NO_SONG_INFO
            LOOKING -> WearStatus.LOOKING
            NO_LYRICS -> WearStatus.NO_LYRICS
            LOOKUP_FAILED -> WearStatus.FAILED
            else -> null
        }
        WearBridge.onLyrics(key, watchLyrics, status, failure)
        if (controller?.playbackState?.activeQueueItemId != nextAfter || controller?.sessionToken != nextFrom) readNext()
        publishPlayer()
        loadEnergy()
        val now = SystemClock.elapsedRealtime()
        WearBridge.onClock(
            key = key,
            positionMs = positionMs(),
            atPhoneMs = now,
            speed = clock.anchor.speed,
            playing = clock.isPlaying,
            canSeek = controller?.playbackState?.actions?.let { it and PlaybackState.ACTION_SEEK_TO != 0L } ?: false,
        )
    }

    private fun metadataAlbum(session: MediaController?): String =
        session?.metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()

    private fun sameArt(next: Bitmap?): Boolean {
        val old = watchArt
        if (old === next) return true
        if (old == null || next == null) return false
        return runCatching { old.sameAs(next) }.getOrDefault(false)
    }

    /** A seek to [targetMs] of lyric time: the player's own time has the delays back on it. */
    private fun seekToLyric(requestedMs: Long) {
        val session = controller ?: return
        val targetMs = requestedMs.coerceIn(0L, durationMs.takeIf { it > 0L } ?: MAX_SEEK_MS)
        val outputDelay = outputProfiles?.let { it.delayMs(it.currentRoute()) } ?: 0
        val songDelay = songDelays?.delayMs(request?.let { LocalLyricsStore.keyOf(it.title, it.artist) }) ?: 0
        val playerDelay = playerDelays?.delayMs(session.packageName) ?: 0
        val playerTarget = (targetMs + outputDelay + songDelay + playerDelay).coerceAtLeast(0L)
        session.transportControls.seekTo(playerTarget)
        clock.seekTo(targetMs, SystemClock.elapsedRealtime())
        show(full = true)
    }

    private fun positionMs(): Long {
        val now = SystemClock.elapsedRealtime()
        val outputDelay = outputProfiles?.let { it.delayMs(it.currentRoute()) } ?: 0
        val songDelay = songDelays?.delayMs(request?.let { LocalLyricsStore.keyOf(it.title, it.artist) }) ?: 0
        val playerDelay = playerDelays?.delayMs(controller?.packageName) ?: 0
        return lyricPositionMs(clock.positionAt(now), outputDelay, songDelay, playerDelay)
    }

    /**
     * Sends the widget its lines if they changed, and the progress bar's step ([full]:
     * everything, cover and buttons too), then sleeps until the next line or step. While the
     * widget can't be seen ([visibility]) it sends nothing and doesn't wake; the next send is full.
     */
    private fun show(full: Boolean = false) {
        main.removeCallbacks(tick)
        publishToWatch()
        val app = context ?: return
        val sendFull = visibility.send(full) ?: return
        val position = positionMs()
        val lines = notice?.let { WidgetLines.notice(it) }
            ?: if (synced) WidgetLines.at(leads, position) else WidgetLines.unsynced(leads)
        val playing = clock.isPlaying
        if (sendFull || lines != shown || (wantsProgress && playing)) {
            shown = lines
            val content = LyricsWidget.Content(
                title = title,
                artist = artist,
                lines = lines,
                playing = playing,
                positionMs = clock.positionAt(SystemClock.elapsedRealtime()),
                durationMs = durationMs,
                credit = credit.takeIf { notice == null },
                cover = cover,
                backdrop = backdrop,
                colors = colors,
                duet = leads.any { it.oppositeAligned },
            )
            last = content
            LyricsWidget.show(app, content, sendFull)
        }
        // Paused, every player's own callbacks wake it again ([follow]).
        if (!playing) return
        val speed = clock.anchor.speed.takeIf { it > 0f } ?: 1f
        val toLine = lines.changesAtMs?.let { ((it - position) / speed).toLong() }
        val wait = listOfNotNull(toLine, PROGRESS_STEP_MS.takeIf { wantsProgress }).minOrNull() ?: MAX_SLEEP_MS
        main.postDelayed(tick, wait.coerceIn(16L, MAX_SLEEP_MS))
    }
}
