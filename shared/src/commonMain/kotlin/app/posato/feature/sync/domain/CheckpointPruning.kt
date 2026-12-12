package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleHistory

/**
 * The entries a written checkpoint keeps (ADR 0006 checkpoint amendment, **Evaluation**; design section 4.2): every
 * entry except the facts no evaluation at an instant `t >= H - 24 h` reads, where [horizonMillis] is `H`.
 *
 * - Skips, occurrence ends, breaks, and break ends of occurrences dated before the UTC day of `H` minus 9 go: the
 *   schedule history catches up [ScheduleHistory.CATCH_UP_DAYS] days before the local date at `t`, which is at most
 *   one day before the UTC day of `t`, itself at most one day before the UTC day of `H`.
 * - A session whose every start has its mandatory end at or before `H - 72 h` is old: a session lasts at most a day,
 *   so it has ended at every such `t`. Old sessions matter only as the candidate that shadows the others; of the old
 *   sessions that are not quarantined, the two whose start is greatest in total order stay (the second answers one
 *   late conflicting start against the first). Every other old session goes, with its end. An end whose session has
 *   no start here stays.
 * - Budget windows dated before the UTC day of [windowCutMillis] minus 2 go with the closes that name them, and a
 *   close whose window is not here goes when its own clock's time is before that day (ADR 0006 TARGETS-015
 *   amendment, **Pruning**). A checkpoint cuts at `H`, a base at `N`. A close of a window that stays, stays.
 * - An entry at the greatest clock always stays, so the greatest clock, which the reader checks, does not move.
 *
 * Removals, puts, websites, rules, limits, defaults, and the policy are never pruned; the state keeps no put or
 * website of a removed set and no put of a removed schedule at all (ADR 0006 local compaction amendment).
 */
internal fun pruneCheckpointEntries(
    entries: List<StateEntry>,
    horizonMillis: Long,
    windowCutMillis: Long = horizonMillis,
): List<StateEntry> {
    val greatest = entries.mapNotNull { entry -> entry.order?.clock }.maxOrNull()
    val firstDay = horizonMillis.floorDiv(DAY_MILLIS) - OCCURRENCE_DAYS_KEPT
    val prunedSessions = prunedSessions(entries, horizonMillis - SESSION_HORIZON_MILLIS, greatest)
    val windows = BudgetWindowCut(entries, windowCutMillis.floorDiv(DAY_MILLIS) - BUDGET_DAYS_KEPT, greatest)
    return entries.filter { entry ->
        val payload = entry.payload
        val atGreatest = greatest != null && entry.order?.clock == greatest
        val occurrence = payload.occurrenceOf()
        when {
            atGreatest -> true
            occurrence != null -> occurrence.date.epochDay >= firstDay
            payload is SyncOperationPayload.SessionStart -> payload.sessionId !in prunedSessions
            payload is SyncOperationPayload.SessionEnd -> payload.sessionId !in prunedSessions
            payload is SyncOperationPayload.BudgetWindowOpen -> windows.keeps(entry)
            payload is SyncOperationPayload.BudgetWindowClose -> windows.keepsClose(entry, payload.windowId)
            else -> true
        }
    }
}

/** The windows a cut at [firstDay] leaves out: those dated before it, unless at the greatest clock. */
private class BudgetWindowCut(
    entries: List<StateEntry>,
    private val firstDay: Long,
    greatest: HybridLogicalClock?,
) {
    private val held = HashSet<BundleId>()
    private val pruned = HashSet<BundleId>()

    init {
        entries.forEach { entry ->
            val open = entry.payload as? SyncOperationPayload.BudgetWindowOpen ?: return@forEach
            val order = checkNotNull(entry.order)
            held += order.operationId
            if (open.date < firstDay && order.clock != greatest) pruned += order.operationId
        }
    }

    fun keeps(entry: StateEntry): Boolean {
        return checkNotNull(entry.order).operationId !in pruned
    }

    fun keepsClose(
        entry: StateEntry,
        windowId: BundleId,
    ): Boolean {
        return if (windowId in held) windowId !in pruned else checkNotNull(entry.order).clock.physicalMillis >= firstDay * DAY_MILLIS
    }
}

/** The old sessions that go: every old one but the two of greatest start order among those not quarantined. */
private fun prunedSessions(
    entries: List<StateEntry>,
    oldEndMillis: Long,
    greatest: HybridLogicalClock?,
): Set<SessionId> {
    val starts = entries.mapNotNull { entry ->
        val payload = entry.payload as? SyncOperationPayload.SessionStart ?: return@mapNotNull null
        payload to checkNotNull(entry.order)
    }.groupBy({ (payload) -> payload.sessionId }, { (payload, order) -> payload to order })
    // A session with a start at the greatest clock stays whole, its end included.
    val old = starts.filterValues { sessionStarts ->
        sessionStarts.all { (payload, order) -> payload.mandatoryEndEpochMillis <= oldEndMillis && order.clock != greatest }
    }
    val shadowing = old.filterValues { sessionStarts -> sessionStarts.size == 1 }
        .entries
        .sortedByDescending { (_, sessionStarts) -> sessionStarts.single().second }
        .take(SHADOWING_SESSIONS)
        .mapTo(HashSet()) { (sessionId) -> sessionId }
    return old.keys - shadowing
}

private fun SyncOperationPayload.occurrenceOf(): ScheduleOccurrenceRef? {
    return when (this) {
        is SyncOperationPayload.ScheduleSkip -> occurrence
        is SyncOperationPayload.ScheduleOccurrenceEnd -> occurrence
        is SyncOperationPayload.ScheduleBreak -> occurrence
        is SyncOperationPayload.ScheduleBreakEnd -> occurrence
        else -> null
    }
}

private const val DAY_MILLIS = 86_400_000L
internal const val OCCURRENCE_DAYS_KEPT = ScheduleHistory.CATCH_UP_DAYS + 2
private const val SESSION_HORIZON_MILLIS = 72 * 3_600_000L
private const val SHADOWING_SESSIONS = 2
private const val BUDGET_DAYS_KEPT = 2
