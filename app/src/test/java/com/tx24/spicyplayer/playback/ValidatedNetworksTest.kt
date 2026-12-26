package com.tx24.spicyplayer.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatedNetworksTest {
    private val networks = ValidatedNetworks<String>()

    @Test fun onlyTheFirstWorkingNetworkAfterNoneIsComingBack() {
        assertFalse(networks.update("wifi", false))
        assertTrue(networks.update("wifi", true))
        // Signal changes and a second network aren't news.
        assertFalse(networks.update("wifi", true))
        assertFalse(networks.update("mobile", true))
        networks.lost("wifi")
        assertFalse(networks.update("mobile", true))
        networks.lost("mobile")
        assertTrue(networks.update("wifi", true))
        networks.update("wifi", false)
        assertTrue(networks.update("wifi", true))
    }
}
