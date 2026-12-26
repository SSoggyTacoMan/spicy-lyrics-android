package com.tx24.spicyplayer.wear.anim

import com.tx24.spicyplayer.lyrics.spicy.animation.BloomMotion
import com.tx24.spicyplayer.lyrics.spicy.parser.GraphemeSegmenter
import com.tx24.spicyplayer.lyrics.spicy.parser.RtlDetector

/**
 * What Bloom needs of a line that never changes while it's sung, worked out once: the sweep's
 * spans, each word's letter times, and which words swell letter by letter.
 */
internal class BloomPlan(line: AnimLine) {
    /** A held word, however many glued parts it is sung in, and the flame its letters share. */
    class Run(
        /** Its first word's index among the line's. */
        val first: Int,
        /** The words of it whose letters swell. */
        private val members: IntArray,
        /** When its first letter starts, and how long the word lasts from there. */
        val startMs: Long,
        val durationMs: Long,
        val letterCount: Int,
    ) {
        private var widths: FloatArray? = null

        /** The letters' widths in em of [textPx], which the flame's push is worked out from. */
        fun widthsEm(line: AnimLine, textPx: Float): FloatArray = widths ?: FloatArray(letterCount).also { out ->
            var at = 0
            for (m in members) {
                val w = line.geometry[m].letterW
                for (k in line.letters[m].indices) out[at++] = if (textPx > 0f) w[k] / textPx else 0f
            }
            widths = out
        }
    }

    private val n = line.words.size
    val starts = LongArray(n) { line.words[it].startMs }
    val ends = LongArray(n) { line.words[it].endMs }
    val spans: Array<BloomMotion.Span?> = Array(n) { i ->
        line.geometry.getOrNull(i)?.let { g ->
            BloomMotion.Span(g.x, g.spanWidth, BloomMotion.reach(g.letters, split = false, rowEnd = g.rowEnd), g.rowStart, g.rowEnd)
        }
    }

    /** Whether word [i] has its own letter times, measured letter by letter. */
    private fun lettered(line: AnimLine, i: Int): Boolean {
        val letters = line.letters.getOrNull(i).orEmpty()
        val g = line.geometry.getOrNull(i)
        return letters.size >= 2 && g != null && g.letterX.size == letters.size && g.letterW.size == letters.size
    }

    /** Each lettered word's letter starts and ends, for the fill to keep their pace. */
    val letterTimes: Array<Pair<LongArray, LongArray>?> = Array(n) { i ->
        if (!lettered(line, i)) null else {
            val letters = line.letters[i]
            LongArray(letters.size) { letters[it].startMs } to LongArray(letters.size) { letters[it].endMs }
        }
    }

    /** Per word, the held word it swells with; null for one that only lifts. */
    val run: Array<Run?> = arrayOfNulls(n)

    /** Per word, where its letters sit in its run's flame. */
    val offset = IntArray(n)

    init {
        var first = 0
        while (first < n) {
            var after = first + 1
            while (after < n && line.attached.getOrElse(after) { false } &&
                !startsNewWord(line.text.getOrElse(after - 1) { "" }, line.text.getOrElse(after) { "" })
            ) after++
            heldRun(line, first, after)?.let { (held, members) -> members.forEach { run[it] = held } }
            first = after
        }
    }

    /**
     * The run of words [first] until [after] as a held word, by the phone's Bloom rules: a second
     * or longer, two to seven letters, left to right, and never a background vocal. Each part
     * with letters of its own swells; the offsets are filled in on the way.
     */
    private fun heldRun(line: AnimLine, first: Int, after: Int): Pair<Run, IntArray>? {
        if (line.background) return null
        val members = (first until after).filter { letterTimes[it] != null }.toIntArray()
        if (members.isEmpty()) return null
        val parts = (first until after).map { line.text.getOrElse(it) { "" } }
        val count = members.sumOf { line.letters[it].size }
        val graphemes = if (parts.all { it.isNotEmpty() }) GraphemeSegmenter.segment(parts.joinToString("")).size else count
        val length = (first until after).maxOf { ends[it] } - starts[first]
        if (length < HELD_MIN_MS || graphemes !in HELD_LETTERS || parts.any(RtlDetector::isRtl)) return null
        var at = 0
        for (m in members) {
            offset[m] = at
            at += line.letters[m].size
        }
        val head = members.first()
        val startMs = line.letters[head].first().startMs
        val durationMs = (members.maxOf { ends[it] } - starts[head]).coerceAtLeast(1L)
        return Run(first, members, startMs, durationMs, count) to members
    }

    private companion object {
        const val HELD_MIN_MS = 1_000L
        val HELD_LETTERS = 2..7

        // The same junctions the phone treats as a new word: across a hyphen, dash or slash, or
        // next to a script written without spaces between words (Chinese, Japanese, Thai...),
        // where glued only means the same line.
        val WORD_JOINERS = "-‐‑‒–—―/".map(Char::code).toSet()
        val UNSPACED_RANGES = listOf(
            0x0E00..0x0EFF, 0x1000..0x109F, 0x1780..0x17FF,
            0x2E80..0x2FDF, 0x3005..0x3007, 0x3021..0x3029, 0x3038..0x303B,
            0x3040..0x30FF, 0x31F0..0x31FF, 0x3400..0x4DBF, 0x4E00..0x9FFF,
            0xF900..0xFAFF, 0xFF66..0xFF9F, 0x20000..0x323AF,
        )

        fun isUnspaced(codePoint: Int) = UNSPACED_RANGES.any { codePoint in it }

        fun startsNewWord(prev: String, next: String): Boolean {
            val before = prev.trimEnd()
            val after = next.trimStart()
            if (before.isEmpty() || after.isEmpty()) return true
            val last = before.codePointBefore(before.length)
            val first = after.codePointAt(0)
            return last in WORD_JOINERS || first in WORD_JOINERS || isUnspaced(last) || isUnspaced(first)
        }
    }
}
