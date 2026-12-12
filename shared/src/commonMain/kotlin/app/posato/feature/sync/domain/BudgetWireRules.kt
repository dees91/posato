package app.posato.feature.sync.domain

/** The validation of kind 24 that a canonical encoding cannot express (ADR 0006 TARGETS-015 amendment). */
internal object BudgetWireRules {
    const val MAX_WINDOW_MINUTES: Int = 15
    private const val DAY_MILLIS: Long = 86_400_000L
    private const val BEFORE_START_MILLIS: Long = 12 * 3_600_000L
    private const val AFTER_START_MILLIS: Long = 14 * 3_600_000L

    fun isValid(open: SyncOperationPayload.BudgetWindowOpen): Boolean {
        return open.startEpochMillis in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS &&
            open.lengthMinutes in 1..MAX_WINDOW_MINUTES &&
            open.lengthMinutes <= open.appliedLimit.minutes &&
            open.date.toLong() in datesFor(open.startEpochMillis)
    }

    /** The dates a window starting at [startEpochMillis] may count on: the UTC dates of 12 hours before through 14 hours after. */
    fun datesFor(startEpochMillis: Long): LongRange {
        return (startEpochMillis - BEFORE_START_MILLIS).floorDiv(DAY_MILLIS)..(startEpochMillis + AFTER_START_MILLIS).floorDiv(DAY_MILLIS)
    }
}

/** The start consistency rule of kinds 20 and 24: a break or a window never starts after its own operation's clock. */
internal fun SyncOperationPayload.startsBy(clock: HybridLogicalClock): Boolean {
    return when (this) {
        is SyncOperationPayload.ScheduleBreak -> startEpochMillis <= clock.physicalMillis
        is SyncOperationPayload.BudgetWindowOpen -> startEpochMillis <= clock.physicalMillis
        else -> true
    }
}
