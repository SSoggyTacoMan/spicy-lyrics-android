package com.tx24.spicyplayer.wear.proto

import com.tx24.spicyplayer.playback.PlayingOn
import com.tx24.spicyplayer.wear.settings.LookSettings
import com.tx24.spicyplayer.wear.settings.PhoneLook
import com.tx24.spicyplayer.wear.settings.TextSize
import com.tx24.spicyplayer.wear.settings.WatchLook
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What versions 2 and 3 of the protocol added, and how they sit beside the ones before. */
class WearExtrasTest {
    private val player = WearPlayer("song", volume = 9, volumeMax = 25, buffering = true, nextTitle = "次の曲", nextArtist = "Artist")
    private val look = PhoneLook(WatchLook().with(LookSettings.textSize, TextSize.Huge).with(LookSettings.delayMs, 150), follow = false, replacedAt = 42L, pickedAt = mapOf("text_size" to 7L))
    private val energy = WearEnergy("song", 500, byteArrayOf(0, 127, -1))

    @Test
    fun `each reads back as it was sent`() {
        assertEquals(player, WearCodec.decodePlayer(WearCodec.encodePlayer(player)))
        val bare = WearPlayer(null)
        assertEquals(bare, WearCodec.decodePlayer(WearCodec.encodePlayer(bare)))
        val progress = WearProgress("song", WearLookupStep.SOURCES, 3, 8)
        assertEquals(progress, WearCodec.decodeProgress(WearCodec.encodeProgress(progress)))
        assertEquals(look, WearCodec.decodeLook(WearCodec.encodeLook(look)))
        assertEquals(WearFont("Inter", 1234L), WearCodec.decodeFont(WearCodec.encodeFont(WearFont("Inter", 1234L))))
        val back = WearCodec.decodeEnergy(WearCodec.encodeEnergy(energy))!!
        assertEquals("song", back.key)
        assertEquals(500, back.stepMs)
        assertArrayEquals(energy.levels, back.levels)
    }

    @Test
    fun `the watch's settings reach the phone, and no older phone takes them for a command`() {
        val packed = WearCodec.encodeWatchLook(look.look)
        assertEquals(look.look, WearCodec.decodeWatchLook(packed))
        assertNull(WearCodec.decodeCommand(packed))
        assertNull(WearCodec.decodeWatchLook(WearCodec.encodeCommand(WearCommand(WearCommandType.NEXT))))
    }

    @Test
    fun `cut short, none of them is read`() {
        val packed = listOf<Pair<ByteArray, (ByteArray) -> Any?>>(
            WearCodec.encodePlayer(player) to WearCodec::decodePlayer,
            WearCodec.encodeProgress(WearProgress("song", WearLookupStep.SAVED)) to WearCodec::decodeProgress,
            WearCodec.encodeLook(look) to WearCodec::decodeLook,
            WearCodec.encodeEnergy(energy) to WearCodec::decodeEnergy,
            WearCodec.encodeFont(WearFont("Inter", 1L)) to WearCodec::decodeFont,
        )
        // A player may end where protocol 2 ended it.
        val before3 = WearCodec.encodePlayer(player).size - PLAYER_ADDED
        for ((bytes, decode) in packed) for (length in 0 until bytes.size) {
            if (decode(bytes) is WearPlayer && length == before3) continue
            assertNull(decode(bytes.copyOf(length)))
        }
        val queue = WearCodec.encodeQueue(WearQueue("song", listOf(WearQueueItem(1L, "One", "A", byteArrayOf(1, 2))), playing = true))
        for (length in 0 until queue.size) assertNull(WearCodec.decodeQueue(queue.copyOf(length)))
    }

    @Test
    fun `where it plays and the queue travel, and a version 2 player is read without them`() {
        val full = player.copy(device = PlayingOn("MacBook Air", remote = true), canSearch = true)
        assertEquals(full, WearCodec.decodePlayer(WearCodec.encodePlayer(full)))
        val packed = WearCodec.encodePlayer(player)
        assertEquals(player, WearCodec.decodePlayer(packed.copyOf(packed.size - PLAYER_ADDED)))
        val queue = WearQueue("song", listOf(WearQueueItem(7L, "On now", "A"), WearQueueItem(9L, "Next", "B", byteArrayOf(3, 4, 5))), playing = true)
        assertEquals(queue, WearCodec.decodeQueue(WearCodec.encodeQueue(queue)))
        assertEquals(listOf(9L), queue.upNext.map { it.id })
        assertEquals(WearQueue(null), WearCodec.decodeQueue(WearCodec.encodeQueue(WearQueue(null))))
    }

    @Test
    fun `a long queue is cut to what one message carries`() {
        val big = List(200) { WearQueueItem(it.toLong(), "x".repeat(500), "y".repeat(500), ByteArray(10_000)) }
        val queue = WearQueue.of("song", big, playing = false)
        assertEquals(WearQueue.MAX_ITEMS, queue.items.size)
        assertEquals(7, queue.items.count { it.thumb != null })
        assertTrue(WearCodec.encodeQueue(queue).size < 100_000)
    }

    @Test
    fun `a song asked for by name travels as a command`() {
        val ask = WearCommand.playSearch(" Get Lucky ", "Daft Punk")
        assertEquals(ask, WearCodec.decodeCommand(WearCodec.encodeCommand(ask)))
        assertEquals("Get Lucky", ask.title)
    }

    @Test
    fun `more after what this build knows is passed over`() {
        assertEquals(player, WearCodec.decodePlayer(WearCodec.encodePlayer(player) + byteArrayOf(1, 2, 3)))
        assertEquals(look, WearCodec.decodeLook(WearCodec.encodeLook(look) + byteArrayOf(9)))
        val unknownStep = WearCodec.encodeProgress(WearProgress("s", WearLookupStep.SAVED)).also { it[1 + 2 + 1] = 99 }
        assertNull(WearCodec.decodeProgress(unknownStep))
    }

    @Test
    fun `a hello's new flags leave the old one readable`() {
        val hello = WearCommand(
            WearCommandType.HELLO, arg = WearProtocol.VERSION.toLong(),
            flags = WearCommand.WANTS_ROMANIZATION or WearCommand.WANTS_ENERGY,
        )
        val read = WearCodec.decodeCommand(WearCodec.encodeCommand(hello))!!
        // All a version 1 phone looks at.
        assertEquals(WearCommand.WANTS_ROMANIZATION, read.flags and 1)
        assertEquals(WearCommand.WANTS_ENERGY, read.flags and WearCommand.WANTS_ENERGY)
    }

    @Test
    fun `loudness is eased between its steps and silent outside the song`() {
        assertEquals(0f, energy.at(-1L), 0f)
        assertEquals(127 / 255f, energy.at(500L), 1e-4f)
        assertEquals((127 / 255f + 1f) / 2f, energy.at(750L), 1e-3f)
        assertEquals(1f, energy.at(1_400L), 1e-4f)
        assertEquals(0f, energy.at(1_500L), 0f)
    }

    @Test
    fun `loudness is sampled over the whole song, one long song kept in bounds`() {
        val sampled = WearEnergy.sample("song", 10_000L) { ms -> if (ms < 5_000L) 0f else 1f }
        assertEquals(21, sampled.levels.size)
        assertEquals(0f, sampled.at(2_000L), 0f)
        assertEquals(1f, sampled.at(8_000L), 0f)
        assertEquals(WearEnergy.MAX_LEVELS, WearEnergy.sample("mix", Long.MAX_VALUE / 2) { 0.5f }.levels.size)
    }

    @Test
    fun `the volume, the next song and the lookup read well, with or without a phone that says`() {
        assertEquals("Volume 36%", WearNotices.volume(player, up = true))
        assertEquals("Muted", WearNotices.volume(player.copy(volume = 0), up = false))
        assertEquals("Volume up", WearNotices.volume(null, up = true))
        assertEquals("This player sets its own volume", WearNotices.volume(WearPlayer("song"), up = false))
        assertEquals("Next: 次の曲 · Artist", WearNotices.next(player))
        assertEquals("Next: 次の曲", WearNotices.next(player.copy(nextArtist = "")))
        assertNull(WearNotices.next(player.copy(nextTitle = null)))
        assertEquals("Asked 8 sources, 3 answered", WearNotices.progress(WearProgress("s", WearLookupStep.SOURCES, 3, 8)))
        assertEquals("Asking the sources…", WearNotices.progress(WearProgress("s", WearLookupStep.SOURCES)))
    }

    private companion object {
        /** What protocol 3 put after a player with no device: a missing name, its kind, whether it's remote, and whether it searches. */
        const val PLAYER_ADDED = 4
    }
}
