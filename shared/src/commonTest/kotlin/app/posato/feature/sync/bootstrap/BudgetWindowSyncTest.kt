package app.posato.feature.sync.bootstrap

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.domain.OffsetScheduleZone
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.domain.FakeSyncReplicaStore
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.domain.OpenSyncWriterResult
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.snapshot
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.DailyBudgets
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.SqlLocalTargetPolicyStore
import app.posato.feature.targets.data.StoredBudgetWindow
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Budget windows between a linked device and the workspace (ADR 0006 TARGETS-015 amendment). Failure modes: a
 * window asked for here is never authored or is authored under another identifier, so the device that asked and
 * the others name different windows; a close is lost; a refused window keeps counting; or windows of the workspace
 * never reach the device's store.
 */
class BudgetWindowSyncTest {
    private val half = checkNotNull(DailyLimit.of(30))
    private val workspaceId = testContext.workspaceId.value.copyBytes()
    private var now = NOW

    private suspend fun openWriter(afterLocalCommit: suspend () -> Unit = {}): SyncWriter {
        val replica = FakeSyncReplicaStore(snapshot(), afterLocalCommit = afterLocalCommit)
        return assertIs<OpenSyncWriterResult.Success>(
            SyncOperationCore(replica, FakeSyncCryptoProvider(), SyncWallClock { NOW }).open(testContext, transportKey()),
        ).writer
    }

    private fun asked(
        id: Int,
        length: Int = 10,
        workspace: ByteArray? = workspaceId,
        date: Int = DATE,
    ): StoredBudgetWindow {
        return StoredBudgetWindow(testIdentifier(id), NEWS, NOW - MINUTE, date, length, half, workspaceId = workspace)
    }

    @Test
    fun `given windows asked for here when a pass runs then each is authored under its own identifier and stored as received`() = runTest {
        withStore("budget-sync-open.db") { store, _ ->
            val writer = openWriter()
            store.open(asked(500))
            store.open(asked(501, date = DATE + 5))

            assertTrue(BudgetWindowSync(store) { DATE }.pass(writer, workspaceId))

            assertEquals(listOf(testIdentifier(500)), writer.projection().budgetWindows.map { it.id })
            val stored = store.read()
            assertEquals(listOf(testIdentifier(500)), stored.map(StoredBudgetWindow::id))
            assertEquals(listOf(false), stored.map(StoredBudgetWindow::openPending))
        }
    }

    @Test
    fun `given an open window closed here when a pass runs then the close is authored and the window is closed everywhere`() = runTest {
        withStore("budget-sync-close.db") { store, _ ->
            val writer = openWriter()
            val sync = BudgetWindowSync(store) { DATE }
            store.open(asked(500))
            sync.pass(writer, workspaceId)

            store.close(testIdentifier(500), workspaceId)
            sync.pass(writer, workspaceId)

            assertEquals(listOf(true), writer.projection().budgetWindows.map { it.closed })
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::closePending))
        }
    }

    @Test
    fun `given Close now pressed while the opening is being authored when the next pass runs then the close is authored`() = runTest {
        withStore("budget-sync-close-race.db") { store, _ ->
            val writer = openWriter(afterLocalCommit = { store.close(testIdentifier(500), workspaceId) })
            val sync = BudgetWindowSync(store) { DATE }
            store.open(asked(500))

            sync.pass(writer, workspaceId)
            sync.pass(writer, workspaceId)

            assertEquals(listOf(true), writer.projection().budgetWindows.map { it.closed })
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::closePending))
        }
    }

    @Test
    fun `given an open window received from another device when Close now is pressed here then the pass authors its close`() = runTest {
        withStore("budget-sync-received-close.db") { store, budgets ->
            val writer = openWriter()
            val sync = BudgetWindowSync(store) { DATE }
            val received = asked(500)
            writer.mutate(
                LocalSyncMutation.OpenBudgetWindow(received.id, checkNotNull(ExactDomain.restore(NEWS)), received.startEpochMillis, DATE, 10, half),
            )
            sync.pass(writer, workspaceId)

            assertTrue(budgets.closeWebsite(NEWS))
            assertTrue(sync.pass(writer, workspaceId))

            assertEquals(listOf(true), writer.projection().budgetWindows.map { it.closed })
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::closePending))
        }
    }

    @Test
    fun `given windows of another workspace and of an old date when a pass runs then they are neither authored nor kept past the cut`() = runTest {
        withStore("budget-sync-other.db") { store, _ ->
            val writer = openWriter()
            store.open(asked(500, workspace = ByteArray(16) { 3 }))
            store.open(asked(501, workspace = null, date = DATE - 3))

            BudgetWindowSync(store) { DATE }.pass(writer, workspaceId)

            assertEquals(emptyList(), writer.projection().budgetWindows)
            assertEquals(listOf(testIdentifier(500)), store.read().map(StoredBudgetWindow::id))
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::openPending))
        }
    }

    @Test
    fun `given a window asked for here and one received when read after a pass then only the first counts as asked here`() = runTest {
        withStore("budget-sync-asked-here.db") { store, budgets ->
            val writer = openWriter()
            val received = asked(501)
            writer.mutate(
                LocalSyncMutation.OpenBudgetWindow(received.id, checkNotNull(ExactDomain.restore(NEWS)), received.startEpochMillis, DATE, 10, half),
            )
            store.open(asked(500))
            BudgetWindowSync(store) { DATE }.pass(writer, workspaceId)

            assertEquals(listOf(testIdentifier(500)), budgets.askedHere().map { asked -> asked.window.id })
        }
    }

    @Test
    fun `given a window asked for here that another device extends when read after its own end then it lasts until the later end`() = runTest {
        withStore("budget-sync-asked-here-extended.db") { store, budgets ->
            val writer = openWriter()
            store.open(asked(500))
            writer.mutate(
                LocalSyncMutation.OpenBudgetWindow(testIdentifier(501), checkNotNull(ExactDomain.restore(NEWS)), NOW, DATE, 15, half),
            )
            BudgetWindowSync(store) { DATE }.pass(writer, workspaceId)
            now = NOW + 10 * MINUTE

            assertEquals(listOf(testIdentifier(500) to NOW + 15 * MINUTE), budgets.askedHere().map { it.window.id to it.untilEpochMillis })
            // Closed while Posato did not run: the notice may still wait in the system, so it is found to be withdrawn.
            budgets.closeWebsite(NEWS)
            assertTrue(budgets.askedHere().any { it.window.id == testIdentifier(500) })

            now = NOW + 15 * MINUTE
            assertEquals(emptyList(), budgets.askedHere())
        }
    }

    @Test
    fun `given no window change when the local date passes retention then the kept window is deleted`() = runTest {
        withStore("budget-date-rollover.db") { store, budgets ->
            store.open(asked(500, workspace = null))

            budgets.current().first { windows ->
                if (windows.isNotEmpty()) now = NOW + 3 * DAY
                windows.isEmpty()
            }

            assertEquals(emptyList(), store.read())
        }
    }

    private suspend fun withStore(
        name: String,
        block: suspend (SqlBudgetWindowStore, DailyBudgets) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            val database = PosatoDatabase(driver)
            val store = SqlBudgetWindowStore(database, Dispatchers.Default)
            val policies = SqlLocalTargetPolicyStore(database, Dispatchers.Default)
            block(store, DailyBudgets(policies, store, OffsetScheduleZone { 0L }, clock = { now }, workspaceId = { workspaceId }))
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
        const val NOW: Long = DATE * 86_400_000L + 9 * 3_600_000L
    }
}
