package app.posato.linux.helper

import app.posato.helper.dns.LocalResolver
import app.posato.helper.dns.ResolverRules
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.ZoneId

/**
 * The helper's resolver and its routing (PLATFORM-007). The resolver listens on `127.0.0.153` from the start; the
 * drop-in routes names to it only while a pause holds websites and [RoutingPlan] finds it safe, rechecked every
 * [REFRESH_MILLIS], and sooner after a lookup no server answered. When it is not routed, the `/etc/hosts` block
 * alone blocks, as before. [sync] runs under the helper's lock after every change and on each tick.
 */
internal class ResolverHost(
    private val routing: ResolvedRouting = ResolvedRouting(),
    private val now: () -> Long = System::currentTimeMillis,
    private val addresses: WindowAddresses? = null,
) {
    @Volatile
    private var rules = ResolverRules.NONE

    @Volatile
    private var upstreams: List<List<InetSocketAddress>> = emptyList()

    @Volatile
    private var stale = false
    private val resolver = LocalResolver(
        InetAddress.getByName(Resolvectl.OWN_ADDRESS),
        DNS_PORT,
        { rules },
        { upstreams },
        onFailure = { stale = true },
        onOpenAnswer = { name, answered -> addresses?.remember(name, answered) },
    )
    private var ready = false

    /** The person's own global scope, last read while the drop-in did not replace it; null until then. */
    private var global: ResolvedScope? = null
    private var blocked: Set<String>? = null
    private var wanted = false
    private var checkedAt = 0L

    /** A drop-in left from before is removed first, so the global scope read later is the person's own. */
    fun start() {
        routing.remove()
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
        val since = now() - checkedAt
        val due = since >= REFRESH_MILLIS || (stale && since >= STALE_MILLIS)
        if (want != wanted || due) {
            refresh(want, changed)
        } else if (changed && routing.installed) {
            routing.flush()
        }
    }

    /** Tries an unfinished removal again while no pause is held, every [REFRESH_MILLIS]. */
    fun retryRemoval() {
        if (!routing.unfinished || now() - checkedAt < REFRESH_MILLIS) return
        checkedAt = now()
        routing.remove()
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
        stale = false
        val plan = if (want) plan() else null
        // The last servers stay: if removing the routing failed, names still reach the resolver and are answered.
        if (plan == null) {
            routing.remove()
            return
        }
        upstreams = plan
        when {
            !routing.installed -> routing.install()
            changed -> routing.flush()
        }
    }

    private fun plan(): List<List<InetSocketAddress>>? {
        if (routing.unfinished) routing.remove()
        val state = routing.read() ?: return null
        if (!routing.installed && !routing.unfinished) global = state.global
        return global?.let { RoutingPlan.upstreams(state, it, routing.stubInUse()) }
    }

    private companion object {
        const val DNS_PORT = 53
        const val REFRESH_MILLIS = 5_000L

        /** A lookup no server answered, as after a network change, reads the servers again this soon. */
        const val STALE_MILLIS = 2_000L
    }
}
