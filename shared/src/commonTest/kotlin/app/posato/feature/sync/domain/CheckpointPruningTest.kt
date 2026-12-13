package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.sync.testIdentifier
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A written checkpoint leaves out facts that no evaluation at an instant `t >= H - 24 h` reads (ADR 0006 checkpoint
 * amendment, **Evaluation**; design section 4.2, invariant I3). Devices cannot produce weeks of sessions and
 * occurrence facts on demand, and a wrong prune shows only in rare histories (an old start that shadows newer ones,
 * a late conflicting start, a fact on the edge of the window), so these properties are checked here: a joiner from
 * the pruned entries evaluates exactly like a joiner from every entry, before and after late operations.
 */
class CheckpointPruningTest {
    @Test
    fun `given random histories when joined from pruned entries then every evaluation from H minus 24 h matches the full state`() {
        repeat(RANDOM_HISTORIES) { seed ->
            val random = Random(seed)
            val history = PruningHistory(random)
            val writer = ReplicaReduction()
            history.operations.forEach(writer::apply)
            val authors = writer.checkpointExport.exportAuthors()
            val entries = writer.checkpointExport.exportEntries()
            val horizon = greatestPhysical(entries, authors)
            val pruned = pruneCheckpointEntries(entries, horizon)
            val full = ReplicaReduction().apply { merge(authors, entries) }
            val joiner = ReplicaReduction().apply { merge(authors, pruned) }
            assertEvaluationsMatch("seed $seed", full, joiner, horizon, random)

            history.late(writer.projection(), horizon).forEach { operation ->
                full.apply(operation)
                joiner.apply(operation)
            }
            assertEvaluationsMatch("seed $seed late", full, joiner, horizon, random)
        }
    }

    @Test
    fun `given occurrence facts around the window when pruned then those dated before the UTC day of H minus 9 are left out`() {
        val horizon = DAY_ONE + 10 * DAY_MILLIS + 5 * HOUR_MILLIS
        val kept = occurrence(day = 2)
        val old = occurrence(day = 1)
        val entries = listOf(
            StateEntry(null, SyncOperationPayload.ScheduleSkip(old)),
            StateEntry(null, SyncOperationPayload.ScheduleOccurrenceEnd(old)),
            StateEntry(null, SyncOperationPayload.ScheduleBreakEnd(old)),
            StateEntry(order(1, horizon - 4 * DAY_MILLIS), SyncOperationPayload.ScheduleBreak(old, horizon - 4 * DAY_MILLIS, 5)),
            StateEntry(null, SyncOperationPayload.ScheduleSkip(kept)),
            StateEntry(order(2, horizon - 3 * DAY_MILLIS), SyncOperationPayload.ScheduleBreak(kept, horizon - 3 * DAY_MILLIS, 5)),
            StateEntry(order(3, horizon), SyncOperationPayload.PauseSetsEnabled),
        )

        val pruned = pruneCheckpointEntries(entries, horizon)

        assertEquals(entries.drop(4), pruned)
    }

    @Test
    fun `given old and recent sessions when pruned then only the two greatest old eligible starts and the recent ones stay`() {
        val horizon = DAY_ONE + 10 * DAY_MILLIS
        val old = horizon - 72 * HOUR_MILLIS
        val starts = listOf(
            start(id = 1, session = 1, clock = old - 30 * HOUR_MILLIS, mandatoryEnd = old - 20 * HOUR_MILLIS),
            start(id = 2, session = 2, clock = old - 20 * HOUR_MILLIS, mandatoryEnd = old - 10 * HOUR_MILLIS),
            start(id = 3, session = 3, clock = old - 10 * HOUR_MILLIS, mandatoryEnd = old),
            start(id = 4, session = 4, clock = old - 5 * HOUR_MILLIS, mandatoryEnd = old - HOUR_MILLIS),
            start(id = 5, session = 4, clock = old - 4 * HOUR_MILLIS, mandatoryEnd = old - HOUR_MILLIS),
            start(id = 6, session = 5, clock = old - HOUR_MILLIS, mandatoryEnd = old + 1),
            start(id = 7, session = 6, clock = horizon, mandatoryEnd = horizon + HOUR_MILLIS),
        )
        val ends = listOf(1, 3, 5, 9).map { session -> StateEntry(null, SyncOperationPayload.SessionEnd(sessionId(session))) }

        val pruned = pruneCheckpointEntries(starts + ends, horizon)

        assertEquals(listOf(starts[1], starts[2], starts[5], starts[6], ends[1], ends[2], ends[3]), pruned)
    }

    @Test
    fun `given an old start at the greatest clock when pruned then it stays so the greatest clock does not move`() {
        val horizon = DAY_ONE + 10 * DAY_MILLIS
        val starts = (1..3).map { index ->
            start(id = index, session = index, clock = horizon - (10 - index) * DAY_MILLIS, mandatoryEnd = horizon - 9 * DAY_MILLIS)
        }
        val greatest = start(id = 4, session = 4, clock = horizon, mandatoryEnd = horizon - 9 * DAY_MILLIS)
        val entries = starts + greatest

        val pruned = pruneCheckpointEntries(entries, horizon)

        assertEquals(listOf(starts[1], starts[2], greatest), pruned)
    }

    @Test
    fun `given windows and closes around the cut when pruned then windows dated before the UTC day of H minus 2 go with their closes`() {
        val horizon = DAY_ONE + 10 * DAY_MILLIS + 5 * HOUR_MILLIS
        val cutDay = (horizon.floorDiv(DAY_MILLIS) - 2).toInt()
        val oldWindow = window(id = 1, clock = horizon - 3 * DAY_MILLIS, date = cutDay - 1)
        val keptWindow = window(id = 2, clock = horizon - 3 * DAY_MILLIS + 1, date = cutDay)
        val oldClose = close(id = 3, clock = horizon - HOUR_MILLIS, window = 1)
        val keptClose = close(id = 4, clock = horizon - 4 * DAY_MILLIS, window = 2)
        val oldWaiting = close(id = 5, clock = cutDay * DAY_MILLIS - 1, window = 99)
        val recentWaiting = close(id = 6, clock = cutDay * DAY_MILLIS, window = 98)
        val greatest = window(id = 7, clock = horizon, date = cutDay - 5)
        val entries = listOf(oldWindow, keptWindow, oldClose, keptClose, oldWaiting, recentWaiting, greatest)

        val pruned = pruneCheckpointEntries(entries, horizon)

        assertEquals(listOf(keptWindow, keptClose, recentWaiting, greatest), pruned)
    }

    @Test
    fun `given windows when pruned with a later window cut then the windows follow that cut and the other facts the horizon`() {
        val horizon = DAY_ONE + 10 * DAY_MILLIS
        val newest = horizon + 30 * DAY_MILLIS
        val cutDay = (newest.floorDiv(DAY_MILLIS) - 2).toInt()
        val entries = listOf(
            window(id = 1, clock = newest - 4 * DAY_MILLIS, date = cutDay - 1),
            window(id = 2, clock = newest - DAY_MILLIS, date = cutDay),
            StateEntry(order(3, newest), SyncOperationPayload.PauseSetsEnabled),
        )

        assertEquals(entries.drop(1), pruneCheckpointEntries(entries, horizon, windowCutMillis = newest))
    }

    private fun window(
        id: Int,
        clock: Long,
        date: Int,
    ): StateEntry {
        val domain = checkNotNull(app.posato.feature.targets.domain.ExactDomain.restore("news.example"))
        val limit = checkNotNull(app.posato.feature.targets.domain.DailyLimit.of(30))
        return StateEntry(order(id, clock), SyncOperationPayload.BudgetWindowOpen(domain, date * DAY_MILLIS, date, 5, limit))
    }

    private fun close(
        id: Int,
        clock: Long,
        window: Int,
    ): StateEntry {
        return StateEntry(order(id, clock), SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(OPERATION_BASE + window))))
    }

    private fun assertEvaluationsMatch(
        label: String,
        full: ReplicaReduction,
        joiner: ReplicaReduction,
        horizon: Long,
        random: Random,
    ) {
        assertSameEvaluations(label, full.projection(), joiner.projection(), horizon, random)
        assertTrue(joiner.isConsistent, "$label consistent")
    }

    private fun greatestPhysical(
        entries: List<StateEntry>,
        authors: List<SyncOperation>,
    ): Long {
        return (entries.mapNotNull { entry -> entry.order?.clock } + authors.map(SyncOperation::clock)).max().physicalMillis
    }

    private fun occurrence(day: Int): ScheduleOccurrenceRef {
        return ScheduleOccurrenceRef(ScheduleSyncId(testIdentifier(SCHEDULE_BASE)), ScheduleDate(2026, 9, day))
    }

    private fun start(
        id: Int,
        session: Int,
        clock: Long,
        mandatoryEnd: Long,
    ): StateEntry {
        return StateEntry(order(id, clock), SyncOperationPayload.SessionStart(sessionId(session), clock, mandatoryEnd))
    }

    private fun order(
        id: Int,
        clock: Long,
    ): OperationOrder {
        return OperationOrder(HybridLogicalClock(clock, 0), AuthorId(testIdentifier(AUTHOR_BASE)), BundleId(testIdentifier(OPERATION_BASE + id)))
    }

    private fun sessionId(index: Int): SessionId {
        return SessionId(testIdentifier(SESSION_BASE + index))
    }

    private companion object {
        const val RANDOM_HISTORIES = 300
        const val AUTHOR_BASE = 10
        const val OPERATION_BASE = 1_000
        const val SESSION_BASE = 300
        const val SCHEDULE_BASE = 200
    }
}

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 24 * HOUR_MILLIS
