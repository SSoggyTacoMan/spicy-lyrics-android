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
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.CommandNote
import com.tx24.spicyplayer.wear.ui.Notice
import com.tx24.spicyplayer.wear.ui.Pill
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
    // "Ask the phone again" says it's asking for a few seconds, instead of silence.
    var askNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(askNote) {
        if (askNote != null) {
            delay(5_000)
            askNote = null
        }
    }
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
    // The words ease in when they're ready and out when their song has gone.
    val words = remember { Animatable(0f) }
    LaunchedEffect(ready, measured?.key) {
        when {
            settings.reducedMotion -> words.snapTo(if (ready) 1f else 0f)
            !ready -> words.animateTo(0f, tween(LEAVE_MS))
            else -> {
                if (words.value > ENTER_FROM) words.snapTo(ENTER_FROM)
                words.animateTo(1f, tween(ENTER_MS))
            }
        }
    }
    // Between songs the notice waits: most lyrics are here before it would be read.
    val notice = remember { Animatable(0f) }
    LaunchedEffect(kind) {
        if (kind != LyricsKind.NOTICE) return@LaunchedEffect notice.snapTo(0f)
        if (track != null && notice.value == 0f) delay(NOTICE_AFTER_MS)
        notice.animateTo(1f, tween(ENTER_MS))
    }
    val uncovered by animateFloatAsState(if (controls) 0f else 1f, tween(180), label = "lyrics")
    val introducing = rememberIntroducing(stage, track?.key) && settings.songStrip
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
            .pointerInput(kind, onOpenSettings) {
                detectTapGestures(
                    onTap = { if (kind != LyricsKind.NOTICE) onControls() },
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
        if (kind == LyricsKind.NOTICE) Box(Modifier.fillMaxSize().graphicsLayer { alpha = notice.value * uncovered }) {
            Notice(
                state, ambient = false, metrics, askNote, onboarded = settings.onboarded,
                onAsk = {
                    askNote = if (state.connected) "Asking the phone\u2026" else "Looking for the phone\u2026"
                    repository.askAgain()
                },
            )
        }
        if (controls) return@Box
        // The song's name stands in the clock's place while it's up.
        val time by animateFloatAsState(if (introducing) 0f else 1f, tween(260), label = "time")
        TimeText(modifier = Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = time })
        SongStrip(state, introducing && kind != LyricsKind.NOTICE, onPlayer, Modifier.align(Alignment.TopCenter))
        if (track != null && state.clock?.playing == false) Icon(
            TransportIcons.Pause,
            contentDescription = "Paused",
            tint = Ink.Neutral.tertiary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = metrics.safeTopDp.dp * 1.15f, end = metrics.diameterDp.dp * 0.14f)
                .size(width = 8.dp, height = 10.dp),
        )
        // Lyrics kept from before the phone went: say so, rather than pass them off as live.
        val lost = !state.connected && state.source == WatchSource.PHONE && !repository.demo && kind != LyricsKind.NOTICE
        val note = when {
            lost -> "Phone not connected" + state.clock?.let { " \u00b7 synced ${WearNotices.ago(System.currentTimeMillis() - it.phoneWallMs)}" }.orEmpty()
            hint -> "Tap a line to play from it. Hold for settings."
            else -> null
        }
        val bottom = Modifier.align(Alignment.BottomCenter)
        NextStrip(
            state, stage.clock, settings.nextStrip && kind != LyricsKind.NOTICE && note == null && state.commandError == null,
            introducing, position, onQueue, bottom,
        )
        if (note != null && state.commandError == null) Pill(note, bottom)
        CommandNote(state, repository, settings.haptics, bottom)
    }
}

/** How dim the words start, and how long they take to come up and to leave. */
private const val ENTER_FROM = 0.15f
private const val ENTER_MS = 320
private const val LEAVE_MS = 360
/** How long a new song's lyrics have before the screen says it's looking for them. */
private const val NOTICE_AFTER_MS = 900L
private const val HINT_MS = 5_000L
/** A rightward swipe this far on the lyrics page dismisses the app. */
private const val DISMISS_SWIPE_DP = 56f
