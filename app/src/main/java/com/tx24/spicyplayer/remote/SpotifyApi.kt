package com.tx24.spicyplayer.remote

import okhttp3.OkHttpClient

internal sealed interface ApiResult {
    /** [value] is null when nothing is playing; the times are when the request left and was answered. */
    data class Playback(val value: RemotePlayback?, val sentAtMs: Long, val receivedAtMs: Long) : ApiResult
    /** Too many requests: none may be sent for [millis]. */
    data class Wait(val millis: Long, val quota: Boolean) : ApiResult
    data object SignedOut : ApiResult
    /** The account isn't on the Spotify app's list, or the app's owner has no Premium. */
    data object Refused : ApiResult
    data object BadClient : ApiResult
    data object Offline : ApiResult
}

/** Spotify's Web API, as far as following and controlling the playing device goes. */
internal class SpotifyApi(
    private val auth: SpotifyAuth,
    private val http: OkHttpClient,
    private val nowMs: () -> Long,
) {
    suspend fun playback(): ApiResult = TODO()

    /** The commands answer whether Spotify took them; it refuses some without Premium or an active device. */
    suspend fun play(): Boolean = TODO()
    suspend fun pause(): Boolean = TODO()
    suspend fun next(): Boolean = TODO()
    suspend fun previous(): Boolean = TODO()
    suspend fun seek(positionMs: Long): Boolean = TODO()
}
