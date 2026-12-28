package com.tx24.spicyplayer.lyrics.spicy.animation

import com.tx24.spicyplayer.lyrics.spicy.models.Line
import com.tx24.spicyplayer.lyrics.spicy.models.LineRole
import com.tx24.spicyplayer.lyrics.spicy.models.Word
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringWordsTest {
    @Test
    fun `one word fills at a time even where the source lets them overlap`() {
        // Each word runs on under the two after it.
        val words = List(5) { Word("w$it", it * 300L, it * 300L + 900) }
        val animator = LyricsAnimator(CoroutineScope(Job()))
        var t = 0L
        while (t < 1_500) {
            val states = animator.animate(listOf(Line(words, 0, 2_400)), t, 0.016f).single().wordStates
            assertTrue("at $t", states.count { it.gradientPosition > -20f && it.gradientPosition < 100f } <= 1)
            t += 16
        }
    }

    @Test
    fun `words wait at full size so the gaps between them are even`() {
        val lines = listOf(Line(listOf(Word("a", 5_000, 5_500), Word("b", 5_500, 6_000)), 5_000))
        LyricsAnimator(CoroutineScope(Job())).animate(lines, 0L, 0.016f).single().wordStates.forEach { assertEquals(1f, it.scale, 0.001f) }
    }

    @Test
    fun `the dots of a long break keep moving`() {
        val animator = LyricsAnimator(CoroutineScope(Job()))
        val dots = listOf(Line(emptyList(), 0, 20_000, role = LineRole.INTERLUDE))
        val heights = ArrayList<Float>()
        var t = 0L
        while (t < 6_000) {
            // The last dot's own turn is far off: only the wave moves it.
            heights += animator.animate(dots, t, 0.016f).single().wordStates.last().yOffset
            t += 16
        }
        assertTrue(heights.max() - heights.min() > LyricsAnimator.DOT_WAVE_RISE * 0.8f)
    }
}
