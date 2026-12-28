package com.tx24.spicyplayer.wear.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookSyncTest {
    private val large = LookSettings.textSize.key to "Large"
    private val spring = LookSettings.motionStyle.key to "Spring"
    private fun phone(vararg values: Pair<String, String>, follow: Boolean = true, replacedAt: Long = 0L) =
        PhoneLook(WatchLook(mapOf(*values)), follow, replacedAt)

    @Test
    fun `a new watch starts with the phone's look, following it or not`() {
        for (follow in listOf(true, false)) {
            val step = LookSync().take(phone(large, follow = follow))
            assertEquals(mapOf(large), step.values)
            assertTrue(step.next.started)
        }
    }

    @Test
    fun `not followed, later changes stay on the phone`() {
        val started = LookSync().take(phone(large, follow = false)).next
        val step = started.take(phone(spring, follow = false))
        assertEquals(emptyMap<String, String>(), step.values)
        assertEquals(emptySet<String>(), step.defaults)
        // The watch's own switch holds it back too.
        assertEquals(emptyMap<String, String>(), started.stopFollowing().take(phone(spring)).values)
    }

    @Test
    fun `what was changed on the watch stays, and the rest follows`() {
        val own = LookSync().take(phone(large)).next.changed(large.first)
        val step = own.take(phone(LookSettings.textSize.key to "Giant", spring))
        assertEquals(mapOf(spring), step.values)
        assertEquals(setOf(large.first), step.next.own)
    }

    @Test
    fun `a setting the phone no longer decides goes back to its default`() {
        val step = LookSync().take(phone(large, spring)).next.take(phone(spring))
        assertEquals(setOf(large.first), step.defaults)
        assertEquals(setOf(spring.first), step.next.fromPhone)
        // One the watch has changed since isn't the phone's to put back.
        val own = LookSync().take(phone(large, spring)).next.changed(large.first)
        assertEquals(emptySet<String>(), own.take(phone(spring)).defaults)
    }

    @Test
    fun `whichever side changed a setting last has it`() {
        val size = large.first
        val own = LookSync().take(phone(large)).next.changed(size)
        // Picked for the watch on the phone afterwards: it's taken, though the watch had its own.
        val picked = phone(size to "Giant").copy(pickedAt = mapOf(size to 10L))
        val taken = own.take(picked)
        assertEquals(mapOf(size to "Giant"), taken.values)
        assertEquals(emptySet<String>(), taken.next.own)
        // Changed on the watch again, the same choice heard once more doesn't undo it.
        assertEquals(emptyMap<String, String>(), taken.next.changed(size).take(picked).values)
    }

    @Test
    fun `dropping what was changed on the watch puts the phone's back, followed or not`() {
        for (follow in listOf(true, false)) {
            val phone = phone(large, follow = follow)
            val own = LookSync().take(phone).next.changed(large.first).changed(spring.first)
            val step = own.followAgain().take(phone)
            assertEquals(mapOf(large), step.values)
            assertEquals(setOf(spring.first), step.defaults)
            assertTrue(step.next.started)
        }
    }

    @Test
    fun `a value from a newer phone that can't be read leaves the setting be`() {
        val had = LookSync().take(phone(large)).next
        val step = had.take(phone(large.first to "Colossal"))
        assertEquals(emptyMap<String, String>(), step.values)
        assertEquals(emptySet<String>(), step.defaults)
        assertEquals(setOf(large.first), step.next.fromPhone)
    }

    @Test
    fun `a choice for the watch is taken even by one that doesn't follow the phone`() {
        val alone = LookSync().take(phone(large)).next.stopFollowing()
        val step = alone.take(phone(large, spring, follow = false).copy(pickedAt = mapOf(spring.first to 3L)))
        assertEquals(mapOf(spring), step.values)
        assertEquals(emptySet<String>(), step.defaults)
    }

    @Test
    fun `sent outright, the phone's look replaces the watch's changes, once`() {
        val own = LookSync().take(phone(large)).next.changed(large.first).changed(LookSettings.glow.key).stopFollowing()
        val step = own.take(phone(large, replacedAt = 5L))
        assertEquals(mapOf(large), step.values)
        assertEquals(setOf(LookSettings.glow.key), step.defaults)
        assertEquals(emptySet<String>(), step.next.own)
        // The same item read again on the next start changes nothing.
        val again = step.next.changed(large.first).take(phone(large, replacedAt = 5L))
        assertEquals(emptyMap<String, String>(), again.values)
    }

    @Test
    fun `following again drops what was changed on the watch`() {
        val own = LookSync().take(phone(large)).next.changed(large.first).changed(LookSettings.glow.key)
        val step = own.followAgain().take(phone(large))
        assertEquals(mapOf(large), step.values)
        assertEquals(setOf(LookSettings.glow.key), step.defaults)
    }

    @Test
    fun `an app updated from before there was a look keeps what was set on it`() {
        val sync = LookSync.forExisting(setOf(large.first, "hinted"))
        assertEquals(setOf(large.first), sync.own)
        assertEquals(mapOf(spring), sync.take(phone(LookSettings.textSize.key to "Small", spring)).values)
    }

    @Test
    fun `a setting or value from a newer phone is left alone`() {
        val step = LookSync().take(phone("sparkles" to "true", LookSettings.textSize.key to "Colossal", spring))
        assertEquals(mapOf(spring), step.values)
    }

    @Test
    fun `every setting reads back what it wrote`() {
        fun <T : Any> check(setting: LookSetting<T>) = assertEquals(setting.default, setting.decode(setting.encode(setting.default)))
        LookSettings.all.forEach { check(it) }
        assertEquals(LookSettings.all.size, LookSettings.all.map { it.key }.toSet().size)
        assertNull(LookSettings.delayMs.decode("90000"))
        assertNull(LookSettings.glow.decode("yes"))
        val look = WatchLook().with(LookSettings.delayMs, -250).with(LookSettings.glow, false)
        assertEquals(-250, look[LookSettings.delayMs])
        assertEquals(false, look[LookSettings.glow])
        assertEquals(true, look.with(LookSettings.glow, null)[LookSettings.glow])
    }
}
