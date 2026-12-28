package com.tx24.spicyplayer.widget

import okhttp3.Dns
import okhttp3.OkHttpClient
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException

/**
 * Fetches addresses another app handed over, from the public web only. The host's name is checked
 * before, but a public name can point at the local network, so the addresses it resolves to are
 * checked too, by the connection that uses them. Redirects aren't followed, as they'd skip the first
 * check, nor is a proxy used, which would look the name up itself and skip the second.
 */
internal object PublicWeb {
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder().dns(PublicDns(Dns.SYSTEM)).proxy(Proxy.NO_PROXY).followRedirects(false).followSslRedirects(false).build()
    }

    class PublicDns(private val dns: Dns) : Dns {
        override fun lookup(hostname: String): List<InetAddress> = dns.lookup(hostname).filter(::isPublic)
            .ifEmpty { throw UnknownHostException("$hostname has no public address") }
    }

    fun isPublic(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val bytes = address.address.map { it.toInt() and 0xff }
        return when (address) {
            // "This network", shared (carrier) addresses, protocol assignments, benchmarking, and the reserved top.
            is Inet4Address -> !(bytes[0] == 0 || bytes[0] == 100 && bytes[1] in 64..127 ||
                bytes[0] == 192 && bytes[1] == 0 && bytes[2] == 0 || bytes[0] == 198 && bytes[1] in 18..19 || bytes[0] >= 240)
            // Unique local addresses, and any IPv4 address wrapped for a network without it (NAT64).
            is Inet6Address -> when {
                bytes[0] and 0xfe == 0xfc -> false
                bytes.take(12) == NAT64 -> isPublic(InetAddress.getByAddress(address.address.copyOfRange(12, 16)))
                else -> true
            }
            else -> false
        }
    }

    private val NAT64 = listOf(0x00, 0x64, 0xff, 0x9b) + List(8) { 0 }
}
