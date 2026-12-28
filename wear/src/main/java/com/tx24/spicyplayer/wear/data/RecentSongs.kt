package com.tx24.spicyplayer.wear.data

import android.graphics.Bitmap
import com.tx24.spicyplayer.platform.cutTo
import com.tx24.spicyplayer.wear.proto.WearCodec
import com.tx24.spicyplayer.wear.proto.WearQueue
import com.tx24.spicyplayer.wear.proto.WearQueueItem
import com.tx24.spicyplayer.wear.proto.WearTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

/** The last songs this watch showed, newest first, kept in one file with their covers as a queue is. */
internal class RecentSongs(private val file: File, private val scope: CoroutineScope) {
    private val worker = Dispatchers.IO.limitedParallelism(1)
    private val _songs = MutableStateFlow<List<WearQueueItem>>(emptyList())
    val songs: StateFlow<List<WearQueueItem>> = _songs.asStateFlow()

    init {
        scope.launch(worker) {
            val kept = runCatching { file.takeIf { it.exists() }?.readBytes()?.let(WearCodec::decodeQueue) }.getOrNull()?.items.orEmpty()
            _songs.value = merge(_songs.value, kept)
        }
    }

    /** [track] is on; [cover] once it's here. The same song again moves to the front. */
    fun add(track: WearTrack, cover: Bitmap?) {
        if (track.title.isBlank()) return
        scope.launch(worker) {
            val thumb = cover?.let { picture ->
                runCatching {
                    ByteArrayOutputStream().also { Bitmap.createScaledBitmap(picture, THUMB_PX, THUMB_PX, true).compress(Bitmap.CompressFormat.JPEG, 78, it) }.toByteArray()
                }.getOrNull()
            }
            val known = _songs.value.firstOrNull { same(it, track.title, track.artist) }
            if (known != null && known === _songs.value.first() && (thumb == null || known.thumb != null)) return@launch
            val song = WearQueueItem(0L, track.title.cutTo(WearQueue.MAX_TEXT), track.artist.cutTo(WearQueue.MAX_TEXT), thumb ?: known?.thumb)
            _songs.value = merge(listOf(song), _songs.value)
            runCatching { file.replaceWith { it.write(WearCodec.encodeQueue(WearQueue(null, _songs.value))) } }
        }
    }

    private fun merge(newer: List<WearQueueItem>, older: List<WearQueueItem>) =
        (newer + older).distinctBy { it.title.lowercase() to it.artist.lowercase() }.take(KEPT)

    private fun same(song: WearQueueItem, title: String, artist: String) =
        song.title.equals(title.cutTo(WearQueue.MAX_TEXT), ignoreCase = true) && song.artist.equals(artist.cutTo(WearQueue.MAX_TEXT), ignoreCase = true)

    private companion object {
        const val KEPT = 20
        const val THUMB_PX = 72
    }
}
