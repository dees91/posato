package app.posato.linux.helper

import app.posato.helper.dns.LocalResolver
import app.posato.helper.dns.ResolverRules
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.ZoneId

/**
 * The helper's resolver and its routing (PLATFORM-007). The resolver listens on `127.0.0.153` from the start; the
 * drop-in routes names to it only while a pause holds websites and [RoutingPlan] finds it safe, rechecked every
 * [REFRESH_MILLIS]. When it is not routed, the `/etc/hosts` block alone blocks, as before. [sync] runs under the
 * helper's lock after every change and on each tick.
 */
internal class ResolverHost(
    private val routing: ResolvedRouting = ResolvedRouting(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Volatile
    private var rules = ResolverRules.NONE

    @Volatile
    private var upstreams: List<List<InetSocketAddress>> = emptyList()
    private val resolver = LocalResolver(InetAddress.getByName(Resolvectl.OWN_ADDRESS), DNS_PORT, { rules }, { upstreams })
    private var ready = false
    private var global: List<InetSocketAddress> = emptyList()
    private var blocked: Set<String>? = null
    private var wanted = false
    private var checkedAt = Long.MIN_VALUE

    /** A drop-in left from before is removed first, so the global servers read next are the person's own. */
    fun start() {
        routing.remove()
        global = routing.read()?.global?.servers.orEmpty()
        ready = resolver.start()
    }

    /** Follows the pause [applied] holds at [epochMillis]: its hosts, and those its window plans block now. */
    fun follow(
        applied: HelperRequest.Apply?,
        epochMillis: Long,
        zone: ZoneId,
    ) {
        sync(applied?.hosts.orEmpty(), applied?.blockedAt(epochMillis, zone).orEmpty())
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
            refresh(want, changed)
        } else if (changed && routing.installed) {
            routing.flush()
        }
    }

    /** Removes the routing; the resolver stays bound until the process ends. */
    fun stop() {
        routing.remove()
    }

    private fun refresh(
        want: Boolean,
        changed: Boolean,
    ) {
        wanted = want
        checkedAt = now()
        val plan = if (want) routing.read()?.let { RoutingPlan.upstreams(it, global, routing.stubInUse()) } else null
        if (plan == null) {
            routing.remove()
            upstreams = emptyList()
            return
        }
        upstreams = plan
        when {
            !routing.installed -> routing.install()
            changed -> routing.flush()
        }
    }

    private companion object {
        const val DNS_PORT = 53
        const val REFRESH_MILLIS = 15_000L
    }
}
