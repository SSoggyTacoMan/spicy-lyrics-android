package com.tx24.spicyplayer.wear.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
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
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.tx24.spicyplayer.wear.anim.RotaryDetent
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.SongSearch
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearQueueItem
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.CommandNote
import com.tx24.spicyplayer.wear.ui.ScreenBackdrop
import com.tx24.spicyplayer.wear.ui.Thumb
import com.tx24.spicyplayer.wear.ui.glyph
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsStage
import com.tx24.spicyplayer.wear.ui.lyrics.currentPosition
import com.tx24.spicyplayer.wear.ui.lyrics.nextSong
import com.tx24.spicyplayer.wear.ui.lyrics.previewOf
import com.tx24.spicyplayer.wear.ui.rememberThumb
import com.tx24.spicyplayer.wear.ui.theme.GlassButton
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.SpicyLabelValue
import com.tx24.spicyplayer.wear.ui.theme.SpicyMenuRow
import com.tx24.spicyplayer.wear.ui.theme.SpicyPageTitle
import com.tx24.spicyplayer.wear.ui.theme.SpicyRow
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.SpicyWideButton
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import com.tx24.spicyplayer.wear.ui.theme.WithInk
import com.tx24.spicyplayer.wear.ui.turnVolume
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/* The player's lists: what can be done from the watch, the queue, the songs heard here, and where the music plays. */

/** The page over the player: search, the queue, the device, the songs this watch showed, and what's needed less. */
@Composable
internal fun BrowsePage(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    onOpen: (PlayerPage) -> Unit,
) {
    val recents by repository.recents.songs.collectAsStateWithLifecycle()
    val phone = state.phonePlayer(repository)
    val canSearch = phone && state.player?.canSearch == true
    val synced = state.lyricsMatch && state.lyrics?.status == WearStatus.READY && state.lyrics.type != WearSyncType.STATIC
    // Each song's queue comes a moment after it: the rows don't move for that, only for a player that has none.
    var sharesQueue by remember { mutableStateOf(state.queue?.upNext?.isNotEmpty() != false) }
    LaunchedEffect(state.queue) { state.queue?.let { sharesQueue = it.upNext.isNotEmpty() } }
    val haptic = LocalHapticFeedback.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f))) {
        SongList("Browse", indicator = false) {
            if (canSearch) item {
                SpicyMenuRow(Glyphs.Search, "Search", state.track?.playerName?.takeIf { it.isNotBlank() }?.let { "In $it" } ?: "Say or type a song") { onOpen(PlayerPage.SEARCH) }
            } else if (phone && sharesQueue) item {
                SpicyMenuRow(Glyphs.Search, "Search", "In the queue") { onOpen(PlayerPage.SEARCH) }
            }
            if (phone) {
                item { SpicyMenuRow(Glyphs.Queue, "Queue", nextSong(state)?.let { "Next: ${it.title}" } ?: "What plays next") { onOpen(PlayerPage.QUEUE) } }
                item { SpicyMenuRow(state.player?.device?.kind?.glyph ?: Glyphs.Speaker, "Playing on", state.player?.device?.name ?: "Your phone") { onOpen(PlayerPage.DEVICE) } }
            }
            if (recents.isNotEmpty()) item {
                SpicyMenuRow(Glyphs.History, "Recent songs", recents.first().title) { onOpen(PlayerPage.RECENT) }
            }
            if (synced) item {
                SpicyMenuRow(Glyphs.Timing, "Lyrics delay", delayLabel(settings.delayMs)) { onOpen(PlayerPage.DELAY) }
            }
            if (state.source == WatchSource.PHONE) item {
                SpicyMenuRow(Glyphs.Phone, "Open on phone", if (state.connected) "Shows the lyrics there" else "Not connected") {
                    if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Confirm)
                    repository.command(WearCommandType.OPEN_ON_PHONE)
                }
            }
            item { SpicyMenuRow(Glyphs.Settings, "Settings", "Text, motion, background") { onOpen(PlayerPage.SETTINGS) } }
        }
    }
}

/** What the player plays next. A tap plays a song from there. */
@Composable
internal fun QueuePage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings) = ListScreen(state, repository, settings) {
    val queue = state.queue
    val next = queue?.upNext.orEmpty()
    SongList("Queue", initial = 0) {
        val track = state.track
        if (track != null) item {
            val cover = remember(state.cover) { state.cover?.asImageBitmap() }
            SongRow(track.title, track.artist, cover, playing = state.clock?.playing == true, onClick = null)
        }
        if (next.isEmpty()) {
            val only = nextSong(state)
            if (only != null) {
                item { ListLabel("Up next") }
                item { SongRow(only.title, only.artist, null as ByteArray?, onClick = null) }
            } else item { ListNote(if (track == null) "Nothing is playing." else "This player doesn't share its queue.") }
        } else {
            item { ListLabel("Up next") }
            items(next) { song -> SongRow(song.title, song.artist, song.thumb) { repository.playFromQueue(song.id) } }
        }
    }
}

/** The last songs this watch showed. A tap has the player find one again. */
@Composable
internal fun RecentPage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings) = ListScreen(state, repository, settings) {
    val recents by repository.recents.songs.collectAsStateWithLifecycle()
    val canSearch = state.phonePlayer(repository) && state.player?.canSearch == true
    SongList("Recent songs") {
        if (recents.isEmpty()) item { ListNote("Songs you follow here are listed for next time.") }
        else if (!canSearch) item { ListNote("The player on your phone only starts songs from its queue.") }
        items(recents) { song ->
            val queued = SongSearch.inQueue(song, state.queue?.upNext.orEmpty())
            SongRow(
                song.title, song.artist, song.thumb,
                onClick = when {
                    queued != null -> ({ repository.playFromQueue(queued.id) })
                    canSearch -> ({ repository.playSearch(song.title, song.artist) })
                    else -> null
                },
            )
        }
    }
}

/**
 * Finds a song by voice or keyboard among the ones the watch knows, or has the player look for it if it can.
 * The field is the page's own: the system's text screen can come up black while the watch is busy with a new song.
 */
@Composable
internal fun SearchPage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings, onPlay: () -> Unit) =
    ListScreen(state, repository, settings) {
        val recents by repository.recents.songs.collectAsStateWithLifecycle()
        var text by rememberSaveable { mutableStateOf("") }
        val query = text.trim()
        val canSearch = state.player?.canSearch == true
        val found = remember(query, state.queue, recents, canSearch) { SongSearch.playable(query, state.queue?.upNext.orEmpty(), recents, canSearch) }
        fun playByName() {
            repository.playSearch(query)
            onPlay()
        }
        SongList("Search") {
            item {
                SearchField(text, { text = it }) {
                    // Nothing here by that name, and a player that can look for it: that's what was asked for.
                    if (query.isNotEmpty() && found.isEmpty() && canSearch) playByName()
                }
            }
            if (query.isEmpty()) return@SongList item { ListNote(if (canSearch) "Say or type a song or artist." else "Finds songs in the queue.") }
            if (canSearch) item {
                WithInk(Ink.Neutral) {
                    SpicyMenuRow(Glyphs.Search, "Play the best match", state.track?.playerName?.takeIf { it.isNotBlank() }?.let { "In $it" } ?: "On your phone", ::playByName)
                }
            }
            if (found.isNotEmpty()) item { ListLabel(if (canSearch) "Heard here or in the queue" else "In the queue") }
            else if (!canSearch) item { ListNote("Not in the queue, and the player on your phone only starts songs from there.") }
            items(found) { song ->
                SongRow(song.title, song.artist, song.thumb) {
                    val queued = SongSearch.inQueue(song, state.queue?.upNext.orEmpty())
                    if (queued != null) repository.playFromQueue(queued.id) else repository.playSearch(song.title, song.artist)
                    onPlay()
                }
            }
        }
    }

/** A row to type in. Empty, it brings the keyboard up as the page opens; a tap brings it back. */
@Composable
private fun SearchField(text: String, onText: (String) -> Unit, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val manager = LocalFocusManager.current
    val window = LocalWindowInfo.current
    val scope = rememberCoroutineScope()
    fun type() {
        focus.requestFocus()
        // The field takes the keyboard's connection in the next frame; asked for sooner, it isn't shown.
        scope.launch {
            withFrameNanos { }
            keyboard?.show()
        }
    }
    LaunchedEffect(window) {
        if (text.isNotEmpty()) return@LaunchedEffect
        snapshotFlow { window.isWindowFocused }.first { it }
        type()
    }
    val style = SpicyText.Body.copy(color = Ink.Neutral.primary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    SpicyRow(onClick = ::type) {
        Icon(Glyphs.Search, contentDescription = null, tint = Ink.Neutral.secondary, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            text, onText,
            modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Song or artist" },
            textStyle = style,
            singleLine = true,
            cursorBrush = SolidColor(Ink.Neutral.primary),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                keyboard?.hide()
                manager.clearFocus()
                onDone()
            }),
            decorationBox = { field ->
                Box {
                    if (text.isEmpty()) Text("Song or artist", style = style.copy(color = Ink.Neutral.secondary))
                    field()
                }
            },
        )
    }
}

/** Where the music plays: the device, its volume (the crown turns it), and the phone's own picker. */
@Composable
internal fun DevicePage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings) = ListScreen(state, repository, settings) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val haptic = LocalHapticFeedback.current
    val detent = remember { RotaryDetent() }
    val device = state.player?.device
    val share = state.player?.volumeShare
    Box(Modifier.fillMaxSize().onPreRotaryScrollEvent { event ->
        val steps = detent.add(event.verticalScrollPixels)
        if (steps != 0) turnVolume(steps, repository, settings.haptics, haptic)
        true
    }) {
        SongList("Playing on") {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(device?.kind?.glyph ?: Glyphs.Phone, contentDescription = null, tint = LocalAccent.current, modifier = Modifier.size(d * 0.13f))
                    Text(
                        device?.name ?: "Your phone",
                        style = SpicyText.Headline.copy(color = Ink.Neutral.primary, fontSize = (16f * metrics.scale).sp, textAlign = TextAlign.Center),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = d * 0.06f),
                    )
                }
            }
            item {
                if (share == null) ListNote("This device sets its own volume.")
                else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    RoundStep(Glyphs.Minus, "Volume down") { repository.command(WearCommandType.VOLUME_DOWN) }
                    LevelBar(share, Modifier.weight(1f).padding(horizontal = 6.dp).height(8.dp))
                    RoundStep(Glyphs.Plus, "Volume up") { repository.command(WearCommandType.VOLUME_UP) }
                }
            }
            item {
                SpicyWideButton("Choose on phone") {
                    if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Confirm)
                    repository.command(WearCommandType.CHOOSE_DEVICE)
                }
            }
        }
    }
}

/** Moves the lyrics against the song, with the line being sung under it to judge by. */
@Composable
internal fun DelayPage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings, stage: LyricsStage) = ListScreen(state, repository, settings) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val haptic = LocalHapticFeedback.current
    val detent = remember { RotaryDetent() }
    fun nudge(steps: Int) {
        val to = (settings.delayMs + steps * DELAY_STEP_MS).coerceIn(-DELAY_MOST_MS, DELAY_MOST_MS)
        if (to == settings.delayMs) return
        settings.delayMs = to
        if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Detent)
    }
    var line by remember { mutableStateOf("") }
    val preview by rememberUpdatedState(previewOf(stage.timeline(state.lyrics, settings.backgroundVocals), settings))
    LaunchedEffect(Unit) {
        while (true) {
            line = preview(currentPosition(repository, settings))?.second.orEmpty()
            delay(60)
        }
    }
    Box(Modifier.fillMaxSize().onPreRotaryScrollEvent { event ->
        nudge(detent.add(event.verticalScrollPixels))
        true
    }) {
        Column(Modifier.align(Alignment.Center).offset(y = d * -0.02f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Lyrics delay", style = SpicyText.Headline.copy(color = Ink.Neutral.secondary, fontSize = (14f * metrics.scale).sp), modifier = Modifier.semantics { heading() })
            Row(Modifier.padding(vertical = d * 0.03f), verticalAlignment = Alignment.CenterVertically) {
                RoundStep(Glyphs.Minus, "Lyrics earlier") { nudge(-1) }
                Text(
                    delayLabel(settings.delayMs),
                    style = SpicyText.Time.copy(color = Ink.Neutral.primary, fontSize = (19f * metrics.scale).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    maxLines = 1,
                    modifier = Modifier.width(d * 0.36f),
                )
                RoundStep(Glyphs.Plus, "Lyrics later") { nudge(1) }
            }
            Text(
                line,
                style = SpicyText.Body.copy(color = Ink.Neutral.primary, fontSize = (15f * metrics.scale).sp, lineHeight = 1.2.em, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(d * 0.7f),
            )
        }
        if (settings.delayMs != 0) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = d * 0.07f).width(d * 0.36f)) {
            SpicyWideButton("Reset") { settings.delayMs = 0 }
        }
    }
}

private fun delayLabel(ms: Int) = if (ms == 0) "In sync" else "${if (ms > 0) "+" else "\u2212"}${kotlin.math.abs(ms)} ms"

/** A list on its own screen: the song's background held still behind it, and what became of a command over it. */
@Composable
private fun ListScreen(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ScreenBackdrop(state, repository, settings, timeNs = null)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)))
        // The scaffold would paint its own black over the background.
        AppScaffold(timeText = {}, containerColor = Color.Transparent) { WithInk(Ink.Neutral) { content() } }
        CommandNote(state, repository, settings.haptics, Modifier.align(Alignment.BottomCenter))
    }
}

/** Rows under a title, shrinking into the round screen's top and bottom. */
@Composable
private fun SongList(
    title: String,
    initial: Int = 0,
    /** The player's page dots stand where the scroll bar would. */
    indicator: Boolean = true,
    rows: ScalingLazyListScope.() -> Unit,
) {
    val list = rememberScalingLazyListState(initialCenterItemIndex = initial)
    val d = LocalWatchMetrics.current.diameterDp.dp
    ScreenScaffold(scrollState = list, timeText = { TimeText() }, scrollIndicator = { if (indicator) ScrollIndicator(list, Modifier.align(Alignment.CenterEnd)) }) {
        ScalingLazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize(),
            autoCentering = null,
            contentPadding = PaddingValues(start = d * 0.07f, end = d * 0.07f, top = d * 0.17f, bottom = d * 0.26f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item { SpicyPageTitle(title) }
            rows()
        }
    }
}

@Composable
private fun SongRow(title: String, artist: String, thumb: ByteArray?, onClick: (() -> Unit)?) =
    SongRow(title, artist, rememberThumb(thumb), playing = false, onClick)

@Composable
private fun SongRow(title: String, artist: String, cover: ImageBitmap?, playing: Boolean, onClick: (() -> Unit)?) {
    SpicyRow(onClick = onClick) {
        Thumb(cover, 34.dp)
        Spacer(Modifier.width(10.dp))
        SpicyLabelValue(title, if (playing) listOf("Playing", artist).filter(String::isNotBlank).joinToString(" \u00b7 ") else artist.ifBlank { null })
    }
}

@Composable
private fun ListLabel(text: String) = Text(
    text,
    style = SpicyText.Footnote.copy(color = Ink.Neutral.secondary, fontWeight = FontWeight.SemiBold),
    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp).semantics { heading() },
)

@Composable
private fun ListNote(text: String) = Text(
    text,
    style = SpicyText.Footnote.copy(color = Ink.Neutral.secondary, textAlign = TextAlign.Center),
    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
)

@Composable
private fun RoundStep(glyph: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    val metrics = LocalWatchMetrics.current
    val size = metrics.diameterDp.dp * 0.17f
    // The step it makes is felt already.
    GlassButton(onClick = onClick, contentDescription = description, size = size, touch = metrics.touchDp.dp, haptics = false) {
        Icon(glyph, contentDescription = null, tint = Ink.Neutral.primary, modifier = Modifier.size(size * 0.46f))
    }
}

@Composable
private fun LevelBar(share: Float, modifier: Modifier) = Canvas(modifier) {
    val round = CornerRadius(size.height / 2f)
    drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = round)
    if (share > 0f) drawRoundRect(Color.White, size = Size((size.width * share).coerceAtLeast(size.height), size.height), cornerRadius = round)
}

private const val DELAY_STEP_MS = 50
private const val DELAY_MOST_MS = 1_000
