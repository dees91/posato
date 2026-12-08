package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleHistory
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testPublicKey
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.ExactDomain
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

    private fun assertEvaluationsMatch(
        label: String,
        full: ReplicaReduction,
        joiner: ReplicaReduction,
        horizon: Long,
        random: Random,
    ) {
        val expected = full.projection()
        val actual = joiner.projection()
        assertEquals(expected.copyWithoutHistory(), actual.copyWithoutHistory(), "$label projection")
        val instants = listOf(horizon - DAY_MILLIS, horizon - HOUR_MILLIS, horizon, horizon + DAY_MILLIS) +
            List(INSTANTS) { horizon - DAY_MILLIS + random.nextLong(0, 4 * DAY_MILLIS) }
        instants.forEach { instant ->
            assertEquals(
                SyncReducer.describeSession(expected, instant, emptySet()),
                SyncReducer.describeSession(actual, instant, emptySet()),
                "$label session at $instant",
            )
            val from = instant.floorDiv(DAY_MILLIS) - OCCURRENCE_DAYS_BEFORE
            assertEquals(expected.facts(from), actual.facts(from), "$label facts at $instant")
        }
        assertTrue(joiner.isConsistent, "$label consistent")
    }

    /** Every projection field but the session and occurrence history the evaluation reads through [facts] and sessions. */
    private fun SyncProjection.copyWithoutHistory(): SyncProjection {
        return copy(
            eligibleSessionStarts = emptyList(),
            conflictedSessionIds = emptySet(),
            scheduleSkips = emptySet(),
            scheduleEnds = emptySet(),
            scheduleBreaks = emptyMap(),
            scheduleBreakEnds = emptySet(),
        )
    }

    /**
     * The occurrence facts an evaluation at an instant can read: those of occurrences dated from [fromDay] on. The
     * schedule history reads [ScheduleHistory.CATCH_UP_DAYS] days before the local date, which a time zone moves by
     * at most one day from the UTC date.
     */
    private fun SyncProjection.facts(fromDay: Long): List<Any> {
        fun ScheduleOccurrenceRef.inWindow(): Boolean = date.epochDay >= fromDay
        return listOf(
            scheduleSkips.filter { it.inWindow() }.toSet(),
            scheduleEnds.filter { it.inWindow() }.toSet(),
            scheduleBreaks.filterKeys { it.inWindow() },
            scheduleBreakEnds.filter { it.inWindow() }.toSet(),
        )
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
        const val INSTANTS = 24
        const val OCCURRENCE_DAYS_BEFORE = ScheduleHistory.CATCH_UP_DAYS + 1
        const val AUTHOR_BASE = 10
        const val OPERATION_BASE = 1_000
        const val SESSION_BASE = 300
        const val SCHEDULE_BASE = 200
    }
}

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 24 * HOUR_MILLIS
private val DAY_ONE = ScheduleDate(2026, 9, 1).epochDay * DAY_MILLIS

/**
 * Three weeks of use by up to three authors, each authoring in clock order: sessions of up to a day (some
 * conflicting, some ended, some starting later than authored), occurrence facts around every day, schedules, sets,
 * websites, and the policy.
 */
private class PruningHistory(
    private val random: Random,
) {
    private var nextId = 1
    private val sessionPool = (1..SESSION_POOL).map { index -> SessionId(testIdentifier(SESSION_BASE + index)) }
    private val schedules = (1..SCHEDULE_POOL).map { index -> ScheduleSyncId(testIdentifier(SCHEDULE_BASE + index)) }
    private val policies = listOf("Focus", "Work").map { name -> checkNotNull(ApplicationPolicyName.restore(name)) }

    val operations: List<SyncOperation> = generate()

    private fun generate(): List<SyncOperation> {
        val authors = (1..random.nextInt(1, MAX_AUTHORS + 1)).map { index -> AUTHOR_BASE + index }
        return authors.flatMap { author ->
            val count = random.nextInt(MIN_OPERATIONS, MAX_OPERATIONS)
            val times = List(count) { DAY_ONE + random.nextLong(0, SPAN_DAYS * DAY_MILLIS) }.sorted()
            listOf(operation(author, 1, DAY_ONE, SyncOperationPayload.AuthorRegister)) +
                times.mapIndexed { index, time -> operation(author, index + 2L, time, payload(time)) }
        }
    }

    /**
     * Operations the writer did not hold, by a new author: new sessions and ends, occurrence facts, and with some odds
     * one conflicting start for the session of the greatest-order old eligible start (a single equivocation the
     * pruned state still answers).
     */
    fun late(
        writer: SyncProjection,
        horizon: Long,
    ): List<SyncOperation> {
        val author = LATE_AUTHOR
        val times = List(random.nextInt(1, LATE_OPERATIONS)) { horizon - 2 * DAY_MILLIS + random.nextLong(0, 4 * DAY_MILLIS) }.sorted()
        val late = times.mapIndexed { index, time -> operation(author, index + 2L, time, latePayload(time)) }
        val oldest = writer.eligibleSessionStarts
            .filter { start -> start.mandatoryEndEpochMillis <= horizon - 72 * HOUR_MILLIS }
            .maxByOrNull(SynchronizedSessionStart::order)
        val conflict = oldest?.takeIf { random.nextInt(3) == 0 }?.let { start ->
            val time = times.last() + 1
            operation(author, times.size + 2L, time, SyncOperationPayload.SessionStart(start.sessionId, time, time + HOUR_MILLIS))
        }
        return listOf(operation(author, 1, horizon - 3 * DAY_MILLIS, SyncOperationPayload.AuthorRegister)) + late + listOfNotNull(conflict)
    }

    private fun latePayload(time: Long): SyncOperationPayload {
        return when (random.nextInt(4)) {
            0 -> {
                SyncOperationPayload.SessionStart(SessionId(testIdentifier(LATE_SESSION_BASE + nextId)), time, time + random.nextLong(1, DAY_MILLIS))
            }

            1 -> {
                SyncOperationPayload.SessionEnd(sessionPool.random(random))
            }

            else -> {
                fact(time)
            }
        }
    }

    private fun payload(time: Long): SyncOperationPayload {
        return when (random.nextInt(12)) {
            0, 1, 2 -> sessionStart(time)
            3 -> SyncOperationPayload.SessionEnd(sessionPool.random(random))
            4, 5, 6 -> fact(time)
            7 -> schedulePut()
            8 -> SyncOperationPayload.ScheduleRemove(schedules.random(random))
            9 -> SyncOperationPayload.DomainPresent(domain(random.nextInt(DOMAIN_POOL)), null)
            10 -> SyncOperationPayload.DomainAbsent(domain(random.nextInt(DOMAIN_POOL)), null)
            else -> SyncOperationPayload.ApplicationPolicyPresent(policies.random(random))
        }
    }

    /** A start of up to a day, sometimes later than authored, rarely for a session that already started (a conflict). */
    private fun sessionStart(time: Long): SyncOperationPayload {
        val start = time + if (random.nextInt(5) == 0) random.nextLong(0, 2 * HOUR_MILLIS) else 0L
        return SyncOperationPayload.SessionStart(sessionPool.random(random), start, start + random.nextLong(1, DAY_MILLIS))
    }

    /** A fact of an occurrence dated within two days of [time]. */
    private fun fact(time: Long): SyncOperationPayload {
        val day = time.floorDiv(DAY_MILLIS) + random.nextLong(-2, 2)
        val occurrence = ScheduleOccurrenceRef(schedules.take(OCCURRENCE_SCHEDULES).random(random), dateOf(day))
        return when (random.nextInt(4)) {
            0 -> SyncOperationPayload.ScheduleSkip(occurrence)

            1 -> SyncOperationPayload.ScheduleOccurrenceEnd(occurrence)

            2 -> SyncOperationPayload.ScheduleBreak(
                occurrence,
                day * DAY_MILLIS + random.nextLong(0, 4) * HOUR_MILLIS,
                listOf(5, 10, 15).random(random),
            )

            else -> SyncOperationPayload.ScheduleBreakEnd(occurrence)
        }
    }

    private fun schedulePut(): SyncOperationPayload.SchedulePut {
        return SyncOperationPayload.SchedulePut(
            scheduleId = schedules.random(random),
            name = "Schedule ${random.nextInt(3)}",
            weekdays = random.nextInt(1, 128),
            startMinute = random.nextInt(0, 600),
            endMinute = random.nextInt(600, 1_440),
            enabled = random.nextBoolean(),
            setId = null,
        )
    }

    private fun operation(
        author: Int,
        sequence: Long,
        physical: Long,
        payload: SyncOperationPayload,
    ): SyncOperation {
        return SyncOperation(
            operationId = BundleId(testIdentifier(OPERATION_BASE + nextId++)),
            context = testContext,
            authorId = AuthorId(testIdentifier(author)),
            publicSigningKey = testPublicKey,
            authorSequence = sequence,
            clock = HybridLogicalClock(physical, 0),
            payload = payload,
        )
    }

    private companion object {
        const val MAX_AUTHORS = 3
        const val MIN_OPERATIONS = 20
        const val MAX_OPERATIONS = 120
        const val LATE_OPERATIONS = 12
        const val SPAN_DAYS = 21L
        const val SESSION_POOL = 40
        const val SCHEDULE_POOL = 6
        const val OCCURRENCE_SCHEDULES = 3
        const val DOMAIN_POOL = 6
        const val AUTHOR_BASE = 10
        const val LATE_AUTHOR = 99
        const val OPERATION_BASE = 10_000
        const val SESSION_BASE = 300
        const val LATE_SESSION_BASE = 50_000
        const val SCHEDULE_BASE = 200
    }
}

private fun domain(index: Int): ExactDomain {
    return checkNotNull(ExactDomain.restore("p$index.example"))
}

/** The civil date of a day since 1970-01-01, after Howard Hinnant's algorithm. */
private fun dateOf(epochDay: Long): ScheduleDate {
    val shifted = epochDay + 719_468
    val era = shifted.floorDiv(146_097)
    val dayOfEra = shifted - era * 146_097
    val yearOfEra = (dayOfEra - dayOfEra / 1_460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val monthIndex = (5 * dayOfYear + 2) / 153
    val day = (dayOfYear - (153 * monthIndex + 2) / 5 + 1).toInt()
    val month = (if (monthIndex < 10) monthIndex + 3 else monthIndex - 9).toInt()
    val year = (yearOfEra + era * 400 + if (month <= 2) 1 else 0).toInt()
    return ScheduleDate(year, month, day)
}
