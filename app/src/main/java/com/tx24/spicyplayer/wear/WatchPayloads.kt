package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.lyrics.NoticeKind
import com.tx24.spicyplayer.lyrics.TimedLine
import com.tx24.spicyplayer.lyrics.spicy.models.LineRole
import com.tx24.spicyplayer.lyrics.spicy.models.LyricsType
import com.tx24.spicyplayer.network.data.ProviderAttempt
import com.tx24.spicyplayer.network.data.ProviderAttemptOutcome
import com.tx24.spicyplayer.wear.proto.WearCredit
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearLetter
import com.tx24.spicyplayer.wear.proto.WearLine
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearSyncType
import com.tx24.spicyplayer.wear.proto.WearWord
import com.tx24.spicyplayer.widget.BackgroundLyrics

/** The phone's lyrics, and why there are none, as the watch takes them. No Android code. */
internal object WatchPayloads {
    /** [lyrics] for song [key], or [notice] and [failure] when there are none. */
    fun lyrics(key: String, lyrics: LyricsState.Ready?, notice: WearStatus?, failure: WearFailure?, romanize: Boolean): WearLyrics =
        if (lyrics == null) WearLyrics(key, notice ?: WearStatus.WAITING, failure = failure) else ready(key, lyrics, romanize)

    /** What the watch is told for a lookup's [result], under its [key]. */
    fun answer(key: String, result: BackgroundLyrics.Result, romanize: Boolean = true): WearLyrics = when (result) {
        is BackgroundLyrics.Result.Found -> ready(key, result.lyrics, romanize)
        BackgroundLyrics.Result.None -> WearLyrics(key, WearStatus.NO_LYRICS)
        is BackgroundLyrics.Result.Failed -> failed(key, result.notice.kind)
    }

    fun failed(key: String, kind: NoticeKind): WearLyrics = WearLyrics(key, statusOf(kind), failure = WearFailure.of(kind))

    /** How many of the sources a lookup asked have answered, and how many it asked. */
    fun sources(attempts: List<ProviderAttempt>): Pair<Int, Int> {
        val asked = attempts.filter { it.outcome !in NOT_ASKED }
        return asked.count { it.outcome != ProviderAttemptOutcome.PENDING } to asked.size
    }

    private val NOT_ASKED = setOf(ProviderAttemptOutcome.DISABLED, ProviderAttemptOutcome.COOLING_DOWN, ProviderAttemptOutcome.SKIPPED)

    /** The status a watch from before [WearFailure] goes by. */
    fun statusOf(kind: NoticeKind): WearStatus = when (kind) {
        NoticeKind.NoLyrics -> WearStatus.NO_LYRICS
        NoticeKind.UnknownTrack -> WearStatus.NO_SONG_INFO
        NoticeKind.Queued -> WearStatus.LOOKING
        else -> WearStatus.FAILED
    }

    private fun ready(key: String, lyrics: LyricsState.Ready, romanize: Boolean): WearLyrics {
        val lines = lines(lyrics.lines, romanize)
        return WearLyrics(
            key = key,
            status = if (lines.isEmpty()) WearStatus.NO_LYRICS else WearStatus.READY,
            type = when (lyrics.lyricsType) {
                LyricsType.Syllable -> WearSyncType.SYLLABLE
                LyricsType.Line -> WearSyncType.LINE
                LyricsType.Static -> WearSyncType.STATIC
            },
            lines = lines,
            credit = WearCredit(
                provider = lyrics.provider,
                source = lyrics.source,
                maker = lyrics.maker?.username,
                uploader = lyrics.uploader?.username,
                songwriters = lyrics.songwriters,
            ),
        )
    }

    /** The lines to draw, without the interludes the watch makes for itself. */
    private fun lines(lines: List<TimedLine>, romanize: Boolean): List<WearLine> = lines
        .filter { it.role != LineRole.INTERLUDE }
        .map { line ->
            val held = HeldWordLetters.forWords(line.words, line.role == LineRole.BACKGROUND)
            WearLine(
                startMs = line.startMs,
                endMs = line.endMs,
                words = line.words.mapIndexed { index, word ->
                    WearWord(
                        word.text, word.startMs, word.endMs, word.attached, word.romanized.takeIf { romanize },
                        // A word sung in syllables carries its letters' own times, so the watch's
                        // fill can keep their pace; a long held word gets them synthesized.
                        letters = (word.letters.ifEmpty { held[index] })
                            .map { WearLetter(it.char, it.startMs, it.endMs) },
                    )
                },
                background = line.role == LineRole.BACKGROUND,
                groupId = line.groupId ?: -1,
                opposite = line.oppositeAligned,
                lineTimed = line.lineTimed,
                translation = line.translation,
            )
        }
}
