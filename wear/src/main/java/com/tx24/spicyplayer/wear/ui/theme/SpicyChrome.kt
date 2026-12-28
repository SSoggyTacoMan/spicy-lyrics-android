package com.tx24.spicyplayer.wear.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * The phone app's chrome on the watch: monochrome white ink on a dark page, glass for the
 * controls over the background, and the lavender plate for Settings. The values are the phone's
 * `ui/theme/SpicyTokens.kt`; keep the two in step.
 */

/** The chrome's colours: white at 92/60/35/18% ([Neutral]), or lavender ink for the themed Settings ([Purple]). */
@Immutable
internal class Ink(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val quaternary: Color,
    val hairline: Color,
    val hairlineStrong: Color,
    /** The soft highlight for rows and flat buttons, and while held. */
    val tint: Color,
    val tintPressed: Color,
    /** The primary button's fill, and the text on it. */
    val fill: Color,
    val onFill: Color,
) {
    companion object {
        val Neutral = Ink(
            primary = Color.White.copy(alpha = 0.92f),
            secondary = Color.White.copy(alpha = 0.6f),
            tertiary = Color.White.copy(alpha = 0.35f),
            quaternary = Color.White.copy(alpha = 0.18f),
            hairline = Color.White.copy(alpha = 0.08f),
            hairlineStrong = Color.White.copy(alpha = 0.14f),
            tint = Color.White.copy(alpha = 0.06f),
            tintPressed = Color.White.copy(alpha = 0.14f),
            fill = Color.White.copy(alpha = 0.95f),
            onFill = Color.Black,
        )

        val Purple = Ink(
            primary = Brand.INK,
            secondary = Brand.INK_MUTED,
            tertiary = Brand.INK.copy(alpha = 0.5f),
            quaternary = Brand.INK.copy(alpha = 0.26f),
            hairline = Brand.INK.copy(alpha = 0.12f),
            hairlineStrong = Brand.INK.copy(alpha = 0.2f),
            tint = Brand.INK.copy(alpha = 0.08f),
            tintPressed = Brand.INK.copy(alpha = 0.14f),
            fill = Brand.CTA,
            onFill = Brand.CTA_INK,
        )
    }
}

internal val LocalInk = staticCompositionLocalOf { Ink.Neutral }

internal val SpicyInk: Ink
    @Composable @ReadOnlyComposable get() = LocalInk.current

/** The themed plate: a deep purple ramp under lavender ink. */
internal object Brand {
    val FIELD = Color(0xFF342057)
    val FIELD_DEEP = Color(0xFF23133E)
    val INK = Color(0xFFD9CAFF)
    val INK_MUTED = Color(0xFFB9AFD7)
    val CTA = Color(0xFFF1EDFE)
    val CTA_INK = Color(0xFF271446)
}

/** The ramp from [Brand.FIELD] to [Brand.FIELD_DEEP], drawn as CSS draws `linear-gradient(165deg, …)`. */
internal fun DrawScope.drawBrandRamp(degrees: Float = 165f) {
    val radians = Math.toRadians(degrees.toDouble())
    val dx = sin(radians).toFloat()
    val dy = -cos(radians).toFloat()
    val half = (abs(size.width * dx) + abs(size.height * dy)) / 2f
    val c = center
    drawRect(
        Brush.linearGradient(
            listOf(Brand.FIELD, Brand.FIELD_DEEP),
            start = Offset(c.x - dx * half, c.y - dy * half),
            end = Offset(c.x + dx * half, c.y + dy * half),
        ),
    )
}

/**
 * The glass the phone's view buttons are made of. The watch draws no blur behind it (a blur
 * per button would cost more GPU than the background), so the darker layer stands in for it,
 * as it does on phones that can't blur.
 */
internal object Glass {
    val NoBlur = Color.Black.copy(alpha = 0.3f)
    val Fill = Color.Black.copy(alpha = 0.10f)
    val FillPressed = Color.White.copy(alpha = 0.12f)
    val EdgeTop = Color.White.copy(alpha = 0.36f)
    val EdgeRing = Color.White.copy(alpha = 0.16f)
    val EdgeBottom = Color.White.copy(alpha = 0.18f)
    val CapsuleFill = Color.White.copy(alpha = 0.08f)
    val CapsuleRing = Color.White.copy(alpha = 0.10f)
    val CapsuleEdgeTop = Color.White.copy(alpha = 0.22f)
}

/** A glass circle: a fill, a 1px ring, and thin bright crescents along its top and bottom edges. */
internal fun Modifier.glassCircle(fill: () -> Color = { Glass.Fill }): Modifier = drawWithCache {
    val radius = size.minDimension / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    val px = 1.dp.toPx()
    val circle = Path().apply { addOval(Rect(center, radius)) }
    fun shifted(dy: Float) = Path().apply { addOval(Rect(center.copy(y = center.y + dy), radius)) }
    val topCrescent = Path().apply { op(circle, shifted(px), PathOperation.Difference) }
    val bottomCrescent = Path().apply { op(circle, shifted(-px), PathOperation.Difference) }
    onDrawBehind {
        drawCircle(Glass.NoBlur, radius = radius, center = center)
        drawCircle(fill(), radius = radius, center = center)
        drawCircle(Glass.EdgeRing, radius = radius - px / 2f, center = center, style = Stroke(px))
        drawPath(topCrescent, Glass.EdgeTop)
        drawPath(bottomCrescent, Glass.EdgeBottom)
    }
}

/** The glass capsule a row of controls shares: a fill, a 1px ring and the bright crescent along its top. */
internal fun Modifier.glassPill(): Modifier = drawWithCache {
    val radius = size.minDimension / 2f
    val px = 1.dp.toPx()
    fun pill(dy: Float) = Path().apply {
        addRoundRect(RoundRect(0f, dy, size.width, size.height + dy, CornerRadius(radius)))
    }
    val shape = pill(0f)
    val topCrescent = Path().apply { op(shape, pill(px), PathOperation.Difference) }
    onDrawBehind {
        drawPath(shape, Glass.NoBlur)
        drawPath(shape, Glass.CapsuleFill)
        drawRoundRect(
            Glass.CapsuleRing,
            topLeft = Offset(px / 2f, px / 2f),
            size = Size(size.width - px, size.height - px),
            cornerRadius = CornerRadius(radius - px / 2f),
            style = Stroke(px),
        )
        drawPath(topCrescent, Glass.CapsuleEdgeTop)
    }
}

internal object SpicyEase {
    /** `--ease-standard`. */
    val Standard = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    /** The springy overshoot the glass scales and the timeline thickens with. */
    val Overshoot = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    /** The toggles and pop-ups: a quick ease-out. */
    val Modal = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    val Press = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
    val Css = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
}

/** The text ramp, in the lyrics font, as the phone's: title, headline, body, caption, footnote. */
internal object SpicyText {
    private val base = TextStyle(fontFamily = LyricsFont)
    val Title = base.copy(fontSize = 17.6.sp, lineHeight = 1.25.em, fontWeight = FontWeight.Bold)
    val Headline = base.copy(fontSize = 15.32.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold)
    val Body = base.copy(fontSize = 14.sp, lineHeight = 1.4.em)
    val Caption = base.copy(fontSize = 13.12.sp, lineHeight = 1.35.em)
    val Footnote = base.copy(fontSize = 12.16.sp, lineHeight = 1.3.em)
    /** The transport's times: medium weight, tabular figures. */
    val Time = base.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
}

/** The transport buttons' press: shrink to 0.9 while held, then a 0.6 s bounce on release. */
private const val SHRINK = 0.9f

private val PressBounce = keyframes {
    val delta = 1f - SHRINK
    durationMillis = 600
    (1f - delta * 1f) at 0 using SpicyEase.Css
    (1f - delta * -0.32f) at 96 using SpicyEase.Css
    (1f - delta * 0.13f) at 168 using SpicyEase.Css
    (1f - delta * -0.05f) at 264 using SpicyEase.Css
    (1f - delta * 0.02f) at 354 using SpicyEase.Css
    (1f - delta * -0.01f) at 438 using SpicyEase.Css
    1f at 528 using SpicyEase.Css
}

private const val DISABLED_ALPHA = 0.35f

/** What holding a [TransportButton] does: [start] says whether it took, [move] follows the finger from the button's middle. */
internal class ButtonHold(val label: String, val start: () -> Boolean, val move: (Offset) -> Unit, val end: () -> Unit)

/**
 * A bare white transport glyph, [width] across at [aspect], in a touch area of [touch]: no
 * circle behind it, as on the phone. [rotate] turns it round, for the previous button.
 */
@Composable
internal fun TransportButton(
    painter: Painter,
    width: Dp,
    aspect: Float,
    description: String,
    modifier: Modifier,
    rotate: Boolean = false,
    haptics: Boolean = true,
    /** False greys the glyph: there is nothing to control. A tap on it then does nothing. */
    enabled: Boolean = true,
    /** On a white disc the size of the button, the glyph cut dark: the main control. */
    filled: Boolean = false,
    /** What holding the button does, where it does something. */
    hold: ButtonHold? = null,
    onClick: () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentHold by rememberUpdatedState(hold)
    val currentEnabled by rememberUpdatedState(enabled)
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val currentHaptics by rememberUpdatedState(haptics)
    Box(
        modifier
            .semantics {
                role = Role.Button
                contentDescription = description
                if (!enabled) disabled()
                onClick { if (currentEnabled) currentOnClick(); true }
                // A screen reader's long click has no finger to lift: the dial opens with it already up.
                if (hold != null && enabled) onLongClick(hold.label) {
                    val now = currentHold
                    (now?.start?.invoke() == true).also { if (it) now?.end?.invoke() }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Claimed even when there's nothing to do, so it doesn't close the transport.
                    val down = awaitFirstDown()
                    down.consume()
                    if (!currentEnabled) {
                        waitForUpOrCancellation()?.consume()
                        return@awaitEachGesture
                    }
                    scope.launch { scale.animateTo(SHRINK, tween(175, easing = SpicyEase.Press)) }
                    var held = false
                    val up = if (currentHold == null) waitForUpOrCancellation() else try {
                        withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        held = currentHold?.start?.invoke() == true
                        if (held) null else waitForUpOrCancellation()
                    }
                    scope.launch { scale.animateTo(1f, PressBounce) }
                    if (held) {
                        // The finger may go anywhere on the screen now: it keeps talking to this button.
                        val middle = Offset(size.width / 2f, size.height / 2f)
                        try {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                change.consume()
                                if (!change.pressed) break
                                currentHold?.move?.invoke(change.position - middle)
                            }
                        } finally {
                            currentHold?.end?.invoke()
                        }
                        return@awaitEachGesture
                    }
                    if (up != null) {
                        up.consume()
                        if (currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        currentOnClick()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (filled) Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = if (enabled) 0.95f else 0.3f), radius = size.minDimension / 2f * scale.value)
        }
        Image(
            painter = painter,
            contentDescription = null,
            colorFilter = ColorFilter.tint(if (filled) Color.Black else Ink.Neutral.primary),
            modifier = Modifier
                .width(width)
                .aspectRatio(aspect)
                .graphicsLayer {
                    alpha = if (enabled) 1f else DISABLED_ALPHA
                    scaleX = scale.value
                    scaleY = scale.value
                    rotationZ = if (rotate) 180f else 0f
                },
        )
    }
}

/** A round glass button, [size] across, scaling to 0.94 while held and brightening its fill. */
@Composable
internal fun GlassButton(
    onClick: () -> Unit,
    contentDescription: String,
    size: Dp,
    modifier: Modifier = Modifier,
    /** The area that takes the touch, round the glass. */
    touch: Dp = size,
    haptics: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    var pressed by remember { mutableStateOf(false) }
    val currentOnClick by rememberUpdatedState(onClick)
    val currentHaptics by rememberUpdatedState(haptics)
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val fill by animateColorAsState(
        if (pressed) Glass.FillPressed else Glass.Fill,
        tween(300, easing = SpicyEase.Standard),
        label = "glassFill",
    )
    Box(
        modifier
            .size(touch)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
                onClick { currentOnClick(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    pressed = true
                    scope.launch { scale.animateTo(0.94f, tween(280, easing = SpicyEase.Overshoot)) }
                    val up = waitForUpOrCancellation()
                    pressed = false
                    scope.launch { scale.animateTo(1f, tween(280, easing = SpicyEase.Overshoot)) }
                    if (up != null) {
                        up.consume()
                        if (currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        currentOnClick()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.glassCircle { fill },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/**
 * A flat pill button that shrinks to 0.97 while held: tinted with a hairline ring, or, when
 * [primary], filled with the palette's bright fill (white, or the lavender call to action).
 */
@Composable
internal fun SpicyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    small: Boolean = false,
) {
    val ink = SpicyInk
    SpicySurface(onClick, modifier, primary, horizontalPadding = if (small) 12.dp else 16.dp, minHeight = if (small) 32.dp else 38.dp) {
        Text(
            text,
            style = (if (small) SpicyText.Footnote else SpicyText.Caption).copy(
                color = if (primary) ink.onFill else ink.primary,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.01.em,
            ),
            maxLines = 1,
        )
    }
}

/** The surface under [SpicyButton] and the icon buttons: a tinted pill, or the bright fill. */
@Composable
internal fun SpicySurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    horizontalPadding: Dp = 16.dp,
    minHeight: Dp = 38.dp,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    content: @Composable RowScope.() -> Unit,
) {
    val ink = SpicyInk
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "buttonScale")
    val haptic = LocalHapticFeedback.current
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .heightIn(min = minHeight)
            .clip(shape)
            .then(
                if (primary) {
                    Modifier.background(if (pressed) ink.fill.copy(alpha = ink.fill.alpha * 0.85f) else ink.fill)
                } else {
                    Modifier
                        .background(if (pressed) ink.tintPressed else ink.tint)
                        .border(1.dp, if (pressed) ink.hairlineStrong else ink.hairline, shape)
                },
            )
            .clickable(interaction, indication = null, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/**
 * A toggle whose state shows through brightness alone: off is a dark groove with a cream knob,
 * on a lit track with a white knob.
 */
@Composable
internal fun SpicyToggle(checked: Boolean, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        if (checked) 1f else 0f,
        tween(220, easing = SpicyEase.Modal),
        label = "toggle",
    )
    Canvas(modifier.size(38.dp, 22.dp)) {
        val r = size.height / 2f
        val px = 1.dp.toPx()
        drawRoundRect(lerp(ToggleTrackOff, ToggleTrackOn, progress), cornerRadius = CornerRadius(r))
        drawRoundRect(
            lerp(Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.24f), progress),
            topLeft = Offset(px / 2f, px / 2f),
            size = Size(size.width - px, size.height - px),
            cornerRadius = CornerRadius(r - px / 2f),
            style = Stroke(px),
        )
        val knobR = r - 2.dp.toPx()
        val travel = size.width - 2f * r
        val knob = Offset(r + progress * travel, r)
        val shadowAt = knob.copy(y = knob.y + 0.75f * px)
        val shadowR = knobR + 2.5f * px
        val shadow = Color.Black.copy(alpha = 0.24f)
        drawCircle(
            Brush.radialGradient(0f to shadow, (knobR - px) / shadowR to shadow, 1f to Color.Transparent, center = shadowAt, radius = shadowR),
            shadowR,
            shadowAt,
        )
        drawCircle(lerp(ToggleKnobOff, Color.White, progress), knobR, knob)
    }
}

private val ToggleTrackOff = Color.Black.copy(alpha = 0.42f)
private val ToggleTrackOn = Color.White.copy(alpha = 0.42f)
private val ToggleKnobOff = Color(245, 245, 245).copy(alpha = 0.78f)

/** The rounded corner the settings rows and plates share. */
internal val RowShape = RoundedCornerShape(26.dp)

/** Provides [ink] to [content]. */
@Composable
internal fun WithInk(ink: Ink, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalInk provides ink, content = content)
}
