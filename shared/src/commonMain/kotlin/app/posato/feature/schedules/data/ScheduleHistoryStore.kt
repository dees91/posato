package app.posato.feature.schedules.data

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.HistoryPlan
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleHistory
import app.posato.feature.schedules.domain.ScheduleZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext

/** This device's day record and whether its section is collapsed. */
internal data class ScheduleHistorySnapshot(
    val days: Map<ScheduleDate, HistoryOutcome> = emptyMap(),
    val lastFinal: ScheduleDate? = null,
    val collapsed: Boolean = false,
) {
    /** The days that show a shape: final ones before [today], so today and a day whose pauses still run stay dots. */
    fun shown(today: ScheduleDate): Map<ScheduleDate, HistoryOutcome> {
        val final = lastFinal ?: return emptyMap()
        return days.filterKeys { date -> date <= final && date < today }
    }

    override fun toString(): String {
        return "ScheduleHistorySnapshot(redacted)"
    }
}

/** The local, never synchronized history of scheduled pauses. */
internal interface ScheduleHistoryStore {
    /** Says that the recorded days or the collapsed state changed; the schedule host never listens to it. */
    val changes: Flow<Unit>

    suspend fun read(): ScheduleResult<ScheduleHistorySnapshot>

    /** Records every day that became final by [nowEpochMillis] on [zone]'s calendar and drops days past the retention. */
    suspend fun advance(
        nowEpochMillis: Long,
        zone: ScheduleZone,
    ): ScheduleResult<Unit>

    /** Deletes every recorded day and keeps the last final date, so the cleared days are not caught up again. */
    suspend fun clear(): ScheduleResult<Unit>

    suspend fun setCollapsed(collapsed: Boolean): ScheduleResult<Unit>
}

internal class SqlScheduleHistoryStore(
    private val database: PosatoDatabase,
    private val databaseDispatcher: CoroutineDispatcher,
) : ScheduleHistoryStore {
    private val mutableChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override val changes: Flow<Unit>
        get() = mutableChanges

    override suspend fun read(): ScheduleResult<ScheduleHistorySnapshot> {
        return transact { readHistory() }
    }

    override suspend fun advance(
        nowEpochMillis: Long,
        zone: ScheduleZone,
    ): ScheduleResult<Unit> {
        return when (val wrote = transact { advanceHistory(nowEpochMillis, zone) }) {
            is ScheduleResult.Failure -> {
                wrote
            }

            is ScheduleResult.Success -> {
                if (wrote.value) {
                    mutableChanges.tryEmit(Unit)
                }
                ScheduleResult.Success(Unit)
            }
        }
    }

    override suspend fun clear(): ScheduleResult<Unit> {
        return transact<Unit> { scheduleHistoryQueries.deleteAllHistoryDays() }.also(::announce)
    }

    override suspend fun setCollapsed(collapsed: Boolean): ScheduleResult<Unit> {
        return transact<Unit> {
            scheduleHistoryQueries.ensureHistoryState()
            scheduleHistoryQueries.setHistoryCollapsed(if (collapsed) 1L else 0L)
        }.also(::announce)
    }

    private fun announce(result: ScheduleResult<Unit>) {
        if (result is ScheduleResult.Success) {
            mutableChanges.tryEmit(Unit)
        }
    }

    private suspend fun <T> transact(block: suspend PosatoDatabase.() -> T): ScheduleResult<T> {
        return withContext(databaseDispatcher) {
            try {
                ScheduleResult.Success(database.transactionWithResult<T> { database.block() })
            } catch (expectedCancellation: CancellationException) {
                throw expectedCancellation
            } catch (_: Exception) {
                ScheduleResult.Failure(ScheduleStoreFailure.STORAGE_FAILURE)
            }
        }
    }
}

private const val OUTCOME_ENDED: String = "ended"

internal suspend fun PosatoDatabase.readHistory(): ScheduleHistorySnapshot {
    val state = scheduleHistoryQueries.selectHistoryState().awaitAsOneOrNull()
    val days = scheduleHistoryQueries.selectHistoryDays { day, outcome ->
        ScheduleDate.ofEpochDay(day) to if (outcome == OUTCOME_ENDED) HistoryOutcome.ENDED else HistoryOutcome.KEPT
    }.awaitAsList().toMap()
    return ScheduleHistorySnapshot(days, state?.last_final_epoch_day?.let(ScheduleDate::ofEpochDay), state?.collapsed == 1L)
}

/**
 * One check: reads only the state row while no new date can be final, so most minutes write nothing. Returns
 * whether it wrote.
 */
private suspend fun PosatoDatabase.advanceHistory(
    nowEpochMillis: Long,
    zone: ScheduleZone,
): Boolean {
    val lastFinal = scheduleHistoryQueries.selectHistoryState().awaitAsOneOrNull()?.last_final_epoch_day?.let(ScheduleDate::ofEpochDay)
    val yesterday = zone.localAt(nowEpochMillis).date.plusDays(-1)
    if (lastFinal != null && lastFinal >= yesterday) {
        return false
    }
    val snapshot = readSnapshot()
    val plans = snapshot.schedules.filterNot { it.refused }.map { HistoryPlan(it.plan, it.changedEpochMillis) }
    val advance = ScheduleHistory.advance(plans, snapshot.facts, lastFinal, nowEpochMillis, zone)
    if (advance.lastFinal == lastFinal) {
        return false
    }
    scheduleHistoryQueries.ensureHistoryState()
    // An End early kept at once for a day the walk skipped would show a ring in a week whose other days stay dots.
    lastFinal?.let { scheduleHistoryQueries.deleteHistoryDaysBetween(it.epochDay + 1, advance.walkedFrom.epochDay - 1) }
    advance.days.forEach { (date, outcome) ->
        when (outcome) {
            HistoryOutcome.KEPT -> scheduleHistoryQueries.insertKeptDay(date.epochDay)
            HistoryOutcome.ENDED -> scheduleHistoryQueries.recordEndedDay(date.epochDay)
        }
    }
    scheduleHistoryQueries.advanceLastFinal(advance.lastFinal.epochDay)
    scheduleHistoryQueries.deleteHistoryDaysBefore(advance.keepFrom.epochDay)
    return true
}

/** Runs in the transaction that records End early facts: each date the history can still take becomes ended early. */
internal suspend fun PosatoDatabase.recordEndedEarly(
    dates: Collection<ScheduleDate>,
    today: ScheduleDate,
) {
    if (dates.isEmpty()) {
        return
    }
    val history = readHistory()
    dates.toSet().filter { date ->
        history.days[date] != HistoryOutcome.ENDED && ScheduleHistory.takesEndedEarly(date, today, history.lastFinal, date in history.days)
    }.forEach { date -> scheduleHistoryQueries.recordEndedDay(date.epochDay) }
}
