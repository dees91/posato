package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.domain.PauseSetStatus
import app.posato.feature.sync.domain.SyncProjection
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.StoredPolicyIntent
import app.posato.feature.targets.domain.WebsiteWindow

/**
 * At first link a rule or a limit is published only for a website the workspace has never ruled or limited, after
 * the website's own seed, so the workspace's register wins as its names and default do. A set the workspace refused
 * takes none.
 */
internal fun windowSeedsFor(
    set: LocalPauseSet,
    projection: SyncProjection,
    pending: List<StoredPolicyIntent>,
): List<StoredPolicyIntent> {
    val status = projection.pauseSetStatus(set.id)
    if (status != PauseSetStatus.LIVE && status != PauseSetStatus.UNKNOWN) {
        return emptyList()
    }
    val ruled = projection.pauseSets.firstOrNull { live -> live.setId == set.id }?.ruledDomains.orEmpty()
    val queued = pending.mapNotNullTo(mutableSetOf()) { intent ->
        (intent as? StoredPolicyIntent.SetWindow)?.domain ?: (intent as? StoredPolicyIntent.SetBudget)?.domain
    }
    return set.domains.filter { domain -> domain !in ruled && domain !in queued }.mapNotNull { domain ->
        set.windows[domain]?.let { window -> StoredPolicyIntent.SetWindow(domain, set.id, window) }
            ?: set.budgets[domain]?.let { limit -> StoredPolicyIntent.SetBudget(domain, set.id, limit) }
    }
}

internal fun LocalPauseSet.withPending(
    pending: List<StoredPolicyIntent>,
    refused: Boolean,
): LocalPauseSet {
    val merged = applyPending(domains.toMutableSet(), pending)
    val rules = applyPendingRules(WebsiteRules(windows, budgets), pending, merged)
    return copy(domains = merged, refused = refused, windows = rules.windows, budgets = rules.budgets)
}

/** A set's rules and limits; a website has at most one of them. */
internal data class WebsiteRules(
    val windows: Map<ExactDomain, WebsiteWindow>,
    val budgets: Map<ExactDomain, DailyLimit>,
) {
    override fun toString(): String {
        return "WebsiteRules(redacted)"
    }
}

/**
 * Queued changes in order: a removal clears its website's rule and limit, a rule change sets or clears its rule,
 * and a limit change its limit; setting either replaces the other, as the shared register does.
 */
internal fun applyPendingRules(
    start: WebsiteRules,
    pending: List<StoredPolicyIntent>,
    domains: List<ExactDomain>,
): WebsiteRules {
    val windows = start.windows.toMutableMap()
    val budgets = start.budgets.toMutableMap()
    pending.forEach { intent ->
        when (intent) {
            is StoredPolicyIntent.RemoveDomain -> {
                windows.remove(intent.domain)
                budgets.remove(intent.domain)
            }

            is StoredPolicyIntent.SetWindow -> {
                windows.remove(intent.domain)
                intent.window?.let { window ->
                    windows[intent.domain] = window
                    budgets.remove(intent.domain)
                }
            }

            is StoredPolicyIntent.SetBudget -> {
                budgets.remove(intent.domain)
                intent.limit?.let { limit ->
                    budgets[intent.domain] = limit
                    windows.remove(intent.domain)
                }
            }

            else -> {}
        }
    }
    return WebsiteRules(windows.filterKeys { it in domains }, budgets.filterKeys { it in domains })
}
