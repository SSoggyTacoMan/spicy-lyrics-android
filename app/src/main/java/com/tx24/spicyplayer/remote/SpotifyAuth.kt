package com.tx24.spicyplayer.remote

import okhttp3.OkHttpClient

internal const val SPOTIFY_REDIRECT = "spicyremote://callback"

/** The preferences with the Client ID and the sign-in. Never in a settings backup. */
internal const val SPOTIFY_STORE = "spotify_remote"

/** A sign-in, and the Client ID it was made with: Spotify takes its refresh token from no other. */
internal data class SpotifyTokens(
    val clientId: String,
    val access: String,
    val accessUntilMs: Long,
    val refresh: String,
    val signedInAtMs: Long,
) {
    override fun toString() = "SpotifyTokens"
}

/** A sign-in the browser is busy with. Stored, since Android may close the app meanwhile. */
internal data class PendingSignIn(val clientId: String, val state: String, val verifier: String) {
    override fun toString() = "PendingSignIn"
}

internal interface SpotifyStore {
    var tokens: SpotifyTokens?
    var pending: PendingSignIn?
    /** The last sign-in was ended by Spotify, not by the user. */
    var expired: Boolean
}

internal enum class SignIn { Done, Declined, Failed, Offline, /** Not the answer to a sign-in started here. */ Ignored }

internal sealed interface Access {
    data class Token(val value: String) : Access {
        override fun toString() = "Token"
    }
    data object SignedOut : Access
    /** Spotify doesn't know the Client ID (any more). */
    data object BadClient : Access
    data class Unavailable(val retryAfterMs: Long?) : Access
}

/** The PKCE code challenge (S256) for [verifier]. */
internal fun pkceChallenge(verifier: String): String = TODO()

/** Signing in to Spotify with PKCE, so without a client secret, and keeping the access token fresh. */
internal class SpotifyAuth(
    private val store: SpotifyStore,
    private val http: OkHttpClient,
    private val nowMs: () -> Long,
) {
    /** Starts a sign-in and returns the page to open in the browser. */
    fun begin(clientId: String): String = TODO()

    fun authorizeUrl(signIn: PendingSignIn): String = TODO()

    /** Takes the link Spotify sent the browser back to. */
    suspend fun finish(redirect: String): SignIn = TODO()

    /** A token to call Spotify with. [rejected] is one it just refused, which is then replaced. */
    suspend fun accessToken(rejected: String? = null): Access = TODO()

    /** Spotify ended the sign-in: forgets it, and remembers that it wasn't the user's doing. */
    fun expire(): Unit = TODO()

    fun signOut(): Unit = TODO()
}
