package com.tx24.spicyplayer.playback

import android.app.Notification
import android.media.session.MediaSession
import android.os.Build
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The device a player says it plays on, by its session. A session tells that it plays elsewhere but
 * not where; the player writes the name in its own media notification. Only a notification that
 * carries a media session is looked at, only for that name, and nothing else of it is kept.
 */
internal object MediaNotificationDevices {
    private val mutableNames = MutableStateFlow<Map<MediaSession.Token, PlayingOn>>(emptyMap())
    val names: StateFlow<Map<MediaSession.Token, PlayingOn>> = mutableNames.asStateFlow()

    fun onPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (!mayBeMedia(notification)) return
        runCatching {
            val extras = notification.extras
            val token = session(notification) ?: return
            val device = PlayingOn.remote(
                extras.getCharSequence(MEDIA_REMOTE_DEVICE)?.toString(),
                sequenceOf(Notification.EXTRA_SUB_TEXT, Notification.EXTRA_INFO_TEXT)
                    .mapNotNull { extras.getCharSequence(it)?.toString() }.firstOrNull { it.isNotBlank() },
            )
            mutableNames.update { known ->
                when {
                    device == known[token] -> known
                    device == null -> known - token
                    else -> known + (token to device)
                }
            }
        }
    }

    fun onRemoved(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        if (mutableNames.value.isEmpty() || !mayBeMedia(notification)) return
        runCatching { session(notification) }.getOrNull()?.let { token -> mutableNames.update { it - token } }
    }

    fun clear() {
        mutableNames.value = emptyMap()
    }

    /** Told without opening the notification: a player's is of the transport category, or belongs to its running service. */
    private fun mayBeMedia(notification: Notification) = notification.category == Notification.CATEGORY_TRANSPORT ||
        notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0

    @Suppress("DEPRECATION")
    private fun session(notification: Notification): MediaSession.Token? =
        if (Build.VERSION.SDK_INT >= 33) notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        else notification.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)

    /** `Notification.EXTRA_MEDIA_REMOTE_DEVICE`, which the SDK keeps to itself. */
    private const val MEDIA_REMOTE_DEVICE = "android.mediaRemoteDevice"
}
