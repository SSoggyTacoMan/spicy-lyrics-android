package com.tx24.spicyplayer.wear.ui

import com.tx24.spicyplayer.wear.data.WatchRepository
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearFailureReason
import com.tx24.spicyplayer.wear.proto.WearLyrics
import com.tx24.spicyplayer.wear.proto.WearProtocol
import com.tx24.spicyplayer.wear.proto.WearStatus
import com.tx24.spicyplayer.wear.proto.WearTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticesTest {
    private val track = WearTrack("new", "Song", "Artist", "", 200_000, "player", "Player", emptyList())
    private val playing = WatchRepository.State(track = track, connected = true, phoneKnown = true, phoneProtocol = WearProtocol.VERSION)

    private fun notice(state: WatchRepository.State, stuck: Boolean = false) = noticeFor(state, onboarded = true, stuck = stuck)

    @Test fun `lyrics on their way are never put into words`() {
        assertNull(notice(playing))
        assertNull(notice(playing.copy(lyrics = WearLyrics("new", WearStatus.LOOKING))))
        // The last song's answer, whatever it was, says nothing about this one.
        assertNull(notice(playing.copy(lyrics = WearLyrics("old", WearStatus.READY))))
        assertNull(notice(playing.copy(lyrics = WearLyrics("old", WearStatus.NO_LYRICS))))
        assertNull(notice(playing.copy(lyrics = WearLyrics("old", WearStatus.FAILED, failure = WearFailure(WearFailureReason.OFFLINE)))))
    }

    @Test fun `lyrics that never come are a failure that can be tried again`() {
        assertTrue(notice(playing, stuck = true)!!.retry)
    }

    @Test fun `only what trying again could help has the button`() {
        assertTrue(notice(playing.copy(lyrics = WearLyrics("new", WearStatus.FAILED)))!!.retry)
        assertTrue(notice(playing.copy(lyrics = WearLyrics("new", WearStatus.NO_LYRICS)))!!.retry)
        assertFalse(notice(playing.copy(track = null))!!.retry)
        assertFalse(notice(playing.copy(phoneOff = true))!!.retry)
        assertFalse(notice(playing.copy(lyrics = WearLyrics("new", WearStatus.NO_ACCESS)))!!.retry)
    }

    @Test fun `nothing asks the phone for anything`() {
        val states = WearStatus.entries.filter { it != WearStatus.READY && it != WearStatus.LOOKING }
            .map { playing.copy(lyrics = WearLyrics("new", it)) } +
            WearFailureReason.entries.map { playing.copy(lyrics = WearLyrics("new", WearStatus.FAILED, failure = WearFailure(it))) } +
            playing.copy(lyrics = WearLyrics("new", WearStatus.FAILED), connected = false) +
            playing.copy(track = null, connected = false)
        for (state in states) {
            val notice = notice(state)
            assertNotNull(state.toString(), notice)
            val words = "${notice!!.title} ${notice.body}".lowercase()
            assertEquals(words, false, "ask" in words.split(Regex("\\W+")))
        }
    }
}
