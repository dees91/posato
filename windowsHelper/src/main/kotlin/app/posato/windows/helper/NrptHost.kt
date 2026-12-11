package app.posato.windows.helper

import app.posato.helper.dns.Forwarder
import app.posato.helper.dns.LocalResolver
import app.posato.helper.dns.ResolverRules
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * The service's resolver and its NRPT rule (PLATFORM-007). The resolver listens on `127.0.0.153` from the start; the
 * rule sends names to it only while a pause holds websites and [NrptPlan] finds it safe, rechecked every
 * [REFRESH_MILLIS]. Without the rule, the WFP filters alone block, as before. While the rule is in place, the
 * service's own lookups for the filters go to the adapters' servers, past the rule. [sync] runs under the service's
 * lock.
 */
internal class NrptHost(
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var rules = ResolverRules.NONE

    @Volatile
    private var upstreams: List<List<InetSocketAddress>> = emptyList()
    private val resolver = LocalResolver(InetAddress.getByName(NrptPlan.OWN_ADDRESS), DNS_PORT, { rules }, { upstreams })
    private val forwarder = Forwarder()
    private var ready = false
    private var blocked: Set<String>? = null
    private var wanted = false
    private var checkedAt = Long.MIN_VALUE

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
        if (want != wanted || now() - checkedAt >= REFRESH_MILLIS) {
            refresh(want)
        }
        if (changed && NrptRouting.installed) DnsNative.flushCache()
    }

    fun stop() {
        NrptRouting.remove()
        resolver.stop()
    }

    /** The addresses of [name] for the filters: past the rule while it is in place, through Windows otherwise. */
    fun addresses(name: String): List<InetAddress> {
        val rounds = upstreams
        return if (rounds.isNotEmpty()) forwarder.addresses(name, rounds) else InetAddress.getAllByName(name).toList()
    }

    private fun refresh(want: Boolean) {
        wanted = want
        checkedAt = now()
        val plan = if (want) DnsNative.adapters()?.let { NrptPlan.upstreams(it, NrptRouting.environment()) } else null
        if (plan == null) {
            NrptRouting.remove()
            upstreams = emptyList()
            return
        }
        upstreams = plan
        if (!NrptRouting.installed && !NrptRouting.install()) {
            NrptRouting.remove()
            upstreams = emptyList()
        }
    }

    private companion object {
        const val DNS_PORT = 53
        const val REFRESH_MILLIS = 15_000L
    }
}
