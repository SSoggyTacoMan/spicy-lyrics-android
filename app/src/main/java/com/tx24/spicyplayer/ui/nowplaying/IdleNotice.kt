package com.tx24.spicyplayer.ui.nowplaying

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.tx24.spicyplayer.remote.RemoteLink
import com.tx24.spicyplayer.remote.SpotifyRemote
import com.tx24.spicyplayer.remote.clockTime
import com.tx24.spicyplayer.remote.idleHint

/**
 * The notice while no song is on: that it waits for any player, or that it can't see the music yet
 * ([allow] asks for access). When Spotify's other devices can't be followed, it adds why.
 */
@Composable
internal fun IdleNotice(allow: (() -> Unit)?, modifier: Modifier, bottomPx: () -> Float, compact: Boolean) {
    val context = LocalContext.current
    val remote by remember { SpotifyRemote.get(context) }.state.collectAsState()
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LyricsPageTurn.IDLE_AFTER_MS)
        waited = true
    }
    if (waited || allow != null) IdleNotice(remote.link, modifier, bottomPx, compact, allow)
}

@Composable
internal fun IdleNotice(link: RemoteLink, modifier: Modifier, bottomPx: () -> Float, compact: Boolean, allow: (() -> Unit)? = null) {
    val context = LocalContext.current
    LyricsNotice(
        if (allow == null) "Waiting for a song" else "Can't see your music yet",
        modifier,
        body = if (allow != null) "Turn on notification access so the app can read the song playing in your music app."
            else link.idleHint { clockTime(context, it) } ?: "Play something in your music app and its lyrics show up here.",
        bottomPx = bottomPx,
        compact = compact,
        action = allow?.let { NoticeAction("Allow notification access", Icons.Rounded.NotificationsActive, it) },
    )
}
