package app.posato.feature.targets.data

import app.posato.core.database.PosatoDatabase
import app.posato.feature.enforcement.BudgetStatus
import app.posato.feature.enforcement.WebsiteBudget
import app.posato.feature.schedules.domain.OffsetScheduleZone
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import app.posato.feature.targets.domain.LocalPauseSet
import app.posato.feature.targets.domain.PauseSets
import app.posato.feature.targets.domain.WebsiteWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The application's daily-limit actions (TARGETS-015). Failure modes: a window opens when Session says none can, is
 * longer than what is left, is dated by UTC instead of the device's date, starts at a time other than the press,
 * is not tied to the linked workspace so it is never authored, a close reaches a window that is not open, or a
 * window is spent although the device could not register its close (the iPhone's close-before-open gate).
 */
class DailyBudgetsTest {
    private val news = checkNotNull(ExactDomain.restore("news.example"))
    private val half = checkNotNull(DailyLimit.of(30))
    private val hourly = checkNotNull(WebsiteWindow.of(60, 5))
    private val workspace = ByteArray(16) { 9 }

    /** Two hours ahead of UTC, so 23:00 UTC is already the next local date. */
    private val zone = OffsetScheduleZone { 2 * 3_600_000L }

    private fun budget(status: BudgetStatus): WebsiteBudget {
        return WebsiteBudget(NEWS, NEWS, half, status)
    }

    @Test
    fun `given a website with a rule when a limit is set and cleared then the rule is replaced and the limit removed`() = runTest {
        withBudgets("daily-budgets-limit.db") { budgets, policies, _ ->
            val sets = checkNotNull(PauseSets.of(listOf(LocalPauseSet(PauseSetId.FIRST, null, listOf(news), windows = mapOf(news to hourly))), null))
            assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(policies.replaceSets(policies.state().revision, sets))

            assertEquals(DailyLimitSave.SAVED, budgets.setLimit(PauseSetId.FIRST, NEWS, half))
            assertEquals(mapOf(news to half), policies.state().sets.sets.single().budgets)
            assertEquals(emptyMap(), policies.state().sets.sets.single().windows)
            assertEquals(DailyLimitSave.UNCHANGED, budgets.setLimit(PauseSetId.FIRST, NEWS, half))

            assertEquals(DailyLimitSave.SAVED, budgets.setLimit(PauseSetId.FIRST, NEWS, null))
            assertEquals(emptyMap(), policies.state().sets.sets.single().budgets)
            assertEquals(DailyLimitSave.UNCHANGED, budgets.setLimit(PauseSetId.FIRST, "absent.example", half))
        }
    }

    @Test
    fun `given minutes left when a window is asked for then it starts at the press on the local date under the linked workspace`() = runTest {
        withBudgets("daily-budgets-open.db") { budgets, _, windows ->
            val opened = assertIs<BudgetOpenResult.Opened>(budgets.open(budget(BudgetStatus.MinutesLeft(12)), askedMinutes = null))

            val stored = windows.read().single()
            assertEquals(opened.windowId, stored.id)
            assertEquals(NOW + 12 * MINUTE, opened.untilEpochMillis)
            assertEquals(
                listOf(NOW, (DATE + 1).toLong(), 12L, 30L),
                listOf(stored.startEpochMillis, stored.date.toLong(), stored.lengthMinutes.toLong(), stored.appliedLimit.minutes.toLong()),
            )
            assertEquals(true, stored.openPending)
            assertEquals(true, stored.workspaceId.contentEquals(workspace))
        }
    }

    @Test
    fun `given a status that cannot open or a length that does not fit when a window is asked for then nothing is stored`() = runTest {
        withBudgets("daily-budgets-refused.db") { budgets, _, windows ->
            listOf(
                budget(BudgetStatus.CannotOpenNow(30)) to 5,
                budget(BudgetStatus.UsedUp) to 5,
                budget(BudgetStatus.OpenUntil(NOW + MINUTE, 20)) to 5,
                budget(BudgetStatus.MinutesLeft(12)) to 15,
            ).forEach { (budget, asked) ->
                assertEquals(BudgetOpenResult.Refused, budgets.open(budget, asked))
            }
            assertEquals(emptyList(), windows.read())
        }
    }

    @Test
    fun `given a close that cannot be registered when a window is asked for then it is refused and nothing is spent`() = runTest {
        val asked = mutableListOf<Long>()
        val refusing: suspend (Long) -> Boolean = { close ->
            asked += close
            false
        }
        withBudgets("daily-budgets-close-refused.db", reserveClose = refusing) { budgets, _, windows ->
            assertEquals(BudgetOpenResult.Refused, budgets.open(budget(BudgetStatus.MinutesLeft(30)), askedMinutes = 10))

            assertEquals(listOf(NOW + 10 * MINUTE), asked)
            assertEquals(emptyList(), windows.read())
        }
    }

    @Test
    fun `given a close registered when a window is asked for then the close is registered at its end before it is stored`() = runTest {
        var storedAtReservation = -1
        lateinit var store: SqlBudgetWindowStore
        withBudgets(
            "daily-budgets-close-first.db",
            reserveClose = { close ->
                storedAtReservation = store.read().size
                close == NOW + 5 * MINUTE
            },
        ) { budgets, _, windows ->
            store = windows
            assertIs<BudgetOpenResult.Opened>(budgets.open(budget(BudgetStatus.MinutesLeft(30)), askedMinutes = 5))

            assertEquals(0, storedAtReservation)
            assertEquals(1, windows.read().size)
        }
    }

    @Test
    fun `given an open window and an unknown one when closed then only the open one closes`() = runTest {
        withBudgets("daily-budgets-close.db") { budgets, _, windows ->
            val opened = assertIs<BudgetOpenResult.Opened>(budgets.open(budget(BudgetStatus.MinutesLeft(30)), askedMinutes = 5))

            assertEquals(false, budgets.close(testIdentifier(999)))
            assertEquals(true, budgets.close(opened.windowId))
            assertEquals(false, budgets.close(opened.windowId))
            assertEquals(listOf(true), windows.read().map(StoredBudgetWindow::closed))
        }
    }

    /** ADR 0006 TARGETS-015 amendment, **Pruning**: a device without a workspace deletes windows dated before its date minus 2. */
    @Test
    fun `given a window asked for without a workspace when two local days pass then it is kept and on the third it is deleted`() = runTest {
        var now = NOW
        withBudgets("daily-budgets-prune.db", clock = { now }, workspace = null) { budgets, _, windows ->
            assertIs<BudgetOpenResult.Opened>(budgets.open(budget(BudgetStatus.MinutesLeft(30)), askedMinutes = 5))

            now += 2 * DAY
            assertEquals(1, budgets.windows().size)
            now += DAY
            assertEquals(emptyList(), budgets.windows())
            assertEquals(emptyList(), windows.read())
        }
    }

    private suspend fun SqlLocalTargetPolicyStore.state(): LocalTargetPolicyState {
        return assertIs<LocalPolicyResult.Success<LocalTargetPolicyState>>(read()).value
    }

    private suspend fun withBudgets(
        name: String,
        reserveClose: suspend (Long) -> Boolean = { true },
        clock: () -> Long = { NOW },
        workspace: ByteArray? = this.workspace,
        block: suspend (DailyBudgets, SqlLocalTargetPolicyStore, SqlBudgetWindowStore) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val policies = SqlLocalTargetPolicyStore(database, Dispatchers.Default)
            val windows = SqlBudgetWindowStore(database, Dispatchers.Default)
            block(DailyBudgets(policies, windows, zone, clock, workspaceId = { workspace }, reserveClose = reserveClose), policies, windows)
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private companion object {
        const val NEWS: String = "news.example"
        const val MINUTE: Long = 60_000L
        const val DAY: Long = 86_400_000L
        const val DATE: Int = 20_833
        const val NOW: Long = DATE * DAY + 23 * 3_600_000L
    }
}
