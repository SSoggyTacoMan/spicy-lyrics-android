package com.tx24.spicyplayer.wear.ui.background

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.BackgroundMotionTuning
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.MotionClock
import com.tx24.spicyplayer.lyrics.spicy.canvas.kawarp.SongEnergy
import com.tx24.spicyplayer.wear.settings.BackgroundStyle
import com.tx24.spicyplayer.wear.ui.theme.WearColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * The screen behind the lyrics.
 *
 * The phone sends a blurred still of the cover with every song, and the watch runs the phone's own
 * Kawarp shader on it where the GPU can (Android 13+): the same domain warp and grading the phone
 * draws, at a watch's size. The warp is rendered into an offscreen buffer a third of the screen
 * and scaled up: the shader's cost follows its pixels, and at a watch's size the finest warp
 * detail doesn't survive the upscale anyway. A new song crossfades through the shader's own `uBlend`, so the
 * change is a melt rather than a cut. Older watches get the blurred still itself, drifting
 * slowly rather than a grid of cells pretending to be a shader. With no still at all, the song's
 * colour is built into a few soft fields instead.
 *
 * The shade over the picture (the dim, the vignette and the bed under the words) is a buffer of
 * its own too, painted once and composited from then on. The warp's clock comes
 * from the page's single frame loop ([timeNs]), throttled to 24 fps there.
 */
/** How dark the bed under the words goes, and where it is centred, as a share of the height. */
private const val TEXT_BED = 0.34f
private const val TEXT_BED_Y = 0.46f
/** The warp layer's size as a share of the screen: the shader's cost follows its pixels. */
private const val WARP_LAYER = 1f / 3f
/** A song change's crossfade, in milliseconds. */
private const val CROSSFADE_MS = 700

/** The music the background moves to: whether it plays, and how loud the song is along its length where that's known. */
internal class BackdropMusic(val playing: Boolean, val energy: SongEnergy?)

/**
 * The background's own time: it runs faster through loud passages and nearly stops with the music,
 * on the phone's own clock ([MotionClock]), slowed for a wrist by the shader's speed. Main thread.
 */
private class BackdropClock {
    private val clock = MotionClock()
    private var lastNs = 0L

    /** Seconds of the background's motion at an unremarkable loudness. */
    val seconds: Float get() = clock.time / NORMAL_RATE
    val scale: Float get() = clock.scale

    /** Once for each new [nanos]: drawing the same frame twice moves nothing. */
    fun advance(nanos: Long, positionSeconds: Float, music: BackdropMusic) {
        if (nanos == lastNs) return
        val dt = if (lastNs == 0L) 0f else (nanos - lastNs) / 1_000_000_000f
        lastNs = nanos
        clock.step(dt, positionSeconds, music.playing, music.energy)
    }

    private companion object {
        const val NORMAL_RATE = BackgroundMotionTuning.RATE_UNANALYZED * BackgroundMotionTuning.MOTION_INTENSITY
    }
}

/** One for the app: the lyrics and the song page show the same background, and swiping between them must not jump it. */
private val SharedClock = BackdropClock()

@Composable
internal fun SongBackdrop(
    style: BackgroundStyle,
    backdrop: ImageBitmap?,
    cover: ImageBitmap?,
    accent: Color,
    motion: Boolean,
    dim: Float,
    /**
     * The page's frame clock, in nanoseconds; read in the draw block so only this canvas redraws.
     * Null holds the background where it is: a list's screen has no frames of its own.
     */
    timeNs: (() -> Long)?,
    music: BackdropMusic,
    positionSeconds: () -> Float,
    modifier: Modifier = Modifier,
) {
    val clock = SharedClock
    // RuntimeShader needs Android 13+; on older watches the blurred still is drawn instead.
    val renderer = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) KawarpRenderer() else null
    }
    val still = when (style) {
        BackgroundStyle.Kawarp -> backdrop ?: cover
        BackgroundStyle.Cover -> cover
        BackgroundStyle.Song, BackgroundStyle.Black -> null
    }
    // A software canvas (an emulator without a GPU, a screenshot) can't run a RuntimeShader.
    val hardware = LocalView.current.isHardwareAccelerated
    // The picture melts into the next one, or into the song's colours while there is none: never a
    // cut. It runs on its own clock, so it also ends while the background holds still.
    val melt = remember { StillMelt(still) }
    val blend = remember { Animatable(1f) }
    melt.show(still)
    LaunchedEffect(still) {
        if (melt.begun) return@LaunchedEffect
        blend.snapTo(0f)
        melt.begun = true
        blend.animateTo(1f, tween(CROSSFADE_MS))
    }
    val paint = remember(style, melt.current, melt.previous, hardware) {
        val shown = melt.current ?: melt.previous
        if (style == BackgroundStyle.Kawarp && shown != null && hardware && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // texCur is what shows at uBlend 0, texNext at 1: the old song melts into the new.
            runCatching { kawarpPaint(melt.previous ?: shown, shown) }.getOrNull()
        } else null
    }
    // Two layers: the picture, which moves, and the shade over it, which doesn't. Drawn in one
    // canvas the shade would be four full-screen passes every background frame for nothing.
    Box(modifier) {
        // The warp renders into a third-size buffer and is scaled up: a ninth of the pixels, all
        // of the motion. Without Offscreen the layer would only scale the drawing, and the shader
        // would still run for every pixel of the screen.
        Canvas(
            Modifier
                .fillMaxSize(WARP_LAYER)
                .graphicsLayer {
                    scaleX = 1f / WARP_LAYER
                    scaleY = 1f / WARP_LAYER
                    transformOrigin = TransformOrigin(0f, 0f)
                    compositingStrategy = CompositingStrategy.Offscreen
                },
        ) {
            drawRect(WearColors.Background)
            val nanos = timeNs?.invoke()
            if (motion && nanos != null) clock.advance(nanos, positionSeconds(), music)
            val seconds = if (motion) clock.seconds else 0f
            if (style == BackgroundStyle.Black) return@Canvas
            // Read whether or not the melt has begun, so its first step draws.
            val value = blend.value
            val p = if (melt.begun) value else 0f
            val current = melt.current
            val previous = melt.previous
            // How much of the picture there is over the song's colours: all of it between two pictures.
            val alpha = when {
                current != null && previous != null -> 1f
                current != null -> p
                previous != null -> 1f - p
                else -> 0f
            }
            if (alpha < 1f) drawColourField(accent, seconds)
            if (alpha <= 0f) return@Canvas
            // A still background is a still: no shader work, no battery, when the motion setting is off.
            val warped = motion && paint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                renderer?.draw(this, paint, seconds, clock.scale, blend = p, alpha = alpha) == true
            if (warped) return@Canvas
            val (zoom, turn) = if (style == BackgroundStyle.Cover) 1.16f to 1.8f else 1.12f to 1.2f
            if (previous != null) drawHeldStill(previous, seconds, motion, zoom, turn, if (current != null) 1f else alpha)
            if (current != null) drawHeldStill(current, seconds, motion, zoom, turn, p)
        }
        if (style == BackgroundStyle.Black) return@Box
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            // The lyrics are the brightest thing on the screen, so the background steps back.
            drawRect(Color.Black.copy(alpha = dim))
            drawVignette()
            // A soft bed under the words, where the song's brightest colours would otherwise sit
            // right behind them: the rim keeps the full picture, the middle keeps the text legible.
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = TEXT_BED), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * TEXT_BED_Y),
                    radius = size.height * 0.58f,
                ),
            )
        }
    }
}

/** The picture on the screen and the one before it, changed in the very frame a new one comes. */
private class StillMelt(var current: ImageBitmap?) {
    var previous: ImageBitmap? = null
    /** Its fade is running, or over. */
    var begun = true

    fun show(still: ImageBitmap?) {
        if (still === current) return
        previous = current
        current = still
        begun = false
    }
}

/**
 * The phone's blurred texture through its own shader. It draws into whatever canvas it's given:
 * a RuntimeShader needs the GPU. If the canvas refuses a shader (an emulator with software
 * rendering), the caller draws the blurred still instead, once.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class KawarpRenderer {
    private var failed = false

    fun draw(scope: DrawScope, paint: Paint, seconds: Float, zoom: Float, blend: Float, alpha: Float): Boolean {
        if (failed) return false
        return runCatching {
            val shader = paint.shader as RuntimeShader
            shader.setFloatUniform("uResolution", scope.size.width, scope.size.height)
            shader.setFloatUniform("uTime", WARP_START_SECONDS + seconds * WARP_SPEED)
            shader.setFloatUniform("uScale", zoom)
            shader.setFloatUniform("uBlend", blend)
            paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
            scope.drawIntoCanvas { it.nativeCanvas.drawPaint(paint) }
            true
        }.getOrElse {
            Log.w("SpicyWear", "Kawarp shader unavailable; drawing the blurred still", it)
            failed = true
            false
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun kawarpPaint(current: ImageBitmap, next: ImageBitmap): Paint {
    fun texture(image: ImageBitmap) = BitmapShader(image.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        filterMode = BitmapShader.FILTER_MODE_LINEAR
    }
    val shader = RuntimeShader(KAWARP_AGSL).apply {
        setFloatUniform("uBlend", 0f)
        setFloatUniform("uIntensity", WARP_INTENSITY)
        setFloatUniform("uSaturation", WARP_SATURATION)
        setFloatUniform("uDithering", 0.006f)
        setFloatUniform("uScale", 1f)
        setInputShader("texCur", texture(current))
        setInputShader("texNext", texture(next))
    }
    return Paint().apply {
        this.shader = shader
        isAntiAlias = false
    }
}

/** A blurred still, drifting and turning slowly: the fallback where the shader can't run. */
private fun DrawScope.drawHeldStill(image: ImageBitmap, seconds: Float, motion: Boolean, zoom: Float, turn: Float, alpha: Float) {
    val t = if (motion) seconds else 0f
    val grow = zoom + 0.025f * sin(t * 0.09f)
    val degrees = sin(t * 0.05f) * turn
    rotate(degrees = degrees, pivot = Offset(size.width / 2f, size.height / 2f)) {
        scale(scaleX = grow, scaleY = grow, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawImage(
                image = image,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(image.width, image.height),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = alpha,
                filterQuality = FilterQuality.Low,
            )
        }
    }
}

/** No still to work from: soft fields of the song's colour, drifting slowly past each other. */
private fun DrawScope.drawColourField(accent: Color, seconds: Float) {
    val deep = lerp(Color.Black, accent, 0.62f)
    val glow = lerp(accent, Color.White, 0.16f)
    val t = seconds * 0.07f
    val phases = floatArrayOf(0f, 2.1f, 4.2f, 1.1f)
    for (index in phases.indices) {
        val phase = t + phases[index]
        val centre = Offset(
            x = size.width * (0.5f + 0.25f * sin(phase * 0.85f + index * 1.4f)),
            y = size.height * (0.44f + 0.21f * cos(phase * 1.05f + index * 1.7f)),
        )
        val radius = size.maxDimension * (0.62f - index * 0.08f)
        val colour = if (index == 0) glow else deep
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colour.copy(alpha = 0.44f - index * 0.075f), Color.Transparent),
                center = centre,
                radius = radius,
            ),
            radius = radius,
            center = centre,
        )
    }
}

/** A round screen's rim, darker than its middle, so the lyrics sit in light rather than on an edge. */
private fun DrawScope.drawVignette() {
    val centre = Offset(size.width / 2f, size.height / 2f)
    drawRect(
        brush = Brush.radialGradient(
            0f to Color.Transparent,
            0.62f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.60f),
            center = centre,
            radius = size.maxDimension * 0.66f,
        ),
        size = size,
    )
}

/** How far into the warp's slow motion the background starts. */
private const val WARP_START_SECONDS = 40f
/** How fast the watch's clock feeds the shader: slower than the phone, so it reads under lyrics. */
private const val WARP_SPEED = 0.35f
private const val WARP_INTENSITY = 0.72f
private const val WARP_SATURATION = 1.35f
