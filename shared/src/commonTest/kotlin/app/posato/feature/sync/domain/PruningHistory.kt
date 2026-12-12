package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleHistory
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testPublicKey
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import kotlin.random.Random
import kotlin.test.assertEquals

private const val HOUR_MILLIS = 3_600_000L
private const val DAY_MILLIS = 24 * HOUR_MILLIS

/** The first day of every [PruningHistory]. */
internal val DAY_ONE = ScheduleDate(2026, 9, 1).epochDay * DAY_MILLIS

/**
 * Asserts that [actual] evaluates like [expected] at every instant `t >= H - 24 h` an evaluation may run at (ADR 0006
 * checkpoint amendment, **Evaluation**): every projection field but the session and occurrence history, the session
 * candidate, and the occurrence facts the schedule history reads.
 */
internal fun assertSameEvaluations(
    label: String,
    expected: SyncProjection,
    actual: SyncProjection,
    horizon: Long,
    random: Random,
    windowCut: Long = horizon,
) {
    assertEquals(expected.copyWithoutHistory(), actual.copyWithoutHistory(), "$label projection")
    // Windows dated from the UTC day of the cut minus 2 on, with their admission and closes, and so every remaining minute.
    val firstWindowDay = windowCut.floorDiv(DAY_MILLIS) - 2
    assertEquals(
        expected.budgetWindows.filter { window -> window.date >= firstWindowDay },
        actual.budgetWindows.filter { window -> window.date >= firstWindowDay },
        "$label windows",
    )
    val instants = listOf(horizon - DAY_MILLIS, horizon - HOUR_MILLIS, horizon, horizon + DAY_MILLIS) +
        List(EVALUATION_INSTANTS) { horizon - DAY_MILLIS + random.nextLong(0, 4 * DAY_MILLIS) }
    instants.forEach { instant ->
        assertEquals(
            SyncReducer.describeSession(expected, instant, emptySet()),
            SyncReducer.describeSession(actual, instant, emptySet()),
            "$label session at $instant",
        )
        val from = instant.floorDiv(DAY_MILLIS) - OCCURRENCE_DAYS_BEFORE
        assertEquals(expected.facts(from), actual.facts(from), "$label facts at $instant")
    }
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
        budgetWindows = emptyList(),
    )
}

/**
 * The occurrence facts an evaluation at an instant can read: those of occurrences dated from [fromDay] on. The
 * schedule history reads [ScheduleHistory.CATCH_UP_DAYS] days before the local date, which a time zone moves by at
 * most one day from the UTC date.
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

private const val EVALUATION_INSTANTS = 24
private const val OCCURRENCE_DAYS_BEFORE = ScheduleHistory.CATCH_UP_DAYS + 1

/**
 * Three weeks of use by up to three authors, each authoring in clock order: sessions of up to a day (some
 * conflicting, some ended, some starting later than authored), occurrence facts around every day, schedules, sets,
 * websites, and the policy.
 */
internal class PruningHistory(
    private val random: Random,
) {
    private var nextId = 1
    private val opened = mutableListOf<Int>()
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
        return when (random.nextInt(14)) {
            12 -> budgetWindow(time)
            13 -> budgetClose()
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

    /** A window of one of two websites, started up to two hours before it is authored, dated on any valid date. */
    private fun budgetWindow(time: Long): SyncOperationPayload {
        opened += nextId
        val start = time - random.nextLong(0, 2 * HOUR_MILLIS)
        val dates = BudgetWireRules.datesFor(start)
        val date = random.nextLong(dates.first, dates.last + 1).toInt()
        val website = if (random.nextBoolean()) domain(0) else checkNotNull(ExactDomain.restore("www.p0.example"))
        return SyncOperationPayload.BudgetWindowOpen(website, start, date, random.nextInt(1, 16), DailyLimit.ALL.take(2).random(random))
    }

    /** A close of an earlier window, or rarely of one nobody holds. */
    private fun budgetClose(): SyncOperationPayload {
        val named = if (opened.isEmpty() || random.nextInt(4) == 0) OPERATION_BASE + WAITING_WINDOW else OPERATION_BASE + opened.random(random)
        return SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(named)))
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
                // A break starts no later than it is authored.
                minOf(time, day * DAY_MILLIS + random.nextLong(0, 4) * HOUR_MILLIS),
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
        const val WAITING_WINDOW = 90_000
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
