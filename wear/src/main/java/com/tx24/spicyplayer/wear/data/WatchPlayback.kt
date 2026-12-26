package com.tx24.spicyplayer.wear.data

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.tx24.spicyplayer.wear.proto.WatchSession
import com.tx24.spicyplayer.wear.proto.WearCommandType

/**
 * The media sessions playing on the watch itself (Spotify for Wear OS, for one), read through
 * [WatchPlayerListener]'s notification access, and their transport.
 *
 * Without the grant [granted] stays false, [sessions] stays empty and nothing else happens: the
 * watch follows the phone exactly as it does without this class. Main thread only.
 */
internal class WatchPlayback private constructor(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val listener = ComponentName(context, WatchPlayerListener::class.java)
    private var manager: MediaSessionManager? = null
    private val controllers = LinkedHashMap<String, MediaController>()
    private val callbacks = HashMap<String, MediaController.Callback>()
    private var running = false

    /** Notification access is granted, so the watch's own players can be read. */
    var granted = false
        private set

    /** What each of the watch's players reports. */
    var sessions: List<WatchSession> = emptyList()
        private set

    /** Called on the main thread whenever [sessions] or [granted] change. */
    var onChange: (() -> Unit)? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }

    fun start() {
        if (running) return
        running = true
        connect()
    }

    fun stop() {
        running = false
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessionsListener) }
        manager = null
        release()
        sessions = emptyList()
    }

    /** The grant may have come or gone ([WatchPlayerListener]): try again. */
    fun refresh() {
        main.post {
            if (!running) return@post
            if (manager == null) connect() else readSessions()
        }
    }

    private fun connect() {
        granted = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        if (!granted) {
            publish(emptyList())
            return
        }
        val sessionManager = context.getSystemService(MediaSessionManager::class.java) ?: return
        runCatching {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listener, main)
            manager = sessionManager
            follow(sessionManager.getActiveSessions(listener))
        }.onFailure {
            // Access was revoked between the check and the call: as if never granted.
            Log.i(TAG, "no access to the watch's media sessions", it)
            granted = false
            manager = null
            publish(emptyList())
        }
    }

    private fun readSessions() {
        val sessionManager = manager ?: return
        runCatching { follow(sessionManager.getActiveSessions(listener)) }.onFailure {
            runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener) }
            manager = null
            granted = false
            release()
            publish(emptyList())
        }
    }

    private fun follow(list: List<MediaController>) {
        val live = list.filter { it.packageName != context.packageName }.associateBy(::idOf)
        (controllers.keys - live.keys).forEach { id ->
            controllers.remove(id)?.let { c -> callbacks.remove(id)?.let(c::unregisterCallback) }
        }
        live.forEach { (id, controller) ->
            if (id in controllers) return@forEach
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) = publishNow()
                override fun onMetadataChanged(metadata: MediaMetadata?) = publishNow()
                override fun onSessionDestroyed() = readSessions()
            }
            controllers[id] = controller
            callbacks[id] = callback
            controller.registerCallback(callback, main)
        }
        publishNow()
    }

    private fun publishNow() = publish(controllers.map { (id, c) -> describe(id, c) }.filterNotNull())

    private var publishedGranted = false

    private fun publish(next: List<WatchSession>) {
        if (next == sessions && granted == publishedGranted) return
        sessions = next
        publishedGranted = granted
        onChange?.invoke()
    }

    private fun describe(id: String, controller: MediaController): WatchSession? {
        val metadata = controller.metadata ?: return null
        val playback = controller.playbackState
        val state = playback?.state ?: PlaybackState.STATE_NONE
        val now = SystemClock.elapsedRealtime()
        return WatchSession(
            id = id,
            packageName = controller.packageName,
            playerName = labelOf(controller.packageName),
            title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE).orEmpty(),
            artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty(),
            album = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty(),
            durationMs = metadata.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            // Buffering and skipping are still the song playing, as on the phone.
            playing = state in PLAYING_STATES,
            positionMs = playback?.position ?: -1L,
            updatedAtMs = playback?.lastPositionUpdateTime?.takeIf { it > 0L } ?: now,
            speed = playback?.playbackSpeed ?: 1f,
            canSeek = (playback?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L,
        )
    }

    /** The session's cover, as its player publishes it. */
    fun cover(id: String): Bitmap? {
        val metadata = controllers[id]?.metadata ?: return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }

    /** The transport for session [id]; false if it isn't one this handles, so it goes to the phone. */
    fun command(id: String, type: WearCommandType, arg: Long): Boolean {
        val controller = controllers[id] ?: return false
        val controls = controller.transportControls
        when (type) {
            WearCommandType.PLAY_PAUSE -> {
                if (controller.playbackState?.state in PLAYING_STATES) controls.pause() else controls.play()
            }
            WearCommandType.NEXT -> controls.skipToNext()
            WearCommandType.PREVIOUS -> controls.skipToPrevious()
            WearCommandType.SEEK -> controls.seekTo(arg.coerceAtLeast(0L))
            WearCommandType.VOLUME_UP, WearCommandType.VOLUME_DOWN -> runCatching {
                val audio = context.getSystemService(AudioManager::class.java)
                val direction = if (type == WearCommandType.VOLUME_UP) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
                audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
            }
            else -> return false
        }
        return true
    }

    /** The watch's own volume and its highest step; null where it can't be turned. */
    fun volume(): Pair<Int, Int>? = runCatching {
        context.getSystemService(AudioManager::class.java)?.takeUnless { it.isVolumeFixed }?.let {
            it.getStreamVolume(AudioManager.STREAM_MUSIC) to it.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }
    }.getOrNull()

    /** Session [id] is waiting for sound. */
    fun buffering(id: String): Boolean = controllers[id]?.playbackState?.state in BUFFERING_STATES

    private fun release() {
        controllers.forEach { (id, c) -> callbacks[id]?.let(c::unregisterCallback) }
        controllers.clear()
        callbacks.clear()
    }

    private fun idOf(controller: MediaController): String = "${controller.packageName}/${controller.tag}"

    private val labels = HashMap<String, String>()

    private fun labelOf(pkg: String): String = labels.getOrPut(pkg) {
        runCatching {
            val info = if (Build.VERSION.SDK_INT >= 33) {
                context.packageManager.getApplicationInfo(pkg, android.content.pm.PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION") context.packageManager.getApplicationInfo(pkg, 0)
            }
            context.packageManager.getApplicationLabel(info).toString()
        }.getOrNull().orEmpty().ifEmpty { pkg }
    }

    companion object {
        private const val TAG = "SpicyWear"

        private val PLAYING_STATES = setOf(
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_CONNECTING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING,
            PlaybackState.STATE_SKIPPING_TO_NEXT,
            PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
            PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM,
        )

        private val BUFFERING_STATES = setOf(PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING)

        /** The grant, for the docs and Settings → About. */
        fun grantCommand(context: Context): String =
            "adb shell cmd notification allow_listener ${context.packageName}/${WatchPlayerListener::class.java.name}"

        @Volatile private var instance: WatchPlayback? = null

        fun of(context: Context): WatchPlayback = instance ?: synchronized(this) {
            instance ?: WatchPlayback(context.applicationContext).also { instance = it }
        }
    }
}
