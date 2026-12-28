package com.tx24.spicyplayer.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import com.tx24.spicyplayer.wear.anim.LoadingDots
import com.tx24.spicyplayer.wear.ui.lyrics.LyricsLayout

/** Lyrics on their way: a break's dots in the middle of the screen, at the size [fontSize] gives them there. */
@Composable
internal fun BreathingDots(fontSize: TextUnit, still: Boolean, modifier: Modifier = Modifier) {
    val elapsedMs = remember { mutableLongStateOf(0L) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { elapsedMs.longValue = (it - start) / 1_000_000L }
    }
    Canvas(modifier.semantics { contentDescription = "Loading lyrics" }) {
        val dot = fontSize.toPx() * LyricsLayout.DOT_EM
        val step = dot * 1.9f
        repeat(LoadingDots.COUNT) { index ->
            val lit = LoadingDots.lit(elapsedMs.longValue, index, still)
            drawCircle(
                Color.White.copy(alpha = LoadingDots.alpha(lit)),
                radius = dot / 2f * LoadingDots.scale(lit),
                center = Offset(center.x + (index - 1) * step, center.y),
            )
        }
    }
}
