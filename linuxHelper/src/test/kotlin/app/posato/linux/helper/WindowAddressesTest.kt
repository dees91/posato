package app.posato.linux.helper

import java.net.InetAddress
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The addresses the resolver answered for a website while its budget window is open, kept in memory only and ended
 * at the close (TARGETS-015, ADR 0010 amendment, Linux connections). Isolated because the bound of 256 per website,
 * the forgetting after a close, and leaving connections alone at a pause end cannot be reached reliably through a
 * guest: a credible regression ends connections at a pause end, keeps addresses past a close, or grows without bound.
 */
class WindowAddressesTest {
    private val addresses = WindowAddresses()

    @Test
    fun `given a budget window open when a covered name is answered then the close ends its addresses once and forgets them`() {
        addresses.follow(open = setOf("example.com"), blocked = setOf("example.org"))
        addresses.remember("www.example.com", listOf(address(1), address(2)))
        addresses.remember("cdn.media.example.com.", listOf(address(2), address(3)))

        assertEquals(setOf(address(1), address(2), address(3)), addresses.follow(open = emptySet(), blocked = setOf("example.com", "example.org")))
        assertEquals(emptySet(), addresses.follow(open = emptySet(), blocked = setOf("example.com", "example.org")))

        addresses.remember("example.com", listOf(address(4)))
        addresses.follow(open = setOf("example.com"), blocked = setOf("example.org"))
        assertEquals(emptySet(), addresses.follow(open = emptySet(), blocked = setOf("example.com")))
    }

    @Test
    fun `given names no open window covers when answered then nothing is remembered`() {
        addresses.follow(open = setOf("example.com"), blocked = emptySet())
        addresses.remember("notexample.com", listOf(address(1)))
        addresses.remember("example.com.evil.net", listOf(address(2)))
        addresses.remember("example.org", listOf(address(3)))

        assertEquals(emptySet(), addresses.follow(open = emptySet(), blocked = setOf("example.com", "example.org")))
    }

    @Test
    fun `given more than 256 answered addresses for one website when it closes then only the first 256 are ended`() {
        addresses.follow(open = setOf("example.com", "example.net"), blocked = emptySet())
        addresses.remember("example.com", (1..300).map(::address))
        addresses.remember("example.net", listOf(address(301)))

        val ended = addresses.follow(open = emptySet(), blocked = setOf("example.com", "example.net"))

        assertEquals((1..256).map(::address).toSet() + address(301), ended)
    }

    @Test
    fun `given a window that ends with the pause or opens on when followed then nothing is ended and the addresses are forgotten`() {
        addresses.follow(open = setOf("example.com", "example.net"), blocked = emptySet())
        addresses.remember("example.com", listOf(address(1)))
        addresses.remember("example.net", listOf(address(2)))

        // The pause ends (nothing blocked any more) for example.com; example.net stays open.
        assertEquals(emptySet(), addresses.follow(open = setOf("example.net"), blocked = emptySet()))
        assertEquals(setOf(address(2)), addresses.follow(open = emptySet(), blocked = setOf("example.com", "example.net")))
    }

    private fun address(index: Int): InetAddress {
        return InetAddress.getByAddress(byteArrayOf(10, 0, (index shr 8).toByte(), index.toByte()))
    }
}
