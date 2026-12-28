package com.tx24.spicyplayer.platform

/** The first [max] chars, or one fewer where that would cut an emoji (a surrogate pair) in half. */
fun String.cutTo(max: Int): String = when {
    length <= max -> this
    max > 0 && this[max - 1].isHighSurrogate() -> substring(0, max - 1)
    else -> substring(0, max.coerceAtLeast(0))
}
