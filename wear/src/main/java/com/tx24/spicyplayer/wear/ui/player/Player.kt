package com.tx24.spicyplayer.wear.ui.player

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.tx24.spicyplayer.playback.PlayingOn
import com.tx24.spicyplayer.wear.anim.RingEase
import com.tx24.spicyplayer.wear.anim.RingScrub
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WatchSource
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.BufferingArc
import com.tx24.spicyplayer.wear.ui.glyph
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsFrame
import com.tx24.spicyplayer.wear.ui.songTime
import com.tx24.spicyplayer.wear.ui.theme.ButtonHold
import com.tx24.spicyplayer.wear.ui.theme.GlassButton
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.PlayPauseGlyph
import com.tx24.spicyplayer.wear.ui.theme.SkipGlyph
import com.tx24.spicyplayer.wear.ui.theme.SpicyEase
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.TransportButton
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Where the player's buttons lead. */
internal enum class PlayerPage { QUEUE, DEVICE, DELAY, RECENT, SETTINGS }

/** Whether the phone's own player is what's on, with a phone that sends its queue and device. */
internal fun WatchRepository.State.phonePlayer(repository: WatchRepository) =
    (source == WatchSource.PHONE || repository.demo) && repository.phoneTakesQueue

/**
 * The player, in the phone's look: a white progress ring round the screen on a faint track, the
 * song's names in white ink, the phone's bare white transport glyphs, and glass for the rest.
 * Holding play turns the whole screen into a dial for the song's position; the ring itself can be
 * dragged too. A tap on the dark space leaves.
 *
 * The same view stands over the lyrics ([overlay]) and on its own page, so the two can't drift
 * apart. The ring reads the frame clock's tick inside its draw block, so it moves with the lyrics
 * and recomposes nothing per frame; the times update once a second.
 */
@Composable
internal fun Player(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    seek: SeekMode,
    overlay: Boolean,
    open: Float,
    secVersion: Long,
    /** The lyric line at a position in the song, with its place in the list. */
    preview: (Long) -> Pair<Int, String>?,
    onDone: () -> Unit,
    onInteract: () -> Unit = {},
    onOpen: (PlayerPage) -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val duration = state.track?.durationMs ?: 0L
    val d = metrics.diameterDp.dp
    // The line the seek is on, with a soft tick as it crosses into the next.
    val target = seek.targetMs
    val line = target?.let(preview)
    LaunchedEffect(line?.first) {
        if (line != null && settings.haptics) haptic.performHapticFeedback(WatchHaptics.Line)
    }
    // Everything but the ring steps aside while seeking.
    val controls by animateFloatAsState(if (seek.active) 0f else 1f, tween(200), label = "controls")
    // The controls share one circle: past this, a large system font would push them off it, and
    // a small watch has no room to grow at all.
    val small = metrics.diameterDp < SMALL_WATCH_DP
    val fitted = Density(density.density, density.fontScale.coerceAtMost(if (small) 1f else PLAYER_MAX_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides fitted) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (overlay) 0.62f * open else 0f))
                .graphicsLayer {
                    alpha = open
                    val s = 0.9f + 0.1f * open
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(Unit) { detectTapGestures(onTap = { onDone() }, onLongPress = { onOpen(PlayerPage.SETTINGS) }) },
        ) {
            ProgressRing(state, repository, frame, seek, onInteract, onDone)
            // A soft pool of shade behind the words and controls, so they read over the background
            // instead of relying on whatever colour happens to be behind them.
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.5f), Color.Black.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.minDimension * 0.5f,
                    ),
                )
            }
            // Every part has its own place on the circle, measured from the centre as a share of
            // the screen, so nothing shifts with the song's name and the same controls are in the
            // same spot over the lyrics and on the player's page. Play sits dead centre.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = controls }) {
                Names(state, settings)
                Transport(state, repository, settings, seek, duration, onInteract)
                Below(state, repository, settings, seek, overlay, duration, secVersion, onInteract, onOpen)
            }
            if (seek.active || controls < 1f) SeekFace(seek, target, line?.second, duration, 1f - controls, d)
        }
    }
}

/** The song's progress round the rim, which a finger can take hold of. */
@Composable
private fun ProgressRing(
    state: WatchRepository.State,
    repository: WatchRepository,
    frame: LyricsFrame,
    seek: SeekMode,
    onInteract: () -> Unit,
    onDone: () -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val duration = state.track?.durationMs ?: 0L
    val canSeek = state.clock?.canSeek == true
    val insetPx = with(LocalDensity.current) { metrics.ringInsetDp.dp.toPx() }
    val ease = remember { RingEase() }
    // The ring thickens while the song is being moved, as the phone's timeline does.
    val ringDp by animateFloatAsState(if (seek.active) RING_DRAGGING_DP else RING_DP, tween(280, easing = SpicyEase.Overshoot), label = "ring")
    val interact by rememberUpdatedState(onInteract)
    val done by rememberUpdatedState(onDone)
    Canvas(
        Modifier
            .fillMaxSize()
            .semantics {
                if (duration <= 0L) return@semantics
                val at = repository.clock.positionAt(SystemClock.elapsedRealtime()).coerceIn(0L, duration)
                contentDescription = "Song position"
                stateDescription = "${songTime(at.toFloat())} of ${songTime(duration.toFloat())}"
                progressBarRangeInfo = ProgressBarRangeInfo(at.toFloat() / duration, 0f..1f)
                if (canSeek) setProgress { to ->
                    repository.seekTo((to.coerceIn(0f, 1f) * duration).toLong())
                    true
                }
            }
            .pointerInput(duration, canSeek) {
                if (duration <= 0L || !canSeek) return@pointerInput
                fun fromCentre(position: Offset) = position - Offset(size.width / 2f, size.height / 2f)
                // 0 is the top, and the song plays clockwise from there.
                fun angleAt(position: Offset): Float = fromCentre(position).let {
                    ((Math.toDegrees(atan2(it.y, it.x).toDouble()).toFloat() + 450f) % 360f) / 360f
                }
                // Only a touch on the ring itself scrubs: taps around it belong to the buttons, and
                // a finger in the middle is the play button's. A handler that covered the screen
                // would take the buttons and the pages behind with it.
                fun onRing(position: Offset) =
                    kotlin.math.abs(fromCentre(position).getDistance() - (minOf(size.width, size.height) / 2f - insetPx)) <= RING_GRAB.toPx()
                awaitEachGesture {
                    // The buttons over the ring's inner edge take their own touches first.
                    val down = awaitFirstDown()
                    if (!onRing(down.position)) return@awaitEachGesture
                    down.consume()
                    var at = angleAt(down.position)
                    var moved = 0f
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        change.consume()
                        moved += (change.position - change.previousPosition).getDistance()
                        // A finger that has travelled is scrubbing; one that hasn't is a tap.
                        if (moved < SCRUB_SLOP.toPx()) continue
                        interact()
                        if (!seek.active) seek.open(repository.clock.positionAt(SystemClock.elapsedRealtime()), duration, held = false)
                        at = RingScrub.follow(at, angleAt(change.position))
                        seek.put(at.coerceIn(0f, 1f))
                    }
                    // A tap on the ring leaves, as a tap anywhere else does.
                    if (moved < SCRUB_SLOP.toPx()) done() else seek.lift()
                }
            },
    ) {
        // Read in the draw block: the ring redraws every frame the page's clock ticks, without
        // the player recomposing per frame.
        frame.posesVersion
        val now = SystemClock.elapsedRealtime()
        val target = seek.targetMs
        val share = when {
            duration <= 0L -> 0f
            else -> ((target ?: repository.clock.positionAt(now)).toFloat() / duration).coerceIn(0f, 1f)
        }
        val shown = (if (target != null) ease.snap(share) else ease.value(share, now)).coerceIn(0f, 1f)
        val radius = size.minDimension / 2f - insetPx
        val width = ringDp.dp.toPx()
        // The phone's timeline: a faint track with a 1px edge, the progress in white.
        drawCircle(Color.Black.copy(alpha = 0.25f), radius, style = Stroke(width))
        drawCircle(Color.White.copy(alpha = 0.16f), radius, style = Stroke(width))
        if (shown > 0f) drawArc(
            Ink.Neutral.fill,
            startAngle = -90f,
            sweepAngle = 360f * shown,
            useCenter = false,
            topLeft = Offset(size.width / 2f - radius, size.height / 2f - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width, cap = StrokeCap.Round),
        )
        // The mark on the ring while it moves. Never past the rim, which would cut it off.
        if (target != null) {
            val angle = Math.toRadians((-90f + 360f * shown).toDouble())
            val dot = Offset(size.width / 2f + (radius * cos(angle)).toFloat(), size.height / 2f + (radius * sin(angle)).toFloat())
            drawCircle(Color.White, radius = minOf(width * 1.1f, insetPx), center = dot)
        }
    }
}

/** The song's name, rolling by where it's too long, over the artist's. */
@Composable
private fun BoxScope.Names(state: WatchRepository.State, settings: WearSettings) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val title = state.track?.title.orEmpty().ifEmpty { "Nothing playing" }
    val style = SpicyText.Title.copy(
        color = Ink.Neutral.primary, fontSize = (16f * metrics.scale).sp, letterSpacing = (-0.01).em, textAlign = TextAlign.Center,
    )
    val measurer = rememberTextMeasurer()
    val width = d * 0.68f
    val widthPx = with(LocalDensity.current) { width.toPx() }
    // Measured here: left to itself the marquee also rolls names that fit. Not while composing:
    // the lyrics are measured on another thread, and a font it has just loaded can't be read from
    // a composition that started before.
    var fits by remember(title, style, widthPx) { mutableStateOf(true) }
    LaunchedEffect(title, style, widthPx, measurer) {
        fits = measurer.measure(title, style, maxLines = 1, softWrap = false).size.width <= widthPx
    }
    val roll = if (settings.reducedMotion || fits) Modifier else Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(ROLL_FADE, blendMode = BlendMode.DstIn)
        }
        .basicMarquee(iterations = 2, initialDelayMillis = 1_500)
        .padding(horizontal = d * 0.02f)
    Text(
        title,
        style = style,
        maxLines = 1,
        overflow = if (settings.reducedMotion) TextOverflow.Ellipsis else TextOverflow.Clip,
        modifier = Modifier.align(Alignment.Center).offset(y = d * -0.29f).width(width).then(roll),
    )
    Text(
        state.track?.artist.orEmpty().ifEmpty { state.track?.playerName.orEmpty() },
        style = SpicyText.Caption.copy(
            color = Ink.Neutral.secondary, fontSize = (13f * metrics.scale).sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.Center).offset(y = d * -0.205f).width(width),
    )
}

/** Previous, play and next. Holding play opens the seek dial. */
@Composable
private fun BoxScope.Transport(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    seek: SeekMode,
    duration: Long,
    onInteract: () -> Unit,
) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    val haptic = LocalHapticFeedback.current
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
    val canSeek = state.clock?.canSeek == true && duration > 0L
    // The skips move on and play turns into pause, as on the phone.
    val scope = rememberCoroutineScope()
    val previousMove = remember { Animatable(0f) }
    val nextMove = remember { Animatable(0f) }
    fun moveOn(glyph: Animatable<Float, AnimationVector1D>) = scope.launch {
        glyph.snapTo(0f)
        glyph.animateTo(1f, tween(SKIP_MOVE_MS, easing = FastOutSlowInEasing))
        glyph.snapTo(0f)
    }
    val pause by animateFloatAsState(if (playing) 1f else 0f, tween(MORPH_MS, easing = FastOutSlowInEasing), label = "playPause")
    val previousGlyph = remember { SkipGlyph { previousMove.value } }
    val nextGlyph = remember { SkipGlyph { nextMove.value } }
    val playGlyph = remember { PlayPauseGlyph { pause } }
    val radius = with(LocalDensity.current) { d.toPx() / 2f }
    TransportButton(
        previousGlyph, d * 0.125f, SKIP_ASPECT, "Previous",
        Modifier.align(Alignment.Center).offset(x = d * -0.29f).size(d * 0.26f),
        rotate = true, haptics = settings.haptics, enabled = controllable,
    ) {
        moveOn(previousMove)
        onInteract()
        repository.command(WearCommandType.PREVIOUS)
    }
    if (waiting) BufferingArc(still = settings.reducedMotion, Modifier.align(Alignment.Center).size(d * 0.29f))
    TransportButton(
        playGlyph, d * 0.074f, PAUSE_ASPECT,
        (if (playing) "Pause" else "Play") + state.track?.playerName?.takeIf { it.isNotBlank() }?.let { ", $it" }.orEmpty(),
        Modifier.align(Alignment.Center).size(d * 0.25f),
        haptics = settings.haptics, enabled = controllable, filled = true,
        hold = ButtonHold(
            label = "Seek",
            start = {
                onInteract()
                if (canSeek) {
                    if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Confirm)
                    seek.open(repository.clock.positionAt(SystemClock.elapsedRealtime()), duration, held = true)
                }
                canSeek
            },
            move = { at ->
                onInteract()
                seek.point(at.x, at.y, radius)
            },
            end = { seek.lift() },
        ),
    ) {
        onInteract()
        repository.command(WearCommandType.PLAY_PAUSE)
    }
    TransportButton(
        nextGlyph, d * 0.125f, SKIP_ASPECT, "Next",
        Modifier.align(Alignment.Center).offset(x = d * 0.29f).size(d * 0.26f),
        haptics = settings.haptics, enabled = controllable,
    ) {
        moveOn(nextMove)
        onInteract()
        repository.command(WearCommandType.NEXT)
    }
}

/** Under the transport: the time, where the music plays (or what's next), and two buttons. */
@Composable
private fun BoxScope.Below(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    seek: SeekMode,
    overlay: Boolean,
    duration: Long,
    secVersion: Long,
    onInteract: () -> Unit,
    onOpen: (PlayerPage) -> Unit,
) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val ink = Ink.Neutral
    var showRemaining by remember { mutableStateOf(false) }
    if (duration > 0L) {
        // Read once a second ([secVersion] changes), so the text doesn't rebuild per frame.
        val currentMs = remember(secVersion, duration) { repository.clock.positionAt(SystemClock.elapsedRealtime()).coerceIn(0L, duration) }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(ink.primary)) { append(songTime(currentMs.toFloat())) }
                withStyle(SpanStyle(ink.tertiary)) {
                    append("  /  ")
                    append(if (showRemaining) "\u2212" + songTime((duration - currentMs).toFloat()) else songTime(duration.toFloat()))
                }
            },
            style = SpicyText.Time.copy(fontSize = (12f * metrics.scale).sp, textAlign = TextAlign.Center),
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).offset(y = d * 0.165f)
                .clip(CircleShape)
                .clickable(enabled = !seek.active, onClickLabel = "Show time left or song length", role = Role.Button) {
                    showRemaining = !showRemaining
                    onInteract()
                }
                .padding(horizontal = 10.dp, vertical = 2.dp),
        )
    }
    val phonePlayer = state.phonePlayer(repository)
    val device = state.player?.device
    val lineStyle = SpicyText.Footnote.copy(color = ink.secondary, fontSize = (11.5f * metrics.scale).sp, textAlign = TextAlign.Center)
    val line = Modifier.align(Alignment.Center).offset(y = d * 0.229f)
    if (device != null) DeviceLine(device, lineStyle, line)
    else WearNotices.next(state.player)?.let {
        Text(it, style = lineStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = line.width(d * 0.58f))
    }
    val button = d * 0.15f
    @Composable
    fun FootButton(glyph: ImageVector, description: String, page: PlayerPage) =
        GlassButton(onClick = { onInteract(); onOpen(page) }, contentDescription = description, size = button, touch = metrics.touchDp.dp, haptics = settings.haptics) {
            Icon(glyph, contentDescription = null, tint = ink.primary, modifier = Modifier.size(button * 0.5f))
        }
    Row(Modifier.align(Alignment.Center).offset(y = d * 0.36f), horizontalArrangement = Arrangement.Center) {
        when {
            overlay || !phonePlayer -> FootButton(Glyphs.Settings, "Settings", PlayerPage.SETTINGS)
            else -> {
                FootButton(device?.kind?.glyph ?: Glyphs.Speaker, "Playing on ${device?.name ?: "your phone"}", PlayerPage.DEVICE)
                FootButton(Glyphs.Queue, "Queue", PlayerPage.QUEUE)
            }
        }
    }
}

/** Where the music plays: the device's glyph and name, as the phone has it under the artist. */
@Composable
internal fun DeviceLine(device: PlayingOn, style: TextStyle, modifier: Modifier) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = "Playing on ${device.name}" }, verticalAlignment = Alignment.CenterVertically) {
        Icon(device.kind.glyph, contentDescription = null, tint = style.color, modifier = Modifier.size(d * 0.05f))
        Spacer(Modifier.width(d * 0.018f))
        Text(device.name, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = d * 0.5f))
    }
}

/** What stands in the player's place while seeking: the time it goes to, large, and the line sung there. */
@Composable
private fun SeekFace(seek: SeekMode, target: Long?, line: String?, duration: Long, shown: Float, d: Dp) {
    val metrics = LocalWatchMetrics.current
    // The last time stays while it fades.
    var last by remember { mutableStateOf(target ?: 0L) }
    if (target != null) last = target
    val radius = with(LocalDensity.current) { d.toPx() / 2f }
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown }
            .then(
                // A dial that's still open takes the whole screen; the finger that opened it still talks to the button.
                if (!seek.active) Modifier else Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        seek.press()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            change.consume()
                            if (!change.pressed) break
                            seek.point(change.position.x - size.width / 2f, change.position.y - size.height / 2f, radius)
                        }
                        seek.lift()
                    }
                },
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            line.orEmpty(),
            style = SpicyText.Caption.copy(color = Ink.Neutral.secondary, fontSize = (13f * metrics.scale).sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(d * 0.62f),
        )
        Text(
            songTime(last.toFloat()),
            style = SpicyText.Time.copy(color = Ink.Neutral.primary, fontSize = (38f * metrics.scale).sp, lineHeight = 1.2.em, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Text(
            songTime(duration.toFloat()),
            style = SpicyText.Time.copy(color = Ink.Neutral.tertiary, fontSize = (13f * metrics.scale).sp),
        )
        Text(
            if (seek.held) "Turn or drag round, let go to play" else "",
            style = SpicyText.Footnote.copy(color = Ink.Neutral.tertiary, fontSize = (10.5f * metrics.scale).sp, textAlign = TextAlign.Center),
            maxLines = 2,
            minLines = 2,
            modifier = Modifier.padding(top = d * 0.02f).width(d * 0.46f),
        )
    }
}

/** How far from the ring a touch still counts as grabbing it. */
private val RING_GRAB = 20.dp
/** How far a finger has to travel on the ring before it's a scrub rather than a tap. */
private val SCRUB_SLOP = 8.dp
/** The ring's width, and while the song is being moved. */
private const val RING_DP = 5f
private const val RING_DRAGGING_DP = 9f
/** How long a skip glyph takes to move on, and play to turn into pause. */
private const val SKIP_MOVE_MS = 420
private const val MORPH_MS = 260
private const val SKIP_ASPECT = 35f / 20f
private const val PAUSE_ASPECT = 15f / 20f
/** How long the song has to be on its way before the play button says so. */
private const val BUFFERING_AFTER_MS = 400L
private val ROLL_FADE = Brush.horizontalGradient(0f to Color.Transparent, 0.025f to Color.Black, 0.975f to Color.Black, 1f to Color.Transparent)
private const val PLAYER_MAX_FONT_SCALE = 1.15f
/** Below this the player has no room for a larger font. */
private const val SMALL_WATCH_DP = 210
