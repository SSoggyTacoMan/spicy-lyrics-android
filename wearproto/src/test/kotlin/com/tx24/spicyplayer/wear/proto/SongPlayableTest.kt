package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongPlayableTest {
    private val queue = listOf(
        WearQueueItem(41, "Alison", "Slowdive"),
        WearQueueItem(42, "Come Undone", "Duran Duran"),
    )
    private val recents = listOf(
        WearQueueItem(0, "alison", "Slowdive"),
        WearQueueItem(0, "When the Sun Hits", "Slowdive"),
    )

    @Test
    fun aPlayerThatTakesNamesIsOfferedTheRecentSongsToo() {
        assertEquals(listOf("Alison", "When the Sun Hits"), SongSearch.playable("slowdive", queue, recents, byName = true).map { it.title })
    }

    @Test
    fun withoutNamesOnlyTheQueueCanBePlayed() {
        assertEquals(listOf(41L), SongSearch.playable("slowdive", queue, recents, byName = false).map { it.id })
        assertEquals(emptyList<WearQueueItem>(), SongSearch.playable("sun hits", queue, recents, byName = false))
    }

    @Test
    fun aRecentSongIsFoundInTheQueueWhateverItsCase() {
        assertEquals(41L, SongSearch.inQueue(recents[0], queue)?.id)
        assertNull(SongSearch.inQueue(recents[1], queue))
    }
}
