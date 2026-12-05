package app.posato.feature.schedules.domain

/** A plan as the history counts it: with the instant its days, times, or on-off state last changed on this device. */
internal data class HistoryPlan(
    val plan: SchedulePlan,
    val changedEpochMillis: Long?,
) {
    override fun toString(): String {
        return "HistoryPlan(redacted)"
    }
}

/**
 * What one check adds: the days that became final with an outcome, the last final date, and the first date kept.
 * Days after the previous last final date and before [walkedFrom] were skipped past the catch-up bound, so nothing
 * recorded for them may show.
 */
internal data class HistoryAdvance(
    val days: Map<ScheduleDate, HistoryOutcome>,
    val lastFinal: ScheduleDate,
    val keepFrom: ScheduleDate,
    val walkedFrom: ScheduleDate,
)

/**
 * The calm history of scheduled pauses (`HISTORY-001`, `docs/product/history-decisions.md`). A day is final once
 * its date has passed and every counted occurrence that started on it has ended; it then ran as planned, was ended
 * early, or records nothing. Only plans that run here count, never a skipped occurrence, and never one that started
 * before its plan last changed on this device. The history begins at the first check and never catches up more than
 * [CATCH_UP_DAYS] days.
 */
internal object ScheduleHistory {
    const val CATCH_UP_DAYS: Long = 7
    const val KEPT_DAYS: Long = 53 * 7

    fun advance(
        plans: List<HistoryPlan>,
        facts: ScheduleFacts,
        lastFinal: ScheduleDate?,
        nowEpochMillis: Long,
        zone: ScheduleZone,
    ): HistoryAdvance {
        val today = zone.localAt(nowEpochMillis).date
        val yesterday = today.plusDays(-1)
        val keepFrom = today.plusDays(-KEPT_DAYS)
        // The first check on a device starts the history; days before it stay dots.
        lastFinal ?: return HistoryAdvance(emptyMap(), yesterday, keepFrom, today)
        val days = mutableMapOf<ScheduleDate, HistoryOutcome>()
        var final = lastFinal
        val walkedFrom = maxOf(lastFinal.plusDays(1), today.plusDays(-CATCH_UP_DAYS))
        var date = walkedFrom
        while (date <= yesterday) {
            val counted = counted(plans, facts, date, zone)
            if (counted.any { it.key !in facts.ended && it.endEpochMillis > nowEpochMillis }) {
                break
            }
            outcome(counted, facts)?.let { days[date] = it }
            final = date
            date = date.plusDays(1)
        }
        return HistoryAdvance(days, final, keepFrom, walkedFrom)
    }

    /**
     * Whether an End early for [date] is recorded now: on a date that already has a row, or after the last final
     * date within the catch-up bound, so an ended-early ring never shows in a week whose kept days were not recorded.
     */
    fun takesEndedEarly(
        date: ScheduleDate,
        today: ScheduleDate,
        lastFinal: ScheduleDate?,
        recorded: Boolean,
    ): Boolean {
        lastFinal ?: return false
        return recorded || (date > lastFinal && date >= today.plusDays(-CATCH_UP_DAYS) && date <= today.plusDays(1))
    }

    private fun counted(
        plans: List<HistoryPlan>,
        facts: ScheduleFacts,
        date: ScheduleDate,
        zone: ScheduleZone,
    ): List<ScheduleOccurrence> {
        return plans.filter { it.plan.enabled && it.plan.runsOn(date.weekday) }.mapNotNull { counted ->
            val occurrence = ScheduleOccurrences.planned(counted.plan, date, zone)
            val changed = counted.changedEpochMillis
            occurrence?.takeIf { it.key !in facts.skipped && (changed == null || changed <= it.startEpochMillis) }
        }
    }

    private fun outcome(
        counted: List<ScheduleOccurrence>,
        facts: ScheduleFacts,
    ): HistoryOutcome? {
        return when {
            counted.any { it.key in facts.ended } -> HistoryOutcome.ENDED
            counted.isNotEmpty() -> HistoryOutcome.KEPT
            else -> null
        }
    }
}
