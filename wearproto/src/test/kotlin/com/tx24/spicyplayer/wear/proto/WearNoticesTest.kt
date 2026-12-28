package com.tx24.spicyplayer.wear.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WearNoticesTest {
    @Test fun `every failure has the phone's headline and a short line of its own`() {
        val notices = WearFailureReason.entries.associateWith { WearNotices.of(WearFailure(it)) }
        notices.forEach { (reason, notice) ->
            assertEquals(reason.notice.title, notice.title)
            assertTrue(notice.body, notice.body.length <= 80 && notice.body.endsWith("."))
        }
        assertEquals(notices.size, notices.values.map { it.body }.toSet().size)
    }

    @Test fun `trying again is offered only where it could help`() {
        for (reason in WearFailureReason.entries) {
            assertEquals(reason.name, WearFailure(reason).retryable, WearNotices.of(WearFailure(reason)).retry)
        }
    }

    @Test fun `every refusal fits the pill at the bottom`() {
        val texts = WearRefusal.entries.map { WearNotices.of(it) }
        assertEquals(texts.size, texts.toSet().size)
        (texts + WearNotices.OUT_OF_REACH + WearNotices.NO_ANSWER).forEach { assertTrue(it, it.length <= 40) }
    }

    @Test fun `a version mismatch says which side to update`() {
        assertEquals(null, WearNotices.version(null))
        assertEquals(null, WearNotices.version(WearProtocol.VERSION))
        assertEquals("Update the phone app", WearNotices.version(0)!!.title)
        assertEquals("Update this watch app", WearNotices.version(WearProtocol.VERSION + 1)!!.title)
    }

    @Test fun `how long ago the phone was heard`() {
        assertEquals("just now", WearNotices.ago(59_999))
        assertEquals("2 min ago", WearNotices.ago(150_000))
        assertEquals("3 h ago", WearNotices.ago(3 * 3_600_000L + 5))
        assertEquals("over a day ago", WearNotices.ago(90_000_000))
    }

    @Test fun `a phone that has just gone isn't said to have synced just now`() {
        assertEquals("Phone not connected", WearNotices.away(null))
        assertEquals("Phone not connected", WearNotices.away(59_999))
        assertEquals("Phone not connected \u00b7 synced 2 min ago", WearNotices.away(150_000))
    }
}
