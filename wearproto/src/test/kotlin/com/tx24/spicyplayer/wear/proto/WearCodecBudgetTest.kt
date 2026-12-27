package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a song costs on the wire and to unpack. The Data Layer refuses a DataItem over 100 kB, and
 * the watch decodes before it can show a line, so both stay well inside their limits.
 */
class WearCodecBudgetTest {
    /** Word-synced lyrics with letters, a romanization and a translation; no two lines alike, so gzip can't cheat. */
    private fun song(lines: Int): WearLyrics {
        val random = java.util.Random(7)
        fun text(length: Int) = String(CharArray(length) { 'a' + random.nextInt(26) })
        return WearLyrics(
            key = "Title\u001fArtist", status = WearStatus.READY, type = WearSyncType.SYLLABLE,
            lines = (0 until lines).map { index ->
                val start = index * 3_000L + random.nextInt(400)
                WearLine(
                    startMs = start, endMs = start + 2_600, groupId = index, opposite = index % 4 == 0,
                    translation = List(7) { text(5) }.joinToString(" "),
                    words = (0 until 8).map { word ->
                        val at = start + word * 320L + random.nextInt(60)
                        WearWord(
                            text(5), at, at + 300, attached = word % 5 == 1, romanized = text(5),
                            letters = if (word == 7) (0 until 5).map { WearLetter(text(1), at + it * 60L, at + it * 60L + 60) } else emptyList(),
                        )
                    },
                )
            },
            credit = WearCredit("Provider", "Source", "maker", "uploader", listOf("One", "Two")),
        )
    }

    @Test fun `a long song fits a DataItem many times over`() {
        val fiveMinutes = WearCodec.encodeLyrics(song(100)).size
        assertTrue("five minutes: $fiveMinutes bytes", fiveMinutes < 20_000)
        val twentyMinutes = WearCodec.encodeLyrics(song(400)).size
        assertTrue("twenty minutes: $twentyMinutes bytes", twentyMinutes < DATA_ITEM_BYTES)
    }

    @Test fun `packing and unpacking a song takes a small part of the first second`() {
        val lyrics = song(100)
        val packed = WearCodec.encodeLyrics(lyrics)
        assertEquals(lyrics, WearCodec.decodeLyrics(packed))
        repeat(100) { WearTimeline(WearCodec.decodeLyrics(WearCodec.encodeLyrics(lyrics))!!) }
        val started = System.nanoTime()
        repeat(50) { WearTimeline(WearCodec.decodeLyrics(WearCodec.encodeLyrics(lyrics))!!) }
        val eachMs = (System.nanoTime() - started) / 50 / 1_000_000.0
        // Generous, for a busy CI machine; the watch's own time comes from the watch.
        assertTrue("$eachMs ms a song", eachMs < 40)
    }

    @Test fun `finding the line being sung doesn't walk the song`() {
        val timeline = WearTimeline(song(2_000))
        val end = timeline.rows.last().endMs
        var found = 0L
        repeat(200_000) { found += timeline.activeIndex(it * 7_919L % end) }
        val started = System.nanoTime()
        repeat(200_000) { found += timeline.activeIndex(it * 7_919L % end) }
        val eachUs = (System.nanoTime() - started) / 200_000 / 1_000.0
        assertTrue("$eachUs us a lookup ($found)", eachUs < 20)
    }

    private companion object {
        const val DATA_ITEM_BYTES = 100 * 1024
    }
}
