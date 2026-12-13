package app.posato.feature.enforcement

import app.posato.feature.targets.domain.BudgetWindow

/** The most open budget intervals one website's plan carries; later ones wait for the next composition. */
internal const val MAX_OPEN_INTERVALS: Int = 8

/**
 * The open intervals of [key]: its admitted, unclosed windows that end after [nowEpochMillis], merged where they
 * touch or overlap, the earliest [MAX_OPEN_INTERVALS], each as its first and last open millisecond.
 */
internal fun openIntervals(
    windows: List<BudgetWindow>,
    key: String,
    nowEpochMillis: Long,
): List<LongRange> {
    val open = windows
        .filter { window -> window.key == key && window.admitted && !window.closed && window.endEpochMillis > nowEpochMillis }
        .sortedBy(BudgetWindow::startEpochMillis)
    val merged = open.fold(mutableListOf<LongRange>()) { kept, window ->
        val last = kept.lastOrNull()
        if (last != null && window.startEpochMillis <= last.last + 1) {
            kept[kept.lastIndex] = last.first..maxOf(last.last, window.endEpochMillis - 1)
        } else {
            kept += window.startEpochMillis until window.endEpochMillis
        }
        kept
    }
    return merged.take(MAX_OPEN_INTERVALS)
}

/**
 * When the website [window] opened closes again: the end of the open interval it is part of, also once [window] itself
 * ended and an overlapping window of [windows] keeps the website open. Null when [window] opens nothing.
 */
internal fun openUntil(
    windows: List<BudgetWindow>,
    window: BudgetWindow,
): Long? {
    val start = window.startEpochMillis
    return openIntervals(windows, window.key, start).firstOrNull { interval -> start in interval }?.let { interval -> interval.last + 1 }
}
