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
import com.tx24.spicyplayer.playback.PlayerUiState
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
 * lyrics, and how they look on the wrist ([WatchLookSection]).
 */
@Composable
internal fun WatchContent(player: PlayerUiState) {
    val state by WearBridge.state.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        // On every return too: notification access may have been given on the way.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                WearBridge.refresh()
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
        searchDescription = "The Spicy Lyrics watch app shows what's playing here, word by word, with the transport on your wrist.",
        icon = Icons.Rounded.DevicesOther,
    )
    WatchLookSection(player, state, enabled = state.enabled)
    MoreOptions("Help") {
        Note("Both apps must be the same build: debug with debug, release with release.")
        Note("Lyrics are only looked up while the watch app is open.")
        Note("Music played on the watch itself is followed too, once the watch allows it: Settings → Now there says how.")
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
