package app.posato.feature.session.ui

import app.posato.core.database.PosatoDatabase
import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.DomainWindowPlan
import app.posato.feature.enforcement.PauseLimits
import app.posato.feature.enforcement.SegmentState
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.enforcement.windowSegment
import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.utc
import app.posato.feature.session.data.SqlLocalSessionStore
import app.posato.feature.session.data.SqlPartRetentionStore
import app.posato.feature.session.domain.FrozenStartSet
import app.posato.feature.session.domain.SessionRecord
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.LocalApplicationMappingsAccess
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.data.LocalApplicationMappingsSnapshot
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.TargetPolicy
import app.posato.feature.targets.domain.TargetPolicyValidationResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A manual session with daily limits (TARGETS-015), with an injected clock. Failure modes: a budgeted website
 * opens without a window, stays blocked inside an admitted one, opens inside an ignored or closed one, or a website
 * without a limit opens through another key's window.
 */
class SessionBudgetCompositionTest {
    private val start = utc(ScheduleDate(2026, 11, 2), 10 * 60)
    private val end = start + 60 * MINUTE
    private val now = start + 10 * MINUTE
    private val record = SessionRecord(SessionId(testIdentifier(21)), start, end)
    private val half = checkNotNull(DailyLimit.of(30))
    private var windows: List<BudgetWindow> = emptyList()
    private var clock: Long = now - MINUTE

    private fun targets(): SessionTargetsState {
        val policy = (TargetPolicy.fromStoredValues(listOf("mail.example", "news.example"), null) as TargetPolicyValidationResult.Success).policy
        val budgets = mapOf(checkNotNull(ExactDomain.restore("news.example")) to half)
        val sets = checkNotNull(PauseSets.of(listOf(LocalPauseSet(PauseSetId.FIRST, null, policy.domains, budgets = budgets)), null))
        val mappings = LocalApplicationMappingsLoadResult.Success(
            checkNotNull(LocalApplicationMappingsSnapshot.restore(emptyList())),
            LocalApplicationMappingsAccess.READY,
        )
        return SessionTargetsState(policy, mappings, PauseSetId.FIRST, sets)
    }

    private fun window(
        id: Int,
        key: String = "news.example",
        admitted: Boolean = true,
        closed: Boolean = false,
        start: Long = now,
        length: Int = 5,
    ): BudgetWindow {
        return BudgetWindow(testIdentifier(id), key, start, start.floorDiv(DAY).toInt(), length, 30, admitted, closed)
    }

    /**
     * The Mac page reads the remaining minutes from the request (ADR 0004 TARGETS-015 amendment); at midnight only
     * they change, so a request that compared equal would leave the page saying "used up" all the next day.
     */
    @Test
    fun `given a used up limit when midnight passes then the request carries the renewed minutes and differs`() = runTest {
        withComposition("session-budget-midnight.db") { composition ->
            windows = listOf(window(1, start = now - 60 * MINUTE, length = 15), window(2, start = now - 40 * MINUTE, length = 15))

            composition.compose(record)
            assertEquals(mapOf("news.example" to 0), composition.composed.value?.pageMinutes)

            clock = (now.floorDiv(DAY) + 1) * DAY + MINUTE

            assertEquals(true, composition.differs(record))
            assertEquals(mapOf("news.example" to 30), composition.composed.value?.pageMinutes)
        }
    }

    @Test
    fun `given a budgeted website with an admitted window when composed then only it opens and only inside the window`() = runTest {
        withComposition("session-budget-open.db") { composition ->
            windows = listOf(window(1), window(2, key = "mail.example"))

            val plans = composition.compose(record).windows

            assertEquals(listOf("news.example"), plans.map(DomainWindowPlan::domain))
            assertEquals(
                listOf(WebsiteBudget("news.example", "news.example", half, BudgetStatus.MinutesLeft(25))),
                composition.budgets.value,
                "a minute before the window, with its five minutes spent",
            )
            assertEquals(
                listOf(windowSegment(now, SegmentState.Blocked), windowSegment(now + 5 * MINUTE, SegmentState.Open)),
                plans.single().segments,
            )
        }
    }

    @Test
    fun `given only ignored or closed windows when composed then the budgeted website stays blocked`() = runTest {
        withComposition("session-budget-blocked.db") { composition ->
            windows = listOf(window(1, admitted = false), window(2, closed = true))

            assertEquals(emptyList(), composition.compose(record).windows)
        }
    }

    private suspend fun withComposition(
        name: String,
        block: suspend (SessionComposition) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            SqlLocalSessionStore(database, Dispatchers.Default)
                .start(record.sessionId, start, end, start, FrozenStartSet(persistentListOf(), 0))
            val composition = SessionComposition(
                SqlPartRetentionStore(database, Dispatchers.Default),
                PauseLimits.MAC,
                { targets() },
                budgetWindows = { windows },
                clock = { clock },
            )
            block(composition)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private companion object {
        const val MINUTE: Long = 60_000L
        const val DAY: Long = 86_400_000L
    }
}
