package com.tx24.spicyplayer.playback

/**
 * The device to name for a player that plays elsewhere. The app's own bridge session posts no
 * notification to read it from, so its name ([bridgeName]) is the one Spotify's servers gave.
 */
internal fun remoteDevice(isBridge: Boolean, bridgeName: String?, noticed: PlayingOn?): PlayingOn =
    if (isBridge) PlayingOn(bridgeName.orEmpty().ifBlank { "Spotify Connect" }, remote = true) else noticed ?: UNNAMED_DEVICE
