package app.posato.helper.dns

/** How the resolver answers one name. */
sealed interface Decision {
    /** No reachable address, and nothing leaves the computer. */
    data object Blocked : Decision

    /** Asked of the system's servers; a held website open in its window keeps its answer at most [maxTtlSeconds]. */
    data class Forward(
        val maxTtlSeconds: Int?,
    ) : Decision
}

/**
 * The websites of the pause the helper holds now: every [held] entry and the ones of them [blocked] at this moment,
 * which the helper recomputes on its tick from the window plans. A name is blocked while any entry that covers it is
 * blocked; a name covered only by entries open in their windows is forwarded with a short lifetime, so caches drop it
 * soon after a window closes. The rules hold names only in memory.
 */
class ResolverRules(
    private val held: List<String>,
    private val blocked: Set<String>,
) {
    fun decide(name: String): Decision {
        val covering = held.filter { entry -> CoverRule.covers(entry, name) }
        return when {
            covering.isEmpty() -> Decision.Forward(null)
            covering.any { it in blocked } -> Decision.Blocked
            else -> Decision.Forward(OPEN_TTL_SECONDS)
        }
    }

    override fun toString(): String = "ResolverRules(redacted)"

    companion object {
        /** The longest an answer for a website open in its window may be kept, as Android's floor (ADR 0010). */
        const val OPEN_TTL_SECONDS = 30
        val NONE = ResolverRules(emptyList(), emptySet())
    }
}
