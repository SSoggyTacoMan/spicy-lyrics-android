package com.tx24.spicyplayer.wear.ui.lyrics

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.wear.anim.AnimLine
import com.tx24.spicyplayer.wear.anim.AnimSpan
import com.tx24.spicyplayer.wear.anim.AnimWordGeometry
import com.tx24.spicyplayer.wear.anim.LineFit
import com.tx24.spicyplayer.wear.anim.WordDirection
import com.tx24.spicyplayer.wear.proto.WearLine
import com.tx24.spicyplayer.wear.proto.WearTimeline
import com.tx24.spicyplayer.wear.proto.WearWord
import com.tx24.spicyplayer.wear.settings.LookMetrics
import com.tx24.spicyplayer.wear.settings.Alignment
import com.tx24.spicyplayer.wear.settings.LineSpacing
import com.tx24.spicyplayer.wear.settings.RomanizationMode
import com.tx24.spicyplayer.wear.settings.TranslationMode

/**
 * The lyrics as the watch draws them: every line measured once for the size and width it's drawn
 * at, with each word's own layout so it can fill, swell and lift without redrawing the whole line
 * three times.
 *
 * [rows] is what the screen scrolls through; [animRows] is the same lyrics flattened into one line
 * per drawn line, so a background line moves on its own while it's sung over its lead.
 */
internal class LyricsLayout(
    val timeline: WearTimeline,
    private val measurer: TextMeasurer,
    /** The column's width in px, which the canvas centres on the screen. */
    val columnPx: Int,
    fontSize: TextUnit,
    romanization: RomanizationMode,
    translation: TranslationMode,
    backgroundVocals: Boolean,
    private val alignment: Alignment,
    private val density: Density,
    lineSpacing: LineSpacing,
    /** The room under a line, in em of the text size: Bloom's gap, or Spring's tighter one. */
    private val gapEm: Float,
    /** The typeface the lyrics are drawn in. */
    private val fontFamily: FontFamily,
    private val interludeDots: Boolean,
    /** Asked before each row: throws once nobody waits for this song any more. */
    checkWanted: () -> Unit = {},
) {
    sealed interface Row {
        val index: Int
        val heightPx: Float
        val startMs: Long
        /** When the singing in it is over, background vocals included. */
        val endMs: Long
        /** The room after this row, before the next: not part of the text being centred. */
        val gapPx: Float
        /** How far under the row's middle the eye rests while the song is on it. */
        val eyePx: Float get() = 0f
    }

    /** One row of drawn text: how far its middle is from the middle of its lyric row, and how wide it is. */
    class Extent(val fromMiddle: Float, val widthPx: Float)

    /** A word's slice of its line: where its letters sit, and its place in the line it came from. */
    class Word(
        /** Its place among the line's words, which is how the animator knows its pose. */
        val sourceIndex: Int,
        /** The box the word's letters cover in the line's layout. */
        val box: Rect,
        /** The word as it's drawn. */
        val text: String,
        measure: () -> TextLayoutResult,
        /** Where the word starts in the line's text, for the wrapped row it sits on. */
        val startOffset: Int,
        /**
         * The word's letters measured on their own, for a held word sung in syllables to swell
         * letter by letter. [Letter.x] is the letter's place in the word's own layout, so the
         * letters keep the positions the whole-word layout gave them.
         */
        val letters: List<Letter> = emptyList(),
        /** Read right to left: filled from the right, drawn out of the line so its letters join. */
        val rtl: Boolean = false,
    ) {
        /**
         * The word measured on its own, so it can be drawn once with its own fill. Measured the first
         * time it's asked for: a song has hundreds, and only those on the screen are waited for.
         */
        val layout: TextLayoutResult by lazy(measure)
    }

    /** One letter of a held word: measured on its own, at its place in the word's layout. */
    class Letter(
        measure: () -> TextLayoutResult,
        /** The letter's box in the word's own layout: a long word can wrap, so the top matters too. */
        val x: Float,
        val y: Float,
        val w: Float,
    ) {
        /** Measured the first time it's asked for, as [Word.layout] is. */
        val layout: TextLayoutResult by lazy(measure)
    }

    /** Where a line's letters are: its words, and how wide each row of its text and of what hangs under it is. */
    class Shape(val words: List<Word>, val rowWidths: List<FloatArray>)

    /**
     * A line of sung text: its drawn text, its words and what hangs under it. [shape] costs far more
     * than the text itself, so it's measured the first time it's asked for.
     */
    class Line(
        val lit: TextLayoutResult,
        /** The line as one string of text, for the screen reader. */
        val text: String,
        shape: () -> Shape,
        override val startMs: Long,
        override val endMs: Long,
        val opposite: Boolean,
        val lineTimed: Boolean,
        val background: Boolean,
        val under: List<TextLayoutResult>,
        val fontSizePx: Float,
        /** Where this line's pose sits in [animRows]. */
        val stateIndex: Int,
    ) : Row {
        val shape: Shape by lazy(shape)
        val words: List<Word> get() = shape.words
        override val index: Int = 0
        override val gapPx: Float = 0f
        override val heightPx: Float
            get() = lit.size.height.toFloat() + under.sumOf { it.size.height.toDouble() }.toFloat() + UNDER_GAP_PX
    }

    class Vocal(override val startMs: Long, val lead: Line, val background: List<Line>, rowIndex: Int, override val gapPx: Float) : Row {
        override val index: Int = rowIndex
        override val heightPx: Float = lead.heightPx + background.sumOf { it.heightPx.toDouble() }.toFloat() + gapPx
        override val endMs: Long = maxOf(lead.endMs, background.maxOfOrNull { it.endMs } ?: 0L)

        /** Every row of text in it, for fitting the whole to the round screen. */
        val extents: List<Extent> by lazy {
            buildList {
                val middle = (heightPx - gapPx) / 2f
                var top = 0f
                for (line in listOf(lead) + background) {
                    var y = top + line.fontSizePx * TOP_GAP
                    (listOf(line.lit) + line.under).forEachIndexed { index, text ->
                        val widths = line.shape.rowWidths[index]
                        for (row in 0 until text.lineCount) {
                            add(Extent(y + (text.getLineTop(row) + text.getLineBottom(row)) / 2f - middle, widths[row]))
                        }
                        y += text.size.height
                    }
                    top += line.heightPx
                }
            }
        }
    }

    /** A break in the singing, drawn as three dots that fill in turn and close again. */
    class Break(
        override val startMs: Long,
        override val endMs: Long,
        override val index: Int,
        val dotPx: Float,
        val stateIndex: Int,
        override val gapPx: Float,
        /** The dots sit above the middle, with the line to come close under them. */
        override val eyePx: Float,
    ) : Row {
        override val heightPx: Float = dotPx * 1.7f + gapPx
    }

    val rows: List<Row>
    /** The same lyrics as the animator sees them. */
    val animRows: List<AnimLine>
    /** Every row's top, in order. */
    val tops: FloatArray
    /** The size a line's text is drawn at, before a long line steps itself down. */
    val fontPx: Float

    init {
        val textAlign = when (alignment) {
            Alignment.Start -> TextAlign.Start
            Alignment.Center -> TextAlign.Center
            Alignment.End -> TextAlign.End
        }
        val lead = TextStyle(
            fontSize = fontSize,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            textAlign = textAlign,
            lineHeight = fontSize * LINE_HEIGHT,
        )
        fontPx = with(density) { fontSize.toPx() }
        val backing = lead.copy(fontSize = fontSize * BACKGROUND_SCALE, fontWeight = FontWeight.SemiBold)
        val under = TextStyle(
            fontSize = fontSize * UNDER_SCALE,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Medium,
            textAlign = textAlign,
            lineHeight = fontSize * UNDER_SCALE * LINE_HEIGHT,
        )
        val constraints = Constraints(maxWidth = columnPx)
        // Room under every line, so the words don't sit on top of each other on a small screen.
        val rowGap = fontPx * gapEm * lineSpacing.scale

        val built = ArrayList<Row>()
        val anim = ArrayList<AnimLine>()
        for (row in timeline.rows) {
            checkWanted()
            when (row) {
                is WearTimeline.Break -> {
                    if (!interludeDots) continue
                    val index = built.size
                    anim += AnimLine(
                        row = index,
                        startMs = row.startMs,
                        endMs = row.endMs,
                        dots = row.dots.map { AnimSpan(it.first, it.second) },
                    )
                    built += Break(row.startMs, row.endMs, index, fontPx * DOT_EM, anim.size - 1, rowGap * BREAK_GAP, fontPx * BREAK_EYE_EM)
                }
                is WearTimeline.Vocal -> {
                    val index = built.size
                    val first = line(row.lead, lead, under, constraints, romanization, translation, anim.size) ?: continue
                    // The lead stays the active line while its background vocals are still being
                    // sung, even if its own words have finished.
                    val groupEnd = maxOf(row.lead.endMs, row.background.maxOfOrNull { it.endMs } ?: 0L)
                    anim += animLineOf(index, row.lead, first, groupEnd)
                    val vocals = if (backgroundVocals) {
                        row.background.mapNotNull { background ->
                            val painted = line(background, backing, under, constraints, romanization, translation, anim.size)
                                ?: return@mapNotNull null
                            anim += animLineOf(index, background, painted)
                            painted
                        }
                    } else emptyList()
                    built += Vocal(row.startMs, first, vocals, index, rowGap)
                }
            }
        }
        rows = built
        animRows = anim
        tops = FloatArray(rows.size)
        var y = 0f
        for (row in rows) {
            tops[row.index] = y
            y += row.heightPx
        }
    }

    /**
     * The drawn row for [positionMs]: the song's own row, or the nearest one that is drawn. A break
     * with its dots turned off is skipped rather than leaving the screen on the line before it,
     * and a long instrumental still puts the next line in view.
     */
    fun active(positionMs: Long): Int {
        if (rows.isEmpty()) return -1
        val source = timeline.activeIndex(positionMs)
        if (source < 0) return if (positionMs < rows.first().startMs) -1 else 0
        val start = timeline.rows.getOrNull(source)?.startMs ?: return -1
        val exact = rows.indexOfFirst { it.startMs == start }
        if (exact >= 0) return exact
        return rows.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
    }

    /**
     * Measures the shapes and words nobody has asked for yet, from row [from] on and round to the
     * ones before it, so the next lines are ready by the time they're drawn: [count] rows in all.
     * [keepGoing] is asked between words.
     */
    fun prepareWords(from: Int, count: Int = rows.size, keepGoing: () -> Boolean = { true }) {
        for (step in 0 until count.coerceAtMost(rows.size)) {
            val row = rows[(from.coerceAtLeast(0) + step) % rows.size] as? Vocal ?: continue
            if (!keepGoing()) return
            row.extents
            for (line in listOf(row.lead) + row.background) {
                for (word in line.words) {
                    if (!keepGoing()) return
                    word.layout
                    for (letter in word.letters) letter.layout
                }
                animRows[line.stateIndex].geometry
            }
        }
    }

    /** One at a time: the measurer's memory isn't made for two threads, and the screen draws while [prepareWords] runs. */
    private fun measure(text: AnnotatedString, style: TextStyle, constraints: Constraints = Constraints()): TextLayoutResult =
        synchronized(measurer) { measurer.measure(text, style, constraints = constraints) }

    /**
     * [text] measured again for its letters to be asked about. The screen draws the one it was given
     * meanwhile, and a text can't be drawn and asked from two threads at once.
     */
    private fun ownCopy(text: TextLayoutResult): TextLayoutResult = with(text.layoutInput) {
        synchronized(measurer) { measurer.measure(this.text, style, constraints = constraints, skipCache = true) }
    }

    private fun rowWidths(text: TextLayoutResult) = FloatArray(text.lineCount) { text.getLineRight(it) - text.getLineLeft(it) }

    private fun animLineOf(row: Int, line: WearLine, painted: Line, endMs: Long = line.endMs): AnimLine = AnimLine(
        row = row,
        startMs = line.startMs,
        endMs = endMs,
        words = line.words.map { AnimSpan(it.startMs, it.endMs) },
        letters = line.words.map { word -> word.letters.map { AnimSpan(it.startMs, it.endMs) } },
        // A line drawn as its translation is timed as a whole, whatever the wire said.
        lineTimed = painted.lineTimed,
        background = line.background,
        attached = line.words.map { it.attached },
        text = line.words.map { it.text },
        measureGeometry = {
            val words = painted.words
            // The space between two words on the same row, as laid out, or the phone's default.
            var gap = BloomMotion.DEFAULT_GAP_EM * painted.fontSizePx
            for (i in 1 until words.size) {
                val before = words[i - 1]
                val after = words[i]
                val sameRow = painted.lit.getLineForOffset(before.startOffset) ==
                    painted.lit.getLineForOffset(after.startOffset)
                if (!sameRow) continue
                // To the right of the word before, or to its left in right-to-left text.
                val between = maxOf(after.box.left - before.box.right, before.box.left - after.box.right)
                if (between > 0f) {
                    gap = between
                    break
                }
            }
            // One strip end to end across wrapped rows, each box holding the space after it, as
            // the phone's LineSweepGeometry lays it out.
            var run = 0f
            val stripX = FloatArray(words.size)
            val spanWidths = FloatArray(words.size)
            for (i in words.indices) {
                val word = words[i]
                val next = words.getOrNull(i + 1)
                val glued = next != null && line.words.getOrNull(next.sourceIndex)?.attached == true
                val span = word.box.width + if (next != null && next.sourceIndex != word.sourceIndex && !glued) gap else 0f
                stripX[i] = run
                spanWidths[i] = span
                run += span
            }
            words.mapIndexed { index, word ->
                val wordRow = painted.lit.getLineForOffset(word.startOffset)
                val previousRow = words.getOrNull(index - 1)?.let { painted.lit.getLineForOffset(it.startOffset) }
                val nextRow = words.getOrNull(index + 1)?.let { painted.lit.getLineForOffset(it.startOffset) }
                // The letters' own boxes, for the fill to keep their pace and the swell to draw
                // per letter, only when the word is drawn as its own text, not swapped for its
                // romanization.
                AnimWordGeometry(
                    x = stripX[index],
                    width = word.box.width,
                    row = wordRow,
                    rowStart = previousRow == null || previousRow != wordRow,
                    rowEnd = nextRow == null || nextRow != wordRow,
                    letters = word.text.count { it.isLetterOrDigit() },
                    letterX = FloatArray(word.letters.size) { word.letters[it].x },
                    letterW = FloatArray(word.letters.size) { word.letters[it].w },
                    spanWidth = spanWidths[index],
                )
            }
        },
    )

    /**
     * Each sung letter measured on its own, with its box in the word's own layout, when the source
     * word carries letter times and is drawn as its own text. Empty when there are none, which
     * makes the fill and the swell fall back to the whole word.
     */
    private fun letterLayouts(
        source: WearWord?,
        part: String,
        word: () -> TextLayoutResult,
        style: TextStyle,
    ): List<Letter> {
        val letters = source?.letters.orEmpty()
        if (letters.size < 2 || source == null || part != source.text) return emptyList()
        if (letters.sumOf { it.char.length } != part.length) return emptyList()
        val wordLayout = ownCopy(word())
        val out = ArrayList<Letter>(letters.size)
        // Each letter ends where the next begins, so one look a letter is enough: a look costs the
        // whole row's measuring again.
        val starts = IntArray(letters.size)
        var offset = 0
        for (i in letters.indices) {
            starts[i] = offset.coerceAtMost(part.length - 1)
            offset += letters[i].char.length
        }
        val x = runCatching { FloatArray(letters.size) { wordLayout.getHorizontalPosition(starts[it], usePrimaryDirection = true) } }
            .getOrNull() ?: return emptyList()
        val end = runCatching { wordLayout.getBoundingBox(part.length - 1).right }.getOrNull() ?: return emptyList()
        for (i in letters.indices) {
            val letter = letters[i].char
            out += Letter(
                measure = { measure(AnnotatedString(letter), style.copy(color = Color.White)) },
                x = x[i],
                y = wordLayout.getLineTop(wordLayout.getLineForOffset(starts[i])),
                w = ((if (i < letters.lastIndex) x[i + 1] else end) - x[i]).coerceAtLeast(1f),
            )
        }
        return out
    }

    private fun line(
        line: WearLine,
        baseStyle: TextStyle,
        underStyle: TextStyle,
        constraints: Constraints,
        romanization: RomanizationMode,
        translation: TranslationMode,
        stateIndex: Int,
    ): Line? {
        val spans = ArrayList<Pair<Int, Pair<Int, Int>>>()
        var last: Char? = null
        val replaceWithRomanized = romanization == RomanizationMode.Replace
        // Replace mode draws the translation instead of the words: it has no word timing of its
        // own, so the line is timed as a whole, like the phone's Replace.
        val replaceWithTranslation = translation == TranslationMode.Replace && !line.translation.isNullOrBlank()
        val text = buildAnnotatedString {
            if (replaceWithTranslation) {
                append(line.translation)
            } else {
                line.words.forEachIndexed { index, word ->
                    val part = when {
                        replaceWithRomanized -> word.romanized?.takeIf { it.isNotBlank() } ?: word.text
                        else -> word.text.ifEmpty { word.romanized.orEmpty() }
                    }
                    if (part.isEmpty()) return@forEachIndexed
                    if (length > 0 && !word.attached && last?.isWhitespace() != true && !part.first().isWhitespace()) append(' ')
                    val first = length
                    append(part)
                    last = part.last()
                    spans += index to (first to length)
                }
            }
        }
        if (text.isEmpty()) return null
        // A long line steps down a little to save a row, then wraps: it's never too small to read.
        fun styleAt(factor: Float) =
            if (factor == 1f) baseStyle else baseStyle.copy(fontSize = baseStyle.fontSize * factor, lineHeight = baseStyle.lineHeight * factor)
        val measured = HashMap<Float, TextLayoutResult>()
        fun litAt(factor: Float) = measured.getOrPut(factor) {
            measure(text, styleAt(factor).copy(color = Color.White), constraints = constraints)
        }
        val factor = LineFit.factor(baseStyle.fontSize.value) { litAt(it).lineCount }
        val style = styleAt(factor)
        val lit = litAt(factor)
        val shrunk = underStyle.copy(
            fontSize = underStyle.fontSize * factor,
            lineHeight = underStyle.lineHeight * factor,
        )
        val below = ArrayList<TextLayoutResult>()
        if (!replaceWithTranslation && romanization == RomanizationMode.Under && line.words.any { !it.romanized.isNullOrBlank() }) {
            below += measure(
                AnnotatedString(romanized(line.words)),
                shrunk.copy(color = Color.White.copy(alpha = UNDER_ROMANIZATION_ALPHA)),
                constraints = constraints,
            )
        }
        val translated = line.translation
        if (translation == TranslationMode.Under && !translated.isNullOrBlank()) {
            below += measure(
                AnnotatedString(translated),
                shrunk.copy(color = Color.White.copy(alpha = UNDER_TRANSLATION_ALPHA)),
                constraints = constraints,
            )
        }
        return Line(
            lit = lit,
            text = text.toString(),
            shape = {
                val asked = ownCopy(lit)
                Shape(
                    words = wordsOf(line, spans, asked, style),
                    rowWidths = listOf(rowWidths(asked)) + below.map { rowWidths(ownCopy(it)) },
                )
            },
            startMs = line.startMs,
            endMs = line.endMs,
            opposite = line.opposite,
            lineTimed = line.lineTimed || replaceWithTranslation,
            background = line.background,
            under = below,
            fontSizePx = with(density) { style.fontSize.toPx() },
            stateIndex = stateIndex,
        )
    }

    /** [line]'s words, each [spans] of the text [lit] shows. */
    private fun wordsOf(line: WearLine, spans: List<Pair<Int, Pair<Int, Int>>>, lit: TextLayoutResult, style: TextStyle): List<Word> {
        val text = lit.layoutInput.text.text
        return spans.mapNotNull { (index, range) ->
            val box = boxOf(lit, range.first, range.second) ?: return@mapNotNull null
            val part = text.substring(range.first, range.second)
            val wordLayout = { measure(AnnotatedString(part), style.copy(color = Color.White)) }
            val rtl = WordDirection.isRtl(part, text)
            Word(
                sourceIndex = index,
                box = box,
                text = part,
                measure = wordLayout,
                startOffset = range.first,
                // Right-to-left words are never split into letters, as on the phone.
                letters = if (rtl) emptyList() else letterLayouts(line.words.getOrNull(index), part, wordLayout, style),
                rtl = rtl,
            )
        }
    }

    /** The words as they read, romanized where the source had it. */
    private fun romanized(words: List<WearWord>): String = buildString {
        for (word in words) {
            val part = word.romanized?.takeIf { it.isNotBlank() } ?: word.text
            if (part.isEmpty()) continue
            if (isNotEmpty() && !word.attached && !last().isWhitespace() && !part.first().isWhitespace()) append(' ')
            append(part)
        }
    }

    companion object {
        const val BACKGROUND_SCALE = 0.74f
        const val UNDER_SCALE = LookMetrics.UNDER_SCALE
        /** A break's dot across, against the text: the size of the phone's. */
        const val DOT_EM = 0.36f
        const val UNDER_GAP_PX = 6f
        /** How tall a wrapped text row is, as a share of the text size: tighter than the font's own. */
        const val LINE_HEIGHT = 1.12f
        /** The room after a break's dots, against the room after a line. */
        const val BREAK_GAP = 0.55f
        /** How far under a break's dots the eye rests, in em of the text. */
        const val BREAK_EYE_EM = 0.6f
        /** A hair of room above a line's text, so its accents aren't clipped. */
        const val TOP_GAP = 0.10f
        private const val UNDER_ROMANIZATION_ALPHA = 0.5f
        private const val UNDER_TRANSLATION_ALPHA = 0.45f

        /** The box [first, end) covers, across the rows it wraps over. */
        private fun boxOf(layout: TextLayoutResult, first: Int, end: Int): Rect? {
            if (end <= first) return null
            val length = layout.layoutInput.text.length
            if (length == 0) return null
            var top = Float.MAX_VALUE
            var bottom = -Float.MAX_VALUE
            var left = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            val startLine = layout.getLineForOffset(first.coerceIn(0, length - 1))
            val endLine = layout.getLineForOffset((end - 1).coerceIn(0, length - 1))
            for (row in startLine..endLine) {
                val from = maxOf(first, layout.getLineStart(row))
                val to = minOf(end, layout.getLineEnd(row))
                if (to <= from) continue
                top = minOf(top, layout.getLineTop(row))
                bottom = maxOf(bottom, layout.getLineBottom(row))
                // A question about one letter measures its whole row, so a word that reads one way
                // is asked for its two ends; only one that mixes both ways needs every letter.
                val direction = layout.getBidiRunDirection(from)
                val oneWay = (from + 1 until to).all { layout.getBidiRunDirection(it) == direction }
                if (oneWay && to < layout.getLineEnd(row)) {
                    val a = layout.getHorizontalPosition(from, usePrimaryDirection = true)
                    val b = layout.getHorizontalPosition(to, usePrimaryDirection = layout.getBidiRunDirection(to) == direction)
                    left = minOf(left, a, b)
                    right = maxOf(right, a, b)
                    continue
                }
                for (offset in from until to step if (oneWay) (to - 1 - from).coerceAtLeast(1) else 1) {
                    val letter = layout.getBoundingBox(offset)
                    left = minOf(left, letter.left)
                    right = maxOf(right, letter.right)
                }
            }
            if (right <= left || bottom <= top) return null
            return Rect(left, top, right, bottom)
        }
    }
}
