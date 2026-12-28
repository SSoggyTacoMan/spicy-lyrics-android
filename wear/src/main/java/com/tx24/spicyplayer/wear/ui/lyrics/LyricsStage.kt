package com.tx24.spicyplayer.wear.ui.lyrics

import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.wear.anim.AnimStyle
import com.tx24.spicyplayer.wear.anim.Motion
import com.tx24.spicyplayer.wear.data.Diagnostics
import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.proto.displayText
import com.tx24.spicyplayer.wear.settings.Alignment
import com.tx24.spicyplayer.wear.settings.EffectLevel
import com.tx24.spicyplayer.wear.settings.LineSpacing
import com.tx24.spicyplayer.wear.settings.LookMetrics
import com.tx24.spicyplayer.wear.settings.MotionStyle
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TranslationMode
import com.tx24.spicyplayer.wear.settings.WearSettings
import com.tx24.spicyplayer.wear.ui.theme.WatchHaptics
import com.tx24.spicyplayer.wear.ui.theme.WatchMetrics
import com.tx24.spicyplayer.wear.ui.theme.lyricsFontFamily
import java.util.concurrent.Executors
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * The lyrics as they stand on the screen: measured, posed and scrolled. It's kept above the
 * navigation, so coming back from the settings or the queue finds them where they were instead of
 * measuring the song again.
 */
@Stable
internal class LyricsStage {
    val clock = LyricsClock()

    /** The song on the screen, measured. The last one stays until the next is ready, so it can fade. */
    var measured by mutableStateOf<Measured?>(null)

    /** Counts the times the screen came up: each names the song again. */
    var opened by mutableIntStateOf(0)

    /** The app has been open long enough for the last song, or the phone, to have been heard. */
    var settled by mutableStateOf(false)
    /** The song and the opening that have been named already. */
    var introduced: Pair<String, Int>? = null

    private var frame: LyricsFrame? = null
    private var frameStyle: AnimStyle? = null

    fun frame(style: AnimStyle): LyricsFrame = frame?.takeIf { frameStyle == style }
        ?: LyricsFrame(style).also { frame = it; frameStyle = style }

    private var timelineOf: Pair<WearLyrics, Boolean>? = null
    private var timeline: WearTimeline? = null

    fun timeline(lyrics: WearLyrics?, backgroundVocals: Boolean): WearTimeline? {
        if (lyrics == null) return null
        val (last, lastVocals) = timelineOf ?: (null to null)
        if (last === lyrics && lastVocals == backgroundVocals) return timeline
        // The phone says the same lyrics again as it connects, and the cache said them before it:
        // the same words keep their timeline, so the song isn't measured over.
        val same = last != null && lastVocals == backgroundVocals &&
            last.key == lyrics.key && last.type == lyrics.type && last.lines == lyrics.lines
        timelineOf = lyrics to backgroundVocals
        if (!same) timeline = WearTimeline(lyrics)
        return timeline
    }

    internal class Measured(val key: MeasureKey, val song: String?, val timeline: WearTimeline, val layout: LyricsLayout)
}

/** Everything a measured song depends on. */
internal data class MeasureKey(
    val timeline: WearTimeline,
    val fontSize: TextUnit,
    val widthPx: Int,
    val alignment: Alignment,
    val lineSpacing: LineSpacing,
    val interludeDots: Boolean,
    val romanization: RomanizationMode,
    val translation: TranslationMode,
    val backgroundVocals: Boolean,
    val style: AnimStyle,
    val font: FontFamily,
)

/** Measures [timeline] for the screen, off the main thread: every line and word at once used to freeze a song change. */
@Composable
internal fun MeasureLyrics(
    stage: LyricsStage,
    timeline: WearTimeline?,
    song: String?,
    frame: LyricsFrame,
    fontSize: TextUnit,
    metrics: WatchMetrics,
    settings: WearSettings,
    position: () -> Long,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 256)
    val font = lyricsFontFamily(settings)
    // The static page reads the timeline's own text, so its words are never measured.
    val key = timeline?.takeIf { it.synced }?.let {
        MeasureKey(
            it, fontSize, lyricColumnPx(metrics, settings, density), settings.alignment, settings.lineSpacing, settings.interludeDots,
            settings.romanizationMode, settings.translationMode, settings.backgroundVocals, settings.motionStyle.toAnimStyle(), font,
        )
    }
    LaunchedEffect(key, frame) {
        if (key == null || stage.measured?.key == key) return@LaunchedEffect
        val began = SystemClock.elapsedRealtime()
        // Only the words about to be seen are waited for; the rest follow once the song is up.
        // The clock is read here, on its own thread: reading it settles its drift.
        val from = position()
        val built = withContext(LayoutThread) {
            layoutOf(key, measurer, density, checkWanted = { ensureActive() }).also { it.prepareWords((it.active(from) - 1).coerceAtLeast(0), FIRST_ROWS) }
        }
        Diagnostics.measured = "${built.rows.size} rows in ${SystemClock.elapsedRealtime() - began} ms"
        Log.i("SpicyWear", "measured ${Diagnostics.measured}")
        // The hand's scroll can't leave the song: bounded by the first and last rows' focus.
        frame.manual.min = focusFor(built, 0)
        frame.manual.max = focusFor(built, built.rows.lastIndex.coerceAtLeast(0))
        frame.openOn(built, position())
        stage.measured = LyricsStage.Measured(key, song, key.timeline, built)
        val next = built.active(position())
        withContext(Dispatchers.Default) { built.prepareWords(next, keepGoing = { isActive }) }
    }
}

/**
 * Where a song is measured while the screen waits for it. A watch has two cores, and the screen's own
 * threads outrank an ordinary worker on both: there it got a twentieth of the time and a song took
 * seconds to appear.
 */
private val LayoutThread = Executors.newSingleThreadExecutor { work ->
    Thread({
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        work.run()
    }, "SpicyLayout").apply { isDaemon = true }
}.asCoroutineDispatcher()

private fun layoutOf(key: MeasureKey, measurer: TextMeasurer, density: Density, checkWanted: () -> Unit) = LyricsLayout(
    timeline = key.timeline,
    measurer = measurer,
    columnPx = key.widthPx,
    fontSize = key.fontSize,
    romanization = key.romanization,
    translation = key.translation,
    backgroundVocals = key.backgroundVocals,
    alignment = key.alignment,
    density = density,
    lineSpacing = key.lineSpacing,
    // Spring packs its lines a quarter tighter than Bloom, as the phone's layout does.
    gapEm = if (key.style == AnimStyle.Spring) BloomMotion.SPRING_GAP_EM else BloomMotion.GAP_EM,
    fontFamily = key.font,
    interludeDots = key.interludeDots,
    checkWanted = checkWanted,
)

internal fun lyricFontSize(settings: WearSettings, metrics: WatchMetrics, density: Density): TextUnit {
    // The size comes from the screen's dp, converted with the font scale left out so a large
    // system font can't blow the lyrics up.
    val system = if (settings.followFontScale) density.fontScale.coerceIn(0.85f, 1.3f) else 1f
    val px = metrics.diameterDp * LookMetrics.textShare(settings.linesShown, settings.textSize) * system * density.density
    return with(Density(density.density, fontScale = 1f)) { px.toSp() }
}

/** The lyric column's width comes from the screen, not a fixed dp, and never outgrows the circle. */
private fun lyricColumnPx(metrics: WatchMetrics, settings: WearSettings, density: Density): Int {
    val columnDp = min(
        metrics.diameterDp * LookMetrics.columnShare(settings.linesShown, settings.lineWidth),
        (metrics.diameterDp - 34).coerceAtLeast(118).toFloat(),
    )
    return with(density) { columnDp.dp.toPx() }.toInt()
}

internal fun EffectLevel.toMotion(): Motion = when (this) {
    EffectLevel.Full -> Motion.Full
    EffectLevel.Lite -> Motion.Lite
    EffectLevel.None -> Motion.None
}

internal fun MotionStyle.toAnimStyle(): AnimStyle = when (this) {
    MotionStyle.Bloom -> AnimStyle.Bloom
    MotionStyle.Spring -> AnimStyle.Spring
}

/** Where the song is on the watch: the watch's own clock, from the phone's last position. */
internal fun currentPosition(repository: WatchRepository, settings: WearSettings): Long =
    (repository.clock.positionAt(SystemClock.elapsedRealtime()) - settings.delayMs).coerceAtLeast(0L)

/** The lyric line at a position in the song, with its place in the list, for scrubbing. */
internal fun previewOf(timeline: WearTimeline?, settings: WearSettings): (Long) -> Pair<Int, String>? = { positionMs ->
    val index = timeline?.takeIf { it.synced }?.activeIndex(positionMs) ?: -1
    (timeline?.rows?.getOrNull(index) as? WearTimeline.Vocal)?.let {
        index to it.lead.displayText(
            replaceTranslation = settings.translationMode == TranslationMode.Replace,
            replaceRomanization = settings.romanizationMode == RomanizationMode.Replace,
        )
    }
}

/** The frame loop's state: what it writes and the pages read, kept out of the composables' bodies. */
@Stable
internal class LyricsClock {
    val backdropNs = mutableLongStateOf(0L)
    val secVersion = mutableLongStateOf(0L)
    val sungLine = mutableStateOf("")
    var lastBackdropNs = 0L
    private var lastSec = -1L
    private var sungRow = -2

    /** The static page announces the whole song as text; synced lyrics announce the line being sung. */
    fun resetFor(timeline: WearTimeline?, translationMode: TranslationMode, romanizationMode: RomanizationMode) {
        sungRow = -2
        sungLine.value = if (timeline != null && !timeline.synced) {
            timeline.rows.filterIsInstance<WearTimeline.Vocal>().joinToString(separator = "\n") { v ->
                // The same text the static page draws, translation and romanization included when they replace.
                v.lead.displayText(
                    replaceTranslation = translationMode == TranslationMode.Replace,
                    replaceRomanization = romanizationMode == RomanizationMode.Replace,
                )
            }
        } else ""
    }

    /** Updates the sung line only when [row] changes, so the loop doesn't rebuild the text every frame. Returns whether it changed. */
    fun sing(layout: LyricsLayout, row: Int): Boolean {
        if (row == sungRow) return false
        sungRow = row
        sungLine.value = lineTextAt(layout, row)
        return true
    }

    /** Bumps the seconds version when the clock's second changes, so the transport redraws once a second. */
    fun second(positionMs: Long) {
        val sec = positionMs / 1_000L
        if (sec != lastSec) {
            lastSec = sec
            secVersion.longValue = sec
        }
    }
}

/** What the frame loop runs for. A change of any of it starts the loop over. */
internal data class LoopInput(
    val ambient: Boolean,
    /** The words to move; null where there are none on the screen. */
    val layout: LyricsLayout?,
    /** The player is over the lyrics, or beside them: only its ring and the background move. */
    val covered: Boolean,
    val motion: Motion,
    val playing: Boolean,
)

/** The one loop of the screen's frames: ambient steps slowly, static lyrics move only the backdrop, synced lyrics tick every frame. */
internal suspend fun runLyricsFrames(
    clock: LyricsClock,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    input: LoopInput,
    haptic: HapticFeedback,
) {
    val layout = input.layout
    while (true) {
        when {
            // Dimmed with nothing to move on (no synced words, or paused), nothing wakes until
            // something changes and the loop starts over.
            input.ambient && (layout == null || !input.playing) -> {
                if (layout != null) clock.sing(layout, activeRow(layout, frame.poses, currentPosition(repository, settings)))
                awaitCancellation()
            }
            input.ambient -> {
                delay(AMBIENT_STEP_MS)
                if (layout != null) clock.sing(layout, activeRow(layout, frame.poses, currentPosition(repository, settings)))
            }
            // No words to step (static lyrics, or no lyrics at all): the backdrop alone moves, and
            // the player's ring where it's up.
            layout == null -> backdropStep(clock, repository, settings, frame)
            frame.quiet && !input.covered -> {
                delay(80)
                frame.wakeIfMoved(currentPosition(repository, settings))
            }
            else -> withFrameNanos { nanos -> frameStep(clock, repository, settings, frame, layout, input, haptic, nanos) }
        }
    }
}

/** The backdrop moves at its own rate with the motion setting on; the clock's seconds still tick over. */
private suspend fun backdropStep(clock: LyricsClock, repository: WatchRepository, settings: WearSettings, frame: LyricsFrame) {
    if (settings.shownMotion) {
        delay(1_000L / settings.powerMode.backdropFps)
        clock.backdropNs.longValue = System.nanoTime()
    } else {
        delay(200)
    }
    frame.tickChrome(System.nanoTime() / 1_000_000)
    clock.second(currentPosition(repository, settings))
}

private fun frameStep(
    clock: LyricsClock,
    repository: WatchRepository,
    settings: WearSettings,
    frame: LyricsFrame,
    layout: LyricsLayout,
    input: LoopInput,
    haptic: HapticFeedback,
    nanos: Long,
) {
    val position = currentPosition(repository, settings)
    if (input.covered) {
        // The player covers the lyrics: tick the chrome clock only.
        frame.tickChrome(nanos / 1_000_000)
    } else {
        val snapped = frame.tick(layout, position, nanos / 1_000_000, input.motion, settings.fadePrevious, settings.smoothScrolling)
        val row = activeRow(layout, frame.poses, position)
        // A soft tick as each line is reached while playing, so the lyrics' pace is felt as well as seen.
        if (clock.sing(layout, row) && settings.haptics && row >= 0 && input.playing) {
            haptic.performHapticFeedback(WatchHaptics.Line)
        }
        if (snapped >= 0 && settings.haptics) haptic.performHapticFeedback(WatchHaptics.Detent)
    }
    // The backdrop moves at its own rate (fewer frames while frames run long), and not at all
    // when the motion setting is off, where every redraw would draw the same still picture.
    val fps = if (settings.shownMotion) frame.quality.backdropFps(settings.powerMode) else 0
    Diagnostics.backdropFps = fps
    if (fps > 0 && nanos - clock.lastBackdropNs >= 1_000_000_000L / fps - FRAME_SLACK_NS) {
        clock.lastBackdropNs = nanos
        clock.backdropNs.longValue = nanos
    }
    clock.second(position)
}

/** The rows on the screen at first: the one before the song's, it, and the next two. */
private const val FIRST_ROWS = 4
/** A display frame a little early still counts for the background's turn. */
private const val FRAME_SLACK_NS = 2_000_000L
/** Dimmed on the wrist the screen shows one line, so it only has to be read a few times a second. */
private const val AMBIENT_STEP_MS = 250L
