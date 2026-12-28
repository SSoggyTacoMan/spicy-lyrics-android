package com.tx24.spicyplayer.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.sp
import com.tx24.spicyplayer.wear.anim.LoadingDots

/**
 * Lyrics on their way: a break's three dots breathing where the focused line will be, and nothing
 * else. [lineSizeSp] is the lyrics' own font size, [lineStartPx] where their column starts and
 * [topPx] the top of the focused line. [still]: the system's animations are off.
 */
@Composable
fun LyricsLoading(lineSizeSp: Float, lineStartPx: Float, topPx: Float, still: Boolean, modifier: Modifier = Modifier) {
    val elapsedMs = remember { mutableLongStateOf(0L) }
    if (!still) LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { elapsedMs.longValue = (it - start) / 1_000_000L }
    }
    Canvas(modifier.fillMaxSize().semantics { contentDescription = "Loading lyrics" }) {
        val line = lineSizeSp.sp.toPx()
        val dot = line * DOT_EM
        repeat(LoadingDots.COUNT) { index ->
            val lit = LoadingDots.lit(elapsedMs.longValue, index, still)
            drawCircle(
                Color.White.copy(alpha = LoadingDots.alpha(lit)),
                radius = dot / 2f * LoadingDots.scale(lit),
                center = Offset(lineStartPx + dot / 2f + index * dot * 1.9f, topPx + line * 0.6f),
            )
        }
    }
}

private const val DOT_EM = 0.36f
