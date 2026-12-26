package com.tx24.spicyplayer.remote

/** How long after [result] to ask Spotify again; null to stop asking. */
internal fun nextPollMs(result: ApiResult, commandJustSent: Boolean): Long? = when (result) {
    is ApiResult.Playback -> when {
        commandJustSent -> SOON_MS
        result.value?.isPlaying != true -> IDLE_MS
        else -> {
            val leftMs = result.value.track.durationMs - result.value.positionMs
            // Well past the end, the length is wrong or unknown: asking at once would never stop.
            if (leftMs < -END_SLACK_MS) PLAYING_MS else (leftMs.coerceAtLeast(0L) + SOON_MS).coerceAtMost(PLAYING_MS)
        }
    }
    is ApiResult.Wait -> result.millis
    ApiResult.Offline -> OFFLINE_MS
    ApiResult.SignedOut, ApiResult.Refused, ApiResult.BadClient -> null
}

private const val PLAYING_MS = 3_000L
private const val IDLE_MS = 10_000L
private const val OFFLINE_MS = 5_000L
private const val END_SLACK_MS = 2_000L

/** After a command, and after a song's end: long enough for Spotify to have caught up. */
private const val SOON_MS = 500L
