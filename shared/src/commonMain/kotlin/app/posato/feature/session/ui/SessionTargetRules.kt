package app.posato.feature.session.ui

import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.WebsiteWindow

/** The window rules of this state's set, by canonical website; a set this device does not hold has none. */
internal fun SessionTargetsState.windowRules(): Map<String, WebsiteWindow> {
    return sets?.sets?.firstOrNull { set -> set.id == setId }?.windows.orEmpty().mapKeys { (domain, _) -> domain.canonicalValue }
}

/** The daily limits of this state's set, by canonical website; a set this device does not hold has none. */
internal fun SessionTargetsState.dailyLimits(): Map<String, DailyLimit> {
    return sets?.sets?.firstOrNull { set -> set.id == setId }?.budgets.orEmpty().mapKeys { (domain, _) -> domain.canonicalValue }
}
