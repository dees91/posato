package app.posato.windows.helper

import java.net.Inet6Address
import java.net.InetSocketAddress

/** One network adapter as `GetAdaptersAddresses` reports it, with the DNS servers Windows uses for it. */
internal data class DnsAdapter(
    val index: Int,
    val up: Boolean,
    val loopback: Boolean,
    val metric: Int,
    val servers: List<InetSocketAddress>,
)

/** What else decides where Windows sends names: policy rules, another rule for every name, DNS over HTTPS. */
internal data class NrptEnvironment(
    val policyRules: Boolean,
    val otherRootRule: Boolean,
    val encryptedDns: Boolean,
)

/**
 * Where the resolver forwards while Posato's NRPT rule sends every name to it, or null when the rule must not be
 * written (PLATFORM-007). Windows asks the working adapters by interface metric, so the resolver asks the first server
 * of each in that order at once and the others a round later. A Group Policy NRPT replaces local rules, another local
 * rule for every name would tie with Posato's, and neither DNS over HTTPS nor a local DNS proxy on loopback (which
 * may encrypt) may fall back to plain DNS through the resolver;
 * in each case only the WFP filters block, as before.
 */
internal object NrptPlan {
    const val OWN_ADDRESS = "127.0.0.153"

    fun upstreams(
        adapters: List<DnsAdapter>,
        environment: NrptEnvironment,
    ): List<List<InetSocketAddress>>? {
        val working = adapters.filter { it.up && !it.loopback }.sortedBy { it.metric }
        val localProxy = working.any { adapter ->
            adapter.servers.any {
                it.address?.isLoopbackAddress == true &&
                    it.address?.hostAddress != OWN_ADDRESS
            }
        }
        val decidedElsewhere = environment.policyRules || environment.otherRootRule || environment.encryptedDns
        if (decidedElsewhere || localProxy) return null
        val lists = working.map { adapter -> adapter.servers.filter(::isUpstream) }
        val first = lists.mapNotNull { it.firstOrNull() }.distinct()
        val rest = lists.flatMap { it.drop(1) }.distinct().filter { it !in first }
        return listOf(first, rest).filter { it.isNotEmpty() }.takeIf { first.isNotEmpty() }
    }

    /**
     * The rule's servers: [OWN_ADDRESS] first, so Windows asks the resolver, then the upstreams, so Windows fails over to
     * them by itself when the resolver does not answer (fail-open). Link-local addresses need a scope the rule cannot
     * carry and are left out; Java prints the scope 0 Windows reports for a global IPv6 address as `%0`, which is cut.
     */
    fun ruleServers(upstreams: List<List<InetSocketAddress>>): String {
        val addresses = upstreams.flatten().mapNotNull { it.address }.filterNot { it.isLinkLocalAddress }
        val servers = addresses.map { it.hostAddress.substringBefore('%') }
        return (listOf(OWN_ADDRESS) + servers).distinct().joinToString(";")
    }

    /** Loopback, unspecified, and the deprecated site-local placeholders (`fec0::/10`) are never asked. */
    private fun isUpstream(server: InetSocketAddress): Boolean {
        val address = server.address ?: return false
        val placeholder = address is Inet6Address && address.isSiteLocalAddress
        return !address.isLoopbackAddress && !address.isAnyLocalAddress && !placeholder && address.hostAddress != OWN_ADDRESS
    }
}
