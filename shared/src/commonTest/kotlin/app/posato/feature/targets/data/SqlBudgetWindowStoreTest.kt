package app.posato.feature.targets.data

import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.testIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The budget windows a device keeps (TARGETS-015). Failure modes: a local-only device admits a window over its
 * limit, a closed window opens again after a restart, a window asked for on a linked device is lost before it is
 * authored or authored twice, a received window does not count here, or windows are kept past two days.
 */
class SqlBudgetWindowStoreTest {
    private val half = checkNotNull(DailyLimit.of(30))
    private val workspace = ByteArray(16) { 9 }

    private fun asked(
        id: Int,
        length: Int,
        date: Int = DATE,
        workspaceId: ByteArray? = null,
    ): StoredBudgetWindow {
        return StoredBudgetWindow(testIdentifier(id), "www.$NEWS", START + id * MINUTE, date, length, half, workspaceId = workspaceId)
    }

    @Test
    fun `given windows asked for on a device without a workspace when read then admission counts every earlier window and closes persist`() =
        runTest {
            withStore("budget-windows-local.db") { store ->
                listOf(asked(1, 10), asked(2, 15), asked(3, 10), asked(4, 5)).forEach { window -> store.open(window) }
                store.close(testIdentifier(1), workspaceId = null)

                val windows = store.read().admitted()

                assertEquals(listOf(true, true, false, false), windows.map(BudgetWindow::admitted))
                assertEquals(listOf(true, false, false, false), windows.map(BudgetWindow::closed))
                assertEquals(setOf(NEWS), windows.mapTo(mutableSetOf(), BudgetWindow::key))
            }
        }

    @Test
    fun `given windows dated before the cut when pruned then only they are deleted`() = runTest {
        withStore("budget-windows-prune.db") { store ->
            store.open(asked(1, 5, date = DATE - 3))
            store.open(asked(2, 5, date = DATE - 2))

            store.prune(firstKeptDate = DATE - 2)

            assertEquals(listOf(testIdentifier(2)), store.read().map(StoredBudgetWindow::id))
        }
    }

    @Test
    fun `given a window asked for on a linked device when the workspace windows arrive then it is authored once and ordered by them`() = runTest {
        withStore("budget-windows-linked.db") { store ->
            store.open(asked(1, 10, workspaceId = workspace))
            store.open(asked(2, 10, workspaceId = workspace))
            assertEquals(listOf(testIdentifier(1), testIdentifier(2)), store.read().filter { it.openPending }.map(StoredBudgetWindow::id))

            val remote = BudgetWindow(testIdentifier(9), NEWS, START, DATE, 15, 30, admitted = true, closed = false)
            val authored = BudgetWindow(testIdentifier(1), NEWS, START + MINUTE, DATE, 10, 30, admitted = true, closed = true)
            store.materialize(listOf(remote, authored))

            val read = store.read()
            assertEquals(listOf(testIdentifier(9), testIdentifier(1), testIdentifier(2)), read.map(StoredBudgetWindow::id))
            assertEquals(listOf(false, false, true), read.map(StoredBudgetWindow::openPending))
            assertEquals(true, read[1].closed)
            assertEquals(listOf(true, true, false), read.admitted().map(BudgetWindow::admitted))

            store.materialize(listOf(authored))
            assertEquals(listOf(testIdentifier(1), testIdentifier(2)), store.read().map(StoredBudgetWindow::id))
        }
    }

    @Test
    fun `given an open window closed on a linked device when read then the close waits to be authored`() = runTest {
        withStore("budget-windows-close.db") { store ->
            store.open(asked(1, 10, workspaceId = workspace))
            store.materialize(listOf(BudgetWindow(testIdentifier(1), NEWS, START + MINUTE, DATE, 10, 30, admitted = true, closed = false)))

            store.close(testIdentifier(1), workspaceId = null)

            assertEquals(listOf(true), store.read().map(StoredBudgetWindow::closePending))
            store.authored(testIdentifier(1))
            assertEquals(listOf(false), store.read().map(StoredBudgetWindow::closePending))
            assertEquals(listOf(true), store.read().map(StoredBudgetWindow::closed))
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
        const val START: Long = DATE * 86_400_000L + 9 * 3_600_000L
    }
}
