package app.posato.feature.targets.domain

import app.posato.feature.sync.domain.SyncIdentifier

/**
 * One window asked for a website with a daily limit (ADR 0006 kind 24): open from [startEpochMillis] for
 * [lengthMinutes] while [admitted] and not [closed], and counted on [date], the asking device's local epoch day.
 */
internal data class BudgetWindow(
    val id: SyncIdentifier,
    val key: String,
    val startEpochMillis: Long,
    val date: Int,
    val lengthMinutes: Int,
    val appliedMinutes: Int,
    val admitted: Boolean,
    val closed: Boolean,
) {
    val endEpochMillis: Long
        get() {
            return startEpochMillis + lengthMinutes * MINUTE_MILLIS
        }

    /** Whether the window holds its website open at [epochMillis]. */
    fun isOpenAt(epochMillis: Long): Boolean {
        return admitted && !closed && epochMillis >= startEpochMillis && epochMillis < endEpochMillis
    }

    override fun toString(): String {
        return "BudgetWindow(redacted)"
    }
}

/**
 * Admission over windows in total order (ADR 0006 TARGETS-015 amendment): per key and date, a window is admitted
 * when the lengths of every earlier window of that key and date, admitted or not, plus its own fit its applied limit.
 */
internal fun admitBudgetWindows(ordered: List<BudgetWindow>): List<BudgetWindow> {
    val spent = HashMap<Pair<String, Int>, Int>()
    return ordered.map { window ->
        val day = window.key to window.date
        val total = (spent[day] ?: 0) + window.lengthMinutes
        spent[day] = total
        window.copy(admitted = total <= window.appliedMinutes)
    }
}

/** The minutes every window of [key] dated [date] counts, ignored ones included. */
internal fun List<BudgetWindow>.spentMinutes(
    key: String,
    date: Int,
): Int {
    return filter { window -> window.key == key && window.date == date }.sumOf(BudgetWindow::lengthMinutes)
}

/** What a [limitMinutes] budget leaves for [key] on [date]: the limit minus every counted window, at least 0. */
internal fun List<BudgetWindow>.remainingMinutes(
    key: String,
    date: Int,
    limitMinutes: Int,
): Int {
    return (limitMinutes - spentMinutes(key, date)).coerceAtLeast(0)
}

private const val MINUTE_MILLIS: Long = 60_000L
