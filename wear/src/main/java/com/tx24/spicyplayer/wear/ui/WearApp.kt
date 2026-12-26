package com.tx24.spicyplayer.wear.ui

import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.PagerDefaults
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.HorizontalPagerScaffold
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.SongEnergy
import com.tx24.spicyplayer.wear.BuildConfig
import com.tx24.spicyplayer.wear.anim.AnimStyle
import com.tx24.spicyplayer.wear.anim.Motion
import com.tx24.spicyplayer.wear.anim.RingEase
import com.tx24.spicyplayer.wear.anim.RotaryDetent
import com.tx24.spicyplayer.wear.data.Diagnostics
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearNotice
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.proto.displayText
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.LookMetrics
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.background.BackdropMusic
import com.tx24.spicyplayer.wear.ui.background.SongBackdrop
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsCanvas
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsFrame
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsLayout
import com.tx24.spicyplayer.wear.ui.lyrics.StaticLyrics
import com.tx24.spicyplayer.wear.ui.lyrics.activeRow
import com.tx24.spicyplayer.wear.ui.lyrics.focusFor
import com.tx24.spicyplayer.wear.ui.lyrics.lineTextAt
import com.tx24.spicyplayer.wear.ui.settings.SettingsScreen
import com.tx24.spicyplayer.wear.ui.theme.GlassButton
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.LyricsFont
import com.tx24.spicyplayer.wear.ui.theme.lyricsFontFamily
import com.tx24.spicyplayer.wear.ui.theme.PlayPauseGlyph
import com.tx24.spicyplayer.wear.ui.theme.SkipGlyph
import com.tx24.spicyplayer.wear.ui.theme.SpicyButton
import com.tx24.spicyplayer.wear.ui.theme.SpicyEase
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.TransportButton
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import com.tx24.spicyplayer.wear.ui.theme.WatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.WearColors
import com.tx24.spicyplayer.wear.ui.theme.appAccent
import com.tx24.spicyplayer.wear.ui.theme.glassPill
import com.tx24.spicyplayer.wear.ui.theme.watchMetrics
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The watch's app: the lyrics with the transport a tap away, and the settings behind a long
 * press. Both are in this one activity, so opening the settings doesn't tell the phone the watch
 * has gone.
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
    val accent by animateColorAsState(
        appAccent(colors, settings.accent),
        tween(600), label = "accent",
    )
    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalWatchMetrics provides metrics,
    ) {
        val nav = rememberSwipeDismissableNavController()
        // Debug/profile: the demo intent may ask for the settings (see DemoHooks).
        val demoOpen by com.tx24.spicyplayer.wear.DemoHooks.open.collectAsState()
        LaunchedEffect(demoOpen) {
            if (demoOpen == com.tx24.spicyplayer.wear.DemoHooks.OPEN_SETTINGS) {
                com.tx24.spicyplayer.wear.DemoHooks.open.value = null
                nav.navigate("settings")
            }
        }
        SwipeDismissableNavHost(navController = nav, startDestination = "lyrics") {
            composable("lyrics") {
                // Only the lyrics destination follows every tick of the clock.
                val state by repository.state.collectAsStateWithLifecycle()
                LyricsScreen(state, repository, settings, ambient, onOpenSettings = {
                    nav.navigate("settings")
                }, onDismiss = onDismiss)
                if (BuildConfig.DEMO) FrameProbe()
            }
            composable("settings") {
                // The settings page follows the song, lyrics and connection, not the clock.
                val state by remember(repository) {
                    repository.state.map { it.forSettings() }.distinctUntilChanged()
                }.collectAsStateWithLifecycle(
                    initialValue = remember(repository) { repository.state.value.forSettings() },
                )
                SettingsScreen(settings, state, repository) {
                    nav.popBackStack()
                }
            }
        }
    }
}

/** Debug/profile: the last frames' times over the screen and in the log (see DemoHooks). */
@Composable
private fun FrameProbe() {
    val on by com.tx24.spicyplayer.wear.DemoHooks.probe.collectAsState()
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

/** The lyrics page and the song page, with the app's one frame clock. */
@Composable
private fun LyricsScreen(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    ambient: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val density = LocalDensity.current
    var controls by remember { mutableStateOf(false) }
    // A transport opened by the demo intent stays up for a measurement, until it's touched.
    var demoPinned by remember { mutableStateOf(false) }
    val demoOpen by com.tx24.spicyplayer.wear.DemoHooks.open.collectAsState()
    LaunchedEffect(demoOpen) {
        if (demoOpen == com.tx24.spicyplayer.wear.DemoHooks.OPEN_TRANSPORT) {
            com.tx24.spicyplayer.wear.DemoHooks.open.value = null
            demoPinned = true
            controls = true
        }
    }
    val timeline = remember(state.lyrics, settings.backgroundVocals) {
        state.lyrics?.let { WearTimeline(it) }
    }
    val showsLyrics = timeline != null && state.lyricsMatch && timeline.rows.isNotEmpty() && timeline.synced
    // Lyrics with no timing get a plain scrolling page instead of the synced screen.
    val staticPage = timeline != null && state.lyricsMatch && timeline.rows.isNotEmpty() && !timeline.synced
    val fontSize = remember(settings.textSize, metrics.diameterDp, settings.linesShown, settings.followFontScale, density.fontScale) {
        lyricFontSize(settings, metrics, density)
    }
    val motion = settings.shownEffects.toMotion()
    val animStyle = settings.motionStyle.toAnimStyle()
    val frame = remember(settings.motionStyle) { LyricsFrame(animStyle) }
    val widthPx = lyricColumnPx(metrics, settings, density)
    val measurer = rememberTextMeasurer(cacheSize = 256)
    // Measured off the main thread: every line and word at once used to freeze a song change.
    var layout by remember { mutableStateOf<LyricsLayout?>(null) }
    val fontFamily = lyricsFontFamily(settings)
    LaunchedEffect(timeline, state.lyrics?.key, fontSize, settings.alignment, settings.lineSpacing, settings.interludeDots, settings.romanizationMode, settings.translationMode, settings.backgroundVocals, widthPx, animStyle, fontFamily) {
        // No lyrics yet (no phone, demo not started): nothing to measure, and no layout to draw.
        // The static page reads the timeline's own text, so its words are never measured either.
        val tl = timeline
        if (tl == null || !tl.synced) {
            layout = null
            return@LaunchedEffect
        }
        val built = withContext(Dispatchers.Default) {
            lyricsLayout(tl, measurer, widthPx, fontSize, settings, density, animStyle, fontFamily)
        }
        // The hand's scroll can't leave the song: bounded by the first and last rows' focus.
        frame.manual.min = focusFor(built, 0)
        frame.manual.max = focusFor(built, built.rows.lastIndex.coerceAtLeast(0))
        frame.openOn(built, currentPosition(repository, settings))
        layout = built
    }
    // The one frame clock: while the screen is up and not quiet it ticks every frame, stepping the
    // lyrics, the background (throttled to 24 fps) and the transport's ring with it. Paused and
    // settled, it sleeps and only checks whether anything moved.
    val clock = remember { LyricsClock() }
    // The static page has no sung line: announce the whole song as text instead.
    LaunchedEffect(timeline, settings.translationMode, settings.romanizationMode) {
        clock.resetFor(timeline, settings.translationMode, settings.romanizationMode)
    }
    val haptic = LocalHapticFeedback.current
    val playing = state.clock?.playing == true
    LaunchedEffect(repository, settings, ambient, frame, layout, controls, playing, staticPage, motion) {
        runLyricsFrames(clock, repository, settings, ambient, staticPage, frame, layout, controls, motion, haptic, playing)
    }
    // The transport closes itself after nine seconds idle; a touch on it restarts the clock.
    var lastInteractMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(controls) {
        if (!controls) return@LaunchedEffect
        lastInteractMs = SystemClock.elapsedRealtime()
        while (true) {
            delay(1_000)
            if (!demoPinned && SystemClock.elapsedRealtime() - lastInteractMs > 9_000) {
                controls = false
                break
            }
        }
    }
    // The transport melts in over the lyrics rather than appearing in a frame.
    val open by animateFloatAsState(
        if (controls) 1f else 0f,
        spring(dampingRatio = 0.8f, stiffness = 300f), label = "transport",
    )
    val lyricAlpha by animateFloatAsState(if (controls) 0f else 1f, tween(180), label = "lyrics")
    // Read as a provider, not a value: a position that changes every frame must not recompose the page.
    val positionProvider = remember(repository, settings) { { currentPosition(repository, settings) } }

    // A song shown once ends the first-run checklist.
    LaunchedEffect(state.track != null) {
        if (state.track != null && !repository.demo) settings.onboarded = true
    }
    // The crown's last volume step, shown for a moment on the song page.
    var volume by remember { mutableStateOf(0 to 0) }
    LaunchedEffect(volume) {
        if (volume.first != 0) {
            delay(1_200)
            volume = 0 to volume.second
        }
    }
    AppScaffold(timeText = {}) {
        val pager = rememberPagerState(pageCount = { 2 })
        // Dimmed on the wrist: one line and the time, whichever page was up. The pages come back
        // as they were on wake.
        if (ambient) {
            AmbientScreen(
                state, repository, settings, metrics, timeline.takeIf { showsLyrics || staticPage },
                positionProvider, clock.sungLine.value,
            )
            return@AppScaffold
        }
        val scope = rememberCoroutineScope()
        // On the song page the crown turns the phone's volume, one step per detent.
        val volumeDetent = remember { RotaryDetent() }
        // Back closes the transport, then returns to the lyrics, before it leaves the app.
        BackHandler(controls || pager.currentPage == 1) {
            if (controls) controls = false else scope.launch { pager.animateScrollToPage(0) }
        }
        // No page dots: they'd sit on the last line of the lyrics.
        HorizontalPagerScaffold(pagerState = pager, pageIndicator = null) {
            HorizontalPager(
                state = pager,
                flingBehavior = PagerDefaults.snapFlingBehavior(state = pager),
                rotaryScrollableBehavior = null,
                modifier = Modifier
                    .fillMaxSize()
                    .onRotaryScrollEvent { event ->
                        if (pager.currentPage != 1) return@onRotaryScrollEvent false
                        val steps = volumeDetent.add(event.verticalScrollPixels)
                        if (steps != 0) {
                            turnVolume(steps, repository, settings.haptics, haptic)
                            volume = steps to volume.second + 1
                        }
                        steps != 0
                    },
            ) { page ->
                when (page) {
                    0 -> LyricsPage(
                        state, repository, settings, frame, layout, timeline, showsLyrics, staticPage,
                        fontSize, positionProvider, { clock.backdropNs.longValue }, clock.secVersion.longValue,
                        clock.sungLine.value,
                        controls, open, lyricAlpha,
                        rotaryActive = { pager.currentPage == 0 },
                        onControls = { controls = it; demoPinned = false },
                        onInteract = { lastInteractMs = SystemClock.elapsedRealtime(); demoPinned = false },
                        onOpenSettings = onOpenSettings,
                        onDismiss = onDismiss,
                        onSongPage = { scope.launch { pager.animateScrollToPage(1) } },
                    )
                    else -> SongPage(
                        state, repository, settings, frame, { clock.backdropNs.longValue }, clock.secVersion.longValue,
                        onDone = { scope.launch { pager.animateScrollToPage(0) } },
                        onSettings = onOpenSettings,
                        preview = previewOf(timeline, settings),
                        volumeStep = volume.first,
                    )
                }
            }
        }
    }
}

/** The frame loop's state: what it writes and the page reads, kept out of the composable's body. */
private class LyricsClock {
    val backdropNs = mutableLongStateOf(0L)
    val secVersion = mutableLongStateOf(0L)
    val sungLine = mutableStateOf("")
    var lastSec = -1L
    var lastBackdropNs = 0L
    var sungRow = -2

    /** The static page announces the whole song as text; synced lyrics announce the line being sung. */
    fun resetFor(timeline: WearTimeline?, translationMode: TranslationMode, romanizationMode: RomanizationMode) {
        sungRow = -2
        sungLine.value = if (timeline != null && !timeline.synced) {
            timeline.rows.filterIsInstance<WearTimeline.Vocal>().joinToString(separator = "\n") { v ->
                // The same text the static page draws, translation and romanization included when they replace.
                v.lead.displayText(
                    replaceTranslation = translationMode == TranslationMode.Replace,
                    replaceRomanization = romanizationMode == RomanizationMode.Replace,
                )
            }
        } else ""
    }

    /** Updates the sung line only when [row] changes, so the loop doesn't rebuild the text every frame. Returns whether it changed. */
    fun sing(layout: LyricsLayout, row: Int): Boolean {
        if (row == sungRow) return false
        sungRow = row
        sungLine.value = lineTextAt(layout, row)
        return true
    }

    /** Bumps the seconds version when the clock's second changes, so the transport redraws once a second. */
    fun second(positionMs: Long) {
        val sec = positionMs / 1_000L
        if (sec != lastSec) {
            lastSec = sec
            secVersion.longValue = sec
        }
    }
}

/** One loop of the lyrics frames: ambient steps slowly, static lyrics move only the backdrop, synced lyrics tick every frame. */
private suspend fun runLyricsFrames(
    clock: LyricsClock,
    repository: WatchRepository,
    settings: WearSettings,
    ambient: Boolean,
    staticPage: Boolean,
    frame: LyricsFrame,
    layout: LyricsLayout?,
    controls: Boolean,
    motion: Motion,
    haptic: HapticFeedback,
    playing: Boolean,
) {
    while (true) {
        val l = layout
        when {
            // Dimmed with nothing to move on (no synced words, or paused), nothing wakes until
            // something changes and the loop starts over.
            ambient && (l == null || !playing) -> {
                if (l != null) clock.sing(l, activeRow(l, frame.poses, currentPosition(repository, settings)))
                awaitCancellation()
            }
            ambient -> ambientStep(clock, repository, settings, frame, l)
            // No words to step (static lyrics, or no lyrics at all): the backdrop alone moves.
            staticPage || l == null -> backdropStep(clock, repository, settings)
            frame.quiet && !controls -> {
                delay(80)
                frame.wakeIfMoved(currentPosition(repository, settings))
            }
            else -> withFrameNanos { nanos ->
                frameStep(clock, repository, settings, frame, l, controls, motion, haptic, playing, nanos)
            }
        }
    }
}

private suspend fun ambientStep(
    clock: LyricsClock,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    layout: LyricsLayout?,
) {
    delay(AMBIENT_STEP_MS)
    if (layout != null) clock.sing(layout, activeRow(layout, frame.poses, currentPosition(repository, settings)))
}

/** The backdrop moves at its own rate with the motion setting on; the clock's seconds still tick over. */
private suspend fun backdropStep(clock: LyricsClock, repository: WatchRepository, settings: WearSettings) {
    if (settings.shownMotion) {
        delay(1_000L / settings.powerMode.backdropFps)
        clock.backdropNs.longValue = System.nanoTime()
    } else {
        delay(200)
    }
    clock.second(currentPosition(repository, settings))
}

private fun frameStep(
    clock: LyricsClock,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    layout: LyricsLayout,
    controls: Boolean,
    motion: Motion,
    haptic: HapticFeedback,
    playing: Boolean,
    nanos: Long,
) {
    val position = currentPosition(repository, settings)
    if (controls) {
        // The transport covers the lyrics: tick the chrome clock only.
        frame.tickChrome(nanos / 1_000_000)
    } else {
        val snapped = frame.tick(layout, position, nanos / 1_000_000, motion, settings.fadePrevious)
        val row = activeRow(layout, frame.poses, position)
        // A soft tick as each line is reached while playing, so the lyrics' pace is felt as well as seen.
        if (clock.sing(layout, row) && settings.haptics && row >= 0 && playing) {
            haptic.performHapticFeedback(WatchHaptics.Line)
        }
        if (snapped >= 0 && settings.haptics) haptic.performHapticFeedback(WatchHaptics.Detent)
    }
    // The backdrop moves at its own rate (fewer frames while frames run long), and not at all
    // when the motion setting is off, where every redraw would draw the same still picture.
    val fps = if (settings.shownMotion) frame.quality.backdropFps(settings.powerMode) else 0
    Diagnostics.backdropFps = fps
    if (fps > 0 && nanos - clock.lastBackdropNs >= 1_000_000_000L / fps - FRAME_SLACK_NS) {
        clock.lastBackdropNs = nanos
        clock.backdropNs.longValue = nanos
    }
    clock.second(position)
}

/** The crown turns the phone's volume, one step per detent. */
private fun turnVolume(steps: Int, repository: WatchRepository, haptics: Boolean, haptic: HapticFeedback) {
    repeat(kotlin.math.abs(steps)) {
        if (haptics) haptic.performHapticFeedback(WatchHaptics.Detent)
        repository.command(if (steps > 0) WearCommandType.VOLUME_UP else WearCommandType.VOLUME_DOWN)
    }
}

private fun lyricFontSize(settings: WearSettings, metrics: WatchMetrics, density: Density): TextUnit {
    // The size comes from the screen's dp, converted with the font scale left out so a large
    // system font can't blow the lyrics up.
    val system = if (settings.followFontScale) density.fontScale.coerceIn(0.85f, 1.3f) else 1f
    val px = metrics.diameterDp * LookMetrics.textShare(settings.linesShown, settings.textSize) * system * density.density
    return with(Density(density.density, fontScale = 1f)) { px.toSp() }
}

/** The lyric column's width comes from the screen, not a fixed dp, and never outgrows the circle. */
private fun lyricColumnPx(metrics: WatchMetrics, settings: WearSettings, density: Density): Int {
    val columnDp = min(
        metrics.diameterDp * LookMetrics.columnShare(settings.linesShown, settings.lineWidth),
        (metrics.diameterDp - 34).coerceAtLeast(118).toFloat(),
    )
    return with(density) { columnDp.dp.toPx() }.toInt()
}

private fun lyricsLayout(
    tl: WearTimeline,
    measurer: TextMeasurer,
    widthPx: Int,
    fontSize: TextUnit,
    settings: WearSettings,
    density: Density,
    animStyle: AnimStyle,
    fontFamily: FontFamily,
): LyricsLayout = LyricsLayout(
    timeline = tl,
    measurer = measurer,
    columnPx = widthPx,
    fontSize = fontSize,
    romanization = settings.romanizationMode,
    translation = settings.translationMode,
    backgroundVocals = settings.backgroundVocals,
    alignment = settings.alignment,
    density = density,
    lineSpacing = settings.lineSpacing,
    // Spring packs its lines a quarter tighter than Bloom, as the phone's layout does.
    gapEm = if (animStyle == AnimStyle.Spring) BloomMotion.SPRING_GAP_EM else BloomMotion.GAP_EM,
    fontFamily = fontFamily,
    interludeDots = settings.interludeDots,
)

private fun EffectLevel.toMotion(): Motion = when (this) {
    EffectLevel.Full -> Motion.Full
    EffectLevel.Lite -> Motion.Lite
    EffectLevel.None -> Motion.None
}

private fun MotionStyle.toAnimStyle(): AnimStyle = when (this) {
    MotionStyle.Bloom -> AnimStyle.Bloom
    MotionStyle.Spring -> AnimStyle.Spring
}

@Composable
private fun LyricsPage(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    layout: LyricsLayout?,
    timeline: WearTimeline?,
    showsLyrics: Boolean,
    staticPage: Boolean,
    fontSize: TextUnit,
    positionProvider: () -> Long,
    backdropNs: () -> Long,
    secVersion: Long,
    /** The line being sung, read out by TalkBack (the whole song for static lyrics). */
    description: String,
    controls: Boolean,
    open: Float,
    lyricAlpha: Float,
    rotaryActive: () -> Boolean,
    onControls: (Boolean) -> Unit,
    /** A touch on the transport restarts its nine-second auto-close. */
    onInteract: () -> Unit,
    onOpenSettings: () -> Unit,
    /** A sideways swipe on the first page leaves the app. */
    onDismiss: () -> Unit,
    onSongPage: () -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val dismissPx = with(LocalDensity.current) { DISMISS_SWIPE_DP.dp.toPx() }
    // "Ask the phone again" says it's asking for a few seconds, instead of silence.
    var askNote by remember { mutableStateOf<String?>(null) }
    // Once, on the first synced lyrics: what a tap and a long press do.
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(showsLyrics) {
        hint = showsLyrics && !settings.hinted
        if (hint) {
            delay(HINT_MS)
            settings.hinted = true
            hint = false
        }
    }
    // Opening mid-song, a new song, or waking: the words ease up from dim rather than popping in.
    val entering = remember { Animatable(ENTER_FROM) }
    LaunchedEffect(layout) {
        if (settings.reducedMotion) return@LaunchedEffect entering.snapTo(1f)
        entering.snapTo(ENTER_FROM)
        entering.animateTo(1f, tween(ENTER_MS))
    }
    LaunchedEffect(askNote) {
        if (askNote != null) {
            delay(5_000)
            askNote = null
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(WearColors.Background)
            // The canvas draws the words, so the screen reader gets the sung line as text.
            .semantics {
                contentDescription = description
                // What the gestures do, for a screen reader that can't make them.
                customActions = listOf(
                    CustomAccessibilityAction("Show controls") { onControls(true); true },
                    CustomAccessibilityAction("Open song page") { onSongPage(); true },
                    CustomAccessibilityAction("Open settings") { onOpenSettings(); true },
                )
            }
            .pointerInput(showsLyrics, staticPage, onOpenSettings) {
                detectTapGestures(
                    onTap = { if (showsLyrics || staticPage) onControls(!controls) },
                    onLongPress = { onOpenSettings() },
                )
            }
            // A rightward swipe on the first page goes nowhere in the pager (leftward is the
            // song page), so it can leave the app instead. Vertical drags stay with the lyrics
            // (browsing) and the static page (scrolling), and an open transport owns its swipes.
            .pointerInput(showsLyrics, staticPage, controls, onDismiss, dismissPx) {
                if (showsLyrics && !staticPage && !controls) {
                    // Only a rightward drag is claimed: consuming a leftward one would keep the
                    // pager from ever turning to the song page.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var dragX = 0f
                        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            if (over > 0f) {
                                dragX = over
                                change.consume()
                            }
                        } ?: return@awaitEachGesture
                        val lifted = horizontalDrag(start.id) { change ->
                            dragX += change.positionChange().x
                            change.consume()
                        }
                        if (lifted && dragX > dismissPx) onDismiss()
                    }
                }
            },
    ) {
        ScreenBackdrop(state, repository, settings, backdropNs)
        when {
            showsLyrics && timeline != null && layout != null -> LyricsCanvas(
                layout = layout,
                timeline = timeline,
                fontSize = fontSize,
                accent = LocalAccent.current,
                effectLevel = settings.shownEffects.let { if (settings.powerMode.halos || it != EffectLevel.Full) it else EffectLevel.Lite },
                motionStyle = settings.motionStyle,
                alignment = settings.alignment,
                lineSpacing = settings.lineSpacing,
                lineWidth = settings.lineWidth,
                linesShown = settings.linesShown,
                interludeDots = settings.interludeDots,
                romanization = settings.romanizationMode,
                translation = settings.translationMode,
                backgroundVocals = settings.backgroundVocals,
                glow = settings.glow,
                distanceBlur = settings.distanceBlur,
                fadePrevious = settings.fadePrevious,
                frame = frame,
                positionProvider = positionProvider,
                visible = lyricAlpha > 0.01f,
                tapToSeek = settings.tapToSeek,
                onSeek = { target -> if (settings.tapToSeek) repository.seekTo(target) },
                onTap = { onControls(true) },
                onLongPress = onOpenSettings,
                rotaryActive = rotaryActive,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // Read here for the frame's tick, so a fade redraws the layer alone.
                    frame.posesVersion
                    alpha = lyricAlpha * entering.value * (LyricsFrame.CUT_FROM + (1f - LyricsFrame.CUT_FROM) * frame.appearing)
                },
            )
            staticPage && timeline != null -> StaticLyrics(
                timeline = timeline,
                fontSize = fontSize,
                alignment = settings.alignment,
                lineSpacing = settings.lineSpacing,
                romanization = settings.romanizationMode,
                translation = settings.translationMode,
                backgroundVocals = settings.backgroundVocals,
                accent = LocalAccent.current,
                diameterDp = metrics.diameterDp,
                fontFamily = lyricsFontFamily(settings),
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = lyricAlpha },
            )
            else -> Notice(
                state, ambient = false, metrics, askNote, onboarded = settings.onboarded,
                onAsk = {
                    askNote = if (state.connected) "Asking the phone…" else "Looking for the phone…"
                    repository.askAgain()
                },
                onDemo = if (BuildConfig.DEMO) ({ repository.startDemo() }) else null,
                onDemoStatic = if (BuildConfig.DEMO) ({ repository.startDemo(static = true) }) else null,
            )
        }
        if (controls || open > 0.01f) {
            Player(
                state = state,
                repository = repository,
                settings = settings,
                metrics = metrics,
                frame = frame,
                overlay = true,
                open = open,
                haptics = settings.haptics,
                secVersion = secVersion,
                onDone = { onControls(false) },
                onInteract = onInteract,
                onSettings = onOpenSettings,
                preview = previewOf(timeline, settings),
            )
        } else {
            TimeText(modifier = Modifier.align(Alignment.TopCenter))
            if (state.track != null && state.clock?.playing == false) {
                Icon(
                    com.tx24.spicyplayer.wear.ui.theme.TransportIcons.Pause,
                    contentDescription = "Paused",
                    tint = Ink.Neutral.tertiary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = metrics.safeTopDp.dp * 1.15f, end = metrics.diameterDp.dp * 0.14f)
                        .size(width = 8.dp, height = 10.dp),
                )
            }
            // A failed command says so, briefly, instead of failing silently.
            val error = state.commandError
            val feel = LocalHapticFeedback.current
            LaunchedEffect(error) {
                if (error != null) {
                    if (settings.haptics) feel.performHapticFeedback(WatchHaptics.Refused)
                    delay(4_000)
                    repository.clearCommandError()
                }
            }
            // Lyrics kept from before the phone went: say so, rather than pass them off as live.
            val lost = !state.connected && state.source == WatchSource.PHONE && !repository.demo &&
                (showsLyrics || staticPage)
            val clock = state.clock
            val note = error ?: if (lost) {
                "Phone not connected" + clock?.let { " \u00b7 synced ${WearNotices.ago(System.currentTimeMillis() - it.phoneWallMs)}" }.orEmpty()
            } else if (hint) "Tap a line to play from it. Hold for settings." else null
            if (note != null) Pill(note, metrics, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** A short note over the bottom of the screen, clear of the rim, read out as it appears. */
@Composable
private fun Pill(text: String, metrics: com.tx24.spicyplayer.wear.ui.theme.WatchMetrics, modifier: Modifier) {
    Text(
        text = text,
        style = SpicyText.Footnote.copy(color = Ink.Neutral.primary, textAlign = TextAlign.Center),
        maxLines = 2,
        modifier = modifier
            .padding(horizontal = metrics.diameterDp.dp * 0.18f, vertical = metrics.diameterDp.dp * 0.085f)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
            .glassPill()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** How finely the lyrics are timed, as the song page says it. */
internal fun timingLabel(type: WearSyncType): String = when (type) {
    WearSyncType.SYLLABLE -> "Word synced"
    WearSyncType.LINE -> "Line synced"
    WearSyncType.STATIC -> "No timing"
}

/** The lyric line at a position in the song, with its place in the list, for scrubbing. */
private fun previewOf(timeline: WearTimeline?, settings: WearSettings): (Long) -> Pair<Int, String>? = { positionMs ->
    val index = timeline?.takeIf { it.synced }?.activeIndex(positionMs) ?: -1
    (timeline?.rows?.getOrNull(index) as? WearTimeline.Vocal)?.let {
        index to it.lead.displayText(
            replaceTranslation = settings.translationMode == TranslationMode.Replace,
            replaceRomanization = settings.romanizationMode == RomanizationMode.Replace,
        )
    }
}

/** How far ambient text is moved to spare the screen (see [com.tx24.spicyplayer.wear.anim.AmbientShift]), in dp. */
internal val LocalAmbientShift = compositionLocalOf { 0 to 0 }

/** Ambient mode: the line being sung and the time, plain on black, or why there is no line. */
@Composable
private fun AmbientScreen(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    metrics: com.tx24.spicyplayer.wear.ui.theme.WatchMetrics,
    /** The song's lyrics where there are some to show. */
    timeline: WearTimeline?,
    positionProvider: () -> Long,
    /** The line being sung; changing it is what draws the next one. */
    description: String,
) {
    val (x, y) = LocalAmbientShift.current
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .offset(x.dp, y.dp)
            .semantics { contentDescription = description },
    ) {
        if (timeline != null) AmbientLine(timeline, positionProvider(), metrics, settings)
        else Notice(state, ambient = true, metrics, askNote = null, onboarded = settings.onboarded, onAsk = { repository.askAgain() })
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}

/** The line being sung, plain white on black, for ambient mode. */
@Composable
private fun AmbientLine(
    timeline: WearTimeline,
    positionMs: Long,
    metrics: com.tx24.spicyplayer.wear.ui.theme.WatchMetrics,
    settings: WearSettings,
) {
    // Lyrics with no timing have no line being sung: ambient shows the song's first line.
    val row = if (timeline.synced) {
        timeline.rows.getOrNull(timeline.activeIndex(positionMs)) as? WearTimeline.Vocal
    } else {
        timeline.rows.filterIsInstance<WearTimeline.Vocal>().firstOrNull()
    }
    // The same text the lyrics screen draws, translation included when it replaces.
    val text = row?.lead?.displayText(
        replaceTranslation = settings.translationMode == TranslationMode.Replace,
        replaceRomanization = settings.romanizationMode == RomanizationMode.Replace,
    ).orEmpty()
    Column(
        Modifier.fillMaxSize().padding(horizontal = metrics.diameterDp.dp * 0.105f),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text.ifEmpty { "Spicy Lyrics" },
            color = Color.White,
            fontFamily = LyricsFont,
            fontSize = metrics.ambientSp.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            lineHeight = metrics.ambientSp.sp * 1.14f,
        )
    }
}

/** The song page: cover, names, transport and where it is. */
@Composable
private fun SongPage(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    backdropNs: () -> Long,
    secVersion: Long,
    onDone: () -> Unit,
    onSettings: () -> Unit,
    preview: (Long) -> Pair<Int, String>?,
    volumeStep: Int,
) {
    val metrics = LocalWatchMetrics.current
    Box(Modifier.fillMaxSize().background(WearColors.Background)) {
        ScreenBackdrop(state, repository, settings, backdropNs)
        Player(
            state = state,
            repository = repository,
            settings = settings,
            metrics = metrics,
            frame = frame,
            overlay = false,
            open = 1f,
            haptics = settings.haptics,
            secVersion = secVersion,
            onDone = onDone,
            onSettings = onSettings,
            preview = preview,
        )
        if (volumeStep != 0) {
            state.player?.volumeShare?.let { VolumeArc(it, Modifier.fillMaxSize()) }
            Pill(WearNotices.volume(state.player, up = volumeStep > 0), metrics, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The volume beside the crown, filling from the bottom up. The pill says it in words. */
@Composable
private fun VolumeArc(share: Float, modifier: Modifier) {
    val shown by animateFloatAsState(share, tween(120), label = "volume")
    Canvas(modifier) {
        val width = VOLUME_ARC_DP.dp.toPx()
        val inset = width / 2f + 1.dp.toPx()
        val arc = Size(size.width - inset * 2, size.height - inset * 2)
        fun side(sweep: Float, color: Color) = drawArc(
            color, startAngle = VOLUME_ARC_SWEEP / 2f, sweepAngle = -sweep, useCenter = false,
            topLeft = Offset(inset, inset), size = arc, style = Stroke(width, cap = StrokeCap.Round),
        )
        side(VOLUME_ARC_SWEEP, Color.White.copy(alpha = 0.22f))
        if (shown > 0.005f) side(VOLUME_ARC_SWEEP * shown, Color.White)
    }
}

/** Turns round the play button while the song is on its way; held still when less motion is asked for. */
@Composable
private fun BufferingArc(still: Boolean, modifier: Modifier) {
    val turn = if (still) 0f else {
        val spin = rememberInfiniteTransition(label = "buffering")
        spin.animateFloat(0f, 360f, infiniteRepeatable(tween(1_000, easing = LinearEasing)), label = "turn").value
    }
    Canvas(modifier.semantics { contentDescription = "Buffering"; liveRegion = LiveRegionMode.Polite }) {
        val width = 2.dp.toPx()
        val side = size.minDimension - width
        drawArc(
            Color.White.copy(alpha = 0.7f), startAngle = turn, sweepAngle = 80f, useCenter = false,
            topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f), size = Size(side, side),
            style = Stroke(width, cap = StrokeCap.Round),
        )
    }
}

/**
 * The player, in the phone's look: a white progress ring round the screen on a faint track, the
 * song's names in white ink, the phone's bare white transport glyphs, and glass for the settings
 * button and the sync nudge. Dragging round the ring seeks, thickening it while it moves; a tap
 * on the dark space closes it.
 *
 * The same view is the transport over the lyrics ([overlay]) and the second page, so the two can't
 * drift apart. The ring reads the frame clock's tick inside its draw block, so it moves with the
 * lyrics and recomposes nothing per frame; the times update once a second.
 */
@Composable
private fun Player(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    metrics: com.tx24.spicyplayer.wear.ui.theme.WatchMetrics,
    frame: LyricsFrame,
    overlay: Boolean,
    open: Float,
    haptics: Boolean,
    secVersion: Long,
    onDone: () -> Unit,
    onInteract: () -> Unit = {},
    onSettings: () -> Unit,
    preview: (Long) -> Pair<Int, String>?,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    fun tap() { if (haptics) haptic.performHapticFeedback(WatchHaptics.Confirm) }
    val ink = Ink.Neutral
    // Waiting for sound the song still counts as playing: a tap on the button pauses it.
    val buffering = state.player?.buffering == true
    val playing = state.clock?.playing == true || buffering
    // A moment's wait, as at every skip, isn't worth a sign.
    var waiting by remember { mutableStateOf(false) }
    LaunchedEffect(buffering) {
        if (buffering) delay(BUFFERING_AFTER_MS)
        waiting = buffering
    }
    // With no song there is nothing for the transport to act on.
    val controllable = state.track != null
    val canSeek = state.clock?.canSeek == true
    val duration = state.track?.durationMs ?: 0L
    val ringInsetPx = with(density) { metrics.ringInsetDp.dp.toPx() }
    // Where the finger has dragged the ring to, until it lets go.
    var scrubbing by remember { mutableStateOf<Float?>(null) }
    // The line the finger is over, with a soft tick as it crosses into the next.
    val scrubLine = scrubbing?.let { preview((it.coerceIn(0f, 1f) * duration).toLong()) }
    LaunchedEffect(scrubLine?.first) {
        if (scrubLine != null && haptics) haptic.performHapticFeedback(WatchHaptics.Line)
    }
    val ringEase = remember { RingEase() }
    // The times under the transport: elapsed and length, or elapsed and what's left.
    var showRemaining by remember { mutableStateOf(false) }
    // The ring thickens while it's dragged, as the phone's timeline does.
    val ringDp by animateFloatAsState(
        if (scrubbing != null) RING_DRAGGING_DP else RING_DP,
        tween(280, easing = SpicyEase.Overshoot), label = "ring",
    )
    // The skips move on and play turns into pause, as on the phone.
    val scope = rememberCoroutineScope()
    val previousMove = remember { Animatable(0f) }
    val nextMove = remember { Animatable(0f) }
    fun moveOn(glyph: Animatable<Float, AnimationVector1D>) = scope.launch {
        glyph.snapTo(0f)
        glyph.animateTo(1f, tween(SKIP_MOVE_MS, easing = FastOutSlowInEasing))
        glyph.snapTo(0f)
    }
    val pause by animateFloatAsState(
        if (playing) 1f else 0f,
        tween(MORPH_MS, easing = FastOutSlowInEasing), label = "playPause",
    )
    val previousGlyph = remember { SkipGlyph { previousMove.value } }
    val nextGlyph = remember { SkipGlyph { nextMove.value } }
    val playGlyph = remember { PlayPauseGlyph { pause } }
    val d = metrics.diameterDp.dp
    // The controls share one circle: past this, a large system font would push them off it, and
    // a small watch has no room to grow at all.
    val small = metrics.diameterDp < SMALL_WATCH_DP
    val fitted = Density(density.density, density.fontScale.coerceAtMost(if (small) 1f else PLAYER_MAX_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides fitted) { Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (overlay) 0.62f else 0f))
            .graphicsLayer {
                alpha = open
                val s = 0.9f + 0.1f * open
                scaleX = s
                scaleY = s
            }
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDone() }, onLongPress = { onSettings() })
            },
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics {
                    if (duration <= 0L) return@semantics
                    val at = repository.clock.positionAt(SystemClock.elapsedRealtime()).coerceIn(0L, duration)
                    contentDescription = "Song position"
                    stateDescription = "${time(at.toFloat())} of ${time(duration.toFloat())}"
                    progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat() / duration, 0f..1f)
                    if (canSeek) setProgress { to ->
                        repository.seekTo((to.coerceIn(0f, 1f) * duration).toLong())
                        true
                    }
                }
                .pointerInput(duration, canSeek) {
                    if (duration <= 0L || !canSeek) return@pointerInput
                    fun angleAt(position: Offset): Float {
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val dx = position.x - centre.x
                        val dy = position.y - centre.y
                        // -90° is the top, and the song plays clockwise from there.
                        val degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                        return ((degrees + 360f) % 360f) / 360f
                    }
                    // Only a touch on the ring itself scrubs: taps around it belong to the
                    // buttons, and a finger in the middle is the play button's.
                    fun onRing(position: Offset): Boolean {
                        if (position.y > size.height * BOTTOM_BUTTONS) return false
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        val radius = minOf(size.width, size.height) / 2f - ringInsetPx
                        val distance = (position - centre).getDistance()
                        return kotlin.math.abs(distance - radius) <= RING_GRAB.toPx()
                    }
                    // A gesture handler that only claims a touch beginning on the ring: one that
                    // covers the screen would take the buttons and the pages behind with it.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!onRing(down.position)) return@awaitEachGesture
                        down.consume()
                        var at = angleAt(down.position)
                        var moved = 0f
                        scrubbing = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            moved += (change.position - change.previousPosition).getDistance()
                            // A finger that has travelled is scrubbing; one that hasn't is a tap.
                            if (moved < SCRUB_SLOP.toPx()) continue
                            onInteract()
                            scrubbing = at
                            val raw = angleAt(change.position)
                            // Crossing the top: follow the short way round.
                            if (raw - at > 0.5f) at -= 1f else if (at - raw > 0.5f) at += 1f
                            at = raw + (at - raw)
                            scrubbing = at
                        }
                        val target = scrubbing
                        scrubbing = null
                        when {
                            // A tap on the ring closes it, as a tap anywhere else does.
                            moved < SCRUB_SLOP.toPx() -> onDone()
                            target != null -> {
                                tap()
                                // Scrubbed against the whole song: the clock follows the phone's seek.
                                repository.seekTo((target * duration).toLong().coerceIn(0L, duration))
                            }
                        }
                    }
                },
        ) {
            // Read in the draw block: the ring redraws every frame the page's clock ticks,
            // without the transport recomposing per frame.
            frame.posesVersion
            val progress = if (duration > 0L) {
                (repository.clock.positionAt(SystemClock.elapsedRealtime()).toFloat() / duration).coerceIn(0f, 1f)
            } else 0f
            val shown = (scrubbing?.let { ringEase.snap(it.coerceIn(0f, 1f)) }
                ?: ringEase.value(progress, SystemClock.elapsedRealtime())).coerceIn(0f, 1f)
            val radius = size.minDimension / 2f - ringInsetPx
            val width = ringDp.dp.toPx()
            // The phone's timeline: a faint track with a 1px edge, the progress in white.
            drawCircle(color = Color.Black.copy(alpha = 0.25f), radius = radius, style = Stroke(width))
            drawCircle(color = Color.White.copy(alpha = 0.16f), radius = radius, style = Stroke(width))
            if (shown > 0f) {
                drawArc(
                    color = ink.fill,
                    startAngle = -90f,
                    sweepAngle = 360f * shown,
                    useCenter = false,
                    topLeft = Offset(size.width / 2f - radius, size.height / 2f - radius),
                    size = Size(radius * 2, radius * 2),
                    style = Stroke(width, cap = StrokeCap.Round),
                )
            }
            // The finger's mark on the ring while it moves.
            if (scrubbing != null) {
                val angle = Math.toRadians((-90f + 360f * shown).toDouble())
                val dot = Offset(
                    size.width / 2f + (radius * cos(angle)).toFloat(),
                    size.height / 2f + (radius * sin(angle)).toFloat(),
                )
                drawCircle(color = Color.White, radius = width * 1.1f, center = dot)
            }
        }
        // A soft pool of shade behind the words and controls, so they read over the background
        // instead of relying on whatever colour happens to be behind them.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.5f), Color.Black.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.minDimension * 0.5f,
                ),
            )
        }
        // One centred stack inside the ring, in the phone's order: settings, the song's names,
        // the transport with the times under it, and the sync nudge. Every size is a share of
        // the screen, so the stack fits the same circle on a small watch as on a big one.
        Column(
            Modifier
                .align(Alignment.Center)
                .width(d * 0.70f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(d * 0.06f)) {
                GlassButton(onClick = { onInteract(); onSettings() }, contentDescription = "Settings", size = d * 0.105f) {
                    Icon(Glyphs.Settings, contentDescription = null, tint = ink.secondary, modifier = Modifier.size(d * 0.052f))
                }
                if (!overlay && state.source == WatchSource.PHONE) {
                    GlassButton(onClick = { tap(); repository.command(WearCommandType.OPEN_ON_PHONE) }, contentDescription = "Open on phone", size = d * 0.105f) {
                        Icon(Glyphs.Phone, contentDescription = null, tint = ink.secondary, modifier = Modifier.size(d * 0.052f))
                    }
                }
            }
            Spacer(Modifier.height(d * 0.03f))
            // Two lines at most, so a long name wraps into view instead of being cut mid-word.
            Text(
                // While the ring is dragged, where it is and the line sung there stand in for the names.
                text = scrubbing?.let { time(it.coerceIn(0f, 1f) * duration) }
                    ?: state.track?.title.orEmpty().ifEmpty { "Nothing playing" },
                style = SpicyText.Title.copy(
                    color = ink.primary,
                    fontSize = (16f * metrics.scale).sp,
                    lineHeight = (18.5f * metrics.scale).sp,
                    letterSpacing = (-0.01).em,
                    textAlign = TextAlign.Center,
                ),
                maxLines = if (small) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            val artist = scrubLine?.second ?: state.track?.artist.orEmpty().ifEmpty { state.track?.playerName.orEmpty() }
            if (artist.isNotEmpty()) {
                Text(
                    text = artist,
                    style = SpicyText.Caption.copy(
                        color = ink.secondary,
                        fontSize = (12.5f * metrics.scale).sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(d * 0.02f))
            // Play is the narrower glyph between the two skips, as on the phone; each gets an
            // equal share of the row as its touch area, so play sits on the screen's centre line.
            val skipWidth = d * 0.135f
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val slot = Modifier.weight(1f).height(metrics.touchDp.dp)
                TransportButton(
                    previousGlyph, skipWidth, SKIP_ASPECT, "Previous", slot, rotate = true, haptics = haptics, enabled = controllable,
                ) {
                    moveOn(previousMove)
                    onInteract()
                    repository.command(WearCommandType.PREVIOUS)
                }
                Box(slot, contentAlignment = Alignment.Center) {
                    if (waiting) BufferingArc(still = settings.reducedMotion, Modifier.size(minOf(metrics.touchDp.dp, d * 0.2f)))
                    TransportButton(
                        playGlyph, skipWidth * (9.25f / 12f), PAUSE_ASPECT,
                        (if (playing) "Pause" else "Play") + state.track?.playerName?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty(),
                        Modifier.fillMaxSize(), haptics = haptics, enabled = controllable,
                    ) {
                        onInteract()
                        repository.command(WearCommandType.PLAY_PAUSE)
                    }
                }
                TransportButton(
                    nextGlyph, skipWidth, SKIP_ASPECT, "Next", slot, haptics = haptics, enabled = controllable,
                ) {
                    moveOn(nextMove)
                    onInteract()
                    repository.command(WearCommandType.NEXT)
                }
            }
            // Where the song is, either end of the row as under the phone's timeline. Read once a
            // second ([secVersion] changes), so the text doesn't rebuild per frame.
            if (duration > 0L) {
                val currentMs = remember(secVersion, scrubbing, duration) {
                    val p = (repository.clock.positionAt(SystemClock.elapsedRealtime()).toFloat() / duration).coerceIn(0f, 1f)
                    ((scrubbing ?: p) * duration).toLong()
                }
                Row(
                    Modifier.width(d * 0.46f).clickable(onClickLabel = "Show time left or song length", role = Role.Button) {
                        showRemaining = !showRemaining
                        onInteract()
                    },
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val timeStyle = SpicyText.Time.copy(fontSize = (11.5f * metrics.scale).sp)
                    Text(time(currentMs.toFloat()), style = timeStyle.copy(color = if (scrubbing != null) ink.primary else ink.secondary), maxLines = 1)
                    Text(
                        if (showRemaining) "\u2212" + time((duration - currentMs).coerceAtLeast(0L).toFloat()) else time(duration.toFloat()),
                        style = timeStyle.copy(color = ink.tertiary), maxLines = 1,
                    )
                }
            }
            // On the song page: what the player has next, where it says.
            val next = if (overlay || small) null else WearNotices.next(state.player)
            if (next != null) {
                Text(
                    next,
                    style = SpicyText.Footnote.copy(color = ink.secondary, fontSize = (10f * metrics.scale).sp, textAlign = TextAlign.Center),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // On the song page: where the lyrics came from and how finely they're timed.
            // Only where there's room: a small watch keeps the controls and the nudge.
            val lyrics = state.lyrics?.takeIf {
                !overlay && !small && state.lyricsMatch && it.status == WearStatus.READY
            }
            if (lyrics != null) {
                Text(
                    listOfNotNull(lyrics.credit?.provider, timingLabel(lyrics.type)).joinToString(" \u00b7 "),
                    style = SpicyText.Footnote.copy(color = ink.tertiary, fontSize = (10f * metrics.scale).sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The sync nudge: the delay setting without opening the settings, in 50 ms taps,
            // shown only when the lyrics are word- or line-synced. One glass capsule, so the two
            // signs read as belonging to the value between them.
            val synced = state.lyricsMatch && state.lyrics?.status == WearStatus.READY &&
                state.lyrics?.type != WearSyncType.STATIC
            if (synced) {
                Spacer(Modifier.height(d * 0.025f))
                val delay = settings.delayMs
                Row(
                    Modifier
                        .height(d * 0.11f)
                        .glassPill(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NudgeSide(Glyphs.Minus, "Lyrics earlier", d) {
                        tap()
                        onInteract()
                        settings.delayMs = (settings.delayMs - 50).coerceAtLeast(-1_000)
                    }
                    Text(
                        if (delay == 0) "In sync" else "${if (delay > 0) "+" else "−"}${kotlin.math.abs(delay)} ms",
                        style = SpicyText.Time.copy(
                            color = if (delay == 0) ink.secondary else ink.primary,
                            fontSize = (11.5f * metrics.scale).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                        modifier = Modifier.width(d * 0.21f),
                    )
                    NudgeSide(Glyphs.Plus, "Lyrics later", d) {
                        tap()
                        onInteract()
                        settings.delayMs = (settings.delayMs + 50).coerceAtMost(1_000)
                    }
                }
            }
        }
    } }
}

/** One end of the sync capsule: a sign that brightens while held. */
@Composable
private fun NudgeSide(
    glyph: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    d: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxHeight()
            .width(d * 0.12f)
            .clip(CircleShape)
            .background(if (pressed) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(interactionSource = press, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(glyph, contentDescription = description, tint = Ink.Neutral.primary, modifier = Modifier.size(d * 0.05f)) }
}

/** What the screen says when there are no lyrics to show. */
@Composable
private fun Notice(
    state: WatchRepository.State,
    ambient: Boolean,
    metrics: com.tx24.spicyplayer.wear.ui.theme.WatchMetrics,
    askNote: String?,
    onboarded: Boolean,
    onAsk: () -> Unit,
    onDemo: (() -> Unit)? = null,
    onDemoStatic: (() -> Unit)? = null,
) {
    val track = state.track
    val failure = state.lyrics?.failure
    val (title, body) = when {
        state.phoneOff -> WearNotices.switchedOff
        state.lyrics?.status == WearStatus.NO_ACCESS -> WearNotice(
            "Allow notification access", "Let Spicy Lyrics on your phone see what's playing, then the lyrics come here.",
        )
        // The first run, before any song: the three things it takes, ticked off as they happen.
        track == null && !onboarded -> WearNotice(
            "Getting started",
            listOf(
                state.connected to "Open Spicy Lyrics on your phone",
                (state.phoneProtocol != null) to "Allow it notification access",
                false to "Play something",
            ).joinToString("\n") { (done, step) -> (if (done) "\u2713 " else "\u25cb ") + step },
        )
        track == null && !state.connected -> WearNotice(
            "No phone yet",
            if (state.phoneKnown) {
                "The phone app is there but isn't answering. Open it once, then tap Ask again."
            } else {
                "Open Spicy Lyrics on your phone. Both apps must be the same build."
            },
        )
        // An app too old to talk in full says so before anything else waits on it.
        track == null && WearNotices.version(state.phoneProtocol) != null -> WearNotices.version(state.phoneProtocol)!!
        // The phone's player has gone, whatever was last on it.
        track == null || state.lyrics?.status == WearStatus.WAITING ->
            WearNotice("Play something", "The lyrics follow whatever plays on your phone.")
        state.lyrics?.status == WearStatus.NO_SONG_INFO -> WearNotices.of(WearFailure(WearFailureReason.UNKNOWN_TRACK))
        state.lyrics == null || state.lyrics?.status == WearStatus.LOOKING -> WearNotice(
            "Looking for lyrics",
            listOfNotNull(track.title, state.progress?.let(WearNotices::progress)).joinToString("\n"),
        )
        !state.lyricsMatch -> WearNotice("Getting the lyrics", track.title)
        state.lyrics?.status == WearStatus.NO_LYRICS -> WearNotices.noLyrics(track.title, track.artist)
        // The phone says why.
        failure != null -> WearNotices.of(failure)
        // The watch's own song with no phone app to ask: waiting longer won't help.
        state.lyrics?.status == WearStatus.FAILED && !state.connected -> WearNotice(
            "No phone app to ask", "Install the same build of Spicy Lyrics on your phone, then tap Ask again.",
        )
        state.lyrics?.status == WearStatus.FAILED -> WearNotice("Couldn't load the lyrics", "Tap Ask again, or open Spicy Lyrics on your phone.")
        state.lyrics?.type == WearSyncType.STATIC -> WearNotice("These lyrics have no timing", track.title)
        else -> WearNotice("Play something", "")
    }
    val ink = Ink.Neutral
    // Centred in the screen below the clock, and scrollable when it's taller than a small
    // screen: the column is at least the screen's height, so short text sits in the middle.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxHeight
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screen)
                .padding(
                    start = metrics.diameterDp.dp * 0.12f,
                    end = metrics.diameterDp.dp * 0.12f,
                    top = metrics.safeTopDp.dp * 0.8f,
                    bottom = metrics.diameterDp.dp * 0.12f,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // The logo's note and sparkles, as over the phone's own screens.
            Icon(
                androidx.compose.ui.res.painterResource(com.tx24.spicyplayer.wear.R.drawable.app_glyph),
                contentDescription = null,
                tint = ink.tertiary,
                modifier = Modifier.width(metrics.diameterDp.dp * 0.085f).aspectRatio(58.17f / 54.92f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = SpicyText.Headline.copy(color = ink.primary, textAlign = TextAlign.Center),
            )
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = body,
                    style = SpicyText.Footnote.copy(
                        color = if (ambient) Color.White.copy(alpha = 0.6f) else ink.secondary,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
            if (askNote != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = askNote,
                    style = SpicyText.Footnote.copy(color = ink.tertiary, textAlign = TextAlign.Center),
                )
            }
            if (!ambient) {
                Spacer(Modifier.height(8.dp))
                // Ask is the one button; the debug builds' demos are quiet links under it.
                SpicyButton("Ask again", onClick = onAsk, primary = true, small = true)
                if (onDemo != null || onDemoStatic != null) {
                    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        onDemo?.let { QuietLink("Demo song", it) }
                        onDemoStatic?.let { QuietLink("Demo, no timing", it) }
                    }
                }
            }
        }
    }
}

/** A link in small dim text, with room around it to tap. */
@Composable
private fun QuietLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = SpicyText.Footnote.copy(color = Ink.Neutral.tertiary),
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp),
    )
}

/**
 * The screen's background, of the style the watch is set to: the phone's Kawarp still set flowing
 * again, the cover itself, the song's colours, or nothing. Its clock is the page's frame loop.
 */
@Composable
private fun ScreenBackdrop(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    timeNs: () -> Long,
) {
    val backdrop = remember(state.backdrop) { state.backdrop?.asImageBitmap() }
    val cover = remember(state.cover) { state.cover?.asImageBitmap() }
    SongBackdrop(
        style = settings.background,
        backdrop = backdrop,
        cover = cover,
        accent = LocalAccent.current,
        motion = settings.shownMotion,
        dim = settings.backgroundDim.alpha,
        timeNs = timeNs,
        music = remember(state.energy, state.clock?.playing) {
            val energy = state.energy
            BackdropMusic(playing = state.clock?.playing == true, energy = energy?.let { SongEnergy { t -> it.at((t * 1_000f).toLong()) } })
        },
        positionSeconds = { repository.clock.positionAt(SystemClock.elapsedRealtime()) / 1_000f },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Where the song is on the watch: the watch's own clock, from the phone's last position. */
internal fun currentPosition(repository: WatchRepository, settings: WearSettings): Long {
    return (repository.clock.positionAt(SystemClock.elapsedRealtime()) - settings.delayMs).coerceAtLeast(0L)
}

private fun time(ms: Float): String {
    val total = (ms / 1000).toInt().coerceAtLeast(0)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

/** How far from the ring a touch still counts as grabbing it. */
private val RING_GRAB = 26.dp
/** How far a finger has to travel on the ring before it's a scrub rather than a tap. */
private val SCRUB_SLOP = 8.dp
/** The ring's width, and while it's dragged. */
private const val RING_DP = 4f
private const val RING_DRAGGING_DP = 6.5f
/** How long a skip glyph takes to move on, and play to turn into pause. */
private const val SKIP_MOVE_MS = 420
private const val MORPH_MS = 260
private const val SKIP_ASPECT = 35f / 20f
private const val PAUSE_ASPECT = 15f / 20f
/** Below this share of the height the ring's own buttons sit, so the ring leaves their taps. */
private const val BOTTOM_BUTTONS = 0.80f
/** A display frame a little early still counts for the background's turn. */
private const val FRAME_SLACK_NS = 2_000_000L
/** Dimmed on the wrist the screen shows one line, so it only has to be read a few times a second. */
private const val AMBIENT_STEP_MS = 250L
/** How dim the words start, and how long they take to come up. */
private const val ENTER_FROM = 0.25f
private const val ENTER_MS = 300
private const val HINT_MS = 5_000L
/** How long the song has to be on its way before the play button says so. */
private const val BUFFERING_AFTER_MS = 400L
private const val VOLUME_ARC_DP = 5f
private const val VOLUME_ARC_SWEEP = 70f
private const val PLAYER_MAX_FONT_SCALE = 1.15f
/** Below this the player has no room for a second title line, the source or a larger font. */
private const val SMALL_WATCH_DP = 210
/** A rightward swipe this far on the lyrics page dismisses the app. */
private const val DISMISS_SWIPE_DP = 56f
