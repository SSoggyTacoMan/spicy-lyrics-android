package com.tx24.spicyplayer.wear.settings

/**
 * The look the phone sends the watch. [follow]: the watch keeps to it as it changes; off, it only
 * fills in what a new watch app starts with. [replacedAt]: when "Send to watch" was last tapped,
 * which overrules what was set on the watch.
 */
data class PhoneLook(val look: WatchLook, val follow: Boolean, val replacedAt: Long = 0L)

/**
 * What the watch remembers about following the phone, and what it does with a [PhoneLook].
 *
 * A setting changed on the watch stays as it is there ([own]) until the watch is told to follow
 * the phone again or the phone sends its look outright. A setting the phone stops deciding goes
 * back to its default, if it was the phone that set it.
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
) {
    /** [values] to store and [defaults] (keys) to put back, and the state after. */
    data class Step(val values: Map<String, String>, val defaults: Set<String>, val next: LookSync)

    fun take(phone: PhoneLook): Step {
        // A value this build can't read is as good as not sent.
        val sent = phone.look.values.filter { (key, value) -> LookSettings.byKey(key)?.decode(value) != null }
        val replace = phone.replacedAt > replacedAt
        if (!replace && started && !(phone.follow && follows)) return Step(emptyMap(), emptySet(), this)
        val kept = if (replace) emptySet() else own
        val values = sent - kept
        // Sent outright, the watch is left as the phone's preview shows it, its own changes gone too.
        val dropped = (if (replace) fromPhone + own else fromPhone) - values.keys - kept
        return Step(
            values = values,
            defaults = dropped,
            next = copy(
                own = kept,
                fromPhone = values.keys.toSet(),
                started = true,
                replacedAt = maxOf(replacedAt, phone.replacedAt),
            ),
        )
    }

    /** [key] was changed on the watch by hand. */
    fun changed(key: String): LookSync = copy(own = own + key, fromPhone = fromPhone - key)

    /** The watch follows the phone again in everything; [take] its look next. */
    fun followAgain(): LookSync = copy(follows = true, own = emptySet(), fromPhone = fromPhone + own)

    fun stopFollowing(): LookSync = copy(follows = false)

    companion object {
        /** For a watch app from before there was a look to follow: what was set on it stays its own. */
        fun forExisting(stored: Set<String>): LookSync = LookSync(own = stored.filterTo(HashSet()) { LookSettings.byKey(it) != null })
    }
}
