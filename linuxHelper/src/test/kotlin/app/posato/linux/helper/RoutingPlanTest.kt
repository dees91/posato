package app.posato.linux.helper

import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * When the drop-in may route every name to the resolver, and where the resolver then forwards. Failure modes: a
 * full-tunnel VPN whose link takes `~.` ties with the drop-in and blocked names race to the VPN's server; DNS over
 * TLS or strict DNSSEC in systemd-resolved makes every lookup fail or downgrades it; a split-DNS link's server gets
 * public names it never got before; the global servers read before the drop-in are lost; a link's server gets names
 * the person's global servers took, all of them (`~.`) or those of one domain; nothing to forward to leaves the
 * computer without names.
 */
class RoutingPlanTest {
    private fun server(address: String) = InetSocketAddress(InetAddress.getByName(address), 53)

    private fun link(
        index: Int,
        servers: List<String>,
        defaultRoute: Boolean = true,
        domains: List<String> = emptyList(),
        dnsOverTls: String = "no",
        dnssec: String = "no",
    ) = ResolvedScope(index, servers.map(::server), domains, defaultRoute, dnsOverTls, dnssec)

    private val global = link(0, emptyList(), defaultRoute = false)
    private val quad9 = link(0, listOf("9.9.9.9", "149.112.112.112"), defaultRoute = false)

    @Test
    fun `given default-route links then the first round asks each link's first server and the global one, the next the rest`() {
        val links = listOf(
            link(2, listOf("192.168.1.1", "192.168.1.2")),
            link(3, listOf("10.8.0.1"), defaultRoute = false, domains = listOf("~corp.example")),
        )
        val state = ResolvedState(global, links)

        val rounds = RoutingPlan.upstreams(state, quad9, stubInUse = true)

        assertEquals(
            listOf(listOf(server("192.168.1.1"), server("9.9.9.9")), listOf(server("192.168.1.2"), server("149.112.112.112"))),
            rounds,
        )
    }

    @Test
    fun `given global servers that take every name then only they are asked`() {
        val state = ResolvedState(global, listOf(link(2, listOf("192.168.1.1"))))

        val rounds = RoutingPlan.upstreams(state, quad9.copy(domains = listOf("~.")), stubInUse = true)

        assertEquals(listOf(listOf(server("9.9.9.9")), listOf(server("149.112.112.112"))), rounds)
    }

    @Test
    fun `given global servers that take one domain beside a link's servers then nothing is routed`() {
        val state = ResolvedState(global, listOf(link(2, listOf("192.168.1.1"))))

        assertNull(RoutingPlan.upstreams(state, quad9.copy(domains = listOf("~corp.example")), stubInUse = true))
        assertNull(RoutingPlan.upstreams(state, quad9.copy(domains = listOf("corp.example")), stubInUse = true))
    }

    @Test
    fun `given a global domain without a second set of servers then the only servers are asked`() {
        val lan = ResolvedState(global, listOf(link(2, listOf("192.168.1.1"))))
        val domain = listOf("corp.example")

        assertEquals(
            listOf(listOf(server("192.168.1.1"))),
            RoutingPlan.upstreams(lan, global.copy(domains = domain), stubInUse = true),
        )
        assertEquals(
            listOf(listOf(server("9.9.9.9")), listOf(server("149.112.112.112"))),
            RoutingPlan.upstreams(ResolvedState(global, emptyList()), quad9.copy(domains = domain), stubInUse = true),
        )
    }

    @Test
    fun `given a link that takes every name then nothing is routed`() {
        val state = ResolvedState(global, listOf(link(2, listOf("192.168.1.1")), link(3, listOf("10.8.0.1"), domains = listOf("~."))))

        assertNull(RoutingPlan.upstreams(state, global, stubInUse = true))
    }

    @Test
    fun `given encrypted or strictly validated DNS, a resolv conf without the stub, or no server then nothing is routed`() {
        val lan = listOf(link(2, listOf("192.168.1.1")))

        assertNull(RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, listOf("192.168.1.1"), dnsOverTls = "yes"))), global, true))
        assertNull(
            RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, listOf("192.168.1.1"), dnsOverTls = "opportunistic"))), global, true),
        )
        assertNull(RoutingPlan.upstreams(ResolvedState(global.copy(dnsOverTls = "yes"), lan), global, true))
        assertNull(RoutingPlan.upstreams(ResolvedState(global.copy(dnssec = "yes"), lan), global, true))
        assertNull(RoutingPlan.upstreams(ResolvedState(global, lan), global, stubInUse = false))
        assertNull(RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, emptyList()))), global, true))
    }

    @Test
    fun `given a split-DNS link only then its server is not an upstream for every name`() {
        val state = ResolvedState(global, listOf(link(3, listOf("10.8.0.1"), defaultRoute = false, domains = listOf("~corp.example"))))

        assertNull(RoutingPlan.upstreams(state, global, stubInUse = true))
        assertEquals(
            listOf(listOf(server("9.9.9.9")), listOf(server("149.112.112.112"))),
            RoutingPlan.upstreams(state, quad9, stubInUse = true),
        )
    }
}
