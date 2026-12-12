package app.posato.windows.helper

import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * When the NRPT rule may send every name to the resolver, and where the resolver then forwards. Failure modes a guest
 * cannot choose: a Group Policy NRPT replaces local rules, so Posato's rule would silently not apply or override an
 * organisation's; another rule for every name ties with Posato's; DNS over HTTPS set for the adapters would fall back to
 * plain DNS through the resolver; the loopback adapter's placeholder `fec0:0:0:ffff::` servers or Posato's own address
 * become upstreams; adapters are asked out of their metric order, so a VPN's server loses its precedence; a local DNS
 * proxy on loopback (one that encrypts) is skipped, so names leave in plain text through another adapter; the rule
 * lists only the resolver, so a crashed service leaves Windows with no server to fail over to, or lists the resolver
 * after another server, so the resolver is not asked first.
 */
class NrptPlanTest {
    private fun server(address: String) = InetSocketAddress(InetAddress.getByName(address), 53)

    private fun adapter(
        index: Int,
        metric: Int,
        servers: List<String>,
        up: Boolean = true,
        loopback: Boolean = false,
    ) = DnsAdapter(index, up, loopback, metric, servers.map(::server))

    private val clear = NrptEnvironment(policyRules = false, otherRootRule = false, encryptedDns = false)

    @Test
    fun `given adapters then the first round asks each working adapter's first server in metric order, the next the rest`() {
        val adapters = listOf(
            adapter(6, 25, listOf("192.168.1.1", "192.168.1.2")),
            adapter(9, 5, listOf("10.8.0.1")),
            adapter(1, 75, listOf("fec0:0:0:ffff::1", "fec0:0:0:ffff::2"), loopback = true),
            adapter(4, 1, listOf("172.16.0.1"), up = false),
            adapter(7, 30, listOf("127.0.0.153", "9.9.9.9")),
        )

        assertEquals(
            listOf(listOf(server("10.8.0.1"), server("192.168.1.1"), server("9.9.9.9")), listOf(server("192.168.1.2"))),
            NrptPlan.upstreams(adapters, clear),
        )
    }

    @Test
    fun `given policy rules, another rule for every name, encrypted DNS, or no server then nothing is routed`() {
        val adapters = listOf(adapter(6, 25, listOf("192.168.1.1")))

        assertNull(NrptPlan.upstreams(adapters, clear.copy(policyRules = true)))
        assertNull(NrptPlan.upstreams(adapters, clear.copy(otherRootRule = true)))
        assertNull(NrptPlan.upstreams(adapters, clear.copy(encryptedDns = true)))
        assertNull(NrptPlan.upstreams(listOf(adapter(1, 75, listOf("fec0:0:0:ffff::1"), loopback = true)), clear))
        assertNull(NrptPlan.upstreams(adapters + adapter(9, 5, listOf("127.0.0.1")), clear))
    }

    @Test
    fun `given upstreams then the rule lists the resolver first and then each server once, scoped addresses left out`() {
        // As DnsNative reads it: Windows reports scope 0 for a global address, which Java then prints as `%0`.
        val globalV6 = Inet6Address.getByAddress(null, InetAddress.getByName("2001:db8::53").address, 0)
        val upstreams = listOf(
            listOf(server("10.8.0.1"), server("192.168.1.1")),
            listOf(server("192.168.1.2"), server("10.8.0.1"), server("fe80::1"), InetSocketAddress(globalV6, 53)),
        )

        assertEquals("127.0.0.153;10.8.0.1;192.168.1.1;192.168.1.2;2001:db8:0:0:0:0:0:53", NrptPlan.ruleServers(upstreams))
    }
}
