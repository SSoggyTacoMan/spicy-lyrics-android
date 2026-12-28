package com.tx24.spicyplayer.wear.ui

import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.hierarchicalFocusGroup
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.tx24.spicyplayer.wear.BuildConfig
import com.tx24.spicyplayer.wear.DemoHooks
import com.tx24.spicyplayer.wear.anim.RotaryDetent
import com.tx24.spicyplayer.wear.data.Diagnostics
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.SongSearch
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.lyrics.LoopInput
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsKind
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsPage
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsStage
import com.tx24.spicyplayer.wear.ui.lyrics.MeasureLyrics
import com.tx24.spicyplayer.wear.ui.lyrics.currentPosition
import com.tx24.spicyplayer.wear.ui.lyrics.lyricFontSize
import com.tx24.spicyplayer.wear.ui.lyrics.previewOf
import com.tx24.spicyplayer.wear.ui.lyrics.runLyricsFrames
import com.tx24.spicyplayer.wear.ui.lyrics.toAnimStyle
import com.tx24.spicyplayer.wear.ui.lyrics.toMotion
import com.tx24.spicyplayer.wear.ui.player.DelayPage
import com.tx24.spicyplayer.wear.ui.player.DevicePage
import com.tx24.spicyplayer.wear.ui.player.FoundPage
import com.tx24.spicyplayer.wear.ui.player.Player
import com.tx24.spicyplayer.wear.ui.player.PlayerLayout
import com.tx24.spicyplayer.wear.ui.player.PlayerPage
import com.tx24.spicyplayer.wear.ui.player.PlayerPages
import com.tx24.spicyplayer.wear.ui.player.QueuePage
import com.tx24.spicyplayer.wear.ui.player.RecentPage
import com.tx24.spicyplayer.wear.ui.player.SeekMode
import com.tx24.spicyplayer.wear.ui.player.SeekModeEffects
import com.tx24.spicyplayer.wear.ui.player.rememberSongSearch
import com.tx24.spicyplayer.wear.ui.settings.SettingsMenu
import com.tx24.spicyplayer.wear.ui.settings.SettingsPage
import com.tx24.spicyplayer.wear.ui.settings.SettingsPageScreen
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.WearColors
import com.tx24.spicyplayer.wear.ui.theme.appAccent
import com.tx24.spicyplayer.wear.ui.theme.watchMetrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The watch's app: the lyrics with the player a swipe or a tap away, and the lists and settings on
 * screens of their own. All of it is in this one activity, so opening the settings doesn't tell
 * the phone the watch has gone, and the measured lyrics outlive the screen they're drawn on.
 */
@Composable
internal fun WearApp(
    repository: WatchRepository,
    settings: WearSettings,
    ambient: Boolean,
    onDismiss: () -> Unit = {},
) {
    val metrics = watchMetrics()
    // The song's colour melts into the next song's rather than switching in a frame. Read only
    // the colours, so the clock ticking doesn't recompose the whole app.
    val colors by remember(repository) {
        repository.state.map { it.track?.colors.orEmpty() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(emptyList())
    val accent by animateColorAsState(appAccent(colors, settings.accent), tween(600), label = "accent")
    val stage = remember { LyricsStage() }
    // Each time the app comes up it names the song again.
    LifecycleStartEffect(stage) {
        stage.opened++
        onStopOrDispose {}
    }
    CompositionLocalProvider(LocalAccent provides accent, LocalWatchMetrics provides metrics) {
        val nav = rememberSwipeDismissableNavController()
        var query by rememberSaveable { mutableStateOf("") }
        fun open(page: PlayerPage) = nav.navigate(if (page == PlayerPage.SETTINGS) SETTINGS_ROUTE else page.name)
        // Debug/profile: the demo intent may ask for a screen (see DemoHooks).
        val demoOpen by DemoHooks.open.collectAsState()
        LaunchedEffect(demoOpen) {
            val asked = demoOpen ?: return@LaunchedEffect
            val route = PlayerPage.entries.firstOrNull { it.name.equals(asked, ignoreCase = true) && it != PlayerPage.SETTINGS }?.name
                ?: asked.takeIf { it == SETTINGS_ROUTE || it in SettingsPage.entries.map { page -> "$SETTINGS_ROUTE/${page.name}" } }
                ?: return@LaunchedEffect
            DemoHooks.open.value = null
            nav.navigate(route)
        }
        SwipeDismissableNavHost(navController = nav, startDestination = LYRICS_ROUTE) {
            composable(LYRICS_ROUTE) {
                // Only the lyrics destination follows every tick of the clock.
                val state by repository.state.collectAsStateWithLifecycle()
                LyricsScreen(
                    state, repository, settings, stage, ambient,
                    onOpen = ::open,
                    onFind = { said ->
                        val known = state.queue?.upNext.orEmpty() + repository.recents.songs.value
                        if (SongSearch.matches(said, known).isEmpty()) repository.playSearch(said) else {
                            query = said
                            nav.navigate(FOUND_ROUTE)
                        }
                    },
                    onDismiss = onDismiss,
                )
                if (BuildConfig.DEMO) FrameProbe()
            }
            composable(PlayerPage.QUEUE.name) { QueuePage(listState(repository), repository, settings) }
            composable(PlayerPage.RECENT.name) { RecentPage(listState(repository), repository, settings) }
            composable(PlayerPage.DEVICE.name) { DevicePage(listState(repository), repository, settings) }
            composable(PlayerPage.DELAY.name) { DelayPage(listState(repository), repository, settings, stage) }
            composable(FOUND_ROUTE) { FoundPage(query, listState(repository), repository, settings) { nav.popBackStack() } }
            composable(SETTINGS_ROUTE) {
                SettingsMenu(settings, settingsState(repository)) { nav.navigate("$SETTINGS_ROUTE/${it.name}") }
            }
            SettingsPage.entries.forEach { page ->
                composable("$SETTINGS_ROUTE/${page.name}") { SettingsPageScreen(page, settings, settingsState(repository), repository) }
            }
        }
    }
}

private const val LYRICS_ROUTE = "lyrics"
private const val FOUND_ROUTE = "found"
private const val SETTINGS_ROUTE = DemoHooks.OPEN_SETTINGS

/** The settings follow the song, lyrics and connection, not the clock. */
@Composable
private fun settingsState(repository: WatchRepository): WatchRepository.State = stateWithout(repository) { it.forSettings() }

/** The lists follow everything but where the song is. */
@Composable
private fun listState(repository: WatchRepository): WatchRepository.State =
    stateWithout(repository) { it.copy(clock = it.clock?.copy(positionMs = 0L, atPhoneMs = 0L, phoneWallMs = 0L, seq = 0L)) }

@Composable
private fun stateWithout(repository: WatchRepository, part: (WatchRepository.State) -> WatchRepository.State): WatchRepository.State {
    val state by remember(repository) { repository.state.map(part).distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = remember(repository) { part(repository.state.value) })
    return state
}

/** Debug/profile: the last frames' times over the screen and in the log (see DemoHooks). */
@Composable
private fun FrameProbe() {
    val on by DemoHooks.probe.collectAsState()
    if (!on) return
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        var seconds = 0
        while (true) {
            delay(1_000)
            text = "${Diagnostics.frames.summary()}\n${Diagnostics.quality()}, bg ${Diagnostics.backdropFps} fps"
            if (++seconds % 10 == 0) Log.i("SpicyWear", "frames: " + text.replace('\n', ' '))
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Text(
            text,
            style = SpicyText.Footnote.copy(color = Color.Green, textAlign = TextAlign.Center),
            modifier = Modifier.padding(bottom = 18.dp).background(Color.Black.copy(alpha = 0.7f)),
        )
    }
}

/** The lyrics and the player beside them, over one background, with the app's one frame clock. */
@Composable
private fun LyricsScreen(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    stage: LyricsStage,
    ambient: Boolean,
    onOpen: (PlayerPage) -> Unit,
    /** A song asked for by voice or keyboard. */
    onFind: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 2 })
    val pages = rememberPagerState(initialPage = PlayerLayout.PLAYER, pageCount = { PlayerLayout.PAGES })
    val seek = remember { SeekMode() }
    SeekModeEffects(seek, state.track?.key) { repository.seekTo(it) }
    var controls by remember { mutableStateOf(false) }
    // A player opened by the demo intent stays up for a measurement, until it's touched.
    var demoPinned by remember { mutableStateOf(false) }
    val demoOpen by DemoHooks.open.collectAsState()
    LaunchedEffect(demoOpen) {
        when (demoOpen) {
            DemoHooks.OPEN_TRANSPORT -> {
                demoPinned = true
                controls = true
            }
            DemoHooks.OPEN_PLAYER, DemoHooks.OPEN_COVER, DemoHooks.OPEN_BROWSE, DemoHooks.OPEN_SEEK -> {
                pager.scrollToPage(1)
                // The pages there have to be laid out before one can be chosen.
                repeat(2) { withFrameNanos {} }
                pages.scrollToPage(
                    when (demoOpen) {
                        DemoHooks.OPEN_COVER -> PlayerLayout.COVER
                        DemoHooks.OPEN_BROWSE -> PlayerLayout.BROWSE
                        else -> PlayerLayout.PLAYER
                    },
                )
                if (demoOpen == DemoHooks.OPEN_SEEK) seek.open(currentPosition(repository, settings), state.track?.durationMs ?: 0L, held = true)
            }
            else -> return@LaunchedEffect
        }
        DemoHooks.open.value = null
    }
    val timeline = stage.timeline(state.lyrics, settings.backgroundVocals)
    val hasRows = timeline != null && state.lyricsMatch && timeline.rows.isNotEmpty()
    val kind = when {
        !hasRows -> LyricsKind.NOTICE
        timeline!!.synced -> LyricsKind.SYNCED
        // Lyrics with no timing get a plain scrolling page instead of the synced screen.
        else -> LyricsKind.UNTIMED
    }
    val fontSize = remember(settings.textSize, metrics.diameterDp, settings.linesShown, settings.followFontScale, density.fontScale) {
        lyricFontSize(settings, metrics, density)
    }
    val frame = stage.frame(settings.motionStyle.toAnimStyle())
    // Read as a provider, not a value: a position that changes every frame must not recompose the page.
    val position = remember(repository, settings) { { currentPosition(repository, settings) } }
    MeasureLyrics(stage, timeline, state.lyrics?.key, frame, fontSize, metrics, settings, position)
    // The static page has no sung line: announce the whole song as text instead.
    LaunchedEffect(timeline, settings.translationMode, settings.romanizationMode) {
        stage.clock.resetFor(timeline, settings.translationMode, settings.romanizationMode)
    }
    // The one frame clock: while the screen is up and not quiet it ticks every frame, stepping the
    // lyrics, the background (throttled to 24 fps) and the player's ring with it. Paused and
    // settled, it sleeps and only checks whether anything moved.
    val onPlayer = pager.currentPage == 1 && !pager.isScrollInProgress
    val loop = LoopInput(
        ambient = ambient,
        layout = stage.measured?.takeIf { kind == LyricsKind.SYNCED && it.song == state.lyrics?.key }?.layout,
        covered = controls || onPlayer,
        motion = settings.shownEffects.toMotion(),
        playing = state.clock?.playing == true,
    )
    LaunchedEffect(repository, settings, frame, loop) { runLyricsFrames(stage.clock, repository, settings, frame, loop, haptic) }
    // The player over the lyrics closes itself after nine seconds idle; a touch on it restarts the clock.
    var lastInteractMs by remember { mutableLongStateOf(0L) }
    fun interact() {
        lastInteractMs = SystemClock.elapsedRealtime()
        demoPinned = false
    }
    LaunchedEffect(controls) {
        if (!controls) return@LaunchedEffect
        lastInteractMs = SystemClock.elapsedRealtime()
        while (demoPinned || seek.active || SystemClock.elapsedRealtime() - lastInteractMs <= OVERLAY_MS) delay(500)
        controls = false
    }
    // It melts in over the lyrics rather than appearing in a frame.
    val open by animateFloatAsState(if (controls) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 300f), label = "player")
    // A song shown once ends the first-run checklist.
    LaunchedEffect(state.track != null) {
        if (state.track != null && !repository.demo) settings.onboarded = true
    }
    // The crown's last volume step, shown for a moment.
    var volume by remember { mutableStateOf(0 to 0) }
    LaunchedEffect(volume) {
        if (volume.first != 0) {
            delay(1_200)
            volume = 0 to volume.second
        }
    }
    val find by rememberUpdatedState(onFind)
    val search = rememberSongSearch { said ->
        find(said)
        scope.launch { pages.scrollToPage(PlayerLayout.PLAYER) }
    }
    AppScaffold(timeText = {}) {
        // Dimmed on the wrist: one line and the time, whichever page was up. The pages come back
        // as they were on wake.
        if (ambient) {
            AmbientScreen(state, repository, settings, metrics, timeline.takeIf { hasRows }, position, stage.clock.sungLine.value)
            return@AppScaffold
        }
        // Back leaves the seek, then the player over the lyrics, then the player's other pages,
        // then the player, before it leaves the app.
        BackHandler(seek.active || controls || pager.currentPage == 1) {
            when {
                seek.active -> seek.close()
                controls -> controls = false
                pages.currentPage != PlayerLayout.PLAYER -> scope.launch { pages.animateScrollToPage(PlayerLayout.PLAYER) }
                else -> scope.launch { pager.animateScrollToPage(0) }
            }
        }
        val detent = remember { RotaryDetent() }
        fun toPlayer() = scope.launch {
            controls = false
            pager.animateScrollToPage(1)
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(WearColors.Background)
                // The crown is the seek's while it's open, and the phone's volume wherever the
                // player is. The lyrics and the lists scroll with it.
                .onPreRotaryScrollEvent { event ->
                    val turnsVolume = if (pager.currentPage == 1) pages.currentPage != PlayerLayout.BROWSE else controls
                    if (!seek.active && !turnsVolume) return@onPreRotaryScrollEvent false
                    val steps = detent.add(event.verticalScrollPixels)
                    if (steps != 0) {
                        if (seek.active) seek.step(steps) else {
                            interact()
                            turnVolume(steps, repository, settings.haptics, haptic)
                            volume = steps to volume.second + 1
                        }
                    }
                    true
                },
        ) {
            // One background for both pages, so turning between them never restarts it.
            ScreenBackdrop(state, repository, settings) { stage.clock.backdropNs.longValue }
            // No page dots: they'd sit on the last line of the lyrics.
            HorizontalPagerScaffold(pagerState = pager, pageIndicator = null) {
                HorizontalPager(
                    state = pager,
                    flingBehavior = PagerDefaults.snapFlingBehavior(state = pager),
                    rotaryScrollableBehavior = null,
                    userScrollEnabled = !seek.active,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    if (page == 0) Box(Modifier.fillMaxSize().hierarchicalFocusGroup(pager.currentPage == 0)) {
                        LyricsPage(
                            state, repository, settings, stage, frame, timeline, kind, fontSize, position,
                            controls = controls || open > 0.01f,
                            rotaryActive = { pager.currentPage == 0 && !controls },
                            onControls = { controls = true },
                            onOpenSettings = { onOpen(PlayerPage.SETTINGS) },
                            onDismiss = onDismiss,
                            onPlayer = { toPlayer() },
                            onQueue = { onOpen(PlayerPage.QUEUE) },
                        )
                        if (controls || open > 0.01f) Player(
                            state, repository, settings, frame, seek, overlay = true, open = open,
                            secVersion = stage.clock.secVersion.longValue,
                            preview = previewOf(timeline, settings),
                            onDone = { controls = false; demoPinned = false },
                            onInteract = ::interact,
                            onOpen = onOpen,
                        )
                    } else PlayerPages(
                        state, repository, settings, frame, seek, pages,
                        active = pager.currentPage == 1,
                        secVersion = stage.clock.secVersion.longValue,
                        preview = previewOf(timeline, settings),
                        volume = volume,
                        onLyrics = { scope.launch { pager.animateScrollToPage(0) } },
                        onOpen = onOpen,
                        onSearch = search,
                    )
                }
            }
            if (controls && volume.first != 0) VolumeNote(state, volume.first)
        }
    }
}

/** How long the player stays over the lyrics untouched. */
private const val OVERLAY_MS = 9_000L
