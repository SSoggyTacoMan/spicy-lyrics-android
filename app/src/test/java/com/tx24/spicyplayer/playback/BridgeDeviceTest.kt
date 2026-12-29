package com.tx24.spicyplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class BridgeDeviceTest {
    private val noticed = PlayingOn("Kitchen speaker", remote = true)

    @Test fun theBridgeSessionsDeviceIsNamedOnTheDeviceLine() = assertEquals(
        PlayingOn("Living Room MacBook Air", remote = true),
        remoteDevice(isBridge = true, bridgeName = "Living Room MacBook Air", noticed = noticed),
    )

    @Test fun anotherPlayerKeepsItsOwnDevice() =
        assertEquals(noticed, remoteDevice(isBridge = false, bridgeName = "Living Room MacBook Air", noticed = noticed))

    @Test fun anUnnamedDeviceIsSpotifyConnect() =
        assertEquals("Spotify Connect", remoteDevice(isBridge = true, bridgeName = " ", noticed = null).name)

    @Test fun anotherPlayerWithNoDeviceSaysSo() =
        assertEquals(UNNAMED_DEVICE, remoteDevice(isBridge = false, bridgeName = null, noticed = null))
}
