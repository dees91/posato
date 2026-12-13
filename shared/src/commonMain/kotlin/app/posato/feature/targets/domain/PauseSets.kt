package app.posato.feature.targets.domain

import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.ScheduleWireRules
import app.posato.feature.sync.domain.SyncFormatLimits

/** One pause set on this device: its synchronized name (absent for an unnamed first set), its websites, and their rules. */
internal data class LocalPauseSet(
    val id: PauseSetId,
    val name: String?,
    val domains: List<ExactDomain>,
    val refused: Boolean = false,
    /** The window rule of each of [domains] that has one; a website has none until one is saved. */
    val windows: Map<ExactDomain, WebsiteWindow> = emptyMap(),
    /** The daily limit of each of [domains] that has one; a website has a rule or a limit, never both (TARGETS-015). */
    val budgets: Map<ExactDomain, DailyLimit> = emptyMap(),
) {
    override fun toString(): String {
        return "LocalPauseSet(redacted)"
    }
}

/**
 * Every pause set this device keeps. At most ten are live (refused sets wait for a free slot), and the
 * websites of all sets together hold at most [ExactDomainPolicyLimits.MAX_DOMAIN_COUNT] unique domains: an
 * address in three sets counts once.
 */
internal class PauseSets private constructor(
    val sets: List<LocalPauseSet>,
    val defaultSetId: PauseSetId?,
) {
    fun domainsOf(setId: PauseSetId): List<ExactDomain> {
        return sets.firstOrNull { set -> set.id == setId }?.domains.orEmpty()
    }

    /**
     * The set a new pause uses unless another is chosen: the stored default while it is live here, else the
     * first set, else any live set. Null when this device has no live set.
     */
    fun resolvedDefault(): PauseSetId? {
        val live = sets.filter { set -> !set.refused }
        return live.firstOrNull { set -> set.id == defaultSetId }?.id
            ?: live.firstOrNull { set -> set.id == PauseSetId.FIRST }?.id
            ?: live.firstOrNull()?.id
    }

    fun uniqueDomains(): Set<ExactDomain> {
        return sets.flatMapTo(linkedSetOf(), LocalPauseSet::domains)
    }

    /** The same sets with [setId]'s websites replaced; null when the result breaks a limit or the set is missing. */
    fun withDomains(
        setId: PauseSetId,
        domains: List<ExactDomain>,
    ): PauseSets? {
        if (sets.none { set -> set.id == setId }) {
            return null
        }
        return of(
            sets.map { set ->
                if (set.id == setId) {
                    set.copy(
                        domains = domains,
                        windows = set.windows.filterKeys {
                            it in domains
                        },
                        budgets = set.budgets.filterKeys { it in domains },
                    )
                } else {
                    set
                }
            },
            defaultSetId,
        )
    }

    /** The same sets with [domain]'s rule in [setId] set, or cleared when [window] is null; null when it is not in that set. */
    fun withWindow(
        setId: PauseSetId,
        domain: ExactDomain,
        window: WebsiteWindow?,
    ): PauseSets? {
        val set = sets.firstOrNull { candidate -> candidate.id == setId }?.takeIf { candidate -> domain in candidate.domains } ?: return null
        val windows = if (window == null) set.windows - domain else set.windows + (domain to window)
        val budgets = if (window == null) set.budgets else set.budgets - domain
        return of(sets.map { candidate -> if (candidate.id == setId) set.copy(windows = windows, budgets = budgets) else candidate }, defaultSetId)
    }

    /**
     * The same sets with [domain]'s daily limit in [setId] set, replacing any rule, or cleared when [limit] is null;
     * null when it is not in that set.
     */
    fun withBudget(
        setId: PauseSetId,
        domain: ExactDomain,
        limit: DailyLimit?,
    ): PauseSets? {
        val set = sets.firstOrNull { candidate -> candidate.id == setId }?.takeIf { candidate -> domain in candidate.domains } ?: return null
        val budgets = if (limit == null) set.budgets - domain else set.budgets + (domain to limit)
        val windows = if (limit == null) set.windows else set.windows - domain
        return of(sets.map { candidate -> if (candidate.id == setId) set.copy(windows = windows, budgets = budgets) else candidate }, defaultSetId)
    }

    override fun equals(other: Any?): Boolean {
        return other is PauseSets && sets == other.sets && defaultSetId == other.defaultSetId
    }

    override fun hashCode(): Int {
        return 31 * sets.hashCode() + defaultSetId.hashCode()
    }

    override fun toString(): String {
        return "PauseSets(redacted)"
    }

    companion object {
        fun of(
            sets: List<LocalPauseSet>,
            defaultSetId: PauseSetId?,
        ): PauseSets? {
            val valid = sets.distinctBy(LocalPauseSet::id).size == sets.size &&
                sets.count { set -> !set.refused } <= SyncFormatLimits.MAX_PAUSE_SETS &&
                sets.all { set -> set.domains.distinct().size == set.domains.size } &&
                sets.all { set -> set.domains.containsAll(set.windows.keys) && set.domains.containsAll(set.budgets.keys) } &&
                sets.all { set -> set.windows.keys.none(set.budgets::containsKey) } &&
                sets.all { set -> set.name == null || ScheduleWireRules.isValidName(set.name) } &&
                sets.flatMapTo(mutableSetOf(), LocalPauseSet::domains).size <= ExactDomainPolicyLimits.MAX_DOMAIN_COUNT
            return if (valid) PauseSets(sets.sortedBy { set -> set.id.value }, defaultSetId) else null
        }

        /** What a device holds before anyone creates a second set: the unnamed first set with [domains]. */
        fun firstSetOnly(domains: List<ExactDomain>): PauseSets {
            return checkNotNull(of(listOf(LocalPauseSet(PauseSetId.FIRST, null, domains)), null))
        }
    }
}
