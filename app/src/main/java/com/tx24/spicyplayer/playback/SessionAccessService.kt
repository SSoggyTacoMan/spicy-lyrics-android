package com.tx24.spicyplayer.playback

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.content.ComponentName
import android.os.Build
import com.tx24.spicyplayer.wear.WearBridge
import com.tx24.spicyplayer.widget.NowPlayingHolder
import kotlin.concurrent.thread

/**
 * Exists for its grant: `MediaSessionManager` lets a notification listener read other apps'
 * sessions. Of the notifications themselves only a player's own is looked at, for the name of the
 * device it plays on ([MediaNotificationDevices]). While access is on, the system keeps it bound and the app's process alive, so the
 * home screen widget starts following the music here.
 */
class SessionAccessService : NotificationListenerService() {
    override fun onListenerConnected() {
        // The watch bridge looks for a watch, and the widget for a placed one: either runs the holder.
        WearBridge.init(this)
        NowPlayingHolder.start(this)
        // Players that were already playing: their notifications came before this.
        val service = this
        thread(name = "media-notifications") {
            runCatching { service.activeNotifications.orEmpty() }.getOrNull()?.forEach(MediaNotificationDevices::onPosted)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = MediaNotificationDevices.onPosted(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) = MediaNotificationDevices.onRemoved(sbn)

    override fun onListenerDisconnected() {
        MediaNotificationDevices.clear()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, SessionAccessService::class.java))
        }
    }
}
