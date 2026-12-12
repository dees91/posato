package app.posato.linux.helper

import app.posato.helper.dns.CoverRule
import java.net.InetAddress

/**
 * The addresses the resolver answered for the websites in an open budget window (TARGETS-015, ADR 0010 amendment,
 * Linux connections): at most [perWebsite] per website, in memory only, never written or logged. [follow] runs after
 * every change of the pause and on each tick; a website that leaves its window blocked returns its addresses once, so
 * the service ends the TCP connections to them, and a website that leaves it any other way, such as at the pause end,
 * is forgotten with nothing ended. Called from the resolver's threads and the service's, so every call is locked.
 */
internal class WindowAddresses(
    private val perWebsite: Int = MAX_PER_WEBSITE,
) {
    private var open: Set<String> = emptySet()
    private val answered = HashMap<String, MutableSet<InetAddress>>()

    /** Keeps [addresses] for each open website that covers [name]; a website already at the bound keeps no more. */
    @Synchronized
    fun remember(
        name: String,
        addresses: List<InetAddress>,
    ) {
        for (website in open) {
            if (!CoverRule.covers(website, name)) continue
            val kept = answered.getOrPut(website) { LinkedHashSet() }
            addresses.asSequence().takeWhile { kept.size < perWebsite || it in kept }.forEach(kept::add)
        }
    }

    /** Moves to the websites [open] now; returns the addresses of those that left their window and are [blocked]. */
    @Synchronized
    fun follow(
        open: Collection<String>,
        blocked: Collection<String>,
    ): Set<InetAddress> {
        this.open = open.toSet()
        val left = answered.keys.filter { it !in this.open }
        val ending = LinkedHashSet<InetAddress>()
        for (website in left) {
            val addresses = answered.remove(website).orEmpty()
            if (website in blocked) ending += addresses
        }
        return ending
    }

    override fun toString(): String = "WindowAddresses(redacted)"

    private companion object {
        const val MAX_PER_WEBSITE = 256
    }
}
