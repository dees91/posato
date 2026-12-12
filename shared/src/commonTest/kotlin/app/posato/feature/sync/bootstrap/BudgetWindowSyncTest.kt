package app.posato.feature.sync.bootstrap

import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.FakeSyncCryptoProvider
import app.posato.feature.sync.domain.FakeSyncReplicaStore
import app.posato.feature.sync.domain.OpenSyncWriterResult
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.snapshot
import app.posato.feature.sync.domain.transportKey
import app.posato.feature.sync.testContext
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.StoredBudgetWindow
import app.posato.feature.targets.data.createLocalPolicyTestDatabase
import app.posato.feature.targets.domain.DailyLimit
import kotlinx.coroutines.Dispatchers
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

    private suspend fun openWriter(): SyncWriter {
        return assertIs<OpenSyncWriterResult.Success>(
            SyncOperationCore(FakeSyncReplicaStore(snapshot()), FakeSyncCryptoProvider(), SyncWallClock { NOW }).open(testContext, transportKey()),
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
        withStore("budget-sync-open.db") { store ->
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
        withStore("budget-sync-close.db") { store ->
            val writer = openWriter()
            val sync = BudgetWindowSync(store) { DATE }
            store.open(asked(500))
            sync.pass(writer, workspaceId)

            store.close(testIdentifier(500))
            sync.pass(writer, workspaceId)

            assertEquals(listOf(true), writer.projection().budgetWindows.map { it.closed })
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::closePending))
        }
    }

    @Test
    fun `given windows of another workspace and of an old date when a pass runs then they are neither authored nor kept past the cut`() = runTest {
        withStore("budget-sync-other.db") { store ->
            val writer = openWriter()
            store.open(asked(500, workspace = ByteArray(16) { 3 }))
            store.open(asked(501, workspace = null, date = DATE - 3))

            BudgetWindowSync(store) { DATE }.pass(writer, workspaceId)

            assertEquals(emptyList(), writer.projection().budgetWindows)
            assertEquals(listOf(testIdentifier(500)), store.read().map(StoredBudgetWindow::id))
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::openPending))
        }
    }

    private suspend fun withStore(
        name: String,
        block: suspend (SqlBudgetWindowStore) -> Unit,
    ) {
        val testDatabase = createLocalPolicyTestDatabase(name)
        val driver = testDatabase.openDriver()
        try {
            block(SqlBudgetWindowStore(PosatoDatabase(driver), Dispatchers.Default))
        } finally {
            driver.close()
            testDatabase.delete()
        }
    }

    private companion object {
        const val NEWS: String = "news.example"
        const val MINUTE: Long = 60_000L
        const val DATE: Int = 20_833
        const val NOW: Long = DATE * 86_400_000L + 9 * 3_600_000L
    }
}
