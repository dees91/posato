package app.posato.feature.schedules.ui

import app.posato.feature.schedules.data.ScheduleHistorySnapshot
import app.posato.feature.schedules.data.ScheduleHistoryStore
import app.posato.feature.schedules.data.ScheduleResult
import app.posato.feature.schedules.data.ScheduleStoreFailure
import app.posato.feature.schedules.domain.CentralEuropeanZone
import app.posato.feature.schedules.domain.HistoryOutcome
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.schedules.domain.utc
import app.posato.feature.session.domain.SessionClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FailingClearHistory : ScheduleHistoryStore {
    var clearResult: ScheduleResult<Unit> = ScheduleResult.Failure(ScheduleStoreFailure.STORAGE_FAILURE)
    var days = mapOf(ScheduleDate(2026, 9, 25) to HistoryOutcome.KEPT)

    override val changes: Flow<Unit> = emptyFlow()

    override suspend fun read(): ScheduleResult<ScheduleHistorySnapshot> {
        return ScheduleResult.Success(ScheduleHistorySnapshot(days, lastFinal = ScheduleDate(2026, 9, 26)))
    }

    override suspend fun advance(
        nowEpochMillis: Long,
        zone: ScheduleZone,
    ): ScheduleResult<Unit> {
        return ScheduleResult.Success(Unit)
    }

    override suspend fun clear(): ScheduleResult<Unit> {
        if (clearResult is ScheduleResult.Success) {
            days = emptyMap()
        }
        return clearResult
    }

    override suspend fun setCollapsed(collapsed: Boolean): ScheduleResult<Unit> {
        return ScheduleResult.Success(Unit)
    }
}

/** Clearing history is a local write E2E cannot make fail; a refused clear used to leave the days with nothing said. */
class ScheduleHistoryHolderTest {
    @Test
    fun `given a clear the store refuses when confirmed then the days stay and the section says it could not clear`() = runTest {
        val store = FailingClearHistory()
        val holder = ScheduleHistoryHolder(store, emptyFlow(), CentralEuropeanZone, SessionClock { utc(ScheduleDate(2026, 9, 27), 360) }, this)
        val collecting = launch { holder.run() }
        advanceUntilIdle()

        holder.clear()
        assertEquals(true, holder.state.clearing)
        advanceUntilIdle()

        assertEquals(false, holder.state.clearing)
        assertEquals(true, holder.state.clearFailed)
        assertEquals(1, holder.state.days.size)

        store.clearResult = ScheduleResult.Success(Unit)
        holder.clear()
        advanceUntilIdle()
        collecting.cancel()

        assertEquals(false, holder.state.clearFailed)
        assertEquals(0, holder.state.days.size)
    }
}
