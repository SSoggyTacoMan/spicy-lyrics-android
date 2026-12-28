package com.tx24.spicyplayer.wear.ui.lyrics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.TimeText
import com.tx24.spicyplayer.wear.anim.LoadingDots
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.CommandNote
import com.tx24.spicyplayer.wear.ui.BreathingDots
import com.tx24.spicyplayer.wear.ui.Notice
import com.tx24.spicyplayer.wear.ui.Pill
import com.tx24.spicyplayer.wear.ui.noticeFor
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.TransportIcons
import com.tx24.spicyplayer.wear.ui.theme.lyricsFontFamily
import kotlinx.coroutines.delay

/** What the page has to show for the song that's on. */
internal enum class LyricsKind { SYNCED, UNTIMED, NOTICE }

/**
 * The lyrics, with the song named over them for a moment and the next one along the bottom. The
 * last song's words stay and fade while the next song's are on their way; a notice comes up only
 * when that takes a while.
 */
@Composable
internal fun LyricsPage(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    stage: LyricsStage,
    frame: LyricsFrame,
    timeline: WearTimeline?,
    kind: LyricsKind,
    fontSize: TextUnit,
    position: () -> Long,
    /** The player is over the lyrics. */
    controls: Boolean,
    rotaryActive: () -> Boolean,
    onControls: () -> Unit,
    onOpenSettings: () -> Unit,
    /** A sideways swipe on the first page leaves the app. */
    onDismiss: () -> Unit,
    onPlayer: () -> Unit,
    onQueue: () -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val dismissPx = with(LocalDensity.current) { DISMISS_SWIPE_DP.dp.toPx() }
    val track = state.track
    // Once, on the first synced lyrics: what a tap and a long press do.
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(kind) {
        hint = kind == LyricsKind.SYNCED && !settings.hinted
        if (hint) {
            delay(HINT_MS)
            settings.hinted = true
            hint = false
        }
    }
    val measured = stage.measured
    val ready = kind == LyricsKind.SYNCED && measured != null && measured.song == state.lyrics?.key
    // "Try again" is answered at once: the dots are back for a moment, whatever comes of it.
    var retrying by remember { mutableStateOf(false) }
    LaunchedEffect(retrying) {
        if (retrying) {
            delay(RETRY_MS)
            retrying = false
        }
    }
    // The app opens before the song it kept has been read or the phone has answered: with no song yet,
    // that isn't a phone that's missing or a player that's silent. The first run says its steps at once.
    LaunchedEffect(Unit) {
        delay(SETTLED_AFTER_MS)
        stage.settled = true
    }
    val opening = track == null && !stage.settled && settings.onboarded && !state.phoneOff
    var stuck by remember { mutableStateOf(false) }
    val onItsWay = kind == LyricsKind.NOTICE && (retrying || opening || noticeFor(state, settings.onboarded) == null)
    LaunchedEffect(onItsWay, track?.key) {
        stuck = false
        if (onItsWay) {
            delay(LoadingDots.STUCK_AFTER_MS)
            stuck = true
        }
    }
    val message = if (kind == LyricsKind.NOTICE && !retrying && !opening) noticeFor(state, settings.onboarded, stuck) else null
    // Lyrics that are here but still being laid out count as on their way too.
    val loading = message == null && (kind == LyricsKind.NOTICE || kind == LyricsKind.SYNCED && !ready)
    val dots = remember { Animatable(0f) }
    LaunchedEffect(loading) {
        if (loading) {
            delay(LoadingDots.AFTER_MS)
            dots.animateTo(1f, tween(DOTS_IN_MS))
        } else {
            dots.animateTo(0f, tween(DOTS_OUT_MS))
        }
    }
    // The words ease in when they're ready and out when their song has gone.
    val words = remember { Animatable(0f) }
    var lit by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ready, measured?.key) {
        when {
            settings.reducedMotion -> words.snapTo(if (ready) 1f else 0f)
            !ready -> words.animateTo(0f, tween(LEAVE_MS))
            else -> {
                // A better source's lyrics for the same song only dip in passing.
                val from = if (lit == measured?.song) SWAP_FROM else ENTER_FROM
                lit = measured?.song
                if (words.value > from) words.snapTo(from)
                words.animateTo(1f, tween(ENTER_MS))
            }
        }
    }
    // Between songs a notice waits: the next song's lyrics are often a moment away.
    val notice = remember { Animatable(0f) }
    LaunchedEffect(message != null) {
        if (message == null) return@LaunchedEffect notice.snapTo(0f)
        if (track != null && notice.value == 0f) delay(NOTICE_AFTER_MS)
        notice.animateTo(1f, tween(ENTER_MS))
    }
    val uncovered by animateFloatAsState(if (controls) 0f else 1f, tween(180), label = "lyrics")
    val introducing = rememberIntroducing(stage, track?.key) && settings.songStrip
    // The song's name stands in the clock's place while it's up: a moment, or until its lyrics are here.
    val named = message == null && (introducing || loading && track != null && settings.songStrip)
    var nextNamed by remember { mutableStateOf(false) }
    // The lines behind a strip give way to it, rather than show in slices round it.
    val underTop = animateFloatAsState(if (named) 1f else 0f, tween(320), label = "underTop")
    val underFoot = animateFloatAsState(if (nextNamed) 1f else 0f, tween(320), label = "underFoot")
    Box(
        Modifier
            .fillMaxSize()
            // The canvas draws the words, so the screen reader gets the sung line as text.
            .semantics {
                contentDescription = stage.clock.sungLine.value
                // What the gestures do, for a screen reader that can't make them.
                customActions = listOf(
                    CustomAccessibilityAction("Show controls") { onControls(); true },
                    CustomAccessibilityAction("Open player") { onPlayer(); true },
                    CustomAccessibilityAction("Open settings") { onOpenSettings(); true },
                )
            }
            .pointerInput(message != null, onOpenSettings) {
                detectTapGestures(
                    onTap = { if (message == null) onControls() },
                    onLongPress = { onOpenSettings() },
                )
            }
            // A rightward swipe on the first page goes nowhere in the pager (leftward is the
            // player), so it can leave the app instead. Vertical drags stay with the lyrics
            // (browsing) and the static page (scrolling), and an open player owns its swipes.
            .pointerInput(controls, onDismiss, dismissPx) {
                if (!controls) {
                    // Only a rightward drag is claimed: consuming a leftward one would keep the
                    // pager from ever turning to the player.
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
        if (measured != null && (ready || words.value > 0f)) LyricsCanvas(
            layout = measured.layout,
            timeline = measured.timeline,
            accent = LocalAccent.current,
            effectLevel = settings.shownEffects.let { if (settings.powerMode.halos || it != EffectLevel.Full) it else EffectLevel.Lite },
            motionStyle = settings.motionStyle,
            alignment = settings.alignment,
            linesShown = settings.linesShown,
            glow = settings.glow,
            distanceBlur = settings.distanceBlur,
            fadePrevious = settings.fadePrevious,
            frame = frame,
            positionProvider = position,
            visible = uncovered > 0.01f,
            tapToSeek = settings.tapToSeek && ready,
            onSeek = repository::seekTo,
            onTap = onControls,
            onLongPress = onOpenSettings,
            rotaryActive = rotaryActive,
            strips = { underTop.value to underFoot.value },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                // The canvas fades its own edges, which needs a layer of its own.
                compositingStrategy = CompositingStrategy.Offscreen
                // Read here for the frame's tick, so a fade redraws the layer alone.
                frame.posesVersion
                alpha = uncovered * words.value * (LyricsFrame.CUT_FROM + (1f - LyricsFrame.CUT_FROM) * frame.appearing)
            },
        )
        if (kind == LyricsKind.UNTIMED && timeline != null) StaticLyrics(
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
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = uncovered },
        )
        if (dots.value > 0f) BreathingDots(
            fontSize, still = settings.reducedMotion,
            Modifier.fillMaxSize().graphicsLayer { alpha = dots.value * uncovered },
        )
        if (message != null) Box(Modifier.fillMaxSize().graphicsLayer { alpha = notice.value * uncovered }) {
            Notice(message, ambient = false, metrics) {
                retrying = true
                repository.askAgain()
            }
        }
        if (controls) return@Box
        val time by animateFloatAsState(if (named) 0f else 1f, tween(260), label = "time")
        TimeText(modifier = Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = time })
        SongStrip(state, named, onPlayer, Modifier.align(Alignment.TopCenter))
        if (message == null && track != null && state.clock?.playing == false) Icon(
            TransportIcons.Pause,
            contentDescription = "Paused",
            tint = Ink.Neutral.tertiary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = metrics.safeTopDp.dp * 1.15f, end = metrics.diameterDp.dp * 0.14f)
                .size(width = 8.dp, height = 10.dp),
        )
        // Lyrics kept from before the phone went: say so, rather than pass them off as live. Not at
        // once: the app opens before it has heard from the phone, and a link drops for a moment.
        val away = !state.connected && state.source == WatchSource.PHONE && !repository.demo && kind != LyricsKind.NOTICE
        var lost by remember { mutableStateOf(false) }
        LaunchedEffect(away) {
            lost = false
            if (!away) return@LaunchedEffect
            delay(LOST_AFTER_MS)
            lost = true
        }
        val note = when {
            lost -> WearNotices.away(state.clock?.let { System.currentTimeMillis() - it.phoneWallMs })
            hint -> "Tap a line to play from it. Hold for settings."
            else -> null
        }
        val bottom = Modifier.align(Alignment.BottomCenter)
        NextStrip(
            state, stage.clock, settings.nextStrip && kind != LyricsKind.NOTICE && note == null && state.commandError == null,
            introducing, position, onShown = { nextNamed = it }, onOpen = onQueue, modifier = bottom,
        )
        if (note != null && state.commandError == null) Pill(note, bottom)
        CommandNote(state, repository, settings.haptics, bottom)
    }
}

/** How dim the words start, and how long they take to come up and to leave. */
private const val ENTER_FROM = 0.15f
private const val ENTER_MS = 320
private const val LEAVE_MS = 360
/** Where the words dip to when the song's lyrics are swapped for better ones. */
private const val SWAP_FROM = 0.6f
private const val DOTS_IN_MS = 420
private const val DOTS_OUT_MS = 180
/** How long a new song's notice waits before it's shown. */
private const val NOTICE_AFTER_MS = 900L
/** How long "Try again" shows the dots, whatever is heard meanwhile. */
private const val RETRY_MS = 4_000L
private const val HINT_MS = 5_000L
private const val SETTLED_AFTER_MS = 4_000L
/** How long the phone is out of reach before the lyrics say so. */
private const val LOST_AFTER_MS = 8_000L
/** A rightward swipe this far on the lyrics page dismisses the app. */
private const val DISMISS_SWIPE_DP = 56f
