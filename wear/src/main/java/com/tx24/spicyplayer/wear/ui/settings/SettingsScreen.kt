package com.tx24.spicyplayer.wear.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListItemScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.tx24.spicyplayer.wear.BuildConfig
import com.tx24.spicyplayer.wear.R
import com.tx24.spicyplayer.wear.anim.PowerMode
import com.tx24.spicyplayer.wear.data.Diagnostics
import com.tx24.spicyplayer.wear.data.WatchPlayback
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearLine
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.settings.AccentStyle
import com.tx24.spicyplayer.wear.settings.Alignment as LyricAlignment
import com.tx24.spicyplayer.wear.settings.BackgroundDim
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.settings.Defaults
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.FontChoice
import com.tx24.spicyplayer.wear.settings.LineSpacing
import com.tx24.spicyplayer.wear.settings.LineWidth
import com.tx24.spicyplayer.wear.settings.LinesShown
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TextSize
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.RowShape
import com.tx24.spicyplayer.wear.ui.theme.SpicyInk
import com.tx24.spicyplayer.wear.ui.theme.SpicyLabelValue
import com.tx24.spicyplayer.wear.ui.theme.SpicyPicker
import com.tx24.spicyplayer.wear.ui.theme.SpicyPlate
import com.tx24.spicyplayer.wear.ui.theme.SpicyRow
import com.tx24.spicyplayer.wear.ui.theme.SpicySection
import com.tx24.spicyplayer.wear.ui.theme.SpicyStepButton
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.SpicyToggleRow
import com.tx24.spicyplayer.wear.ui.theme.SpicyWideButton
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import com.tx24.spicyplayer.wear.ui.theme.WithInk
import com.tx24.spicyplayer.wear.ui.theme.drawBrandMark
import com.tx24.spicyplayer.wear.ui.theme.drawBrandRamp
import com.tx24.spicyplayer.wear.ui.theme.lyricsFontFamily
import com.tx24.spicyplayer.wear.ui.timingLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The watch's own settings, as a screen of this app (not a separate activity, so the phone isn't
 * told the watch has gone when it opens), dressed as the phone's Settings: the purple plate with
 * the logo's mark in its corner, lavender ink, tinted rows and the phone's toggles. Every row
 * writes to [WearSettings] as it's tapped; the values are Compose state, so the lyrics screen
 * behind redraws without being reopened.
 */
@Composable
internal fun SettingsScreen(
    settings: WearSettings,
    state: WatchRepository.State,
    repository: WatchRepository,
    onDone: () -> Unit,
) {
    val mark = rememberVectorPainter(ImageVector.vectorResource(R.drawable.app_glyph))
    WithInk(Ink.Purple) {
        AppScaffold {
            val listState = rememberScalingLazyListState()
            var query by remember { mutableStateOf("") }
            ScreenScaffold(scrollState = listState, timeText = { TimeText() }) { padding ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawBrandRamp()
                            drawBrandMark(mark, width = size.width * 0.62f, right = -size.width * 0.14f, top = size.height * 0.02f, degrees = 14f)
                        },
                ) {
                    ScalingLazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = padding,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        item { BrandHeading() }
                        item { SearchField(query) { query = it } }
                        var section = ""
                        var found = false
                        // Searching shows only the settings whose own name or section's matches.
                        fun row(label: String, content: @Composable ScalingLazyListItemScope.() -> Unit) {
                            val wanted = query.trim()
                            if (wanted.isEmpty() || label.contains(wanted, ignoreCase = true) || section.contains(wanted, ignoreCase = true)) {
                                found = true
                                item(content = content)
                            }
                        }
                        fun other(content: @Composable ScalingLazyListItemScope.() -> Unit) {
                            if (query.isBlank()) item(content = content)
                        }
                        section = "Now"
                        other { SpicySection("Now", Icons.Filled.PlayArrow) }
                        other { NowCard(state, repository) }
                        WearNotices.version(state.phoneProtocol)?.let { notice ->
                            other {
                                Text(
                                    text = "${notice.title}. ${notice.body}",
                                    style = SpicyText.Footnote.copy(color = SpicyInk.primary, textAlign = TextAlign.Center),
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                                )
                            }
                        }
                        other { CreditNote(state) }
                        other { SourceNote(state) }

                        section = "Look"
                        other { SpicySection("Look", Icons.Filled.Star) }
                        row("Accent") {
                            SpicyPicker("Accent", settings.accent.label, AccentStyle.entries.map { it.label to it }, changed = settings.accent != Defaults.accent) {
                                settings.accent = it
                            }
                        }
                        section = "Lyrics"
                        other { SpicySection("Lyrics", Icons.AutoMirrored.Filled.List) }
                        other { Preview(settings, state.lyrics) }
                        row("Text size") {
                            SpicyPicker("Text size", settings.textSize.label, TextSize.entries.map { it.label to it }, changed = settings.textSize != Defaults.textSize) {
                                settings.textSize = it
                            }
                        }
                        row("Follow system font size") {
                            SpicyToggleRow("Follow system font size", settings.followFontScale, changed = settings.followFontScale != Defaults.followFontScale) {
                                settings.followFontScale = it
                            }
                        }
                        row("Line width") {
                            SpicyPicker("Line width", settings.lineWidth.label, LineWidth.entries.map { it.label to it }, changed = settings.lineWidth != Defaults.lineWidth) {
                                settings.lineWidth = it
                            }
                        }
                        row("Line spacing") {
                            SpicyPicker("Line spacing", settings.lineSpacing.label, LineSpacing.entries.map { it.label to it }, changed = settings.lineSpacing != Defaults.lineSpacing) {
                                settings.lineSpacing = it
                            }
                        }
                        row("Lines on screen") {
                            SpicyPicker("Lines on screen", settings.linesShown.label, LinesShown.entries.map { it.label to it }, changed = settings.linesShown != Defaults.linesShown) {
                                settings.linesShown = it
                            }
                        }
                        row("Alignment") {
                            SpicyPicker("Alignment", settings.alignment.label, LyricAlignment.entries.map { it.label to it }, changed = settings.alignment != Defaults.alignment) {
                                settings.alignment = it
                            }
                        }
                        row("Font") {
                            SpicyPicker("Font", settings.font.label, FontChoice.entries.filter { it != FontChoice.Phone || settings.phoneFont.isNotEmpty() || settings.font == it }.map { it.label to it }, changed = settings.font != Defaults.font) {
                                settings.font = it
                            }
                        }

                        section = "Motion"
                        other { SpicySection("Motion", Icons.Filled.Refresh) }
                        if (settings.reducedMotion) other {
                            Text(
                                text = "Motion is off while the watch removes animations or saves battery.",
                                style = SpicyText.Footnote.copy(color = SpicyInk.tertiary, textAlign = TextAlign.Center),
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                            )
                        }
                        row("Style") {
                            SpicyPicker("Style", settings.motionStyle.label, MotionStyle.entries.map { it.label to it }, changed = settings.motionStyle != Defaults.motionStyle) {
                                settings.motionStyle = it
                            }
                        }
                        row("Amount") {
                            SpicyPicker("Amount", settings.effects.label, EffectLevel.entries.map { it.label to it }, changed = settings.effects != Defaults.effects) {
                                settings.effects = it
                            }
                        }
                        row("Glow") { SpicyToggleRow("Glow", settings.glow, changed = settings.glow != Defaults.glow) { settings.glow = it } }
                        row("Distance blur") { SpicyToggleRow("Distance blur", settings.distanceBlur, changed = settings.distanceBlur != Defaults.distanceBlur) { settings.distanceBlur = it } }
                        row("Fade sung lines") { SpicyToggleRow("Fade sung lines", settings.fadePrevious, changed = settings.fadePrevious != Defaults.fadePrevious) { settings.fadePrevious = it } }
                        row("Break dots") { SpicyToggleRow("Break dots", settings.interludeDots, changed = settings.interludeDots != Defaults.interludeDots) { settings.interludeDots = it } }

                        section = "Words"
                        other { SpicySection("Words", Icons.Filled.Edit) }
                        row("Romanization") {
                            SpicyPicker("Romanization", settings.romanizationMode.label, RomanizationMode.entries.map { it.label to it }, changed = settings.romanizationMode != Defaults.romanizationMode) {
                                settings.romanizationMode = it
                            }
                        }
                        row("Translation") {
                            SpicyPicker("Translation", settings.translationMode.label, TranslationMode.entries.map { it.label to it }, changed = settings.translationMode != Defaults.translationMode) {
                                settings.translationMode = it
                            }
                        }
                        row("Background vocals") { SpicyToggleRow("Background vocals", settings.backgroundVocals, changed = settings.backgroundVocals != Defaults.backgroundVocals) { settings.backgroundVocals = it } }

                        section = "Background"
                        other { SpicySection("Background", Icons.Filled.Favorite) }
                        row("Style") {
                            SpicyPicker("Style", settings.background.label, BackgroundStyle.entries.map { it.label to it }, changed = settings.background != Defaults.background) {
                                settings.background = it
                            }
                        }
                        row("Dim") {
                            SpicyPicker("Dim", settings.backgroundDim.label, BackgroundDim.entries.map { it.label to it }, changed = settings.backgroundDim != Defaults.backgroundDim) {
                                settings.backgroundDim = it
                            }
                        }
                        row("Moving background") { SpicyToggleRow("Moving background", settings.motion, changed = settings.motion != Defaults.motion) { settings.motion = it } }

                        section = "Performance"
                        other { SpicySection("Performance", Icons.Filled.Build) }
                        row("Power") {
                            SpicyPicker("Power", settings.powerMode.name, PowerMode.entries.map { it.name to it }, changed = settings.powerMode != Defaults.powerMode) {
                                settings.powerMode = it
                            }
                        }

                        section = "Timing"
                        other { SpicySection("Timing", Icons.Filled.DateRange) }
                        row("Lyrics delay") { DelayStepper(settings) }
                        row("Tap a line to seek") { SpicyToggleRow("Tap a line to seek", settings.tapToSeek, changed = settings.tapToSeek != Defaults.tapToSeek) { settings.tapToSeek = it } }
                        row("Keep the screen on") { SpicyToggleRow("Keep the screen on", settings.keepScreenOn, changed = settings.keepScreenOn != Defaults.keepScreenOn) { settings.keepScreenOn = it } }
                        row("Haptics") { SpicyToggleRow("Haptics", settings.haptics, changed = settings.haptics != Defaults.haptics) { settings.haptics = it } }
                        if (settings.haptics) row("Try the haptics") { HapticPreviewButton() }

                        section = "Gestures"
                        other { SpicySection("Gestures", Icons.Filled.ThumbUp) }
                        other {
                            SpicyPlate {
                                GESTURES.forEachIndexed { i, (gesture, does) ->
                                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SpicyInk.hairline))
                                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
                                        Text(gesture, style = SpicyText.Footnote.copy(color = SpicyInk.primary, fontWeight = FontWeight.Medium))
                                        Text(does, style = SpicyText.Footnote.copy(color = SpicyInk.secondary))
                                    }
                                }
                            }
                        }

                        section = "Phone"
                        other { SpicySection("Phone", Icons.Filled.Phone) }
                        other { ConnectionCard(state) }
                        // Only once a phone has sent a look: an older one has none.
                        if (settings.phoneHasLook) {
                            row("Follow the phone's look") {
                                SpicyToggleRow("Follow the phone's look", settings.sync.follows, changed = !settings.sync.follows) {
                                    if (it) settings.followPhone() else settings.stopFollowingPhone()
                                }
                            }
                            val own = settings.sync.own.size
                            if (settings.sync.follows && own > 0) other {
                                SpicyWideButton(if (own == 1) "Drop the change made here" else "Drop $own changes made here") { settings.followPhone() }
                            }
                        }
                        other { SpicyWideButton("Ask the phone again") { repository.askAgain() } }
                        other { SpicyWideButton("Open on the phone") { repository.command(WearCommandType.OPEN_ON_PHONE) } }
                        other { PingButton(repository) }
                        if (BuildConfig.DEMO) other { CopyDiagnosticsButton(repository) }
                        if (!found) item {
                            Text("No setting by that name", style = SpicyText.Footnote.copy(color = SpicyInk.secondary))
                        }
                        item { Spacer(Modifier.height(6.dp)) }
                        if (query.isBlank()) item { ResetButton(settings) }
                        item { SpicyWideButton("Done", primary = true, onClick = onDone) }
                    }
                }
            }
        }
    }
}

/** The small brand line over the page's title, as at the top of the phone's Settings. */
@Composable
private fun BrandHeading() {
    val ink = SpicyInk
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                ImageVector.vectorResource(R.drawable.app_glyph),
                contentDescription = null,
                tint = ink.secondary,
                modifier = Modifier.width(13.dp).aspectRatio(58.17f / 54.92f),
            )
            Text("Spicy Lyrics", style = SpicyText.Footnote.copy(color = ink.secondary, fontWeight = FontWeight.SemiBold))
        }
        Text("Settings", style = SpicyText.Title.copy(color = ink.primary, fontSize = 21.sp, letterSpacing = (-0.01).em))
    }
}

/** The lyric delay as a −/+ stepper: down as well as up, in 50 ms taps. */
@Composable
private fun DelayStepper(settings: WearSettings) {
    val ink = SpicyInk
    SpicyRow(onClick = null) {
        SpicyLabelValue("Lyrics delay", if (settings.delayMs == 0) "None" else "${if (settings.delayMs > 0) "+" else ""}${settings.delayMs} ms")
        SpicyStepButton(Glyphs.Minus, "Earlier") { settings.delayMs = (settings.delayMs - 50).coerceAtLeast(-1_000) }
        Spacer(Modifier.width(6.dp))
        SpicyStepButton(Glyphs.Plus, "Later") { settings.delayMs = (settings.delayMs + 50).coerceAtMost(1_000) }
    }
}

/** Filters the settings by name; tapping it brings up the watch's keyboard or voice input. */
@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val ink = SpicyInk
    SpicyRow(onClick = null) {
        Icon(Icons.Filled.Search, contentDescription = null, tint = ink.secondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = SpicyText.Body.copy(color = ink.primary, fontSize = 13.5.sp),
            cursorBrush = SolidColor(ink.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Search settings" },
            decorationBox = { field ->
                if (query.isEmpty()) Text("Search settings", style = SpicyText.Body.copy(color = ink.tertiary, fontSize = 13.5.sp))
                field()
            },
        )
    }
}

/** Every gesture the app takes, so none has to be found by accident. */
private val GESTURES = listOf(
    "Tap a line" to "Play from that line",
    "Tap elsewhere" to "Show the controls",
    "Long press" to "Settings",
    "Crown or drag" to "Read ahead or back",
    "Swipe left" to "Song page; the crown is the volume there",
    "Swipe right" to "Close the app",
    "Drag the ring" to "Move through the song",
    "Tap the times" to "Time left or song length",
)

/** Plays the watch's haptics one after another. */
@Composable
private fun HapticPreviewButton() {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    SpicyWideButton("Try the haptics") { scope.launch { WatchHaptics.preview(haptic) } }
}

/** Reset takes a second tap, since it can't be undone. */
@Composable
private fun ResetButton(settings: WearSettings) {
    var sure by remember { mutableStateOf(false) }
    LaunchedEffect(sure) {
        if (sure) {
            delay(3_000)
            sure = false
        }
    }
    SpicyWideButton(if (sure) "Tap again to reset" else "Reset settings") {
        if (sure) settings.reset()
        sure = !sure
    }
}

/** Asks the phone to answer, and says how long it took. */
@Composable
private fun PingButton(repository: WatchRepository) {
    val note by repository.pingNote.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SpicyWideButton("Ping phone") { repository.pingByHand() }
        note?.let {
            Text(it, style = SpicyText.Footnote.copy(color = SpicyInk.secondary), modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

/** For bug reports: the state as text, on the clipboard and in the log (`adb logcat -s SpicyWear`). */
@Composable
private fun CopyDiagnosticsButton(repository: WatchRepository) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000)
            copied = false
        }
    }
    SpicyWideButton(if (copied) "Copied and logged" else "Copy diagnostics") {
        val report = Diagnostics.report(repository, WearSettings.of(context))
        Log.i("SpicyWear", report)
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Spicy Lyrics watch", report))
        copied = true
    }
}

/** What the watch is following, as one plate of facts with hairlines between them. */
@Composable
private fun NowCard(state: WatchRepository.State, repository: WatchRepository) {
    // The settings page doesn't follow the clock, so the ages here are read once a second.
    val tick by produceState(0) {
        while (true) {
            delay(1_000)
            value++
        }
    }
    val rows = remember(tick, state) { nowRows(state, repository) }
    SpicyPlate {
        rows.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(SpicyInk.hairline))
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = SpicyText.Footnote.copy(color = SpicyInk.secondary), modifier = Modifier.weight(1f))
                Text(
                    value,
                    style = SpicyText.Footnote.copy(color = SpicyInk.primary, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun nowRows(state: WatchRepository.State, repository: WatchRepository): List<Pair<String, String>> {
    val age = repository.clockAgeMs(SystemClock.elapsedRealtime())
    return listOf(
        "Following" to when {
            repository.demo -> "Demo song"
            state.source == WatchSource.WATCH -> "This watch"
            else -> "Phone"
        },
        "Phone" to when {
            repository.demo -> "Demo song"
            state.phoneOff -> "Turned off there"
            state.connected -> "Connected"
            state.phoneKnown -> "Not answering"
            else -> "Not found"
        },
        "Player" to state.track?.playerName.orEmpty().ifEmpty { "None" },
        "Lyrics" to (state.lyrics?.credit?.provider ?: "None"),
        "Timing" to (state.lyrics?.takeIf { it.status == WearStatus.READY }?.let { timingLabel(it.type) } ?: "None"),
        // How the watch knows the song's position: measured by ping, or wall clocks.
        "Clock" to when {
            repository.demo -> "Demo"
            state.source == WatchSource.WATCH -> "This watch's player"
            repository.sync.measured -> "${repository.sync.bestRttMs} ms round trip"
            else -> "Wall clock"
        },
        "Last heard" to (age?.let { "${it / 1_000} s ago" } ?: "Not yet"),
        "Protocol" to "Watch ${WearProtocol.VERSION}, phone ${state.phoneProtocol ?: "?"}",
        "Quality" to Diagnostics.quality(),
    )
}

/** Who the lyrics are from, and who wrote the song. */
@Composable
private fun CreditNote(state: WatchRepository.State) {
    val credit = state.lyrics?.credit ?: return
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = credit.text(),
            style = SpicyText.Footnote.copy(color = SpicyInk.secondary, textAlign = TextAlign.Center),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 1.dp),
        )
        if (credit.songwriters.isNotEmpty()) {
            Text(
                text = "Written by ${credit.songwriters.joinToString(", ")}",
                style = SpicyText.Footnote.copy(color = SpicyInk.tertiary, textAlign = TextAlign.Center),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 1.dp),
            )
        }
    }
}

/** The one thing about this app that surprises people: where the song comes from. */
@Composable
private fun SourceNote(state: WatchRepository.State) {
    val context = LocalContext.current
    Text(
        text = if (state.watchAccess) {
            "Music playing on this watch is followed while it plays, with its lyrics " +
                "looked up by the phone. Otherwise the phone's player is followed."
        } else {
            "Lyrics come from whatever plays on the phone. To follow music played on " +
                "this watch too, allow access once (it lasts through updates):\n" +
                WatchPlayback.grantCommand(context)
        },
        style = SpicyText.Footnote.copy(color = SpicyInk.tertiary, textAlign = TextAlign.Center),
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
    )
}

/** A small sample of the lyric screen, drawn with the settings as they are now. */
@Composable
private fun Preview(settings: WearSettings, lyrics: WearLyrics?) {
    val base = 12.sp * settings.textSize.scale
    val gap = (base.value * settings.lineSpacing.scale * 0.55f).dp
    // The song being played, where there is one: a preview of your own lyrics says more than
    // a made-up line. The demo's words stand in before anything has arrived.
    val source = remember(lyrics) {
        lyrics?.lines.orEmpty().filter { !it.background && it.words.isNotEmpty() }
    }
    // What the lyrics page would draw for each line under the current word modes.
    fun shown(line: WearLine): String = when {
        settings.translationMode == TranslationMode.Replace && !line.translation.isNullOrBlank() -> line.translation!!
        else -> line.words.joinToString(" ") { word ->
            if (settings.romanizationMode == RomanizationMode.Replace) {
                word.romanized?.takeIf { it.isNotBlank() } ?: word.text
            } else word.text
        }
    }
    val lines = source.map(::shown)
    val middle = lines.size / 2
    val active = lines.getOrNull(middle) ?: "Midnight city, don't you let me go"
    val before = lines.getOrNull(middle - 1) ?: "Waiting in a car"
    val after = lines.getOrNull(middle + 1) ?: "Every light a promise"
    val font = lyricsFontFamily(settings)
    Box(
        Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RowShape)
            .background(Color.Black.copy(alpha = 0.4f))
            .border(1.dp, SpicyInk.hairlineStrong, RowShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = when (settings.alignment) {
                LyricAlignment.Start -> Alignment.Start
                LyricAlignment.Center -> Alignment.CenterHorizontally
                LyricAlignment.End -> Alignment.End
            },
            verticalArrangement = Arrangement.spacedBy(gap),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (settings.linesShown != LinesShown.One) {
                Text(
                    text = before,
                    color = Color.White.copy(alpha = 0.42f),
                    fontFamily = font,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = base * 0.78f,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = previewAlign(settings.alignment),
                )
            }
            Text(
                text = active,
                color = Color.White,
                fontFamily = font,
                fontWeight = FontWeight.Bold,
                fontSize = base,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = base * 1.12f,
                textAlign = previewAlign(settings.alignment),
            )
            if (settings.linesShown != LinesShown.One) {
                Text(
                    text = after,
                    color = Color.White.copy(alpha = 0.34f),
                    fontFamily = font,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = base * 0.78f,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = previewAlign(settings.alignment),
                )
            }
        }
    }
}

private fun previewAlign(alignment: LyricAlignment): TextAlign = when (alignment) {
    LyricAlignment.Start -> TextAlign.Start
    LyricAlignment.Center -> TextAlign.Center
    LyricAlignment.End -> TextAlign.End
}

@Composable
private fun ConnectionCard(state: WatchRepository.State) {
    val (title, body) = when {
        state.phoneOff -> WearNotices.switchedOff.let { it.title to it.body }
        state.connected -> "Phone connected" to "Sending the song as it plays."
        state.phoneKnown -> "Phone found" to "It isn't answering right now. Open Spicy Lyrics on the phone."
        else -> "No phone yet" to "Install the phone app from the same build as this watch app, open it, and let it see what's playing."
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = SpicyText.Body.copy(color = SpicyInk.primary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium))
        Spacer(Modifier.height(2.dp))
        Text(body, style = SpicyText.Footnote.copy(color = SpicyInk.secondary, textAlign = TextAlign.Center))
    }
}
