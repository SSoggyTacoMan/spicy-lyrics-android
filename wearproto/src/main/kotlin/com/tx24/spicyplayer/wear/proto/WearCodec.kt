package com.tx24.spicyplayer.wear.proto

import com.tx24.spicyplayer.playback.PlayingOn
import com.tx24.spicyplayer.playback.PlayingOnKind
import com.tx24.spicyplayer.wear.settings.PhoneLook
import com.tx24.spicyplayer.wear.settings.WatchLook
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Packs the Data Layer payloads: a version byte, then fields in a fixed order. Lyrics are
 * gzipped, with word times as deltas from their line's start, which keeps a whole song to a few kB.
 * A payload of another version reads as null, so the phone and the watch can update apart.
 */
object WearCodec {
    const val VERSION = 2

    fun encodeTrack(track: WearTrack): ByteArray = write { out ->
        out.writeUTF(track.key)
        out.writeUTF(track.title)
        out.writeUTF(track.artist)
        out.writeUTF(track.album)
        out.writeLong(track.durationMs)
        out.writeUTF(track.playerPackage)
        out.writeUTF(track.playerName)
        out.writeByte(track.colors.size)
        track.colors.forEach(out::writeInt)
    }

    fun decodeTrack(bytes: ByteArray): WearTrack? = read(bytes) { input ->
        WearTrack(
            key = input.readUTF(),
            title = input.readUTF(),
            artist = input.readUTF(),
            album = input.readUTF(),
            durationMs = input.readLong(),
            playerPackage = input.readUTF(),
            playerName = input.readUTF(),
            colors = List(input.readUnsignedByte()) { input.readInt() },
        )
    }

    fun encodeLyrics(lyrics: WearLyrics): ByteArray {
        val raw = ByteArrayOutputStream()
        DataOutputStream(raw).use { out ->
            out.writeUTF(lyrics.key)
            out.writeByte(lyrics.status.ordinal)
            out.writeByte(lyrics.type.ordinal)
            out.writeVarLong(lyrics.lines.size.toLong())
            var lastStart = 0L
            for (line in lyrics.lines) {
                out.writeSignedVarLong(line.startMs - lastStart)
                lastStart = line.startMs
                out.writeVarLong((line.endMs - line.startMs).coerceAtLeast(0L))
                var flags = 0
                if (line.background) flags = flags or 1
                if (line.opposite) flags = flags or 2
                if (line.lineTimed) flags = flags or 4
                if (line.translation != null) flags = flags or 8
                out.writeByte(flags)
                out.writeSignedVarLong(line.groupId.toLong())
                line.translation?.let(out::writeUTF)
                out.writeVarLong(line.words.size.toLong())
                for (word in line.words) {
                    out.writeUTF(word.text)
                    out.writeSignedVarLong(word.startMs - line.startMs)
                    out.writeVarLong((word.endMs - word.startMs).coerceAtLeast(0L))
                    out.writeByte(
                        (if (word.attached) 1 else 0) or
                            (if (word.romanized != null) 2 else 0) or
                            (if (word.letters.isNotEmpty()) 4 else 0),
                    )
                    word.romanized?.let(out::writeUTF)
                    if (word.letters.isNotEmpty()) {
                        out.writeVarLong(word.letters.size.toLong())
                        for (letter in word.letters) {
                            out.writeUTF(letter.char)
                            out.writeSignedVarLong(letter.startMs - word.startMs)
                            out.writeVarLong((letter.endMs - letter.startMs).coerceAtLeast(0L))
                        }
                    }
                }
            }
            val credit = lyrics.credit
            out.writeBoolean(credit != null)
            if (credit != null) {
                out.writeUTF(credit.provider)
                out.writeNullable(credit.source)
                out.writeNullable(credit.maker)
                out.writeNullable(credit.uploader)
                out.writeVarLong(credit.songwriters.size.toLong())
                credit.songwriters.forEach(out::writeUTF)
            }
            // Appended after the credit: an older reader stops before it.
            lyrics.failure?.let { failure ->
                out.writeByte(failure.reason.ordinal)
                out.writeBoolean(failure.retryable)
            }
        }
        val packed = ByteArrayOutputStream()
        packed.write(VERSION)
        GZIPOutputStream(packed).use { it.write(raw.toByteArray()) }
        return packed.toByteArray()
    }

    fun decodeLyrics(bytes: ByteArray): WearLyrics? {
        if (bytes.isEmpty() || bytes[0].toInt() != VERSION) return null
        return runCatching {
            val body = GZIPInputStream(ByteArrayInputStream(bytes, 1, bytes.size - 1)).readBounded()
            DataInputStream(ByteArrayInputStream(body)).use { input ->
                val key = input.readUTF()
                val status = WearStatus.entries.getOrNull(input.readUnsignedByte()) ?: WearStatus.FAILED
                val type = WearSyncType.entries.getOrNull(input.readUnsignedByte()) ?: WearSyncType.SYLLABLE
                var lastStart = 0L
                val lines = List(input.readCount()) {
                    val start = lastStart + input.readSignedVarLong()
                    lastStart = start
                    val end = start + input.readVarLong()
                    val flags = input.readUnsignedByte()
                    val group = input.readSignedVarLong().toInt()
                    val translation = if (flags and 8 != 0) input.readUTF() else null
                    val words = List(input.readCount()) {
                        val text = input.readUTF()
                        val wordStart = start + input.readSignedVarLong()
                        val wordEnd = wordStart + input.readVarLong()
                        val wordFlags = input.readUnsignedByte()
                        val romanized = if (wordFlags and 2 != 0) input.readUTF() else null
                        val letters = if (wordFlags and 4 != 0) {
                            List(input.readCount()) {
                                val char = input.readUTF()
                                val letterStart = wordStart + input.readSignedVarLong()
                                WearLetter(char, letterStart, letterStart + input.readVarLong())
                            }
                        } else emptyList()
                        WearWord(text, wordStart, wordEnd, wordFlags and 1 != 0, romanized, letters)
                    }
                    WearLine(start, end, words, flags and 1 != 0, group, flags and 2 != 0, flags and 4 != 0, translation)
                }
                val credit = if (input.readBoolean()) {
                    WearCredit(
                        provider = input.readUTF(),
                        source = input.readNullable(),
                        maker = input.readNullable(),
                        uploader = input.readNullable(),
                        songwriters = List(input.readCount()) { input.readUTF() },
                    )
                } else null
                // Anything after the credit is appended by a newer build: a reason this build
                // doesn't know reads as unknown, and a field it can't parse is dropped rather
                // than losing the lyrics.
                val failure = if (input.available() > 0) runCatching {
                    WearFailure(
                        reason = WearFailureReason.entries.getOrElse(input.readUnsignedByte()) { WearFailureReason.UNKNOWN },
                        retryable = input.readBoolean(),
                    )
                }.getOrNull() else null
                WearLyrics(key, status, type, lines, credit, failure)
            }
        }.getOrNull()
    }

    fun encodeClock(clock: WearClock): ByteArray = write { out ->
        out.writeUTF(clock.key)
        out.writeLong(clock.positionMs)
        out.writeLong(clock.atPhoneMs)
        out.writeLong(clock.phoneWallMs)
        out.writeFloat(clock.speed)
        out.writeBoolean(clock.playing)
        out.writeBoolean(clock.canSeek)
        out.writeLong(clock.seq)
    }

    fun decodeClock(bytes: ByteArray): WearClock? = read(bytes) { input ->
        WearClock(
            key = input.readUTF(),
            positionMs = input.readLong(),
            atPhoneMs = input.readLong(),
            phoneWallMs = input.readLong(),
            speed = input.readFloat(),
            playing = input.readBoolean(),
            canSeek = input.readBoolean(),
            seq = input.readLong(),
        )
    }

    fun encodeCommand(command: WearCommand): ByteArray = write { out ->
        out.writeByte(command.type.ordinal)
        out.writeLong(command.arg)
        out.writeInt(command.flags)
        // Appended after the original three fields: an older reader stops before them.
        val title = command.title
        val artist = command.artist
        if (title != null || artist != null) {
            out.writeUTF(title.orEmpty())
            out.writeUTF(artist.orEmpty())
        }
    }

    fun decodeCommand(bytes: ByteArray): WearCommand? = read(bytes) { input ->
        val type = WearCommandType.entries[input.readUnsignedByte()]
        val arg = input.readLong()
        val flags = input.readInt()
        val named = input.available() > 0
        WearCommand(
            type, arg, flags,
            title = if (named) input.readUTF() else null,
            artist = if (named) input.readUTF() else null,
        )
    }

    /**
     * A lookup, laid out as a LOOKUP command with the album after its names. A phone from before
     * `/spicy/lookup` reads every Message as a command whatever its path, so anything else in that
     * place could come out as a transport command.
     */
    fun encodeLookup(request: WearLookupRequest): ByteArray = write { out ->
        out.writeByte(WearCommandType.LOOKUP.ordinal)
        out.writeLong(request.durationMs.coerceAtLeast(0L))
        out.writeInt((if (request.romanize) LOOKUP_ROMANIZE else 0) or (if (request.retry) LOOKUP_RETRY else 0))
        out.writeUTF(request.title)
        out.writeUTF(request.artist)
        out.writeUTF(request.album)
    }

    fun decodeLookup(bytes: ByteArray): WearLookupRequest? = read(bytes) { input ->
        require(input.readUnsignedByte() == WearCommandType.LOOKUP.ordinal) { "not a lookup" }
        val durationMs = input.readLong()
        val flags = input.readInt()
        WearLookupRequest(
            title = input.readUTF(),
            artist = input.readUTF(),
            durationMs = durationMs,
            album = input.readUTF(),
            romanize = flags and LOOKUP_ROMANIZE != 0,
            retry = flags and LOOKUP_RETRY != 0,
        )
    }

    fun encodePlayer(player: WearPlayer): ByteArray = write { out ->
        out.writeNullable(player.key)
        out.writeInt(player.volume ?: -1)
        out.writeInt(player.volumeMax)
        out.writeBoolean(player.buffering)
        out.writeNullable(player.nextTitle)
        out.writeNullable(player.nextArtist)
        // Appended in protocol 3: an older reader stops before them.
        out.writeNullable(player.device?.name)
        out.writeByte(player.device?.kind?.ordinal ?: 0)
        out.writeBoolean(player.device?.remote == true)
        out.writeBoolean(player.canSearch)
    }

    fun decodePlayer(bytes: ByteArray): WearPlayer? = read(bytes) { input ->
        val player = WearPlayer(
            key = input.readNullable(),
            volume = input.readInt().takeIf { it >= 0 },
            volumeMax = input.readInt(),
            buffering = input.readBoolean(),
            nextTitle = input.readNullable(),
            nextArtist = input.readNullable(),
        )
        if (input.available() == 0) return@read player
        val name = input.readNullable()
        val kind = PlayingOnKind.entries.getOrElse(input.readUnsignedByte()) { PlayingOnKind.OTHER }
        val remote = input.readBoolean()
        player.copy(device = name?.let { PlayingOn(it, kind, remote) }, canSearch = input.readBoolean())
    }

    fun encodeQueue(queue: WearQueue): ByteArray = write { out ->
        out.writeNullable(queue.key)
        out.writeBoolean(queue.playing)
        out.writeVarLong(queue.items.size.toLong())
        for (item in queue.items) {
            out.writeLong(item.id)
            out.writeUTF(item.title)
            out.writeUTF(item.artist)
            out.writeVarLong((item.thumb?.size ?: 0).toLong())
            item.thumb?.let(out::write)
        }
    }

    fun decodeQueue(bytes: ByteArray): WearQueue? = read(bytes) { input ->
        val key = input.readNullable()
        val playing = input.readBoolean()
        WearQueue(
            key,
            List(input.readCount()) {
                WearQueueItem(
                    id = input.readLong(),
                    title = input.readUTF(),
                    artist = input.readUTF(),
                    thumb = input.readCount().takeIf { it > 0 }?.let { ByteArray(it).also(input::readFully) },
                )
            },
            playing,
        )
    }

    fun encodeProgress(progress: WearProgress): ByteArray = write { out ->
        out.writeUTF(progress.key)
        out.writeByte(progress.step.ordinal)
        out.writeInt(progress.done)
        out.writeInt(progress.total)
    }

    /** Null for a step this build doesn't know: the lookup goes on without a word about it. */
    fun decodeProgress(bytes: ByteArray): WearProgress? = read(bytes) { input ->
        WearProgress(input.readUTF(), WearLookupStep.entries[input.readUnsignedByte()], input.readInt(), input.readInt())
    }

    fun encodeEnergy(energy: WearEnergy): ByteArray = write { out ->
        out.writeUTF(energy.key)
        out.writeInt(energy.stepMs)
        out.writeInt(energy.levels.size)
        out.write(energy.levels)
    }

    fun decodeEnergy(bytes: ByteArray): WearEnergy? = read(bytes) { input ->
        val key = input.readUTF()
        val stepMs = input.readInt()
        val count = input.readInt()
        require(stepMs > 0 && count in 0..input.available()) { "bad loudness" }
        WearEnergy(key, stepMs, ByteArray(count).also(input::readFully))
    }

    fun encodeLook(phone: PhoneLook): ByteArray = write { out ->
        out.writeBoolean(phone.follow)
        out.writeLong(phone.replacedAt)
        out.writeVarLong(phone.look.values.size.toLong())
        phone.look.values.toSortedMap().forEach { (key, value) ->
            out.writeUTF(key)
            out.writeUTF(value)
        }
        out.writeVarLong(phone.pickedAt.size.toLong())
        phone.pickedAt.toSortedMap().forEach { (key, at) ->
            out.writeUTF(key)
            out.writeLong(at)
        }
    }

    fun decodeLook(bytes: ByteArray): PhoneLook? = read(bytes) { input ->
        val follow = input.readBoolean()
        val replacedAt = input.readLong()
        PhoneLook(
            look = WatchLook(List(input.readCount()) { input.readUTF() to input.readUTF() }.toMap()),
            follow = follow,
            replacedAt = replacedAt,
            pickedAt = List(input.readCount()) { input.readUTF() to input.readLong() }.toMap(),
        )
    }

    /**
     * The settings the watch has, for the phone to show. A phone reads a Message it doesn't know as
     * a command, so this starts with a byte that's none.
     */
    fun encodeWatchLook(look: WatchLook): ByteArray = write { out ->
        out.writeByte(NOT_A_COMMAND)
        out.writeVarLong(look.values.size.toLong())
        look.values.toSortedMap().forEach { (key, value) ->
            out.writeUTF(key)
            out.writeUTF(value)
        }
    }

    fun decodeWatchLook(bytes: ByteArray): WatchLook? = read(bytes) { input ->
        require(input.readUnsignedByte() == NOT_A_COMMAND) { "not a look" }
        WatchLook(List(input.readCount()) { input.readUTF() to input.readUTF() }.toMap())
    }

    fun encodeFont(font: WearFont): ByteArray = write { out ->
        out.writeUTF(font.name)
        out.writeLong(font.bytes)
    }

    fun decodeFont(bytes: ByteArray): WearFont? = read(bytes) { input -> WearFont(input.readUTF(), input.readLong()) }

    private const val NOT_A_COMMAND = 0xFF
    private const val LOOKUP_ROMANIZE = 1
    private const val LOOKUP_RETRY = 2

    private inline fun write(block: (DataOutputStream) -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(VERSION)
            block(out)
        }
        return bytes.toByteArray()
    }

    private inline fun <T> read(bytes: ByteArray, block: (DataInputStream) -> T): T? {
        if (bytes.isEmpty() || bytes[0].toInt() != VERSION) return null
        return runCatching { DataInputStream(ByteArrayInputStream(bytes, 1, bytes.size - 1)).use(block) }.getOrNull()
    }

    /** A list count, bounded by the bytes left so a corrupt payload can't ask for a huge list. */
    private fun DataInputStream.readCount(): Int {
        val count = readVarLong()
        require(count in 0..Int.MAX_VALUE.toLong() && count <= available()) { "bad count $count" }
        return count.toInt()
    }

    /** Lyrics are a few kB; a corrupt stream must not be able to expand for ever. */
    private fun GZIPInputStream.readBounded(limit: Int = 16 * 1024 * 1024): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = read(buffer)
            if (read < 0) break
            require(out.size() + read <= limit) { "lyrics too large" }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun DataOutputStream.writeNullable(value: String?) {
        writeBoolean(value != null)
        if (value != null) writeUTF(value)
    }

    private fun DataInputStream.readNullable(): String? = if (readBoolean()) readUTF() else null

    private fun DataOutputStream.writeVarLong(value: Long) {
        var v = value
        while (v and 0x7FL.inv() != 0L) {
            writeByte(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
        writeByte(v.toInt())
    }

    private fun DataInputStream.readVarLong(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            val b = readUnsignedByte()
            result = result or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
            require(shift < 64) { "varint too long" }
        }
    }

    private fun DataOutputStream.writeSignedVarLong(value: Long) = writeVarLong((value shl 1) xor (value shr 63))

    private fun DataInputStream.readSignedVarLong(): Long {
        val raw = readVarLong()
        return (raw ushr 1) xor -(raw and 1)
    }
}
