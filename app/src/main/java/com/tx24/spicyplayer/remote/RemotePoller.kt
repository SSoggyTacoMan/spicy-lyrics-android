package com.tx24.spicyplayer.remote

/** How long after [result] to ask Spotify again; null to stop asking. */
internal fun nextPollMs(result: ApiResult, commandJustSent: Boolean): Long? = when (result) {
    is ApiResult.Playback -> when {
        commandJustSent -> SOON_MS
        result.value?.isPlaying != true -> IDLE_MS
        result.value.track.durationMs <= 0L -> PLAYING_MS
        else -> (result.value.track.durationMs - result.value.positionMs).coerceAtLeast(0L).plus(SOON_MS).coerceAtMost(PLAYING_MS)
    }
    is ApiResult.Wait -> result.millis
    ApiResult.Offline -> OFFLINE_MS
    ApiResult.SignedOut, ApiResult.Refused, ApiResult.BadClient -> null
}

private const val PLAYING_MS = 3_000L
private const val IDLE_MS = 10_000L
private const val OFFLINE_MS = 5_000L

/** After a command, and after a song's end: long enough for Spotify to have caught up. */
private const val SOON_MS = 500L
