package com.tx24.spicyplayer.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Whether the phone has no working internet connection right now: no network other than a VPN
 * that reaches the internet. A VPN (Tailscale, say) stays up and validated with mobile data
 * and Wi-Fi off, so the active network alone can't tell.
 */
@Suppress("DEPRECATION") // allNetworks: the callback alternative needs a listener kept for this one question.
internal fun Context.deviceOffline(): Boolean {
    val connectivity = getSystemService(ConnectivityManager::class.java) ?: return false
    return connectivity.allNetworks.none { network ->
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return@none false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) &&
            !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    }
}
