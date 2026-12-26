package com.tx24.spicyplayer.lyrics.spicy.canvas

import com.tx24.spicyplayer.lyrics.spicy.models.FooterLine
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.verticalScrollAxisRange
import androidx.compose.ui.unit.IntOffset
import com.tx24.spicyplayer.lyrics.spicy.models.Word
import kotlin.math.roundToInt

/**
 * The lyrics for a screen reader. They're drawn on a canvas, so each line gets an unseen node
 * where it's drawn: read in order, double-tapped to seek there, and scrolled like a list.
 * Takes no touches, so it changes nothing for anyone else.
 */
@Composable
internal fun LyricsAccessibilityLines(
    layouts: List<LineLayout>,
    /** Lines that aren't drawn right now, by index. */
    hidden: (Int) -> Boolean,
    romanized: Boolean,
    activeLine: () -> Int,
    /** A line's drawn top in the view, read when it is placed, so scrolling moves the nodes. */
    top: (Int) -> Float,
    scrolled: () -> Float,
    contentHeight: () -> Float,
    onScrollBy: (Float) -> Unit,
    /** Null where lines can't be sought (lyrics without timing). */
    onSeek: ((LineLayout) -> Unit)?,
    /** The credits after the lyrics, and where they're drawn. */
    credits: List<FooterLine>,
    creditsTop: () -> Float,
    creditsHeight: Float,
    onProfile: (FooterLine) -> Unit,
) {
    val density = LocalDensity.current
    val active = activeLine()
    Box(
        Modifier.fillMaxSize().semantics {
            isTraversalGroup = true
            verticalScrollAxisRange = ScrollAxisRange(scrolled, contentHeight)
            scrollBy { _, y ->
                onScrollBy(y)
                true
            }
        },
    ) {
        layouts.forEachIndexed { index, layout ->
            val text = if (layout.isInterlude || layout.isSongwriter) "" else spokenText(layout.line.words, romanized)
            if (text.isBlank() || hidden(index)) return@forEachIndexed
            key(index) {
                Box(
                    Modifier
                        .offset { IntOffset(0, top(index).roundToInt()) }
                        .fillMaxWidth()
                        .height(with(density) { layout.height.toDp() })
                        .semantics {
                            contentDescription = text
                            if (index == active) stateDescription = "Singing now"
                            if (onSeek != null) onClick(label = "Seek here") {
                                onSeek(layout)
                                true
                            }
                        },
                )
            }
        }
        if (credits.isNotEmpty()) Box(
            Modifier
                .offset { IntOffset(0, creditsTop().roundToInt()) }
                .fillMaxWidth()
                .height(with(density) { creditsHeight.toDp() })
                .creditsSemantics(credits, onProfile),
        )
    }
}

/** [lines] read aloud, with an action for each profile they link to. */
internal fun Modifier.creditsSemantics(lines: List<FooterLine>, onProfile: ((FooterLine) -> Unit)?): Modifier = semantics {
    contentDescription = spokenCredits(lines)
    if (onProfile != null) {
        customActions = lines.flatMap { it.parts.ifEmpty { listOf(it) } }.filter { it.profileUrl != null }.map { credit ->
            CustomAccessibilityAction(credit.name?.let { "Open @$it's profile" } ?: "Open the profile") {
                onProfile(credit)
                true
            }
        }
    }
}

internal fun spokenCredits(lines: List<FooterLine>): String = lines.joinToString(". ") { line ->
    (listOf(line.text) + line.parts.map { it.text }).filter(String::isNotBlank).joinToString(", ")
}

/**
 * A line's words as read aloud: glued syllables joined, the rest spaced. A line with nothing but
 * its romanization is read by that, as it's drawn.
 */
internal fun spokenText(words: List<Word>, romanized: Boolean): String = buildString {
    val romanize = romanized || words.none { it.text.isNotBlank() }
    for (word in words) {
        val text = (if (romanize) word.romanizedText else null) ?: word.text
        if (isNotEmpty() && !word.isPartOfWord && text.isNotEmpty()) append(' ')
        append(text)
    }
}.trim()
