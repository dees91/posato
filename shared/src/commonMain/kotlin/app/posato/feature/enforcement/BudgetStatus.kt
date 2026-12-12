package app.posato.feature.enforcement

import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.remainingMinutes
import app.posato.feature.targets.domain.websiteKey

/** What Session says about one budgeted website during a pause (TARGETS-015). */
internal sealed interface BudgetStatus {
    /** A window can be asked for; [minutes] of today's limit are left. */
    data class MinutesLeft(
        val minutes: Int,
    ) : BudgetStatus

    /** Open now since [sinceEpochMillis] until [epochMillis]; [minutesLeft] of today's limit are left after it. */
    data class OpenUntil(
        val epochMillis: Long,
        val minutesLeft: Int,
        val sinceEpochMillis: Long = epochMillis,
    ) : BudgetStatus

    /** Nothing of today's limit is left; it renews at midnight. */
    data object UsedUp : BudgetStatus

    /** A break runs, or another running part keeps the website blocked; [minutesLeft] are left for later. */
    data class CannotOpenNow(
        val minutesLeft: Int,
    ) : BudgetStatus
}

/**
 * One budgeted website: its first held entry, its key, the smallest limit of the parts covering it, its status, and
 * whether a window could be asked for it now (no break runs and no other part keeps it blocked).
 */
internal data class WebsiteBudget(
    val domain: String,
    val key: String,
    val limit: DailyLimit,
    val status: BudgetStatus,
    val askable: Boolean = true,
) {
    /**
     * The minutes the Mac page may show, sent only while a window could be asked for (ADR 0004 TARGETS-015
     * amendment): a website another part keeps blocked, or during a break, gets none, even with its limit spent.
     */
    val pageMinutes: Int?
        get() {
            if (!askable) {
                return null
            }
            return when (status) {
                is BudgetStatus.MinutesLeft -> status.minutes
                is BudgetStatus.OpenUntil -> status.minutesLeft
                BudgetStatus.UsedUp -> 0
                is BudgetStatus.CannotOpenNow -> null
            }
        }

    override fun toString(): String {
        return "WebsiteBudget(redacted)"
    }
}

/**
 * The budgeted websites the running [parts] hold at [nowEpochMillis] on the local [date], one per key (ADR 0006
 * TARGETS-015 amendment **Remaining minutes** and **Writers**). The limit is the smallest of the covering parts'
 * limits; the minutes left subtract every window of the key dated [date]. A window can be asked for only when no
 * break runs and every covering entry of every covering part has a limit, a parent entry included (`TARGETS-014`).
 */
internal fun websiteBudgets(
    parts: List<WindowPart>,
    windows: List<BudgetWindow>,
    nowEpochMillis: Long,
    date: Int,
    breakRunning: Boolean,
): List<WebsiteBudget> {
    val held = parts.flatMap(WindowPart::held).distinct().sorted()
    return held.groupBy(::websiteKey).mapNotNull { (key, entries) ->
        val covering = parts.filter { part -> part.held.any { entry -> entry.covers(key) } }
        val limit = covering.flatMap { part -> entries.mapNotNull(part.limits::get) }.minByOrNull(DailyLimit::minutes)
        limit?.let {
            val askable = !breakRunning && covering.all { part -> part.held.filter { entry -> entry.covers(key) }.all(part.limits::containsKey) }
            WebsiteBudget(entries.first(), key, it, budgetStatus(windows, key, date, it, nowEpochMillis, askable), askable)
        }
    }
}

/** Whether this held entry covers the website [key]: its own key, or a parent of it (`TARGETS-014`). */
internal fun String.covers(key: String): Boolean {
    val own = websiteKey(this)
    return key == own || key.endsWith(".$own")
}

private fun budgetStatus(
    windows: List<BudgetWindow>,
    key: String,
    date: Int,
    limit: DailyLimit,
    nowEpochMillis: Long,
    askable: Boolean,
): BudgetStatus {
    val left = windows.remainingMinutes(key, date, limit.minutes)
    val open = openIntervals(windows, key, nowEpochMillis).firstOrNull { interval -> nowEpochMillis in interval }
    return when {
        open != null && askable -> BudgetStatus.OpenUntil(open.last + 1, left, open.first)
        left == 0 -> BudgetStatus.UsedUp
        askable -> BudgetStatus.MinutesLeft(left)
        else -> BudgetStatus.CannotOpenNow(left)
    }
}

/**
 * The length of a window asked for with [minutesLeft] left: [asked] from the fixed choices when it fits, or, for
 * null, the rest when it is below the largest choice. Null when nothing can be asked for.
 */
internal fun budgetWindowLength(
    asked: Int?,
    minutesLeft: Int,
): Int? {
    return when {
        asked == null -> minutesLeft.takeIf { it in 1 until MAX_WINDOW_LENGTH }
        asked in WINDOW_LENGTHS && asked <= minutesLeft -> asked
        else -> null
    }
}

/** When what Session says about [budgets] next changes by itself: an open window's end, or [nextMidnight]. */
internal fun nextBudgetChange(
    budgets: List<WebsiteBudget>,
    nowEpochMillis: Long,
    nextMidnight: Long,
): Long? {
    if (budgets.isEmpty()) {
        return null
    }
    val ends = budgets.mapNotNull { budget -> (budget.status as? BudgetStatus.OpenUntil)?.epochMillis?.takeIf { it > nowEpochMillis } }
    return (ends + nextMidnight).min()
}

/** The page minutes of every entry in [domains] whose key has them in [budgets], so each held form finds its value. */
internal fun pageMinutes(
    domains: Collection<String>,
    budgets: List<WebsiteBudget>,
): Map<String, Int> {
    val byKey = budgets.mapNotNull { budget -> budget.pageMinutes?.let { minutes -> budget.key to minutes } }.toMap()
    return domains.distinct().mapNotNull { domain -> byKey[websiteKey(domain)]?.let { minutes -> domain to minutes } }.toMap()
}

/** The lengths Session offers (TARGETS-015). */
internal val WINDOW_LENGTHS: List<Int> = listOf(5, 10, 15)

private const val MAX_WINDOW_LENGTH: Int = 15
