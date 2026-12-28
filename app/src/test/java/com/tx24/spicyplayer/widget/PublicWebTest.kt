package com.tx24.spicyplayer.widget

import okhttp3.Dns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.UnknownHostException

class PublicWebTest {
    private fun address(literal: String) = InetAddress.getByName(literal)

    @Test
    fun `local and reserved addresses aren't public`() {
        listOf(
            "127.0.0.1", "0.0.0.0", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "100.64.0.1", "224.0.0.1", "240.0.0.1",
            "::1", "::", "fe80::1", "fd12:3456::1", "ff02::1", "::ffff:192.168.1.1", "64:ff9b::a00:1",
        ).forEach { assertFalse(it, PublicWeb.isPublic(address(it))) }
        listOf("1.1.1.1", "151.101.1.1", "100.128.0.1", "2606:4700::1111", "64:ff9b::101:101").forEach { assertTrue(it, PublicWeb.isPublic(address(it))) }
    }

    @Test
    fun `a public name pointing at the local network doesn't resolve`() {
        fun dns(vararg literals: String) = PublicWeb.PublicDns(object : Dns {
            override fun lookup(hostname: String) = literals.map(::address)
        })
        assertThrows(UnknownHostException::class.java) { dns("192.168.1.1", "::1").lookup("covers.example.com") }
        assertEquals(listOf(address("1.1.1.1")), dns("192.168.1.1", "1.1.1.1").lookup("covers.example.com"))
    }

    @Test
    fun `redirects aren't followed`() {
        assertFalse(PublicWeb.client.followRedirects)
        assertFalse(PublicWeb.client.followSslRedirects)
    }
}
