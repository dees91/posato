package app.posato.windows.helper

import app.posato.helper.dns.Forwarder
import app.posato.helper.dns.LocalResolver
import app.posato.helper.dns.ResolverRules
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * The service's resolver and its NRPT rule (PLATFORM-007). The resolver listens on `127.0.0.153` from the start; the
 * rule sends names to it only while a pause holds websites and [NrptPlan] finds it safe, rechecked every
 * [REFRESH_MILLIS] and after a lookup no server answered; the rule is written again when the servers change. Without
 * the rule, the WFP filters alone block, as before. While the rule is in place, the service's own lookups for the
 * filters go to the adapters' servers, past the rule. [sync] runs under the service's lock.
 */
internal class NrptHost(
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var rules = ResolverRules.NONE

    @Volatile
    private var upstreams: List<List<InetSocketAddress>> = emptyList()

    @Volatile
    private var stale = false

    @Volatile
    private var routed = false
    private val resolver =
        LocalResolver(InetAddress.getByName(NrptPlan.OWN_ADDRESS), DNS_PORT, { rules }, { upstreams }, onFailure = { stale = true })
    private val forwarder = Forwarder()
    private var ready = false
    private var blocked: Set<String>? = null
    private var wanted = false
    private var checkedAt = 0L
    private var written: String? = null

    fun start() {
        NrptRouting.remove()
        ready = resolver.start()
    }

    fun sync(
        hosts: List<String>,
        blockedNow: List<String>,
    ) {
        val next = blockedNow.toSet()
        val changed = blocked != null && next != blocked
        blocked = next
        rules = ResolverRules(hosts, next)
        val want = ready && hosts.isNotEmpty()
        val since = now() - checkedAt
        val due = since >= REFRESH_MILLIS || (stale && since >= STALE_MILLIS)
        if (want != wanted || due) {
            refresh(want)
        }
        if (changed && NrptRouting.installed) DnsNative.flushCache()
    }

    /** A tick still waiting for the lock then removes the rule instead of writing it again. */
    fun stop() {
        ready = false
        NrptRouting.remove()
        resolver.stop()
    }

    /** The addresses of [name] for the filters: past the rule while it is in place, through Windows otherwise. */
    fun addresses(name: String): List<InetAddress> {
        val rounds = upstreams
        return if (routed && rounds.isNotEmpty()) forwarder.addresses(name, rounds) else InetAddress.getAllByName(name).toList()
    }

    private fun refresh(want: Boolean) {
        wanted = want
        checkedAt = now()
        stale = false
        val plan = if (want) DnsNative.adapters()?.let { NrptPlan.upstreams(it, NrptRouting.environment()) } else null
        // The last servers stay, so a lookup already routed to the resolver is still answered.
        if (plan != null) upstreams = plan
        val servers = plan?.let(NrptPlan::ruleServers)
        val current = servers != null && servers == written && NrptRouting.installed
        routed = servers != null && (current || NrptRouting.install(servers))
        written = servers.takeIf { routed }
        if (!routed) NrptRouting.remove()
    }

    private companion object {
        const val DNS_PORT = 53

        /** Adapters are cheap to read, so a network change or a VPN reaches the resolver within seconds. */
        const val REFRESH_MILLIS = 3_000L
        const val STALE_MILLIS = 1_000L
    }
}
