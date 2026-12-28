package com.tx24.spicyplayer.wear

import android.graphics.Bitmap
import com.tx24.spicyplayer.lyrics.LyricsState
import com.tx24.spicyplayer.wear.proto.WearCommand
import com.tx24.spicyplayer.wear.proto.WearEnergy
import com.tx24.spicyplayer.wear.proto.WearFailure
import com.tx24.spicyplayer.wear.proto.WearPlayer
import com.tx24.spicyplayer.wear.proto.WearProgress
import com.tx24.spicyplayer.wear.proto.WearQueue
import com.tx24.spicyplayer.wear.proto.WearRefusal
import com.tx24.spicyplayer.wear.proto.WearStatus

/**
 * What the phone hands the watch, and what the watch can ask of it:
 * [com.tx24.spicyplayer.widget.NowPlayingHolder] calls the first three as the song plays, and
 * [onCommand] arrives from the watch. The Data Layer stays in [WearBridge]. Main thread only.
 */
internal interface WatchFeed {
    /** A new song or a new cover for it. */
    fun onTrack(track: WatchTrack)

    /**
     * The lyrics for [key] (a [WatchTrack.key], or null before a song). With none, [notice] says
     * what the watch shows in their place, and [failure] why a lookup failed.
     */
    fun onLyrics(key: String?, lyrics: LyricsState.Ready?, notice: WearStatus?, failure: WearFailure?)

    /** Where [key] is in lyric time at [atPhoneMs] on the phone's clock. */
    fun onClock(key: String?, positionMs: Long, atPhoneMs: Long, speed: Float, playing: Boolean, canSeek: Boolean)

    /** What the player is up to besides its clock, whenever it may have changed. */
    fun onPlayer(player: WearPlayer) = Unit

    /** A lookup got on a step. */
    fun onProgress(progress: WearProgress) = Unit

    /** How loud the song is along its length, once that's known. */
    fun onEnergy(energy: WearEnergy) = Unit

    /** What the player has in its queue from here on. */
    fun onQueue(queue: WearQueue) = Unit

    /** The transport ([WearCommand.arg]: a SEEK's target in ms of lyric time); why it wasn't carried out, or null. */
    fun onCommand(command: WearCommand): WearRefusal?
}

internal data class WatchTrack(
    val key: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val playerPackage: String,
    val playerName: String,
    val cover: Bitmap?,
    val backdrop: Bitmap?,
    /** The blurred cover alone, for the watch's own Kawarp shader. */
    val watchBackdrop: Bitmap? = null,
    /** Three shades of the cover's main colour, darkest last. */
    val colors: List<Int>,
)
