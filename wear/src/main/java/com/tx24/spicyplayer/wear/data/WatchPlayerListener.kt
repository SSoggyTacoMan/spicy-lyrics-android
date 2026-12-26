package com.tx24.spicyplayer.wear.data

import android.service.notification.NotificationListenerService

/**
 * Exists only so the watch can be granted notification access, which is what lets it read other
 * apps' media sessions (Spotify for Wear OS, for one). Wear OS has no settings page for that
 * grant; it's given once over adb (see docs/wear.md). It reads no notifications.
 */
class WatchPlayerListener : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        // Granted while the app was open: start following the watch's own players now.
        WatchPlayback.of(applicationContext).refresh()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        WatchPlayback.of(applicationContext).refresh()
    }
}
