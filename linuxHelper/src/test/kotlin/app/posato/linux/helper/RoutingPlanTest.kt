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
 * public names it never got before; the global servers read before the drop-in are lost; nothing to forward to
 * leaves the computer without names.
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

    @Test
    fun `given default-route links then the first round asks each link's first server and the global one, the next the rest`() {
        val links = listOf(
            link(2, listOf("192.168.1.1", "192.168.1.2")),
            link(3, listOf("10.8.0.1"), defaultRoute = false, domains = listOf("~corp.example")),
        )
        val state = ResolvedState(global, links)

        val rounds = RoutingPlan.upstreams(state, listOf(server("9.9.9.9")), stubInUse = true)

        assertEquals(listOf(listOf(server("192.168.1.1"), server("9.9.9.9")), listOf(server("192.168.1.2"))), rounds)
    }

    @Test
    fun `given a link that takes every name then nothing is routed`() {
        val state = ResolvedState(global, listOf(link(2, listOf("192.168.1.1")), link(3, listOf("10.8.0.1"), domains = listOf("~."))))

        assertNull(RoutingPlan.upstreams(state, emptyList(), stubInUse = true))
    }

    @Test
    fun `given encrypted or strictly validated DNS, a resolv conf without the stub, or no server then nothing is routed`() {
        val lan = listOf(link(2, listOf("192.168.1.1")))

        assertNull(RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, listOf("192.168.1.1"), dnsOverTls = "yes"))), emptyList(), true))
        assertNull(
            RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, listOf("192.168.1.1"), dnsOverTls = "opportunistic"))), emptyList(), true),
        )
        assertNull(RoutingPlan.upstreams(ResolvedState(global.copy(dnsOverTls = "yes"), lan), emptyList(), true))
        assertNull(RoutingPlan.upstreams(ResolvedState(global.copy(dnssec = "yes"), lan), emptyList(), true))
        assertNull(RoutingPlan.upstreams(ResolvedState(global, lan), emptyList(), stubInUse = false))
        assertNull(RoutingPlan.upstreams(ResolvedState(global, listOf(link(2, emptyList()))), emptyList(), true))
    }

    @Test
    fun `given a split-DNS link only then its server is not an upstream for every name`() {
        val state = ResolvedState(global, listOf(link(3, listOf("10.8.0.1"), defaultRoute = false, domains = listOf("~corp.example"))))

        assertNull(RoutingPlan.upstreams(state, emptyList(), stubInUse = true))
        assertEquals(listOf(listOf(server("9.9.9.9"))), RoutingPlan.upstreams(state, listOf(server("9.9.9.9")), stubInUse = true))
    }
}
