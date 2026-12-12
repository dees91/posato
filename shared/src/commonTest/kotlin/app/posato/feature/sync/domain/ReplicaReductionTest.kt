package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.sync.data.ImmutableBytes
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testPublicKey
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.WebsiteWindow
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The incremental reduction must give exactly the ADR 0006 ordered reduction of the operations it was given, in
 * whatever order and with whatever repeats they arrive (design section 2, invariant I1). Every expectation is the
 * reference reducer's own result over the same set.
 */
class ReplicaReductionTest {
    @Test
    fun `given random histories when delivered in any order with repeats then every step equals the full reduction`() {
        repeat(RANDOM_HISTORIES) { seed ->
            val random = Random(seed)
            val history = HistoryGenerator(random, Profile.entries[seed % Profile.entries.size]).generate()
            // Every third history withholds one operation, leaving its author's later ones behind a gap.
            val withheld = if (seed % 3 == 0) random.nextInt(history.size) else -1
            val delivered = history.filterIndexed { index, _ -> index != withheld }

            assertEveryStepMatches(seed, deliver(delivered, random))
        }
    }

    @Test
    fun `given a repeated author sequence with another operation when delivered then the state equals the full reduction`() {
        val register = operation(1, author = 10, sequence = 1, SyncOperationPayload.AuthorRegister)
        val first = operation(2, author = 10, sequence = 2, SyncOperationPayload.DomainPresent(domain(1)))
        val repeated = operation(3, author = 10, sequence = 2, SyncOperationPayload.DomainPresent(domain(2)))
        val next = operation(4, author = 10, sequence = 3, SyncOperationPayload.DomainPresent(domain(3)))

        listOf(listOf(register, first, repeated, next), listOf(next, repeated, register, first)).forEachIndexed { index, order ->
            assertEveryStepMatches(index, order)
        }
    }

    @Test
    fun `given a removed set and schedule when delivered in any order then the export keeps no put or website of either`() {
        val set = checkNotNull(PauseSetId.of(testIdentifier(150)))
        val schedule = ScheduleSyncId(testIdentifier(250))
        val put = SyncOperationPayload.SchedulePut(schedule, "Mornings", 31, 480, 600, true, set)
        val history = listOf(
            operation(1, author = 10, sequence = 1, SyncOperationPayload.AuthorRegister),
            operation(2, author = 10, sequence = 2, SyncOperationPayload.PauseSetPut(set, "Work")),
            operation(3, author = 10, sequence = 3, SyncOperationPayload.DomainPresent(domain(1), set)),
            operation(4, author = 10, sequence = 4, SyncOperationPayload.SetDomainWindow(set, domain(1), WebsiteWindow.ALL.first())),
            operation(5, author = 10, sequence = 5, put),
            operation(6, author = 10, sequence = 6, SyncOperationPayload.PauseSetRemove(set)),
            operation(7, author = 10, sequence = 7, SyncOperationPayload.ScheduleRemove(schedule)),
            operation(8, author = 10, sequence = 8, SyncOperationPayload.PauseSetPut(set, "Later")),
            operation(9, author = 10, sequence = 9, SyncOperationPayload.DomainPresent(domain(2), set)),
            operation(10, author = 10, sequence = 10, put.copy(name = "Later")),
        )

        repeat(REMOVED_ORDERS) { seed ->
            val reduction = ReplicaReduction()
            deliver(history, Random(seed)).forEach(reduction::apply)
            val exported = reduction.checkpointExport.exportEntries().map(StateEntry::payload)

            assertEquals(SyncReducer.reduce(history), reduction.projection(), "order $seed")
            assertEquals(
                listOf(SyncOperationPayload.PauseSetRemove(set), SyncOperationPayload.ScheduleRemove(schedule)),
                exported,
                "order $seed",
            )
        }
    }

    @Test
    fun `given histories with 2048 and 2049 distinct domains when delivered in any order then the state equals the full reduction`() {
        listOf(SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS, SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS + 1).forEach { distinct ->
            repeat(CAP_SEEDS) { seed ->
                val random = Random(distinct * 10 + seed)
                val history = capHistory(distinct, random, withRemovals = seed % 2 == 1)
                val reduction = ReplicaReduction()
                val delivered = deliver(history, random)
                delivered.forEachIndexed { index, operation ->
                    reduction.apply(operation)
                    if (index % CAP_CHECK_INTERVAL == 0 || index == delivered.lastIndex) {
                        assertMatches("cap $distinct seed $seed step $index", delivered.take(index + 1), reduction)
                    }
                }
            }
        }
    }

    @Test
    fun `given a checkpoint of any received subset when merged then the rest arrives in any order then the state equals the full reduction`() {
        repeat(RANDOM_HISTORIES) { seed ->
            val random = Random(seed)
            val history = HistoryGenerator(random, Profile.entries[seed % Profile.entries.size]).generate()
            val writer = ReplicaReduction()
            deliver(history.filter { random.nextInt(4) != 0 }, random).forEach(writer::apply)
            val joiner = ReplicaReduction()
            if (seed % 4 == 1) deliver(history.filter { random.nextInt(3) == 0 }, random).forEach(joiner::apply)

            joiner.mergeCheckpointOf(writer)
            if (seed % 5 == 2) joiner.mergeCheckpointOf(writer)
            deliver(history, random).forEach(joiner::apply)

            assertMatches("checkpoint seed $seed", history, joiner)
            assertEquals(true, joiner.isConsistent, "checkpoint seed $seed consistent")
        }
    }

    @Test
    fun `given two overlapping checkpoints when both are merged before the walk from the start then the state equals the full reduction`() {
        repeat(RANDOM_HISTORIES) { seed ->
            val random = Random(seed + OVERLAP_SEED_OFFSET)
            val history = HistoryGenerator(random, Profile.entries[seed % Profile.entries.size]).generate()
            val older = ReplicaReduction()
            val newer = ReplicaReduction()
            deliver(history.filter { random.nextBoolean() }, random).forEach { operation ->
                older.apply(operation)
                newer.apply(operation)
            }
            deliver(history.filter { random.nextBoolean() }, random).forEach(newer::apply)
            val joiner = ReplicaReduction()

            joiner.mergeCheckpointOf(newer)
            joiner.mergeCheckpointOf(older)
            val walk = deliver(history, random)
            walk.forEachIndexed { index, operation ->
                joiner.apply(operation)
                if (index % OVERLAP_CHECK_INTERVAL == 0) assertEquals(true, joiner.isConsistent, "overlap seed $seed step $index")
            }

            assertMatches("overlap seed $seed", history, joiner)
        }
    }

    @Test
    fun `given a checkpoint above the cap when merged then the state equals the full reduction`() {
        val random = Random(CAP_CHECKPOINT_SEED)
        val history = capHistory(SyncFormatLimits.MAX_SYNCHRONIZED_DOMAINS + CAP_CHECKPOINT_EXTRA, random, withRemovals = true)
        val writer = ReplicaReduction()
        deliver(history.take(history.size - CAP_CHECKPOINT_EXTRA), random).forEach(writer::apply)
        val joiner = ReplicaReduction()

        joiner.mergeCheckpointOf(writer)
        deliver(history, random).forEach(joiner::apply)

        assertMatches("cap checkpoint", history, joiner)
    }

    @Test
    fun `given a merged checkpoint when an operation repeats a covered author sequence then the reduction reports itself inconsistent`() {
        val register = operation(1, author = 10, sequence = 1, SyncOperationPayload.AuthorRegister)
        val first = operation(2, author = 10, sequence = 2, SyncOperationPayload.DomainPresent(domain(1)))
        val repeated = operation(3, author = 10, sequence = 2, SyncOperationPayload.DomainPresent(domain(2)))
        val writer = ReplicaReduction()
        listOf(register, first).forEach(writer::apply)
        val joiner = ReplicaReduction()
        joiner.mergeCheckpointOf(writer)

        listOf(register, first, repeated).forEach(joiner::apply)

        assertEquals(false, joiner.isConsistent)
    }

    /** What a writer's checkpoint gives a joiner: its entries, its covered authors, and the operations it carries. */
    private fun ReplicaReduction.mergeCheckpointOf(writer: ReplicaReduction) {
        merge(writer.checkpointExport.exportAuthors(), writer.checkpointExport.exportEntries())
        (writer.checkpointExport.heldOperations() + writer.checkpointExport.optionalOperations()).forEach(::apply)
    }

    private fun assertEveryStepMatches(
        seed: Int,
        delivered: List<SyncOperation>,
    ) {
        val reduction = ReplicaReduction()
        delivered.forEachIndexed { index, operation ->
            reduction.apply(operation)
            assertMatches("seed $seed step $index", delivered.take(index + 1), reduction)
        }
    }

    private fun assertMatches(
        label: String,
        delivered: List<SyncOperation>,
        reduction: ReplicaReduction,
    ) {
        val audited = SyncReducer.reduceWithAudit(delivered)
        val expected = audited.projection
        val actual = reduction.projection()
        assertEquals(expected.applicationPolicyName, actual.applicationPolicyName, "$label policy")
        assertEquals(expected.eligibleSessionStarts, actual.eligibleSessionStarts, "$label sessions")
        assertEquals(expected.conflictedSessionIds, actual.conflictedSessionIds, "$label conflicts")
        assertEquals(expected.schedules, actual.schedules, "$label schedules")
        assertEquals(expected.refusedSchedules, actual.refusedSchedules, "$label refused schedules")
        assertEquals(expected.pauseSets, actual.pauseSets, "$label sets")
        assertEquals(expected, actual, "$label projection")
        assertEquals(audited.applicableSessionStartIds(delivered), reduction.applicableSessionStartIds(), "$label session ids")
    }

    /** The operations in a random order, with about one in eight delivered a second time later. */
    private fun deliver(
        operations: List<SyncOperation>,
        random: Random,
    ): List<SyncOperation> {
        val shuffled = operations.shuffled(random).toMutableList()
        operations.filter { random.nextInt(8) == 0 }.forEach { repeat -> shuffled.add(random.nextInt(shuffled.size + 1), repeat) }
        return shuffled
    }

    /** Without removals every present of a new domain counts, so a 2,049th one is refused in every order. */
    private fun capHistory(
        distinct: Int,
        random: Random,
        withRemovals: Boolean,
    ): List<SyncOperation> {
        val workSet = checkNotNull(PauseSetId.of(testIdentifier(SET_BASE)))
        val payloads = mutableListOf<SyncOperationPayload>(SyncOperationPayload.PauseSetPut(workSet, "Work"))
        repeat(distinct) { index ->
            val setId = if (random.nextBoolean()) workSet else PauseSetId.FIRST
            payloads += SyncOperationPayload.DomainPresent(domain(index), setId)
            if (withRemovals && random.nextInt(CAP_REMOVAL_ODDS) == 0) {
                payloads += SyncOperationPayload.DomainAbsent(domain(random.nextInt(index + 1)), setId)
            }
        }
        val register = operation(1, author = 10, sequence = 1, SyncOperationPayload.AuthorRegister)
        return listOf(register) + payloads.mapIndexed { index, payload ->
            operation(index + 2, author = 10, sequence = index + 2L, payload, physical = random.nextLong(1, CAP_CLOCK_RANGE))
        }
    }

    private companion object {
        const val RANDOM_HISTORIES = 600
        const val CAP_SEEDS = 2
        const val REMOVED_ORDERS = 20
        const val CAP_CHECK_INTERVAL = 512
        const val CAP_REMOVAL_ODDS = 20
        const val CAP_CLOCK_RANGE = 5_000L
        const val SET_BASE = 500
        const val OVERLAP_SEED_OFFSET = 10_000
        const val OVERLAP_CHECK_INTERVAL = 7
        const val CAP_CHECKPOINT_SEED = 77
        const val CAP_CHECKPOINT_EXTRA = 40
    }
}

private enum class Profile {
    MIXED,
    SETS_AND_SCHEDULES,
    SESSIONS_AND_FACTS,
    CAPS,
    WINDOWS,
    BUDGETS,
}

/** Random valid-looking histories over every kind, with small pools so that keys collide and caps are reached. */
private class HistoryGenerator(
    private val random: Random,
    private val profile: Profile,
) {
    private val sets = listOf(PauseSetId.FIRST) + (1..SET_POOL).map { index -> checkNotNull(PauseSetId.of(testIdentifier(SET_ID_BASE + index))) }
    private val schedules = (1..SCHEDULE_POOL).map { index -> ScheduleSyncId(testIdentifier(SCHEDULE_ID_BASE + index)) }
    private val sessions = (1..SESSION_POOL).map { index -> SessionId(testIdentifier(SESSION_ID_BASE + index)) }
    private val policies = listOf("Focus", "Work").map { name -> checkNotNull(ApplicationPolicyName.restore(name)) }
    private var nextId = 1
    private val opened = mutableListOf<Int>()

    fun generate(): List<SyncOperation> {
        val authors = (1..random.nextInt(1, MAX_AUTHORS + 1)).map { index -> AUTHOR_BASE + index }
        val sequences = authors.associateWith { 0L }.toMutableMap()
        val count = random.nextInt(MIN_OPERATIONS, MAX_OPERATIONS)
        return List(count) {
            val author = authors.random(random)
            val sequence = sequences.getValue(author) + 1
            sequences[author] = sequence
            val payload = when {
                sequence == 1L && random.nextInt(INVALID_REGISTRATION_ODDS) != 0 -> SyncOperationPayload.AuthorRegister
                random.nextInt(LATE_REGISTER_ODDS) == 0 -> SyncOperationPayload.AuthorRegister
                else -> payload()
            }
            operation(nextId++, author, sequence, payload, physical = random.nextLong(1, CLOCK_RANGE), logical = random.nextInt(0, 3))
        }
    }

    private fun payload(): SyncOperationPayload {
        val kinds = when (profile) {
            Profile.MIXED -> 14
            Profile.SETS_AND_SCHEDULES -> 6
            Profile.SESSIONS_AND_FACTS -> 8
            Profile.CAPS -> 8
            Profile.WINDOWS -> 6
            Profile.BUDGETS -> 9
        }
        val choice = random.nextInt(kinds)
        return when (profile) {
            Profile.MIXED -> mixed(choice)
            Profile.SETS_AND_SCHEDULES -> setsAndSchedules(choice)
            Profile.SESSIONS_AND_FACTS -> sessionsAndFacts(choice)
            Profile.CAPS -> caps(choice)
            Profile.WINDOWS -> windows(choice)
            Profile.BUDGETS -> budgets(choice)
        }
    }

    /** Rules and limits racing in one register, windows of one key in two forms over two dates, and closes. */
    private fun budgets(choice: Int): SyncOperationPayload {
        val setId = if (random.nextBoolean()) PauseSetId.FIRST else sets[1]
        val website = if (random.nextBoolean()) domain(0) else checkNotNull(ExactDomain.restore("www.d0.example"))
        return when (choice) {
            0 -> {
                SyncOperationPayload.DomainPresent(website, setId)
            }

            1 -> {
                SyncOperationPayload.DomainAbsent(website, setId)
            }

            2 -> {
                SyncOperationPayload.SetDomainWindow(setId, website, window())
            }

            3 -> {
                SyncOperationPayload.SetDomainBudget(setId, website, if (random.nextInt(4) == 0) null else DailyLimit.ALL.random(random))
            }

            4, 5, 6 -> {
                opened += nextId
                SyncOperationPayload.BudgetWindowOpen(website, 0, random.nextInt(2), random.nextInt(1, 16), DailyLimit.ALL.take(2).random(random))
            }

            else -> {
                val named = if (opened.isEmpty() || random.nextInt(4) == 0) WAITING_WINDOW else opened.random(random)
                SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(named)))
            }
        }
    }

    /** Puts of more sets and schedules than the caps allow, with a rare removal that frees a slot. */
    private fun caps(choice: Int): SyncOperationPayload {
        return when (choice) {
            0, 1, 2 -> SyncOperationPayload.PauseSetPut(set(), "Set ${random.nextInt(3)}")
            3, 4, 5 -> schedulePut()
            6 -> if (random.nextBoolean()) SyncOperationPayload.PauseSetDefault(set()) else SyncOperationPayload.ScheduleSkip(occurrence())
            else -> removal()
        }
    }

    private fun removal(): SyncOperationPayload {
        return if (random.nextBoolean()) {
            SyncOperationPayload.PauseSetRemove(set())
        } else {
            SyncOperationPayload.ScheduleRemove(schedules.random(random))
        }
    }

    /** Two websites in the first set and one other: adds, removals, and rules racing on the same keys. */
    private fun windows(choice: Int): SyncOperationPayload {
        val setId = if (random.nextBoolean()) PauseSetId.FIRST else sets[1]
        val website = domain(random.nextInt(2))
        return when (choice) {
            0 -> SyncOperationPayload.PauseSetPut(sets[1], "Work")
            1, 2 -> SyncOperationPayload.DomainPresent(website, setId)
            3 -> SyncOperationPayload.DomainAbsent(website, setId)
            else -> SyncOperationPayload.SetDomainWindow(setId, website, window())
        }
    }

    private fun mixed(choice: Int): SyncOperationPayload {
        return when (choice) {
            0, 1 -> SyncOperationPayload.DomainPresent(domain(random.nextInt(DOMAIN_POOL)), maybeSet())
            2 -> SyncOperationPayload.DomainAbsent(domain(random.nextInt(DOMAIN_POOL)), maybeSet())
            3 -> SyncOperationPayload.SetDomainWindow(set(), domain(random.nextInt(DOMAIN_POOL)), window())
            4 -> SyncOperationPayload.ApplicationPolicyPresent(policies.random(random))
            5 -> SyncOperationPayload.ApplicationPolicyAbsent
            6 -> setsAndSchedules(random.nextInt(6))
            7, 8 -> sessionsAndFacts(random.nextInt(8))
            9 -> SyncOperationPayload.PauseSetsEnabled
            10 -> SyncOperationPayload.PauseSetDefault(set())
            11 -> optional()
            12 -> SyncOperationPayload.DomainPresent(domain(random.nextInt(DOMAIN_POOL)), set())
            else -> SyncOperationPayload.PauseSetRemove(set())
        }
    }

    private fun setsAndSchedules(choice: Int): SyncOperationPayload {
        return when (choice) {
            0, 1 -> SyncOperationPayload.PauseSetPut(set(), "Set ${random.nextInt(3)}")
            2 -> if (random.nextInt(3) == 0) SyncOperationPayload.PauseSetRemove(set()) else SyncOperationPayload.PauseSetDefault(set())
            3, 4 -> schedulePut()
            else -> SyncOperationPayload.ScheduleRemove(schedules.random(random))
        }
    }

    private fun sessionsAndFacts(choice: Int): SyncOperationPayload {
        return when (choice) {
            0, 1 -> {
                val start = random.nextLong(0, CLOCK_RANGE)
                SyncOperationPayload.SessionStart(sessions.random(random), start, start + random.nextLong(1, CLOCK_RANGE), maybeSet())
            }

            2 -> {
                SyncOperationPayload.SessionEnd(sessions.random(random))
            }

            3 -> {
                SyncOperationPayload.ScheduleSkip(occurrence())
            }

            4 -> {
                SyncOperationPayload.ScheduleOccurrenceEnd(occurrence())
            }

            5 -> {
                SyncOperationPayload.ScheduleBreak(occurrence(), random.nextLong(0, BREAK_STARTS), listOf(5, 10, 15).random(random))
            }

            6 -> {
                SyncOperationPayload.ScheduleBreakEnd(occurrence())
            }

            else -> {
                if (random.nextBoolean()) schedulePut() else SyncOperationPayload.ScheduleRemove(schedules.random(random))
            }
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
            setId = maybeSet(),
        )
    }

    private fun occurrence(): ScheduleOccurrenceRef {
        return ScheduleOccurrenceRef(schedules.take(OCCURRENCE_SCHEDULES).random(random), ScheduleDate(2026, 9, random.nextInt(1, 3)))
    }

    private fun optional(): SyncOperationPayload {
        return SyncOperationPayload.OptionalExtension(random.nextInt(128, 256), ImmutableBytes(random.nextBytes(random.nextInt(0, 4))))
    }

    private fun window(): WebsiteWindow? {
        return if (random.nextInt(4) == 0) null else WebsiteWindow.ALL.random(random)
    }

    private fun set(): PauseSetId {
        return sets.random(random)
    }

    private fun maybeSet(): PauseSetId? {
        return if (random.nextInt(3) == 0) null else set()
    }

    private companion object {
        const val MAX_AUTHORS = 4
        const val MIN_OPERATIONS = 8
        const val MAX_OPERATIONS = 70
        const val CLOCK_RANGE = 40L
        const val BREAK_STARTS = 4L
        const val DOMAIN_POOL = 6
        const val SET_POOL = 12
        const val SCHEDULE_POOL = 12
        const val SESSION_POOL = 5
        const val OCCURRENCE_SCHEDULES = 3
        const val INVALID_REGISTRATION_ODDS = 25
        const val LATE_REGISTER_ODDS = 60
        const val AUTHOR_BASE = 10
        const val SET_ID_BASE = 100
        const val SCHEDULE_ID_BASE = 200
        const val SESSION_ID_BASE = 300
        const val WAITING_WINDOW = 9_999
    }
}

private fun domain(index: Int): ExactDomain {
    return checkNotNull(ExactDomain.restore("d$index.example"))
}

private fun operation(
    id: Int,
    author: Int,
    sequence: Long,
    payload: SyncOperationPayload,
    physical: Long = sequence,
    logical: Int = 0,
): SyncOperation {
    return SyncOperation(
        operationId = BundleId(testIdentifier(id)),
        context = testContext,
        authorId = AuthorId(testIdentifier(author)),
        publicSigningKey = testPublicKey,
        authorSequence = sequence,
        clock = HybridLogicalClock(physical, logical),
        payload = payload,
    )
}
