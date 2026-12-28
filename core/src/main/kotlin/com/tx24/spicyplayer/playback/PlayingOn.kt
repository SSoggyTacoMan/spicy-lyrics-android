package com.tx24.spicyplayer.playback

import com.tx24.spicyplayer.platform.cutTo

/** What kind of thing the music comes out of, for its icon. Appended only: the ordinal travels to the watch. */
enum class PlayingOnKind { OTHER, HEADPHONES, SPEAKER, COMPUTER, TV, CAR, PHONE }

/**
 * Where the music plays, when that isn't simply this phone: "MacBook Air" for a player that is
 * controlling another device ([remote]), or the headphones or speaker this phone plays through.
 */
data class PlayingOn(val name: String, val kind: PlayingOnKind = kindOf(name), val remote: Boolean = false) {
    companion object {
        /** A device's name longer than this is cut: it's one line of small text. */
        const val MAX_NAME = 60

        /** What players put before the name in their own notification, in the languages they say it in. */
        private val PREFIX = Regex(
            """^(?:now\s+)?(?:listening|playing|casting|streaming|connected|luistert|speelt af|wordt afgespeeld|""" +
                """wiedergabe|läuft|écoute|lecture|escuchando|reproduciendo|sonando|ouvindo|tocando|in ascolto|in riproduzione)""" +
                """(?:\s+(?:on|to|via|op|auf|sur|en|em|su))\s+""",
            RegexOption.IGNORE_CASE,
        )

        private val WORDS = listOf(
            PlayingOnKind.HEADPHONES to Regex("""head(?:phone|set)s?|ear(?:bud|phone|pod)s?|airpods?|\bbuds|koptelefoon|kopfhörer|casque|\bwh-|\bwf-|quietcomfort|momentum""", RegexOption.IGNORE_CASE),
            PlayingOnKind.TV to Regex("""\btv\b|television|chromecast|bravia|roku|fire ?stick|shield|playstation|\bps[45]\b|xbox""", RegexOption.IGNORE_CASE),
            PlayingOnKind.CAR to Regex("""\bcar\b|\bauto\b|carplay|\bvw\b|\bbmw\b|\baudi\b|toyota|\bford\b|tesla|volvo|\bkia\b|hyundai|renault|peugeot""", RegexOption.IGNORE_CASE),
            PlayingOnKind.COMPUTER to Regex("""macbook|imac|mac ?mini|mac ?studio|laptop|desktop|computer|\bpc\b|windows|linux|web player|thinkpad|chromebook|surface""", RegexOption.IGNORE_CASE),
            PlayingOnKind.SPEAKER to Regex("""speaker|sonos|homepod|\becho\b|nest|google home|soundbar|\bjbl\b|bose|marshall|luidspreker|lautsprecher|enceinte|boombox|\bflip\b""", RegexOption.IGNORE_CASE),
            PlayingOnKind.PHONE to Regex("""phone|pixel|galaxy (?:s|a|z|note)|oneplus|xperia|smartphone""", RegexOption.IGNORE_CASE),
        )

        /** Told from the words in the name; [PlayingOnKind.OTHER] when none say. */
        fun kindOf(name: String): PlayingOnKind = WORDS.firstOrNull { (_, words) -> words.containsMatchIn(name) }?.first ?: PlayingOnKind.OTHER

        /**
         * The device a player that plays elsewhere names in its own media notification: [device] is
         * what it gives the system for this, [line] a line of text such as "Listening on MacBook Air".
         * A line that doesn't start like that is some other text (the album), so it says nothing.
         */
        fun remote(device: String?, line: String?): PlayingOn? {
            val said = device?.trim()?.takeIf(String::isNotEmpty)
                ?: line?.trim()?.let { text -> PREFIX.find(text)?.let { text.substring(it.range.last + 1).trim() } }
            return named(said, remote = true)
        }

        /** [name] tidied for the line; null for a blank one. */
        fun named(name: String?, kind: PlayingOnKind? = null, remote: Boolean = false): PlayingOn? {
            val tidy = name?.replace(Regex("""\s+"""), " ")?.trim()?.takeIf(String::isNotEmpty) ?: return null
            val short = if (tidy.length > MAX_NAME) tidy.cutTo(MAX_NAME - 1).trimEnd() + "…" else tidy
            return PlayingOn(short, kind ?: kindOf(tidy), remote)
        }
    }
}
