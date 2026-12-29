package com.tx24.spicyplayer.ui.nowplaying

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LaptopMac
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.tx24.spicyplayer.R
import com.tx24.spicyplayer.playback.PlayingOn
import com.tx24.spicyplayer.playback.PlayingOnKind
import com.tx24.spicyplayer.ui.components.LocalUiAnimations
import com.tx24.spicyplayer.ui.controls.keepsControlsHidden
import com.tx24.spicyplayer.ui.theme.SpicyMotion

/** The device the song's text names under its artists, and what a tap on it does (null: nothing). */
internal data class ShownDevice(val device: PlayingOn, val onOpen: (() -> Unit)?, val spotify: Boolean = false)

/** What every copy of the song's text shows, wherever the header, the stage or the Canvas puts it. */
internal val LocalShownDevice = compositionLocalOf<ShownDevice?> { null }

internal val PlayingOnKind.icon: ImageVector
    get() = when (this) {
        PlayingOnKind.HEADPHONES -> Icons.Rounded.Headphones
        PlayingOnKind.SPEAKER -> Icons.Rounded.Speaker
        PlayingOnKind.COMPUTER -> Icons.Rounded.LaptopMac
        PlayingOnKind.TV -> Icons.Rounded.Tv
        PlayingOnKind.CAR -> Icons.Rounded.DirectionsCar
        PlayingOnKind.PHONE -> Icons.Rounded.Smartphone
        PlayingOnKind.OTHER -> Icons.Rounded.Devices
    }

/** The device line's text size under artists of [artists]: three quarters of it, never too small to read. */
internal fun deviceTextSizeSp(artists: Float): Float = (artists * 0.75f).coerceAtLeast(11f)

/** Whether the line has room under a name and artists [textHeightSp] tall in a bar of [barHeightSp]. */
internal fun deviceLineFits(barHeightSp: Float, textHeightSp: Float, artistsSizeSp: Float): Boolean =
    barHeightSp - textHeightSp >= deviceTextSizeSp(artistsSizeSp) * DEVICE_LINE_HEIGHT + 2 * DEVICE_LINE_PADDING_DP

private const val DEVICE_LINE_HEIGHT = 1.3f
private const val DEVICE_LINE_PADDING_DP = 3f

/**
 * Where the music plays, as one quiet line: the device's picture and its name. It fades and makes
 * room as it comes and goes, and takes taps only while [active].
 */
@Composable
internal fun PlayingOnLine(shown: ShownDevice?, style: TextStyle, modifier: Modifier = Modifier, active: Boolean = true) {
    // Kept while it fades out.
    var last by remember { mutableStateOf(shown) }
    if (shown != null) last = shown
    val animate = LocalUiAnimations.current
    AnimatedVisibility(
        visible = shown != null,
        modifier = modifier,
        enter = if (animate) fadeIn(tween(SpicyMotion.SLOW_MS)) + expandVertically(tween(SpicyMotion.BASE_MS, easing = SpicyMotion.Standard)) else EnterTransition.None,
        exit = if (animate) fadeOut(tween(SpicyMotion.BASE_MS)) + shrinkVertically(tween(SpicyMotion.BASE_MS, easing = SpicyMotion.Standard)) else ExitTransition.None,
    ) {
        val line = last ?: return@AnimatedVisibility
        val size = deviceTextSizeSp(if (style.fontSize.isSpecified) style.fontSize.value else 0f).sp
        val color = Color.White.copy(alpha = 0.6f)
        val open = line.onOpen.takeIf { active && shown != null }
        Row(
            Modifier
                .then(
                    if (open == null) Modifier else Modifier.clickable(
                        remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                        onClickLabel = if (line.spotify) "Open its settings" else "Pick another device", onClick = open,
                    ).keepsControlsHidden(),
                )
                .semantics(mergeDescendants = true) { contentDescription = "Playing on ${line.device.name}" }
                .padding(vertical = DEVICE_LINE_PADDING_DP.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            val mark = with(LocalDensity.current) { (size * 1.1f).toDp() }
            if (line.spotify) Icon(painterResource(R.drawable.spotify_icon_white), stringResource(R.string.spotify), Modifier.size(mark), tint = color)
            else Icon(line.device.kind.icon, null, Modifier.size(mark), tint = color)
            Text(
                line.device.name,
                // The row reads it out, with what it is.
                Modifier.weight(1f, fill = false).clearAndSetSemantics { },
                style = style.copy(fontSize = size, lineHeight = size * DEVICE_LINE_HEIGHT, color = color),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
