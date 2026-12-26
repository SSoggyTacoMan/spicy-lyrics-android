package com.tx24.spicyplayer.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tx24.spicyplayer.playback.SessionAccessService
import com.tx24.spicyplayer.ui.components.DescriptionStyle
import com.tx24.spicyplayer.ui.components.Searchable
import com.tx24.spicyplayer.ui.components.SpicyButton
import com.tx24.spicyplayer.ui.components.ToggleRow
import com.tx24.spicyplayer.ui.components.outlinedCard
import com.tx24.spicyplayer.ui.theme.SpicyColors
import com.tx24.spicyplayer.ui.theme.SpicySpacing
import com.tx24.spicyplayer.ui.theme.SpicyType
import com.tx24.spicyplayer.wear.WatchState
import com.tx24.spicyplayer.wear.WatchStatus
import com.tx24.spicyplayer.wear.WearBridge
import kotlinx.coroutines.delay

/** With the page open, Play services is asked this often which watches there are: it doesn't say when one connects. */
private const val RECHECK_MS = 15_000L

/**
 * Settings → Device → Watch: how the watch is doing, whether the phone sends it the song and its
 * lyrics, and how they arrive on the wrist.
 *
 * The watch looks after its own screen: its text size, alignment and background are set there
 * (the lyrics' button in the transport opens them). What the phone decides is what it sends.
 */
@Composable
internal fun WatchContent() {
    val state by WearBridge.state.collectAsState()
    var romanization by remember { mutableStateOf(WearBridge.romanization) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // On every return too: notification access may have been given on the way.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                WearBridge.refresh()
                romanization = WearBridge.romanization
                now = System.currentTimeMillis()
                delay(RECHECK_MS)
            }
        }
    }
    Searchable(
        "Watch", "Wear OS", "Wearable", "Smartwatch", "Galaxy Watch", "Pixel Watch", "Connection", "Connected", "Pair", "Pairing",
        "Bluetooth", "Check again", "Notification access", "Status",
        WatchStatusText.title(state), WatchStatusText.body(state),
    ) {
        StatusCard(state, maxOf(now, state.lastSyncAtWallMs ?: 0L))
    }
    ToggleRow(
        label = "Send lyrics to the watch",
        checked = state.enabled,
        onCheckedChange = WearBridge::setEnabled,
        description = "The Spicy Lyrics watch app shows what's playing here, word by word, with the transport on your wrist.",
        icon = Icons.Rounded.DevicesOther,
    )
    ToggleRow(
        label = "Romanize for the watch",
        checked = romanization,
        onCheckedChange = {
            romanization = it
            WearBridge.setRomanization(it)
        },
        description = "Send Japanese, Chinese and Korean lines with their pronunciation. The watch's own setting takes over when it opens.",
        searchDescription = "Read the lyrics' pronunciation under Japanese, Chinese or Korean lines. The watch can also ask for this itself.",
        icon = Icons.Rounded.Translate,
        enabled = state.enabled,
    )
    MoreOptions("What the watch is sent, how it stays in time, and which builds pair") {
        Note(
            "The phone finds the lyrics and sends them with the song's position; the watch keeps time from " +
                "its own clock, so it stays in step even with the phone in a pocket. A song's lyrics are only " +
                "looked up while the watch app is open, and nothing is sent while it's closed.",
        )
        Note(
            "Both halves must be the same build: debug talks to debug, release to release, and the two " +
                "must share the app's signature. The phone app on GitHub Releases is signed with the release key, " +
                "so a watch app built locally (which uses the debug key) pairs with a local debug or release " +
                "build from this repository, not with the GitHub APK.",
        )
        Note(
            "The wire format is versioned too: an older watch app won't read a newer phone's lyrics " +
                "(it keeps showing the last ones it could read), so update both halves together.",
        )
        Note(
            "The watch follows this phone's player, Spotify Connect included. Music played on the watch itself is " +
                "followed once the watch may read its own players (Settings → Now there says how), and this phone " +
                "looks its lyrics up.",
        )
    }
}

@Composable
private fun Note(text: String) = Searchable(text) {
    Text(text, style = SpicyType.Caption, color = SpicyColors.TextSecondary, modifier = Modifier.padding(bottom = SpicySpacing.S2))
}

/** How the watch is doing and the one thing to do about it, kept current. */
@Composable
private fun StatusCard(state: WatchState, nowWallMs: Long) {
    Column(
        Modifier.padding(vertical = SpicySpacing.S2).fillMaxWidth().outlinedCard(tinted = true).padding(SpicySpacing.S4),
        verticalArrangement = Arrangement.spacedBy(SpicySpacing.S2),
    ) {
        // Read out as one, and again when the watch comes or goes.
        Column(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(SpicySpacing.S1),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpicySpacing.S2)) {
                Box(Modifier.size(10.dp).background(dotColor(state.status), CircleShape))
                Text(WatchStatusText.title(state), style = SpicyType.Headline, modifier = Modifier.semantics { heading() })
            }
            Text(WatchStatusText.body(state), style = SpicyType.Caption, color = SpicyColors.TextSecondary)
            WatchStatusText.versionNote(state)?.let { Text(it, style = SpicyType.Caption, color = SpicyColors.StatusWarning) }
        }
        // Outside the live region: it changes every few seconds.
        WatchStatusText.activity(state, nowWallMs)?.let { Text(it, style = DescriptionStyle) }
        when (state.status) {
            WatchStatus.Disabled -> Unit
            WatchStatus.NeedsNotificationAccess -> AccessButton()
            else -> CheckButton(state.checking)
        }
    }
}

@Composable
private fun dotColor(status: WatchStatus): Color = when (status) {
    WatchStatus.Connected -> SpicyColors.StatusSuccess
    WatchStatus.WatchAppFoundClosed -> SpicyColors.TextSecondary
    WatchStatus.NeedsNotificationAccess, WatchStatus.WatchConnectedNoApp -> SpicyColors.StatusWarning
    WatchStatus.Error -> SpicyColors.StatusDanger
    WatchStatus.Disabled, WatchStatus.NoWatchFound -> SpicyColors.TextTertiary
}

@Composable
private fun CheckButton(checking: Boolean) {
    // Says it's checking only when asked to, not for the page's own rounds, and long enough to be read.
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked, checking) {
        if (asked) {
            delay(600)
            if (!checking) asked = false
        }
    }
    SpicyButton(
        if (asked) "Checking…" else "Check again",
        onClick = {
            asked = true
            WearBridge.refresh()
        },
        enabled = !asked,
    )
}

@Composable
private fun AccessButton() {
    val context = LocalContext.current
    var missing by remember { mutableStateOf(false) }
    SpicyButton("Open notification access", onClick = {
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (none: ActivityNotFoundException) {
            missing = true
        }
    })
    if (missing) {
        Text(
            "This device has no notification access screen. Allow it from a computer: adb shell cmd notification " +
                "allow_listener ${context.packageName}/${SessionAccessService::class.java.name}",
            style = SpicyType.Caption,
            color = SpicyColors.TextSecondary,
        )
    }
}
