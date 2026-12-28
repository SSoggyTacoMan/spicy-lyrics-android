package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import com.tx24.spicyplayer.wear.settings.WearSettings

/** The room at each end of a [RollingText] where it fades out as it rolls: text beside one starts this far in. */
internal val ROLL_EDGE = 4.dp

/**
 * One line of text, at most [width] wide with its [ROLL_EDGE]s, that rolls sideways where it doesn't
 * fit. With less motion asked for it ends in an ellipsis instead.
 */
@Composable
internal fun RollingText(
    text: String, style: TextStyle, width: Dp, modifier: Modifier = Modifier, waitMs: Int = 1_500, dpPerSecond: Dp = 30.dp,
    alignment: Alignment = Alignment.Center,
) {
    val still = WearSettings.of(LocalContext.current).reducedMotion
    val measurer = rememberTextMeasurer()
    val roomPx = with(LocalDensity.current) { (width - ROLL_EDGE * 2).toPx() }
    // Measured here: left to itself the marquee also rolls names that fit. Not while composing:
    // the lyrics are measured on another thread, and a font it has just loaded can't be read from
    // a composition that started before.
    var fits by remember(text, style, roomPx) { mutableStateOf(true) }
    LaunchedEffect(text, style, roomPx, measurer) {
        fits = measurer.measure(text, style, maxLines = 1, softWrap = false).size.width <= roomPx
    }
    val roll = if (still || fits) Modifier else Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edge = ROLL_EDGE.toPx()
            drawRect(Brush.horizontalGradient(FADE_IN, startX = 0f, endX = edge), size = Size(edge, size.height), blendMode = BlendMode.DstIn)
            drawRect(
                Brush.horizontalGradient(FADE_OUT, startX = size.width - edge, endX = size.width),
                topLeft = Offset(size.width - edge, 0f), size = Size(edge, size.height), blendMode = BlendMode.DstIn,
            )
        }
        .basicMarquee(iterations = 2, initialDelayMillis = waitMs, velocity = dpPerSecond)
    Box(modifier.widthIn(max = width), contentAlignment = alignment) {
        Text(
            text,
            style = style,
            maxLines = 1,
            overflow = if (still) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = roll.padding(horizontal = ROLL_EDGE),
        )
    }
}

private val FADE_IN = listOf(Color.Transparent, Color.Black)
private val FADE_OUT = listOf(Color.Black, Color.Transparent)
