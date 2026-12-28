package com.tx24.spicyplayer.wear

import com.tx24.spicyplayer.wear.proto.SongSearch
import com.tx24.spicyplayer.wear.proto.WearQueueItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SongSearchTest {
    private val songs = listOf(
        WearQueueItem(1, "Déjà Vu", "Beyoncé"),
        WearQueueItem(2, "Halo", "Beyoncé"),
        WearQueueItem(3, "Halo", "BEYONCÉ"),
        WearQueueItem(4, "Don't Stop Me Now", "Queen"),
    )

    @Test fun `accents, case and punctuation don't matter`() {
        assertEquals(listOf(1L), SongSearch.matches("deja vu", songs).map { it.id })
        assertEquals(listOf(4L), SongSearch.matches("queen, stop", songs).map { it.id })
    }

    @Test fun `the same song counts once`() = assertEquals(listOf(2L), SongSearch.matches("Halo", songs).map { it.id })

    @Test fun `nothing said finds nothing`() = assertEquals(emptyList<Long>(), SongSearch.matches("  ?", songs).map { it.id })
}
