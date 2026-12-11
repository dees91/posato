package app.posato.linux.helper

import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The text of `resolvectl dns`, `domain`, `default-route`, `dnsovertls`, and `dnssec` (systemd 255, Ubuntu 24.04) is
 * the only source of the servers the system uses. Failure modes a guest run cannot choose: a server written with a
 * port, an SNI name, or brackets is dropped or misread; a link-local server loses its link; Posato's own or the stub's
 * address is taken as an upstream (a loop); the odd `Global` block of `default-route` is read as a link.
 */
class ResolvectlTest {
    private val dns =
        """
        Global: 9.9.9.9#dns.quad9.net 127.0.0.153
        Link 2 (enp0s1): 192.168.64.1 fe80::f4d4:88ff:fe08:b564
        Link 3 (wg0): [2606:4700::1111]:5353#one.one 10.8.0.1:53 127.0.0.53
        Link 4 (docker0):
        """.trimIndent()
    private val domain =
        """
        Global: ~.
        Link 2 (enp0s1): home.arpa
        Link 3 (wg0): ~corp.example
        Link 4 (docker0):
        """.trimIndent()
    private val defaultRoute =
        """
        Global
                 Protocols: -LLMNR -mDNS -DNSOverTLS DNSSEC=no/unsupported
          resolv.conf mode: stub
        Link 2 (enp0s1): yes
        Link 3 (wg0): no
        Link 4 (docker0): no
        """.trimIndent()
    private val dnsOverTls = "Global: no\nLink 2 (enp0s1): opportunistic\nLink 3 (wg0): no\nLink 4 (docker0): no"
    private val dnssec = "Global: allow-downgrade\nLink 2 (enp0s1): no\nLink 3 (wg0): yes\nLink 4 (docker0): no"

    @Test
    fun `given the five outputs then each link and the global scope are read with their servers and settings`() {
        val state = assertNotNull(Resolvectl.parse(dns, domain, defaultRoute, dnsOverTls, dnssec))

        assertEquals(listOf(InetSocketAddress(InetAddress.getByName("9.9.9.9"), 53)), state.global.servers)
        assertEquals("allow-downgrade", state.global.dnssec)
        val lan = state.links.single { it.index == 2 }
        assertEquals(true, lan.defaultRoute)
        assertEquals(listOf("home.arpa"), lan.domains)
        assertEquals("opportunistic", lan.dnsOverTls)
        assertEquals(InetAddress.getByName("192.168.64.1"), lan.servers[0].address)
        val linkLocal = lan.servers[1].address as Inet6Address
        assertEquals(2, linkLocal.scopeId)
        val vpn = state.links.single { it.index == 3 }
        assertEquals(
            listOf(InetSocketAddress(InetAddress.getByName("2606:4700::1111"), 5353), InetSocketAddress(InetAddress.getByName("10.8.0.1"), 53)),
            vpn.servers,
        )
        assertEquals(listOf("~corp.example"), vpn.domains)
        assertEquals(false, vpn.defaultRoute)
        assertEquals(emptyList(), state.links.single { it.index == 4 }.servers)
    }

    @Test
    fun `given output that is not resolvectl's then nothing is read`() {
        assertNull(Resolvectl.parse("Failed to get global data: Unit dbus-org.freedesktop.resolve1.service not found.", "", "", "", ""))
    }
}
