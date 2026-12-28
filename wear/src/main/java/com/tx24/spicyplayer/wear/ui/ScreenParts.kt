package com.tx24.spicyplayer.wear.ui

import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.SongEnergy
import com.tx24.spicyplayer.playback.PlayingOnKind
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearCommandType
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.background.BackdropMusic
import com.tx24.spicyplayer.wear.ui.background.SongBackdrop
import com.tx24.spicyplayer.wear.ui.theme.Glyphs
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LocalAccent
import com.tx24.spicyplayer.wear.ui.theme.LocalWatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import com.tx24.spicyplayer.wear.ui.theme.glassPill
import kotlinx.coroutines.delay

/* The small parts the lyrics, the player and its pages share. */

/** A short note over the bottom of the screen, clear of the rim, read out as it appears. */
@Composable
internal fun Pill(text: String, modifier: Modifier) {
    val d = LocalWatchMetrics.current.diameterDp.dp
    Text(
        text = text,
        style = SpicyText.Footnote.copy(color = Ink.Neutral.primary, textAlign = TextAlign.Center),
        maxLines = 2,
        modifier = modifier
            .padding(horizontal = d * 0.18f, vertical = d * 0.085f)
            .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(50))
            .glassPill()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** A command that failed says so, briefly, wherever it was given. */
@Composable
internal fun CommandNote(state: WatchRepository.State, repository: WatchRepository, haptics: Boolean, modifier: Modifier) {
    val error = state.commandError
    val feel = LocalHapticFeedback.current
    LaunchedEffect(error) {
        if (error != null) {
            if (haptics) feel.performHapticFeedback(WatchHaptics.Refused)
            delay(4_000)
            repository.clearCommandError()
        }
    }
    if (error != null) Pill(error, modifier)
}

/** The crown turns the phone's volume, one step per detent. */
internal fun turnVolume(steps: Int, repository: WatchRepository, haptics: Boolean, haptic: HapticFeedback) {
    repeat(kotlin.math.abs(steps)) {
        if (haptics) haptic.performHapticFeedback(WatchHaptics.Detent)
        repository.command(if (steps > 0) WearCommandType.VOLUME_UP else WearCommandType.VOLUME_DOWN)
    }
}

/** The volume beside the crown, filling from the bottom up. The pill says it in words. */
@Composable
internal fun VolumeArc(share: Float, modifier: Modifier) {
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
internal fun BufferingArc(still: Boolean, modifier: Modifier) {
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

/** A small square cover with soft corners, or a note where there is none. */
@Composable
internal fun Thumb(picture: ImageBitmap?, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.2f)
    Box(modifier.size(size).clip(shape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
        if (picture != null) Image(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Glyphs.Note, contentDescription = null, tint = Ink.Neutral.secondary, modifier = Modifier.size(size * 0.5f))
    }
}

/** A queue cover's few kilobytes as a picture, decoded once. */
@Composable
internal fun rememberThumb(jpeg: ByteArray?): ImageBitmap? = remember(jpeg) {
    jpeg?.takeIf { it.isNotEmpty() }?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() }
}

internal val PlayingOnKind.glyph: ImageVector
    get() = when (this) {
        PlayingOnKind.HEADPHONES -> Glyphs.Headphones
        PlayingOnKind.COMPUTER -> Glyphs.Computer
        PlayingOnKind.TV -> Glyphs.Tv
        PlayingOnKind.CAR -> Glyphs.Car
        PlayingOnKind.PHONE -> Glyphs.Phone
        PlayingOnKind.SPEAKER, PlayingOnKind.OTHER -> Glyphs.Speaker
    }

/**
 * The screen's background, of the style the watch is set to: the phone's Kawarp still set flowing
 * again, the cover itself, the song's colours, or nothing. Its clock is the page's frame loop;
 * with none it stands still.
 */
@Composable
internal fun ScreenBackdrop(state: WatchRepository.State, repository: WatchRepository, settings: WearSettings, timeNs: (() -> Long)?) {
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

/** How finely the lyrics are timed, as the settings say it. */
internal fun timingLabel(type: WearSyncType): String = when (type) {
    WearSyncType.SYLLABLE -> "Word synced"
    WearSyncType.LINE -> "Line synced"
    WearSyncType.STATIC -> "No timing"
}

internal fun songTime(ms: Float): String {
    val total = (ms / 1000).toInt().coerceAtLeast(0)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

private const val VOLUME_ARC_DP = 5f
private const val VOLUME_ARC_SWEEP = 70f

/** The volume after a turn of the crown: beside it as an arc, and in words. */
@Composable
internal fun VolumeNote(state: WatchRepository.State, step: Int) = Box(Modifier.fillMaxSize()) {
    state.player?.volumeShare?.let { VolumeArc(it, Modifier.fillMaxSize()) }
    Pill(WearNotices.volume(state.player, up = step > 0), Modifier.align(Alignment.BottomCenter))
}
