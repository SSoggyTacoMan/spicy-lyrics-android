package com.tx24.spicyplayer.wear.settings

/**
 * The look the phone sends the watch. [follow]: the watch keeps to it as it changes; off, it only
 * fills in what a new watch app starts with. [replacedAt]: when the watch was last told to match the
 * phone, over what was set on it. [pickedAt]: when a setting was last picked for the watch on the
 * phone, by key; the watch takes each such choice once, whatever else it follows.
 */
data class PhoneLook(
    val look: WatchLook,
    val follow: Boolean,
    val replacedAt: Long = 0L,
    val pickedAt: Map<String, Long> = emptyMap(),
)

/**
 * What the watch remembers about following the phone, and what it does with a [PhoneLook].
 *
 * Whichever side changed a setting last has it: a choice made for the watch on the phone arrives as
 * a new [PhoneLook.pickedAt], and one made on the watch is its [own] until then. What the phone only
 * suggests, from its own settings, never changes one of those. A setting the phone stops deciding
 * goes back to its default, if it was the phone that set it.
 */
data class LookSync(
    /** Settings changed on the watch, by key. */
    val own: Set<String> = emptySet(),
    /** Settings the phone last set, by key. */
    val fromPhone: Set<String> = emptySet(),
    /** Whether the watch follows the phone, its own switch. */
    val follows: Boolean = true,
    /** The phone's look has been taken once, so its defaults aren't taken again. */
    val started: Boolean = false,
    /** The [PhoneLook.replacedAt] last carried out. */
    val replacedAt: Long = 0L,
    /** The newest [PhoneLook.pickedAt] carried out: the phone's own clock, so the two are never compared. */
    val pickedAt: Long = 0L,
) {
    /** [values] to store and [defaults] (keys) to put back, and the state after. */
    data class Step(val values: Map<String, String>, val defaults: Set<String>, val next: LookSync)

    fun take(phone: PhoneLook): Step {
        val sent = phone.look.values.filter { (key, value) -> LookSettings.byKey(key)?.decode(value) != null }
        // A value this build can't read changes nothing: what the watch has stays.
        val unread = phone.look.values.keys - sent.keys
        val picked = phone.pickedAt.filterValues { it > pickedAt }.keys intersect sent.keys
        val replace = phone.replacedAt > replacedAt
        val seen = copy(
            own = own - picked,
            pickedAt = maxOf(pickedAt, phone.pickedAt.values.maxOrNull() ?: 0L),
            replacedAt = maxOf(replacedAt, phone.replacedAt),
        )
        if (!replace && started && !(phone.follow && follows)) {
            return Step(sent.filterKeys { it in picked }, emptySet(), seen.copy(fromPhone = fromPhone + picked))
        }
        val kept = if (replace) emptySet() else seen.own
        val values = sent - kept
        // Told to match the phone, what was changed on the watch goes too.
        val dropped = (if (replace) fromPhone + own else fromPhone) - values.keys - kept - unread
        return Step(values, dropped, seen.copy(own = kept, fromPhone = values.keys + (fromPhone intersect unread), started = true))
    }

    /** [key] was changed on the watch by hand. */
    fun changed(key: String): LookSync = copy(own = own + key, fromPhone = fromPhone - key)

    /** The watch follows the phone again in everything; [take] its look next, which is taken once even from a phone that doesn't ask to be followed. */
    fun followAgain(): LookSync = copy(follows = true, own = emptySet(), fromPhone = fromPhone + own, started = false)

    fun stopFollowing(): LookSync = copy(follows = false)

    companion object {
        /** For a watch app from before there was a look to follow: what was set on it stays its own. */
        fun forExisting(stored: Set<String>): LookSync = LookSync(own = stored.filterTo(HashSet()) { LookSettings.byKey(it) != null })
    }
}
