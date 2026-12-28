package com.tx24.spicyplayer.wear.ui.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.tx24.spicyplayer.wear.anim.SongStrips
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearQueueItem
import com.tx24.spicyplayer.wear.ui.Thumb
import com.tx24.spicyplayer.wear.ui.rememberThumb
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.ROLL_EDGE
import com.tx24.spicyplayer.wear.ui.theme.RollingText
import com.tx24.spicyplayer.wear.ui.theme.SpicyEase
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.glassPill
import kotlinx.coroutines.delay

/** Whether the song on the screen is being named: for a moment as it starts, and as the screen opens. */
@Composable
internal fun rememberIntroducing(stage: LyricsStage, song: String?): Boolean {
    var introducing by remember { mutableStateOf(false) }
    LaunchedEffect(song, stage.opened) {
        val naming = song?.let { it to stage.opened }
        // Back from the settings it's the same song on the same screen: it has been named.
        if (naming == null || stage.introduced == naming) {
            introducing = false
            return@LaunchedEffect
        }
        introducing = true
        delay(SongStrips.INTRO_MS)
        stage.introduced = naming
        introducing = false
    }
    return introducing
}

/** What the player has next, with its cover where the phone sent the queue. */
internal fun nextSong(state: WatchRepository.State): WearQueueItem? = state.queue?.upNext?.firstOrNull()
    ?: state.player?.nextTitle?.takeIf { it.isNotBlank() }?.let { WearQueueItem(0L, it, state.player.nextArtist.orEmpty()) }

/** The song that's on, in the clock's place for a moment: its cover, name and artist. */
@Composable
internal fun SongStrip(state: WatchRepository.State, shown: Boolean, onOpen: () -> Unit, modifier: Modifier) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    val cover = remember(state.cover) { state.cover?.asImageBitmap() }
    Strip(shown, fromTop = true, modifier.padding(top = d * 0.062f)) {
        StripPlate(state.track?.title.orEmpty(), state.track?.artist.orEmpty(), cover, "Now playing", onOpen)
    }
}

/** The next song, along the bottom: named with the song that's on, and again as it ends. */
@Composable
internal fun NextStrip(state: WatchRepository.State, clock: LyricsClock, enabled: Boolean, introducing: Boolean, position: () -> Long, onShown: (Boolean) -> Unit, onOpen: () -> Unit, modifier: Modifier) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    val next = nextSong(state)
    val duration = state.track?.durationMs ?: 0L
    val playing = state.clock?.playing == true
    // Read once a second, and recomposed only when the answer changes.
    val due by remember(duration, playing, introducing) {
        derivedStateOf {
            clock.secVersion.longValue
            SongStrips.nextShown(position(), duration, playing, introducing)
        }
    }
    // The strip leaves with the song it named, not with the one after that.
    var named by remember { mutableStateOf<WearQueueItem?>(null) }
    val shown = enabled && next != null && due
    if (shown) named = next
    LaunchedEffect(shown) { onShown(shown) }
    Strip(shown, fromTop = false, modifier.padding(bottom = d * 0.062f)) {
        named?.let { StripPlate("Up next", listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" \u00b7 "), rememberThumb(it.thumb), "Queue", onOpen, quietTitle = true) }
    }
}

@Composable
private fun Strip(shown: Boolean, fromTop: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    fun away(height: Int) = if (fromTop) -height / 2 else height / 2
    AnimatedVisibility(
        shown, modifier,
        enter = fadeIn(tween(320)) + slideInVertically(tween(420, easing = SpicyEase.Modal)) { away(it) },
        exit = fadeOut(tween(260)) + slideOutVertically(tween(320, easing = SpicyEase.Standard)) { away(it) },
    ) { content() }
}

/** Two lines beside a cover on dark glass, narrow enough for the circle near its rim. */
@Composable
private fun StripPlate(first: String, second: String, cover: ImageBitmap?, action: String, onOpen: () -> Unit, quietTitle: Boolean = false) {
    val metrics = LocalWatchMetrics.current
    val d = metrics.diameterDp.dp
    val label = if (quietTitle) SpicyText.Footnote.copy(color = Ink.Neutral.secondary, fontSize = (10f * metrics.scale).sp)
    else SpicyText.Caption.copy(color = Ink.Neutral.primary, fontSize = (12.5f * metrics.scale).sp, fontWeight = FontWeight.SemiBold)
    val under = if (quietTitle) SpicyText.Caption.copy(color = Ink.Neutral.primary, fontSize = (12f * metrics.scale).sp, fontWeight = FontWeight.SemiBold)
    else SpicyText.Footnote.copy(color = Ink.Neutral.secondary, fontSize = (11f * metrics.scale).sp)
    Row(
        Modifier
            .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(50))
            .glassPill()
            .clickable(onClickLabel = action, role = Role.Button, onClick = onOpen)
            .clearAndSetSemantics { contentDescription = "$first, $second" }
            .padding(start = d * 0.03f, end = d * 0.055f - ROLL_EDGE, top = d * 0.018f, bottom = d * 0.018f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(cover, d * 0.115f)
        Spacer(Modifier.width(d * 0.03f - ROLL_EDGE))
        // The plate is only up for a moment, so its names set off sooner and roll faster.
        val width = d * 0.36f + ROLL_EDGE * 2
        Column {
            RollingText(first, label.copy(lineHeight = 1.15.em), width, waitMs = STRIP_WAIT_MS, dpPerSecond = STRIP_SPEED)
            if (second.isNotBlank()) RollingText(second, under.copy(lineHeight = 1.2.em), width, waitMs = STRIP_WAIT_MS, dpPerSecond = STRIP_SPEED)
        }
    }
}

private const val STRIP_WAIT_MS = 700
private val STRIP_SPEED = 50.dp
