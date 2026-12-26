package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

/** Corrupt, truncated and future payloads must decode to null or a sane value, never throw. */
class WearCodecFuzzTest {
    private val track = WearTrack("k", "Title", "Artist", "Album", 180_000, "com.spotify", "Spotify", listOf(-1, -2, -3))
    private val lyrics = WearLyrics(
        key = "k",
        status = WearStatus.READY,
        type = WearSyncType.SYLLABLE,
        lines = listOf(
            WearLine(
                0, 2_000,
                listOf(
                    WearWord("Hel", 0, 1_000, false, "Hel", listOf(WearLetter("H", 0, 500), WearLetter("e", 500, 1_000))),
                    WearWord("lo", 1_000, 2_000, true),
                ),
            ),
        ),
        credit = WearCredit("Spicy Lyrics", source = "unison", maker = "m", uploader = "u", songwriters = listOf("A", "B")),
        failure = WearFailure(WearFailureReason.OFFLINE, retryable = true),
    )
    private val clock = WearClock("k", 1_000, 2_000, 3_000, 1f, true, true, 9)
    private val command = WearCommand.lookup("Title", "Artist", 180_000)
    private val lookup = WearLookupRequest("Title", "Artist", 180_000, "Album", romanize = true, retry = true)

    private fun payloads(): List<Pair<String, (ByteArray) -> Any?>> = listOf(
        "track" to WearCodec::decodeTrack,
        "lyrics" to WearCodec::decodeLyrics,
        "clock" to WearCodec::decodeClock,
        "command" to WearCodec::decodeCommand,
        "lookup" to WearCodec::decodeLookup,
    )

    private val encoded = listOf(
        WearCodec.encodeTrack(track),
        WearCodec.encodeLyrics(lyrics),
        WearCodec.encodeClock(clock),
        WearCodec.encodeCommand(command),
        WearCodec.encodeLookup(lookup),
    )

    @Test fun `every truncated prefix decodes to null without throwing`() {
        for ((index, bytes) in encoded.withIndex()) {
            val (name, decode) = payloads()[index]
            for (length in 0 until bytes.size) {
                val cut = bytes.copyOf(length)
                runCatching { decode(cut) }.onFailure { throw AssertionError("$name threw at length $length", it) }
            }
        }
    }

    @Test fun `bit flips and random bytes never throw`() {
        val random = Random(1234)
        for ((index, bytes) in encoded.withIndex()) {
            val (name, decode) = payloads()[index]
            repeat(300) {
                val mutated = bytes.copyOf()
                if (mutated.isNotEmpty()) {
                    repeat(random.nextInt(1, 5)) {
                        val at = random.nextInt(mutated.size)
                        mutated[at] = (mutated[at].toInt() xor (1 shl random.nextInt(8))).toByte()
                    }
                }
                runCatching { decode(mutated) }.onFailure { throw AssertionError("$name threw on mutation", it) }
            }
        }
        repeat(500) { size ->
            val bytes = random.nextBytes(size)
            if (bytes.isNotEmpty()) {
                bytes[0] = WearCodec.VERSION.toByte()
                for (entry in payloads()) {
                    val name = entry.first
                    val decode = entry.second
                    runCatching { decode(bytes) }.onFailure { throw AssertionError("$name threw on random $size", it) }
                }
            }
        }
    }

    @Test fun `a corrupt huge list count is rejected before allocating`() {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).use { out ->
            out.writeUTF("k")
            out.writeByte(WearStatus.READY.ordinal)
            out.writeByte(WearSyncType.SYLLABLE.ordinal)
            // A varint claiming 0x7fffffff lines with no bytes left after it.
            var v = 0x7fffffffL
            while (v and 0x7FL.inv() != 0L) {
                out.writeByte(((v and 0x7F) or 0x80).toInt())
                v = v ushr 7
            }
            out.writeByte(v.toInt())
        }
        val packed = ByteArrayOutputStream()
        packed.write(WearCodec.VERSION)
        GZIPOutputStream(packed).use { it.write(body.toByteArray()) }
        val started = System.nanoTime()
        assertNull(WearCodec.decodeLyrics(packed.toByteArray()))
        assertTrue("rejected quickly", System.nanoTime() - started < 1_000_000_000L)
    }

    @Test fun `an unknown status and failure reason decode without throwing`() {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).use { out ->
            out.writeUTF("k")
            out.writeByte(250) // unknown status
            out.writeByte(250) // unknown sync type
            out.writeByte(0) // no lines
            out.writeBoolean(false) // no credit
            out.writeByte(250) // unknown failure reason
            out.writeBoolean(true)
        }
        val packed = ByteArrayOutputStream()
        packed.write(WearCodec.VERSION)
        GZIPOutputStream(packed).use { it.write(body.toByteArray()) }
        val decoded = WearCodec.decodeLyrics(packed.toByteArray())!!
        assertTrue(decoded.status == WearStatus.FAILED)
        assertTrue(decoded.type == WearSyncType.SYLLABLE)
        assertTrue(decoded.failure?.reason == WearFailureReason.UNKNOWN)
        assertTrue(decoded.failure?.retryable == true)
    }

    @Test fun `a truncated appended failure block doesn't lose the lyrics`() {
        val full = WearCodec.encodeLyrics(lyrics)
        // Decompress, cut the last byte (the failure's retryable boolean), recompress.
        val raw = java.util.zip.GZIPInputStream(full.inputStream().let { java.io.ByteArrayInputStream(full, 1, full.size - 1) }).readBytes()
        val cut = raw.copyOf(raw.size - 1)
        val packed = ByteArrayOutputStream()
        packed.write(WearCodec.VERSION)
        GZIPOutputStream(packed).use { it.write(cut) }
        val decoded = WearCodec.decodeLyrics(packed.toByteArray())
        assertTrue(decoded != null && decoded.lines.size == 1)
        assertNull(decoded?.failure)
    }
}
