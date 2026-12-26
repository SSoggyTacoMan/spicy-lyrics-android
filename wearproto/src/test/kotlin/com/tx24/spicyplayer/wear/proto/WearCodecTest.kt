package com.tx24.spicyplayer.wear.proto

import com.tx24.spicyplayer.lyrics.NoticeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearCodecTest {
    private val lyrics = WearLyrics(
        key = "song\u001fartist",
        status = WearStatus.READY,
        type = WearSyncType.SYLLABLE,
        lines = listOf(
            WearLine(
                1_000, 3_000,
                listOf(
                    WearWord("Hel", 1_000, 1_400, false),
                    WearWord("lo", 1_400, 1_800, true, "ro"),
                    WearWord(
                        "world", 2_000, 3_000, false,
                        letters = listOf(WearLetter("w", 2_000, 2_200), WearLetter("o", 2_200, 2_600), WearLetter("rld", 2_600, 3_000)),
                    ),
                ),
                groupId = 3, translation = "Hallo Welt",
            ),
            WearLine(1_200, 2_800, listOf(WearWord("(ooh)", 1_200, 2_800, false)), background = true, groupId = 3, opposite = true),
            WearLine(500, 900, emptyList(), lineTimed = true),
        ),
        credit = WearCredit("Spicy Lyrics", "spicy_lyrics", maker = "gc", uploader = "spikerko", songwriters = listOf("A", "B")),
    )

    @Test fun lyricsRoundTrip() {
        assertEquals(lyrics, WearCodec.decodeLyrics(WearCodec.encodeLyrics(lyrics)))
    }

    @Test fun lyricsArePacked() {
        val words = List(400) { WearWord("word$it", it * 500L, it * 500L + 400, false) }
        val big = lyrics.copy(lines = words.chunked(8).map { WearLine(it.first().startMs, it.last().endMs, it) })
        val bytes = WearCodec.encodeLyrics(big)
        assertTrue("${bytes.size} bytes", bytes.size < 8_000)
        assertEquals(big, WearCodec.decodeLyrics(bytes))
    }

    @Test fun otherRoundTrips() {
        val track = WearTrack("k", "Title", "Artist", "Album", 200_000, "com.spotify.music", "Spotify", listOf(1, -2, 3))
        assertEquals(track, WearCodec.decodeTrack(WearCodec.encodeTrack(track)))
        val clock = WearClock("k", 12_345, 99_000, 1_700_000_000_000, 1f, true, true, 7)
        assertEquals(clock, WearCodec.decodeClock(WearCodec.encodeClock(clock)))
        val command = WearCommand(WearCommandType.SEEK, 42_000, WearCommand.WANTS_ROMANIZATION)
        assertEquals(command, WearCodec.decodeCommand(WearCodec.encodeCommand(command)))
        // A ping's answer carries the phone's clock; appended last, so old ordinals don't shift.
        val pong = WearCommand(WearCommandType.PONG, 1_234_567L)
        assertEquals(pong, WearCodec.decodeCommand(WearCodec.encodeCommand(pong)))
        assertEquals(WearCommandType.PING.ordinal, 8)
        assertEquals(WearCommandType.PONG.ordinal, 10)
    }

    @Test fun otherVersionReadsAsNull() {
        val bytes = WearCodec.encodeTrack(WearTrack("k", "", "", "", 0, "", "", emptyList()))
        bytes[0] = 99
        assertNull(WearCodec.decodeTrack(bytes))
        assertNull(WearCodec.decodeLyrics(byteArrayOf(99, 1, 2)))
        assertNull(WearCodec.decodeClock(ByteArray(0)))
    }

    @Test fun letterTimesSurviveTheWire() {
        val round = WearCodec.decodeLyrics(WearCodec.encodeLyrics(lyrics))!!
        val world = round.lines[0].words[2]
        assertEquals(listOf(WearLetter("w", 2_000, 2_200), WearLetter("o", 2_200, 2_600), WearLetter("rld", 2_600, 3_000)), world.letters)
    }

    @Test fun lettersCostBytesOnlyWhenThereAreLetters() {
        val plain = WearLyrics("k", WearStatus.READY, WearSyncType.SYLLABLE, listOf(WearLine(0, 4_000, listOf(WearWord("world", 0, 4_000, false)))))
        val withLetters = plain.copy(lines = listOf(plain.lines[0].copy(words = listOf(
            WearWord("world", 0, 4_000, false, letters = listOf(WearLetter("w", 0, 1_000), WearLetter("orld", 1_000, 4_000))),
        ))))
        assertTrue(WearCodec.encodeLyrics(withLetters).size > WearCodec.encodeLyrics(plain).size)
        assertEquals(withLetters, WearCodec.decodeLyrics(WearCodec.encodeLyrics(withLetters)))
    }

    @Test fun credit() {
        assertEquals("Lyrics from spicy_lyrics · uploaded by spikerko, made by gc", lyrics.credit!!.text())
        assertEquals("Lyrics from LRCLIB", WearCredit("LRCLIB").text())
    }

    @Test fun lookupRoundTrip() {
        val command = WearCommand.lookup("Midnight City", "M83", 243_000)
        val round = WearCodec.decodeCommand(WearCodec.encodeCommand(command))
        assertEquals(command, round)
        assertEquals(WearCommandType.LOOKUP, round!!.type)
        assertEquals("Midnight City", round.title)
        assertEquals("M83", round.artist)
        assertEquals(243_000L, round.arg)
    }

    @Test fun lookupKeepsUnicodeAndEmptyNames() {
        val command = WearCommand.lookup("夜に駆ける", "", -5)
        val round = WearCodec.decodeCommand(WearCodec.encodeCommand(command))!!
        assertEquals("夜に駆ける", round.title)
        assertEquals("", round.artist)
        assertEquals(0L, round.arg)
    }

    @Test fun commandWithoutNamesIsTheOriginalFormat() {
        // A command with no names packs exactly the three fields older builds read and write.
        val bytes = WearCodec.encodeCommand(WearCommand(WearCommandType.PING, 7))
        assertEquals(1 + 1 + 8 + 4, bytes.size)
        val round = WearCodec.decodeCommand(bytes)!!
        assertNull(round.title)
        assertNull(round.artist)
    }

    @Test fun olderReaderStopsBeforeTheNames() {
        // The trailing names don't disturb a reader that only knows type, arg and flags.
        val bytes = WearCodec.encodeCommand(WearCommand.lookup("T", "A", 1_000))
        val input = java.io.DataInputStream(java.io.ByteArrayInputStream(bytes))
        assertEquals(WearCodec.VERSION, input.readUnsignedByte())
        assertEquals(WearCommandType.LOOKUP.ordinal, input.readUnsignedByte())
        assertEquals(1_000L, input.readLong())
        assertEquals(0, input.readInt())
    }

    @Test fun unknownCommandReadsAsNull() {
        val bytes = WearCodec.encodeCommand(WearCommand(WearCommandType.PING))
        bytes[1] = 120
        assertNull(WearCodec.decodeCommand(bytes))
    }

    @Test fun watchKeys() {
        val key = WearLookup.key("Title", "Artist")
        assertEquals("watch:Title\u001fArtist", key)
        assertTrue(WearLookup.isWatchKey(key))
        assertTrue(!WearLookup.isWatchKey("Title\u001fArtist"))
        assertTrue(!WearLookup.isWatchKey(null))
    }

    @Test fun watchKeyedLyricsRoundTrip() {
        val answer = lyrics.copy(key = WearLookup.key("song", "artist"))
        assertEquals(answer, WearCodec.decodeLyrics(WearCodec.encodeLyrics(answer)))
    }

    // ---- Protocol version 1: failures, acknowledgements, lookups -----------------------------

    private fun unpack(bytes: ByteArray) =
        java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(bytes, 1, bytes.size - 1)).readBytes()

    private fun pack(body: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(WearCodec.VERSION)
        java.util.zip.GZIPOutputStream(out).use { it.write(body) }
        return out.toByteArray()
    }

    @Test fun everyFailureRoundTrips() {
        for (reason in WearFailureReason.entries) for (retryable in listOf(true, false)) {
            val failed = WearLyrics("k", WearStatus.FAILED, failure = WearFailure(reason, retryable))
            assertEquals(failed, WearCodec.decodeLyrics(WearCodec.encodeLyrics(failed)))
        }
        // With a credit before it too: the failure is read from after it.
        val both = lyrics.copy(failure = WearFailure(WearFailureReason.RENDER_FAILED))
        assertEquals(both, WearCodec.decodeLyrics(WearCodec.encodeLyrics(both)))
    }

    @Test fun lyricsFromAnOlderPhoneHaveNoFailure() {
        // Without one the payload is byte for byte what older builds write.
        val failed = WearLyrics("k", WearStatus.FAILED)
        val withFailure = WearCodec.encodeLyrics(failed.copy(failure = WearFailure(WearFailureReason.OFFLINE)))
        val older = unpack(withFailure).dropLast(2).toByteArray()
        assertTrue(older.contentEquals(unpack(WearCodec.encodeLyrics(failed))))
        assertEquals(failed, WearCodec.decodeLyrics(pack(older)))
    }

    @Test fun anOlderWatchReadsUpToTheFailure() {
        // Key, status, type, no lines, no credit: where an older reader stops, with bytes left over.
        val body = unpack(WearCodec.encodeLyrics(WearLyrics("k", WearStatus.FAILED, failure = WearFailure(WearFailureReason.OFFLINE))))
        val input = java.io.DataInputStream(java.io.ByteArrayInputStream(body))
        assertEquals("k", input.readUTF())
        assertEquals(WearStatus.FAILED.ordinal, input.readUnsignedByte())
        assertEquals(WearSyncType.SYLLABLE.ordinal, input.readUnsignedByte())
        assertEquals(0, input.readUnsignedByte())
        assertEquals(false, input.readBoolean())
        assertEquals(2, input.available())
    }

    @Test fun aFailureFromANewerPhoneReadsAsUnknown() {
        val body = unpack(WearCodec.encodeLyrics(WearLyrics("k", WearStatus.FAILED, failure = WearFailure(WearFailureReason.OFFLINE, true))))
        body[body.size - 2] = 77
        assertEquals(WearFailure(WearFailureReason.UNKNOWN, true), WearCodec.decodeLyrics(pack(body))!!.failure)
    }

    @Test fun oldOrdinalsDoNotShift() {
        assertEquals(6, WearCommandType.HELLO.ordinal)
        assertEquals(11, WearCommandType.LOOKUP.ordinal)
        assertEquals(12, WearCommandType.ACK.ordinal)
        assertEquals(13, WearCommandType.NACK.ordinal)
        assertEquals(14, WearCommandType.RETRY.ordinal)
        assertEquals(6, WearStatus.FAILED.ordinal)
    }

    @Test fun acknowledgementsNameTheirCommand() {
        val ack = WearCodec.decodeCommand(WearCodec.encodeCommand(WearCommand.ack(WearCommandType.NEXT)))!!
        assertEquals(WearCommandType.ACK, ack.type)
        assertEquals(WearCommandType.NEXT, ack.answered)
        val nack = WearCodec.decodeCommand(WearCodec.encodeCommand(WearCommand.nack(WearCommandType.SEEK, WearRefusal.CANT_SEEK)))!!
        assertEquals(WearCommandType.SEEK, nack.answered)
        assertEquals(WearRefusal.CANT_SEEK, nack.refusal)
        // From a newer phone: a command or a reason this build has no name for.
        assertNull(WearCommand(WearCommandType.ACK, 200).answered)
        assertEquals(WearRefusal.UNKNOWN, WearCommand(WearCommandType.NACK, 0, 200).refusal)
    }

    @Test fun lookupPayloadRoundTrips() {
        val request = WearLookupRequest("夜に駆ける", "YOASOBI", 261_000, "THE BOOK", romanize = false, retry = true)
        assertEquals(request, WearCodec.decodeLookup(WearCodec.encodeLookup(request)))
        assertEquals("watch:夜に駆ける\u001fYOASOBI", request.key)
    }

    @Test fun aLookupNeverReadsAsATransportCommand() {
        // An older phone decodes every path's payload as a command.
        val bytes = WearCodec.encodeLookup(WearLookupRequest("T", "A", 1_000))
        assertEquals(WearCommandType.LOOKUP, WearCodec.decodeCommand(bytes)!!.type)
        // And a command isn't taken for a lookup.
        assertNull(WearCodec.decodeLookup(WearCodec.encodeCommand(WearCommand(WearCommandType.NEXT))))
    }

    @Test fun aCutPayloadReadsAsNull() {
        val lookup = WearCodec.encodeLookup(WearLookupRequest("Title", "Artist", 1_000))
        for (size in 0 until lookup.size) assertNull(WearCodec.decodeLookup(lookup.copyOf(size)))
        val packed = WearCodec.encodeLyrics(lyrics)
        for (size in 0 until packed.size - 8) assertNull("$size", WearCodec.decodeLyrics(packed.copyOf(size)))
    }

    @Test fun failuresShareThePhonesNotices() {
        // Every phone notice but "no lyrics" and "on the way" has a failure of its own, retried
        // where the phone would.
        for (kind in NoticeKind.entries) {
            val failure = WearFailure.of(kind)
            if (kind == NoticeKind.NoLyrics || kind == NoticeKind.Queued) assertNull(failure) else {
                assertEquals(kind, failure!!.reason.notice)
                assertEquals(kind.retry, failure.retryable)
            }
        }
    }
}
