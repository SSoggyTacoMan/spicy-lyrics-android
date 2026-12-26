package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.NoticeKind
import com.tx24.spicyplayer.lyrics.TimedLine
import com.tx24.spicyplayer.lyrics.TimedWord
import com.tx24.spicyplayer.lyrics.spicy.models.LineRole
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsType
import com.tx24.spicyplayer.network.data.LyricsContributor
import com.tx24.spicyplayer.wear.proto.WearCodec
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearLookup
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.widget.BackgroundLyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchLookupAnswerTest {
    private val key = WearLookup.key("Midnight City", "M83")

    private fun ready(lines: List<TimedLine>, type: LyricsType = LyricsType.Syllable) = LyricsState.Ready(
        lines = lines,
        source = "spicy_lyrics",
        maker = LyricsContributor("gc"),
        uploader = null,
        songwriters = listOf("Anthony Gonzalez"),
        provider = "Spicy Lyrics",
        lyricsType = type,
    )

    @Test
    fun `found lyrics go to the watch under its own key, interludes left out`() {
        val lines = listOf(
            TimedLine(1_000, 2_000, listOf(TimedWord("Waiting", 1_000, 2_000, false))),
            TimedLine(2_000, 6_000, emptyList(), role = LineRole.INTERLUDE),
            TimedLine(6_000, 7_000, listOf(TimedWord("(ooh)", 6_000, 7_000, false)), role = LineRole.BACKGROUND, groupId = 2),
        )
        val answer = WatchPayloads.answer(key, BackgroundLyrics.Result.Found(ready(lines)))
        assertEquals(key, answer.key)
        assertEquals(WearStatus.READY, answer.status)
        assertEquals(WearSyncType.SYLLABLE, answer.type)
        assertEquals(2, answer.lines.size)
        assertTrue(answer.lines[1].background)
        assertEquals(2, answer.lines[1].groupId)
        assertEquals("Spicy Lyrics", answer.credit?.provider)
        assertEquals("gc", answer.credit?.maker)
        assertEquals(listOf("Anthony Gonzalez"), answer.credit?.songwriters)
        // And it survives the wire.
        assertEquals(answer, WearCodec.decodeLyrics(WearCodec.encodeLyrics(answer)))
    }

    @Test
    fun `a held word gets letter times for the swell`() {
        val lines = listOf(TimedLine(0, 2_000, listOf(TimedWord("tonight", 0, 1_600, false))))
        val answer = WatchPayloads.answer(key, BackgroundLyrics.Result.Found(ready(lines)))
        assertEquals("tonight".length, answer.lines.single().words.single().letters.size)
    }

    @Test
    fun `static lyrics keep their type`() {
        val lines = listOf(TimedLine(0, 0, listOf(TimedWord("words", 0, 0, false))))
        assertEquals(WearSyncType.STATIC, WatchPayloads.answer(key, BackgroundLyrics.Result.Found(ready(lines, LyricsType.Static))).type)
    }

    @Test
    fun `no lyrics is an answer, and an empty song has none`() {
        assertEquals(WearLyrics(key, WearStatus.NO_LYRICS), WatchPayloads.answer(key, BackgroundLyrics.Result.None))
        assertEquals(WearStatus.NO_LYRICS, WatchPayloads.answer(key, BackgroundLyrics.Result.Found(ready(emptyList()))).status)
    }

    @Test
    fun `a failure keeps its reason, over a status older watches know`() {
        for (kind in NoticeKind.entries) {
            val answer = WatchPayloads.answer(key, BackgroundLyrics.Result.Failed(LyricsState.Error(kind, "detail")))
            assertEquals(key, answer.key)
            assertEquals(WearFailure.of(kind), answer.failure)
            val status = when (kind) {
                NoticeKind.NoLyrics -> WearStatus.NO_LYRICS
                NoticeKind.UnknownTrack -> WearStatus.NO_SONG_INFO
                NoticeKind.Queued -> WearStatus.LOOKING
                else -> WearStatus.FAILED
            }
            assertEquals(kind.name, status, answer.status)
        }
    }

    @Test
    fun `romanization goes only when the watch shows it`() {
        val lines = listOf(TimedLine(0, 900, listOf(TimedWord("夜", 0, 900, false, romanized = "yoru"))))
        fun word(romanize: Boolean) =
            WatchPayloads.answer(key, BackgroundLyrics.Result.Found(ready(lines)), romanize).lines.single().words.single()
        assertEquals("yoru", word(true).romanized)
        assertEquals(null, word(false).romanized)
        assertEquals("夜", word(false).text)
    }

    @Test
    fun `the phone's own song says what it waits for`() {
        val failure = WearFailure(WearFailureReason.OFFLINE)
        assertEquals(WearLyrics("k", WearStatus.LOOKING), WatchPayloads.lyrics("k", null, WearStatus.LOOKING, null, true))
        assertEquals(WearLyrics("k", WearStatus.FAILED, failure = failure), WatchPayloads.lyrics("k", null, WearStatus.FAILED, failure, true))
        assertEquals(WearStatus.WAITING, WatchPayloads.lyrics("", null, null, null, true).status)
    }
}
