package app.posato.feature.session.ui

import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WINDOW_LENGTHS
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.covers
import app.posato.feature.targets.domain.websiteKey

/** One length Session offers for a budgeted website, disabled when it is longer than what is left. */
internal data class BudgetLength(
    val minutes: Int,
    val enabled: Boolean,
)

/** What Session offers a website with [minutesLeft] left: the fixed lengths, or only the rest below the shortest. */
internal data class BudgetChoices(
    val lengths: List<BudgetLength>,
    val rest: Int?,
)

/** The lengths for [minutesLeft], those longer than it disabled; below the shortest, only "the rest" (DESIGN.md). */
internal fun budgetChoices(minutesLeft: Int): BudgetChoices {
    return if (minutesLeft < WINDOW_LENGTHS.first()) {
        BudgetChoices(emptyList(), minutesLeft.takeIf { it > 0 })
    } else {
        BudgetChoices(WINDOW_LENGTHS.map { minutes -> BudgetLength(minutes, minutes <= minutesLeft) }, null)
    }
}

/**
 * The budgeted websites of a manual session and a scheduled pause that may run together, one per website key. A
 * website both budget takes the smaller limit and minutes, and opens only while both let it; one that a part covers in
 * [manualHeld] or [scheduledHeld] by an entry without a limit, a parent included, stays blocked there, so no window can
 * be asked for.
 */
internal fun combinedBudgets(
    manual: List<WebsiteBudget>,
    manualHeld: Set<String>,
    scheduled: List<WebsiteBudget>,
    scheduledHeld: Set<String>,
): List<WebsiteBudget> {
    val byKey = scheduled.associateBy(WebsiteBudget::key)
    val manualBudgeted = manual.mapTo(mutableSetOf(), WebsiteBudget::key)
    val fromManual = manual.map { budget ->
        val merged = byKey[budget.key]?.let { other -> both(budget, other) } ?: budget
        if (scheduledHeld.keepBlocked(budget.key, byKey.keys)) merged.blocked() else merged
    }
    val fromScheduled = scheduled.filter { budget -> budget.key !in manualBudgeted }.map { budget ->
        if (manualHeld.keepBlocked(budget.key, manualBudgeted)) budget.blocked() else budget
    }
    return fromManual + fromScheduled
}

/** Whether one of these held entries covers the website [key] and has no limit, its own key not in [budgeted]. */
private fun Set<String>.keepBlocked(
    key: String,
    budgeted: Set<String>,
): Boolean {
    return any { entry -> entry.covers(key) && websiteKey(entry) !in budgeted }
}

private fun both(
    first: WebsiteBudget,
    second: WebsiteBudget,
): WebsiteBudget {
    val limit = minOf(first.limit, second.limit, compareBy { it.minutes })
    val left = minOf(first.status.minutesLeft(), second.status.minutesLeft())
    val firstOpen = first.status as? BudgetStatus.OpenUntil
    val secondOpen = second.status as? BudgetStatus.OpenUntil
    val status = when {
        firstOpen != null && secondOpen != null -> {
            BudgetStatus.OpenUntil(
                minOf(firstOpen.epochMillis, secondOpen.epochMillis),
                left,
                maxOf(firstOpen.sinceEpochMillis, secondOpen.sinceEpochMillis),
            )
        }

        left == 0 -> {
            BudgetStatus.UsedUp
        }

        first.status is BudgetStatus.MinutesLeft && second.status is BudgetStatus.MinutesLeft -> {
            BudgetStatus.MinutesLeft(left)
        }

        else -> {
            BudgetStatus.CannotOpenNow(left)
        }
    }
    return WebsiteBudget(first.domain, first.key, limit, status)
}

/** The same website kept blocked by a part without a limit for it, or while a break runs. */
internal fun WebsiteBudget.blocked(): WebsiteBudget {
    val left = status.minutesLeft()
    return copy(status = if (left == 0) BudgetStatus.UsedUp else BudgetStatus.CannotOpenNow(left))
}

internal fun BudgetStatus.minutesLeft(): Int {
    return when (this) {
        is BudgetStatus.MinutesLeft -> minutes
        is BudgetStatus.OpenUntil -> minutesLeft
        BudgetStatus.UsedUp -> 0
        is BudgetStatus.CannotOpenNow -> minutesLeft
    }
}
