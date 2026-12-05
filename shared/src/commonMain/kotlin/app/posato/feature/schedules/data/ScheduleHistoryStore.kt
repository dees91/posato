package app.posato.feature.schedules.data

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleZone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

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
        return ScheduleResult.Success(ScheduleHistorySnapshot())
    }

    override suspend fun advance(
        nowEpochMillis: Long,
        zone: ScheduleZone,
    ): ScheduleResult<Unit> {
        return ScheduleResult.Success(Unit)
    }

    override suspend fun clear(): ScheduleResult<Unit> {
        return ScheduleResult.Success(Unit)
    }

    override suspend fun setCollapsed(collapsed: Boolean): ScheduleResult<Unit> {
        return ScheduleResult.Success(Unit)
    }
}
