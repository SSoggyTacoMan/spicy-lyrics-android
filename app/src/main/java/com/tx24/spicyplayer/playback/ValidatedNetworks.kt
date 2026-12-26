package com.tx24.spicyplayer.playback

/** The networks that reach the internet, to tell when the phone comes back online. */
internal class ValidatedNetworks<T> {
    private val validated = HashSet<T>()

    /** True when this makes the first network that works after none did. */
    fun update(network: T, works: Boolean): Boolean {
        if (!works) {
            validated.remove(network)
            return false
        }
        val first = validated.isEmpty()
        validated.add(network)
        return first
    }

    fun lost(network: T) {
        validated.remove(network)
    }
}
