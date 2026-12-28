package com.tx24.spicyplayer.wear.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearNotice
import com.tx24.spicyplayer.wear.proto.WearNotices
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.proto.displayText
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.theme.Ink
import com.tx24.spicyplayer.wear.ui.theme.LyricsFont
import com.tx24.spicyplayer.wear.ui.theme.SpicyButton
import com.tx24.spicyplayer.wear.ui.theme.SpicyText
import com.tx24.spicyplayer.wear.ui.theme.WatchMetrics
import kotlin.math.min
/** How far ambient text is moved to spare the screen (see [com.tx24.spicyplayer.wear.anim.AmbientShift]), in dp. */
internal val LocalAmbientShift = compositionLocalOf { 0 to 0 }

/** Ambient mode: the line being sung and the time, plain on black, or why there is no line. */
@Composable
internal fun AmbientScreen(
    state: WatchRepository.State,
    repository: WatchRepository,
    settings: WearSettings,
    metrics: WatchMetrics,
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
        else {
            val notice = noticeFor(state, settings.onboarded)
            if (notice == null) BreathingDots(metrics.ambientSp.sp, still = true, Modifier.fillMaxSize()) else Notice(notice, ambient = true, metrics)
        }
        TimeText(modifier = Modifier.align(Alignment.TopCenter))
    }
}

/** The line being sung, plain white on black, for ambient mode. */
@Composable
private fun AmbientLine(
    timeline: WearTimeline,
    positionMs: Long,
    metrics: WatchMetrics,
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
    // A long line goes a size down and on over more rows, rather than losing its end.
    val size = metrics.ambientSp.sp * if (text.length > LONG_AMBIENT_LINE) 0.84f else 1f
    Column(
        Modifier.fillMaxSize().padding(horizontal = metrics.diameterDp.dp * 0.105f),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text.ifEmpty { "Spicy Lyrics" },
            color = Color.White,
            fontFamily = LyricsFont,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            lineHeight = size * 1.14f,
        )
    }
}

/** About what three rows take at full size. */
private const val LONG_AMBIENT_LINE = 44

/**
 * What the screen says when there are no lyrics to show; null while they're on their way, which
 * [BreathingDots] stand for without a word. [stuck]: they've been on their way for too long.
 */
internal fun noticeFor(state: WatchRepository.State, onboarded: Boolean, stuck: Boolean = false): WearNotice? {
    val track = state.track
    val failure = state.lyrics?.failure
    return when {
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
                "Open Spicy Lyrics on your phone once, then try again."
            } else {
                "Open Spicy Lyrics on your phone. Both apps must be the same build."
            },
            retry = true,
        )
        // An app too old to talk in full says so before anything else waits on it.
        track == null && WearNotices.version(state.phoneProtocol) != null -> WearNotices.version(state.phoneProtocol)!!
        // The phone's player has gone, whatever was last on it.
        track == null || state.lyrics?.status == WearStatus.WAITING ->
            WearNotice("Play something", "The lyrics follow whatever plays on your phone.")
        state.lyrics?.status == WearStatus.NO_SONG_INFO -> WearNotices.of(WearFailure(WearFailureReason.UNKNOWN_TRACK))
        state.lyrics == null || state.lyrics?.status == WearStatus.LOOKING || !state.lyricsMatch ->
            if (stuck) WearNotice("Couldn't load the lyrics", "Your connection may be slow.", retry = true) else null
        state.lyrics?.status == WearStatus.NO_LYRICS -> WearNotices.noLyrics(track.title, track.artist)
        // The phone says why.
        failure != null -> WearNotices.of(failure)
        // The watch's own song with no phone app to ask: waiting longer won't help.
        state.lyrics?.status == WearStatus.FAILED && !state.connected -> WearNotice(
            "Phone app not found", "Install the same build of Spicy Lyrics on your phone.", retry = true,
        )
        state.lyrics?.status == WearStatus.FAILED -> WearNotice("Couldn't load the lyrics", "", retry = true)
        state.lyrics?.type == WearSyncType.STATIC -> WearNotice("These lyrics have no timing", track.title)
        else -> WearNotice("Play something", "")
    }
}

/** [notice] in the middle of the screen, with a button where trying again could help and there's an [onRetry]. */
@Composable
internal fun Notice(notice: WearNotice, ambient: Boolean, metrics: WatchMetrics, onRetry: (() -> Unit)? = null) {
    val (title, body) = notice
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
                    start = metrics.diameterDp.dp * 0.14f,
                    end = metrics.diameterDp.dp * 0.14f,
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
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = SpicyText.Headline.copy(color = ink.primary, textAlign = TextAlign.Center),
            )
            if (body.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = body,
                    style = SpicyText.Footnote.copy(
                        color = if (ambient) Color.White.copy(alpha = 0.6f) else ink.secondary,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
            if (notice.retry && onRetry != null) {
                Spacer(Modifier.height(14.dp))
                SpicyButton("Try again", onClick = onRetry, primary = true, small = true)
            }
        }
    }
}
