package com.tx24.spicyplayer.wear.proto

import java.text.Normalizer

/** Finds songs the watch already knows (the queue, the ones heard lately) by what was said or typed. */
object SongSearch {
    /** The songs of [songs] with every word of [query] in their title or artist, once each. */
    fun matches(query: String, songs: List<WearQueueItem>): List<WearQueueItem> {
        val words = fold(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return songs.filter { song ->
            val text = fold("${song.title} ${song.artist}")
            words.all { it in text }
        }.distinctBy { fold(it.title) to fold(it.artist) }
    }

    /** Lower case, without accents or punctuation: "Beyoncé" is found by "beyonce". */
    private fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(MARKS, "").lowercase().replace(NOT_WORDS, " ").trim()

    private val MARKS = Regex("\\p{Mn}+")
    private val NOT_WORDS = Regex("[^\\p{L}\\p{N}]+")
}
