package com.tx24.spicyplayer.wear.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.SpicyEase
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.TransportIcons
import com.tx24.spicyplayer.wear.ui.theme.TransportIcons.aspect
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** The cover over the whole screen. Two taps pause or play it; a sideways swipe changes the song. */
@Composable
internal fun CoverPage(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val cover = remember(state.cover) { state.cover?.asImageBitmap() }
    val playing = state.clock?.playing == true
    val track = rememberUpdatedState(state.track?.key)
    val controllable by rememberUpdatedState(state.track != null)
    // How far the cover has been pushed aside, as a share of its width.
    val slide = remember { Animatable(0f) }
    // What two taps did, over the cover for a moment; and what the gestures are, for one tap.
    var tapped by remember { mutableIntStateOf(0) }
    val flash = remember { Animatable(0f) }
    var paused by remember { mutableStateOf(false) }
    var told by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapped) {
        if (tapped == 0) return@LaunchedEffect
        flash.snapTo(1f)
        delay(FLASH_MS)
        flash.animateTo(0f, tween(260))
    }
    LaunchedEffect(told) {
        if (told == 0) return@LaunchedEffect
        delay(HINT_MS)
        told = 0
    }
    fun toggle() {
        if (!controllable) return
        paused = playing
        tapped++
        if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Confirm)
        repository.command(WearCommandType.PLAY_PAUSE)
    }
    val currentToggle by rememberUpdatedState(::toggle)
    fun rest() = scope.launch { slide.animateTo(0f, tween(240, easing = SpicyEase.Modal)) }
    fun change(next: Boolean) {
        // The song may have gone while the finger was on its cover.
        if (!controllable) {
            rest()
            return
        }
        if (settings.haptics) haptic.performHapticFeedback(WatchHaptics.Confirm)
        val before = track.value
        // Sent before the cover moves: another swipe cancels the animation, never the skip.
        repository.command(if (next) WearCommandType.NEXT else WearCommandType.PREVIOUS)
        scope.launch {
            val away = if (next) -1f else 1f
            slide.animateTo(away, tween(180, easing = SpicyEase.Standard))
            // The next cover comes in from the other side once its song is on, or this one comes back.
            val changed = withTimeoutOrNull(NEW_SONG_MS) { snapshotFlow { track.value }.first { it != before } } != null
            if (changed) slide.snapTo(-away * 0.5f)
            slide.animateTo(0f, tween(320, easing = SpicyEase.Modal))
        }
    }
    val currentChange by rememberUpdatedState(::change)
    Box(
        Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = listOf(state.track?.title, state.track?.artist).filterNot { it.isNullOrBlank() }.joinToString(", ").ifEmpty { "Nothing playing" }
                customActions = listOf(
                    CustomAccessibilityAction(if (playing) "Pause" else "Play") { toggle(); true },
                    CustomAccessibilityAction("Next") { change(true); true },
                    CustomAccessibilityAction("Previous") { change(false); true },
                )
            }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { currentToggle() }, onTap = { told++ }) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(slide.value) >= SWIPE_SHARE) currentChange(slide.value < 0f)
                        else rest()
                    },
                    onDragCancel = { rest() },
                ) { change, drag ->
                    change.consume()
                    if (controllable) scope.launch { slide.snapTo((slide.value + drag / size.width).coerceIn(-0.7f, 0.7f)) }
                }
            },
    ) {
        // The picture for a song without one, and what the cover slides off.
        val accent = LocalAccent.current
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(lerp(accent, Color.Black, 0.62f), Color.Black)))
        }
        Crossfade(cover, animationSpec = tween(420), label = "cover", modifier = Modifier.fillMaxSize().graphicsLayer {
            translationX = slide.value * size.width
            alpha = 1f - abs(slide.value).coerceAtMost(1f) * 0.9f
            // Paused, the cover rests a little darker rather than carrying a sign.
        }) { picture ->
            if (picture != null) Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Glyphs.Note, contentDescription = null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(d * 0.3f))
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(0.42f to Color.Transparent, 0.72f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.9f)))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = d * 0.115f).width(d * 0.6f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val hint = told > 0
            Text(
                if (hint) "Double-tap to ${if (playing) "pause" else "play"}" else state.track?.title.orEmpty().ifEmpty { "Nothing playing" },
                style = SpicyText.Title.copy(color = Color.White, fontSize = (16f * metrics.scale).sp, lineHeight = 1.15.em, textAlign = TextAlign.Center),
                maxLines = if (hint) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (hint) "Swipe for the next song" else state.track?.artist.orEmpty(),
                style = SpicyText.Caption.copy(color = Color.White.copy(alpha = 0.72f), fontSize = (12.5f * metrics.scale).sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val glyph = if (paused) TransportIcons.Pause else TransportIcons.Play
        Box(
            Modifier.align(Alignment.Center).size(d * 0.26f).graphicsLayer {
                alpha = flash.value
                val s = 0.85f + 0.15f * flash.value
                scaleX = s
                scaleY = s
            },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) { drawCircle(Color.Black.copy(alpha = 0.5f)) }
            Icon(glyph, contentDescription = null, tint = Ink.Neutral.primary, modifier = Modifier.width(d * 0.085f).aspectRatio(glyph.aspect))
        }
    }
}

/** How far the cover has to be pushed to change the song. */
private const val SWIPE_SHARE = 0.2f
private const val FLASH_MS = 520L
private const val HINT_MS = 2_400L
/** How long the player has to start the next song before the cover comes back. */
private const val NEW_SONG_MS = 1_800L
