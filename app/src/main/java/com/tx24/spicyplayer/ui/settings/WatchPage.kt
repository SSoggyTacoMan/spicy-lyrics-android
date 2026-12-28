package com.tx24.spicyplayer.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tx24.spicyplayer.playback.PlayerUiState
import com.tx24.spicyplayer.playback.SessionAccessService
import com.tx24.spicyplayer.ui.components.DescriptionStyle
import com.tx24.spicyplayer.ui.components.LocalSettingsQuery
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
 * Settings → Watch: how the watch is doing, whether the phone sends it the song and its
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
    // Connected, the preview's caption says so: the card is for when there's something to do.
    val connected = state.status == WatchStatus.Connected && WatchStatusText.versionNote(state) == null
    if (!connected || LocalSettingsQuery.current.isNotBlank()) Searchable(
        "Watch", "Wear OS", "Wearable", "Smartwatch", "Galaxy Watch", "Pixel Watch", "Connection", "Connected", "Pair", "Pairing",
        "Bluetooth", "Check again", "Notification access", "Status", "Install", "Set up", "Open on the watch",
        WatchStatusText.title(state), WatchStatusText.body(state),
    ) {
        StatusCard(state, maxOf(now, state.lastSyncAtWallMs ?: 0L))
    }
    WatchLookSection(player, state, enabled = state.enabled, statusShown = !connected)
    Card {
        ToggleRow(
            label = "Lyrics on the watch",
            checked = state.enabled,
            onCheckedChange = WearBridge::setEnabled,
            searchDescription = "Send lyrics to the watch",
        )
    }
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
                Box(Modifier.size(10.dp).background(dotColor(state), CircleShape))
                Text(WatchStatusText.title(state), style = SpicyType.Headline, modifier = Modifier.semantics { heading() })
            }
            Text(WatchStatusText.body(state), style = SpicyType.Caption, color = SpicyColors.TextSecondary)
            WatchStatusText.versionNote(state)?.let { Text(it, style = SpicyType.Caption, color = SpicyColors.StatusWarning) }
        }
        // Outside the live region: it changes every few seconds.
        WatchStatusText.activity(state, nowWallMs)?.let { Text(it, style = DescriptionStyle) }
        WatchStatusText.waitingOn(state)?.let { Steps(it) }
        FlowRow(
            Modifier.padding(top = SpicySpacing.S1),
            horizontalArrangement = Arrangement.spacedBy(SpicySpacing.S2),
            verticalArrangement = Arrangement.spacedBy(SpicySpacing.S2),
        ) { WatchStatusText.actions(state).forEach { ActionButton(it) } }
    }
}

/** The way to a watch with lyrics on it: what's there ticked off, and the step it's waiting on. */
@Composable
private fun Steps(waitingOn: WatchStep) {
    Column(Modifier.padding(vertical = SpicySpacing.S1), verticalArrangement = Arrangement.spacedBy(SpicySpacing.S2)) {
        WatchStep.entries.forEach { step ->
            val done = step < waitingOn
            val now = step == waitingOn
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics {
                    contentDescription = "Step ${step.ordinal + 1}, ${step.label}, " + if (done) "done" else if (now) "to do now" else "to do"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpicySpacing.S3),
            ) {
                val ring = if (now) SpicyColors.Accent else SpicyColors.TextTertiary
                Box(
                    Modifier.size(20.dp).then(
                        if (done) Modifier.background(SpicyColors.StatusSuccess, CircleShape) else Modifier.border(1.5.dp, ring, CircleShape),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (done) Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = Color.Black)
                    else Text("${step.ordinal + 1}", style = SpicyType.Footnote.copy(fontWeight = FontWeight.SemiBold), color = if (now) SpicyColors.TextPrimary else SpicyColors.TextTertiary)
                }
                Text(
                    step.label,
                    style = SpicyType.Caption.copy(fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (now) SpicyColors.TextPrimary else SpicyColors.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun ActionButton(action: WatchAction) {
    val context = LocalContext.current
    when (action) {
        WatchAction.TurnOn -> SpicyButton(action.label, onClick = { WearBridge.setEnabled(true) })
        WatchAction.NotificationAccess -> AccessButton()
        // Phones without that screen have the settings themselves.
        WatchAction.Bluetooth -> SpicyButton(action.label, onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) } }
        })
        WatchAction.InstallGuide -> SpicyButton(action.label, onClick = { openUrl(context, INSTALL_GUIDE_URL) }, external = true)
        WatchAction.OpenOnWatch -> OpenButton()
        WatchAction.SendAgain -> WaitingButton(action.label, "Sending…", WearBridge.state.collectAsState().value.checking, WearBridge::resend)
        WatchAction.CheckAgain -> WaitingButton(action.label, "Checking…", WearBridge.state.collectAsState().value.checking, WearBridge::refresh)
    }
}

/** Starts the watch app, and says what to do when the watch doesn't take it. */
@Composable
private fun OpenButton() {
    // Null: not asked, or the answer has been read.
    var said by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(said) {
        if (said != null) {
            // Longer than the watch's answer may take, so "Opening…" always ends.
            delay(if (said == OPENING) 20_000 else 5_000)
            said = null
        }
    }
    SpicyButton(
        said ?: WatchAction.OpenOnWatch.label,
        onClick = {
            said = OPENING
            WearBridge.openOnWatch { started -> said = if (started) "Look at your watch" else "Open it on the watch itself" }
        },
        enabled = said == null,
    )
}

private const val OPENING = "Opening…"
private const val INSTALL_GUIDE_URL = "https://github.com/SSoggyTacoMan/spicy-lyrics-wearos/blob/main/docs/install.md#the-watch-app"

@Composable
private fun dotColor(state: WatchState): Color = when (state.status) {
    WatchStatus.Connected -> SpicyColors.StatusSuccess
    WatchStatus.WatchAppFoundClosed -> SpicyColors.TextSecondary
    WatchStatus.NeedsNotificationAccess, WatchStatus.WatchConnectedNoApp -> SpicyColors.StatusWarning
    // Waiting on a step isn't a fault.
    WatchStatus.Error -> if (WatchStatusText.waitingOn(state) != null) SpicyColors.TextTertiary else SpicyColors.StatusDanger
    WatchStatus.Disabled, WatchStatus.NoWatchFound -> SpicyColors.TextTertiary
}

/** A button that says it's at it only when asked to, not for the page's own rounds, and long enough to be read. */
@Composable
private fun WaitingButton(label: String, waiting: String, busy: Boolean, onClick: () -> Unit) {
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked, busy) {
        if (asked) {
            delay(600)
            if (!busy) asked = false
        }
    }
    SpicyButton(
        if (asked) waiting else label,
        onClick = {
            asked = true
            onClick()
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
