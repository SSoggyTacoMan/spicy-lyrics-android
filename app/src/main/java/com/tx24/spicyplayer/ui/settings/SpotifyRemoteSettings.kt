package com.tx24.spicyplayer.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tx24.spicyplayer.BuildConfig
import com.tx24.spicyplayer.R
import com.tx24.spicyplayer.remote.RemoteLink
import com.tx24.spicyplayer.remote.RemoteState
import com.tx24.spicyplayer.remote.SPOTIFY_REDIRECT
import com.tx24.spicyplayer.remote.SpotifyRemote
import com.tx24.spicyplayer.remote.clientIdIn
import com.tx24.spicyplayer.remote.clockTime
import com.tx24.spicyplayer.ui.components.DescriptionStyle
import com.tx24.spicyplayer.ui.components.LocalSettingsQuery
import com.tx24.spicyplayer.ui.components.LocalUiAnimations
import com.tx24.spicyplayer.ui.components.Searchable
import com.tx24.spicyplayer.ui.components.SettingRow
import com.tx24.spicyplayer.ui.components.SettingsSection
import com.tx24.spicyplayer.ui.components.SpicyButton
import com.tx24.spicyplayer.ui.components.SpicySelect
import com.tx24.spicyplayer.ui.components.SpicyTextField
import com.tx24.spicyplayer.ui.components.outlinedCard
import com.tx24.spicyplayer.ui.theme.SpicyColors
import com.tx24.spicyplayer.ui.theme.SpicyMotion
import com.tx24.spicyplayer.ui.theme.SpicySpacing
import com.tx24.spicyplayer.ui.theme.SpicyType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Settings → Advanced → Spotify on other devices: signing in to Spotify, so the lyrics can follow
 * what it plays elsewhere (remote/), and how that stands.
 */

private const val DASHBOARD_URL = "https://developer.spotify.com/dashboard"

/** The page's card on Advanced, with how the connection stands under its name. */
@Composable
internal fun SpotifyRemoteCard() {
    val context = LocalContext.current
    val state by remember { SpotifyRemote.get(context) }.state.collectAsState()
    SubPageCard { SubPageRow(SettingsPage.SpotifyRemote, Icons.Rounded.Devices, status(state.link, context)?.title ?: "Not set up") }
}

@Composable
internal fun SpotifyRemoteContent(settings: AppSettings) {
    val context = LocalContext.current
    val remote = remember { SpotifyRemote.get(context) }
    val state by remote.state.collectAsState()
    val connect = { openInBrowser(context, remote.connect()) }
    Searchable("Spotify on other devices", "Computer", "Mac", "Connect", "Status", "Web API") {
        status(state.link, context)?.let { StatusCard(it, state.link, remote, connect) }
    }
    Searchable("How this works", "Spotify Connect", "Privacy", "Computer", "TV", "Speaker") {
        HowItWorks(folded = state.link != RemoteLink.NotSetUp)
    }
    when (state.link) {
        RemoteLink.NotSetUp -> if (BuildConfig.SPOTIFY_CLIENT_ID.isBlank()) {
            SetupSteps(state, remote, connect)
        } else {
            ConnectRow("Connect Spotify", enabled = true, connect)
            OtherApp(state, remote, connect)
        }
        RemoteLink.Waiting, RemoteLink.Declined, is RemoteLink.Failed, RemoteLink.Expired -> OtherApp(state, remote, connect)
        else -> {
            SettingRow(
                label = "Show the device",
                description = "On touch puts it by the timeline, Always under the artist.",
                icon = Icons.Rounded.Devices,
            ) {
                SpicySelect(
                    value = settings.playingOn.name,
                    options = PlayingOnPosition.entries.map { it.name },
                    labels = PlayingOnPosition.entries.map { it.label },
                    onChange = { settings.playingOn = PlayingOnPosition.valueOf(it) },
                )
            }
            Account(state, remote, connect)
        }
    }
    // Spotify's own logo, unaltered: white on a dark page and 70 wide, its smallest allowed size.
    if (LocalSettingsQuery.current.isBlank()) {
        Box(Modifier.fillMaxWidth().padding(top = SpicySpacing.S5, bottom = SpicySpacing.S1), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.spotify_full_logo_white), contentDescription = "Spotify", modifier = Modifier.width(70.dp))
        }
    }
}

/** What the page is about, in four short answers; [folded] behind a row once that's known. */
@Composable
private fun HowItWorks(folded: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    val animate = LocalUiAnimations.current
    Column(Modifier.fillMaxWidth().padding(vertical = SpicySpacing.S2).outlinedCard(tinted = !folded)) {
        if (folded) {
            GroupRow(
                Icons.AutoMirrored.Rounded.HelpOutline, "How this works", "What it does, and what it can see",
                trailing = if (open) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            ) { open = !open }
        }
        AnimatedVisibility(
            visible = !folded || open,
            enter = if (animate) expandVertically(tween(SpicyMotion.MODAL_MS, easing = SpicyMotion.Modal)) + fadeIn(tween(SpicyMotion.FAST_MS)) else EnterTransition.None,
            exit = if (animate) shrinkVertically(tween(SpicyMotion.FAST_MS, easing = SpicyMotion.Standard)) + fadeOut(tween(SpicyMotion.FAST_MS)) else ExitTransition.None,
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(SpicySpacing.S3)) {
                val tint = SpicyColors.TextSecondary
                StatusText(Status(Icons.Rounded.Devices, tint, "What it does", "Lyrics follow Spotify Connect: music playing on your computer, TV or speaker."))
                StatusText(
                    Status(
                        Icons.Rounded.Smartphone, tint, "Why it's needed",
                        "Spicy normally reads the Spotify app on this phone, but that can stop updating when the music plays elsewhere.",
                    ),
                )
                StatusText(Status(Icons.Rounded.Sync, tint, "How it works", "While lyrics are on screen, Spicy asks Spotify every few seconds what your account is playing."))
                StatusText(
                    Status(
                        Icons.Rounded.Lock, tint, "What it can do",
                        "See the song, its position and the device, and play, pause, skip or seek. It never sees your password.",
                    ),
                )
            }
        }
    }
}

@Composable
private fun OtherApp(state: RemoteState, remote: SpotifyRemote, connect: () -> Unit) {
    MoreOptions("Use a different Spotify app") { SetupSteps(state, remote, connect) }
}

@Composable
private fun SetupSteps(state: RemoteState, remote: SpotifyRemote, connect: () -> Unit) {
    val context = LocalContext.current
    var typed by remember { mutableStateOf(state.ownClientId) }
    var copied by remember { mutableStateOf(false) }
    val clientId = clientIdIn(typed)
    SettingRow(
        label = "1. Open the Spotify dashboard",
        description = "Sign in and tap Create app. Any name works. You need Spotify Premium.",
        icon = Icons.AutoMirrored.Rounded.OpenInNew,
    ) { SpicyButton("Open", onClick = { openUrl(context, DASHBOARD_URL) }, external = true) }
    SettingRow(
        label = "2. Copy the redirect link",
        description = "Paste it into Redirect URIs on that page, then save: $SPOTIFY_REDIRECT",
        icon = Icons.Rounded.Link,
    ) {
        SpicyButton(if (copied) "Copied" else "Copy", onClick = {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard?.setPrimaryClip(ClipData.newPlainText("Redirect link", SPOTIFY_REDIRECT))
            copied = clipboard != null
        })
    }
    SettingRow(
        label = "3. Paste your Client ID",
        description = "It's on your app's page. Don't paste the client secret.",
        icon = Icons.Rounded.Key,
        stacked = true,
    ) {
        SpicyTextField(
            typed,
            {
                typed = it
                remote.useClientId(clientIdIn(it).orEmpty())
            },
            placeholder = "32 numbers and letters",
            modifier = Modifier.fillMaxWidth(),
            notice = if (typed.isBlank() || clientId != null) null else {
                {
                    // The keyboard is up while it's typed in, and would hide this.
                    val intoView = remember { BringIntoViewRequester() }
                    LaunchedEffect(Unit) { intoView.bringIntoView() }
                    StatusText(
                        Status(
                            Icons.Rounded.ErrorOutline, SpicyColors.StatusDanger, "That isn't a Client ID",
                            "It has 32 characters: numbers and the letters a to f. Copy it from your app's page.",
                        ),
                        Modifier.bringIntoViewRequester(intoView).padding(SpicySpacing.S3),
                    )
                }
            },
        )
    }
    ConnectRow("4. Connect Spotify", enabled = clientId != null, connect)
}

@Composable
private fun ConnectRow(label: String, enabled: Boolean, connect: () -> Unit) {
    SettingRow(
        label = label,
        description = "Opens your browser. Sign in there and tap Agree.",
        icon = Icons.AutoMirrored.Rounded.Login,
    ) { SpicyButton("Connect", onClick = connect, enabled = enabled) }
}

@Composable
private fun Account(state: RemoteState, remote: SpotifyRemote, connect: () -> Unit) {
    SettingsSection("Account") {
        state.signInEndsMs?.let { ends ->
            SettingRow(
                label = "Sign in again by ${longDate(ends)}",
                description = "Spotify ends every sign-in after 6 months.",
                icon = Icons.Rounded.EventBusy,
            ) { SpicyButton("Sign in", onClick = connect) }
        }
        SettingRow(
            label = "Disconnect",
            description = "Forgets the sign-in on this phone. Your Client ID stays.",
            icon = Icons.Rounded.PersonOff,
        ) { SpicyButton("Disconnect", onClick = remote::disconnect) }
    }
}

private class Status(val icon: ImageVector, val tint: Color, val title: String, val description: String)

/** What the card says about [link]; null before anything was set up. */
@Composable
private fun status(link: RemoteLink, context: Context): Status? = when (link) {
    RemoteLink.NotSetUp -> null
    RemoteLink.Waiting -> Status(
        Icons.Rounded.HourglassTop, SpicyColors.StatusInfo, "Waiting for Spotify",
        "Finish in your browser and you'll come back here. If it says INVALID_CLIENT, check your Client ID and redirect link.",
    )
    RemoteLink.Declined -> Status(
        Icons.Rounded.Block, SpicyColors.StatusWarning, "Not connected", "Spotify wasn't given permission. Nothing was saved.",
    )
    is RemoteLink.Failed -> Status(
        if (link.offline) Icons.Rounded.WifiOff else Icons.Rounded.Block, SpicyColors.StatusWarning, "Not connected",
        if (link.offline) "Spotify couldn't be reached to finish the sign-in. Check your internet." else "Spotify didn't finish the sign-in. Nothing was saved.",
    )
    is RemoteLink.Connected -> Status(
        Icons.Rounded.CheckCircle, SpicyColors.StatusSuccess,
        if (link.song == null || link.device.isBlank()) "Connected" else "${if (link.playing) "Following" else "Paused on"} ${link.device}",
        when {
            link.checking -> "Checking what's playing…"
            link.song == null -> "Nothing is playing. Start a song in Spotify on any device."
            else -> "Spotify Connect · ${link.song}" + if (link.artist.isBlank()) "" else " by ${link.artist}"
        },
    )
    RemoteLink.Expired -> Status(
        Icons.Rounded.EventBusy, SpicyColors.StatusWarning, "Sign in again",
        "Your Spotify sign-in ended. This happens every 6 months, or when you remove the app in Spotify.",
    )
    RemoteLink.Offline -> Status(
        Icons.Rounded.WifiOff, SpicyColors.StatusWarning, "Can't reach Spotify", "Check your internet. It keeps trying, and you stay signed in.",
    )
    is RemoteLink.Paused -> Status(
        Icons.Rounded.Schedule, SpicyColors.StatusWarning, "Paused until ${clockTime(context, link.untilMs)}",
        "Spotify's request limit was reached. It starts again by itself.",
    )
    RemoteLink.Refused -> Status(
        Icons.Rounded.PersonOff, SpicyColors.StatusDanger, "Spotify refused this account",
        "Add it under User Management in the dashboard. The app's owner also needs Premium.",
    )
    RemoteLink.BadClient -> Status(
        Icons.Rounded.Key, SpicyColors.StatusDanger, "Spotify doesn't know this Client ID",
        "Its app may be gone from the dashboard. Disconnect, then connect with another Client ID.",
    )
}

/** What can be done about [link], if anything. */
@Composable
private fun LinkButtons(link: RemoteLink, remote: SpotifyRemote, connect: () -> Unit) {
    val context = LocalContext.current
    val dashboard = @Composable { SpicyButton("Open dashboard", onClick = { openUrl(context, DASHBOARD_URL) }, external = true) }
    when (link) {
        RemoteLink.Waiting -> {
            SpicyButton("Open again", onClick = { openInBrowser(context, remote.waitingPage()) }, external = true)
            SpicyButton("Cancel", onClick = remote::cancelSignIn)
        }
        RemoteLink.Declined, is RemoteLink.Failed -> SpicyButton("Try again", onClick = connect)
        RemoteLink.Expired -> SpicyButton("Sign in", onClick = connect)
        RemoteLink.Refused -> {
            dashboard()
            SpicyButton("Try again", onClick = remote::retry)
        }
        RemoteLink.BadClient -> dashboard()
        else -> {}
    }
}

@Composable
private fun StatusCard(status: Status, link: RemoteLink, remote: SpotifyRemote, connect: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = SpicySpacing.S2).outlinedCard(tinted = true).padding(14.dp)) {
        StatusText(status)
        // Lined up under the text, past the icon.
        if (link !is RemoteLink.Connected && link !is RemoteLink.Paused && link != RemoteLink.Offline) {
            Spacer(Modifier.height(SpicySpacing.S3))
            Row(Modifier.padding(start = 32.dp), horizontalArrangement = Arrangement.spacedBy(SpicySpacing.S2)) { LinkButtons(link, remote, connect) }
        }
    }
}

@Composable
private fun StatusText(status: Status, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpicySpacing.S3)) {
        Icon(status.icon, null, tint = status.tint, modifier = Modifier.padding(top = 1.dp).size(20.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(status.title, style = SpicyType.Body.copy(fontWeight = FontWeight.Medium))
            Text(status.description, style = DescriptionStyle)
        }
    }
}

/** Opens [url] in the browser even where the Spotify app takes links to Spotify's sign-in page. */
private fun openInBrowser(context: Context, url: String) {
    val page = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
        selector = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)
    }
    runCatching { context.startActivity(page) }.onFailure { openUrl(context, url) }
}

/** "24 June 2027", in the phone's own order. */
private fun longDate(atMs: Long): String =
    SimpleDateFormat(DateFormat.getBestDateTimePattern(Locale.getDefault(), "d MMMM yyyy"), Locale.getDefault()).format(Date(atMs))
