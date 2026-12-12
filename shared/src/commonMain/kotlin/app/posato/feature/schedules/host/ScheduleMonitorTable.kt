package app.posato.feature.schedules.host

import app.posato.feature.enforcement.openIntervals
import app.posato.feature.schedules.data.ScheduleSnapshot
import app.posato.feature.schedules.domain.ScheduleBreakRules
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.schedules.domain.ScheduleOccurrence
import app.posato.feature.schedules.domain.ScheduleOccurrences
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.ui.SessionTargetsState
import app.posato.feature.session.ui.dailyLimits
import app.posato.feature.session.ui.windowRules
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.targets.data.choiceSet
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.websiteKey

/** What an evaluation hands to the process that starts schedules while the app is closed. */
internal class ScheduleMonitorInput(
    val snapshot: ScheduleSnapshot,
    val running: List<ScheduleOccurrence>,
    val nowEpochMillis: Long,
    /** The budget windows this device keeps, admission decided (TARGETS-015). */
    val budgetWindows: List<BudgetWindow> = emptyList(),
    /** A set's websites and this device's apps; null is the default set. */
    val targets: suspend (PauseSetId?) -> SessionTargetsState,
) {
    override fun toString(): String {
        return "ScheduleMonitorInput(redacted)"
    }
}

internal data class MonitorSchedule(
    val id: String,
    val name: String,
    val weekdays: Int,
    val startMinute: Int,
    val endMinute: Int,
    val stoppedDates: List<ScheduleDate>,
    val setId: String = PauseSetId.FIRST.hexId(),
) {
    override fun toString(): String {
        return "MonitorSchedule(redacted)"
    }
}

internal data class MonitorRunning(
    val id: String,
    val date: ScheduleDate,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
)

/** A running occurrence's break; over once End break or this device ended it, or when it starts beyond the bound. */
internal data class MonitorBreak(
    val id: String,
    val date: ScheduleDate,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val over: Boolean,
)

/** One website's window rule in a set, for the monitor to open it while the app is closed (TARGETS-013). */
internal data class MonitorWindow(
    val domain: String,
    val periodMinutes: Int,
    val lengthMinutes: Int,
) {
    override fun toString(): String {
        return "MonitorWindow(redacted)"
    }
}

/**
 * One open budget interval of a website (TARGETS-015), from [startEpochMillis] until [endEpochMillis] (exclusive), for
 * the monitor to open and close it while the app is closed.
 */
internal data class MonitorOpenWindow(
    val domain: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
) {
    override fun toString(): String {
        return "MonitorOpenWindow(redacted)"
    }
}

/**
 * A set a listed schedule or a running occurrence uses: its websites, this device's app choices, its rules, and the
 * websites it gives a daily limit.
 */
internal data class MonitorSet(
    val id: String,
    val domains: List<String>,
    val mappingIds: List<String>,
    val windows: List<MonitorWindow> = emptyList(),
    val limits: List<String> = emptyList(),
) {
    override fun toString(): String {
        return "MonitorSet(redacted)"
    }
}

/**
 * The schedule table a monitor reads: enabled plans with their stopped dates and sets, running occurrences, those sets,
 * and the open budget intervals of the websites the sets limit.
 */
internal data class ScheduleMonitorTable(
    val schedules: List<MonitorSchedule>,
    val running: List<MonitorRunning>,
    val sets: List<MonitorSet>,
    val breaks: List<MonitorBreak> = emptyList(),
    val openWindows: List<MonitorOpenWindow> = emptyList(),
) {
    override fun toString(): String {
        return "ScheduleMonitorTable(redacted)"
    }
}

internal object ScheduleMonitorTables {
    /**
     * Only enabled plans the workspace accepted are listed. A date is stopped by a skip or an early end, and by
     * a natural end observed here that its current interval starts before, from yesterday until the furthest
     * date a fact may name. A running occurrence carries its own start, which may be that observed end.
     */
    suspend fun build(
        input: ScheduleMonitorInput,
        zone: ScheduleZone,
    ): ScheduleMonitorTable {
        val today = zone.localAt(input.nowEpochMillis).date
        val first = today.plusDays(-1)
        val last = today.plusDays(ScheduleLimits.MAX_FACT_DAYS_AHEAD.toLong())
        val facts = input.snapshot.facts
        val schedules = input.snapshot.runnable.filter { it.enabled }.map { plan ->
            val cutShort = facts.expired.filter { (key, end) ->
                key.schedule == plan.id && (ScheduleOccurrences.planned(plan, key.date, zone)?.let { it.startEpochMillis < end } ?: false)
            }.keys
            val stopped = (facts.skipped + facts.ended + cutShort).filter { it.schedule == plan.id && it.date in first..last }
            MonitorSchedule(
                id = plan.id.hex,
                name = plan.name,
                weekdays = plan.weekdays,
                startMinute = plan.startMinute,
                endMinute = plan.endMinute,
                stoppedDates = stopped.map { it.date }.distinct().sorted(),
                setId = plan.setId.hexId(),
            )
        }.sortedBy { it.id }
        val running = input.running.map { occurrence ->
            MonitorRunning(occurrence.key.schedule.hex, occurrence.key.date, occurrence.startEpochMillis, occurrence.endEpochMillis)
        }
        val plans = input.snapshot.schedules.map { it.plan }
        val runningSets = input.running.mapNotNull { occurrence -> plans.firstOrNull { it.id == occurrence.key.schedule }?.setId }
        val sets = (input.snapshot.runnable.filter { it.enabled }.map { it.setId } + runningSets).distinct().map { setId ->
            val targets = input.targets(setId)
            val selection = targets.scheduleSelection()
            val windows = targets.windowRules().filterKeys { domain -> domain in selection.domains }.map { (domain, window) ->
                MonitorWindow(domain, window.periodMinutes, window.lengthMinutes)
            }.sortedBy(MonitorWindow::domain)
            val limits = targets.dailyLimits().keys.filter { domain -> domain in selection.domains }.sorted()
            MonitorSet(setId.hexId(), selection.domains, selection.mappingIds, windows, limits)
        }
        val openWindows = sets.flatMap(MonitorSet::limits).distinct().sorted().flatMap { domain ->
            openIntervals(input.budgetWindows, websiteKey(domain), input.nowEpochMillis).map { interval ->
                MonitorOpenWindow(domain, interval.first, interval.last + 1)
            }
        }
        val breaks = input.running.mapNotNull { occurrence ->
            val taken = facts.breaks[occurrence.key] ?: return@mapNotNull null
            val beyondBound = taken.startEpochMillis > input.nowEpochMillis + ScheduleBreakRules.FUTURE_START_BOUND_MILLIS
            MonitorBreak(
                id = occurrence.key.schedule.hex,
                date = occurrence.key.date,
                startEpochMillis = taken.startEpochMillis,
                endEpochMillis = taken.endEpochMillis,
                over = occurrence.key in facts.breakEnds || occurrence.key in facts.breaksOver || beyondBound,
            )
        }
        return ScheduleMonitorTable(schedules, running, sets, breaks, openWindows)
    }
}

/** A set's identifier as the monitor names it: the sixteen bytes as lowercase hex. */
internal fun PauseSetId.hexId(): String {
    return choiceSet().hex
}
