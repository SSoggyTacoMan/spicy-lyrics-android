package com.tx24.spicyplayer.remote

internal data class RemoteTrack(
    /** Null for a local file, which Spotify has no ID for. */
    val id: String?,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artUrl: String?,
)

/** What one of the account's devices is playing, or has paused. */
internal data class RemotePlayback(
    val track: RemoteTrack,
    val isPlaying: Boolean,
    val positionMs: Long,
    val deviceName: String,
)

/** Reads the answer of `GET /v1/me/player`; null when no song is on (nothing, an episode, an ad). */
internal fun parsePlayback(status: Int, body: String): RemotePlayback? = TODO()
