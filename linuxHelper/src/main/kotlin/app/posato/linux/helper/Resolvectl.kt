package app.posato.linux.helper

import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress

/** One scope of systemd-resolved: the global one (index 0) or a link, as `resolvectl` prints it. */
internal data class ResolvedScope(
    val index: Int,
    val servers: List<InetSocketAddress>,
    val domains: List<String>,
    val defaultRoute: Boolean,
    val dnsOverTls: String,
    val dnssec: String,
)

internal data class ResolvedState(
    val global: ResolvedScope,
    val links: List<ResolvedScope>,
)

/**
 * Reads the lines `Global: …` and `Link <index> (<name>): …` of `resolvectl dns`, `domain`, `default-route`,
 * `dnsovertls`, and `dnssec`. A server is an address with an optional port (`addr:port` or `[v6]:port`) and SNI name
 * (`#name`); a link-local address gets its link's index as scope. The stub's addresses and Posato's own are never
 * servers, so the resolver cannot ask itself.
 */
internal object Resolvectl {
    const val OWN_ADDRESS = "127.0.0.153"
    private const val DNS_PORT = 53
    private const val OUTPUTS = 5
    private const val DNS_OVER_TLS = 3
    private const val DNSSEC = 4
    private val NOT_UPSTREAM = setOf("127.0.0.53", "127.0.0.54", OWN_ADDRESS)
    private val LINK = Regex("""^Link (\d+) \([^)]*\):(.*)$""")
    private val GLOBAL = Regex("""^Global:(.*)$""")
    private val LITERAL = Regex("""^[0-9A-Fa-f:.]+$""")

    /** The outputs of `dns`, `domain`, `default-route`, `dnsovertls`, and `dnssec`, in that order. */
    fun parse(outputs: List<String>): ResolvedState? =
        outputs.takeIf { it.size == OUTPUTS }?.let { parse(it[0], it[1], it[2], it[DNS_OVER_TLS], it[DNSSEC]) }

    fun parse(
        dns: String,
        domain: String,
        defaultRoute: String,
        dnsOverTls: String,
        dnssec: String,
    ): ResolvedState? {
        val servers = values(dns).takeIf { 0 in it } ?: return null
        val domains = values(domain)
        val routes = values(defaultRoute)
        val tls = values(dnsOverTls)
        val validation = values(dnssec)

        fun scope(index: Int) = ResolvedScope(
            index = index,
            servers = servers[index].orEmpty().mapNotNull { server(it, index) },
            domains = domains[index].orEmpty(),
            defaultRoute = routes[index]?.firstOrNull() == "yes",
            dnsOverTls = tls[index]?.firstOrNull() ?: "no",
            dnssec = validation[index]?.firstOrNull() ?: "no",
        )
        return ResolvedState(scope(0), servers.keys.filter { it > 0 }.sorted().map(::scope))
    }

    /** The words after each scope's colon by index, the global scope as 0 (`default-route` prints no `Global:`). */
    private fun values(output: String): Map<Int, List<String>> {
        val result = HashMap<Int, List<String>>()
        output.lines().map(String::trim).forEach { line ->
            val link = LINK.matchEntire(line)
            val global = GLOBAL.matchEntire(line)
            when {
                link != null -> result[link.groupValues[1].toInt()] = words(link.groupValues[2])
                global != null -> result[0] = words(global.groupValues[1])
            }
        }
        return result
    }

    private fun words(text: String) = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun server(
        token: String,
        index: Int,
    ): InetSocketAddress? {
        val plain = token.substringBefore('#')
        val (host, port) = when {
            plain.startsWith("[") -> plain.substringAfter('[').substringBefore(']') to plain.substringAfter("]:", "").ifEmpty { null }
            plain.count { it == ':' } == 1 -> plain.substringBefore(':') to plain.substringAfter(':')
            else -> plain to null
        }
        val literal = host.substringBefore('%')
        val numeric = LITERAL.matches(literal) && ('.' in literal || ':' in literal)
        if (!numeric || literal in NOT_UPSTREAM) return null
        val number = port?.toIntOrNull() ?: DNS_PORT
        val address = InetAddress.getByName(literal)
        val scoped = if (address is Inet6Address && address.isLinkLocalAddress &&
            index > 0
        ) {
            Inet6Address.getByAddress(null, address.address, index)
        } else {
            address
        }
        return InetSocketAddress(scoped, number)
    }
}

/**
 * Where the resolver forwards while the drop-in routes every name to it, or null when it must not route. The drop-in
 * makes the global scope take `~.`; systemd-resolved then sends a name to a link only for that link's more specific
 * routing domains (split DNS keeps its route), so the resolver stands in for the default-route links and the global
 * servers the person configured, read before the drop-in. When those take every name (`~.`), only they are asked. It
 * does not route when a link takes `~.` itself (a tie would race blocked names to that link), when the global servers
 * take only some domains and a default-route link has servers too (the resolver asks the same servers for every name),
 * when DNS over TLS or strict DNSSEC is on for a scope it would stand in for, when `/etc/resolv.conf` is not the stub,
 * or when there is nothing to forward to.
 */
internal object RoutingPlan {
    private const val EVERY_NAME = "~."
    private val ENCRYPTED = setOf("yes", "opportunistic")

    fun upstreams(
        state: ResolvedState,
        global: ResolvedScope,
        stubInUse: Boolean,
    ): List<List<InetSocketAddress>>? {
        val routes = state.links.filter { it.defaultRoute }
        val scopes = routes + state.global
        val globalTakesAll = global.servers.isNotEmpty() && EVERY_NAME in global.domains
        val globalTakesSome = global.servers.isNotEmpty() && global.domains.isNotEmpty() && !globalTakesAll
        val unsafe = !stubInUse || state.links.any { EVERY_NAME in it.domains } ||
            scopes.any { it.dnsOverTls in ENCRYPTED || it.dnssec == "yes" } ||
            (globalTakesSome && routes.any { it.servers.isNotEmpty() })
        val lists = if (globalTakesAll) listOf(global.servers) else routes.map { it.servers } + listOf(global.servers)
        val first = lists.mapNotNull { it.firstOrNull() }
        val rest = lists.flatMap { it.drop(1) }
        return listOf(first, rest).filter { it.isNotEmpty() }.takeIf { !unsafe && first.isNotEmpty() }
    }
}
