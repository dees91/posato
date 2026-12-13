package app.posato.feature.targets.data

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.posato.core.database.LocalExactDomainPolicyQueries
import app.posato.core.database.PosatoDatabase
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.targets.domain.BudgetWindow
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.admitBudgetWindows
import app.posato.feature.targets.domain.websiteKey
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * One budget window this device keeps: asked for here or received from the workspace. [workspaceId] names the
 * workspace a window asked for here waits to be authored in; [openPending] and [closePending] say what waits.
 */
internal data class StoredBudgetWindow(
    val id: SyncIdentifier,
    val domain: String,
    val startEpochMillis: Long,
    val date: Int,
    val lengthMinutes: Int,
    val appliedLimit: DailyLimit,
    val closed: Boolean = false,
    val workspaceId: ByteArray? = null,
    val openPending: Boolean = workspaceId != null,
    val closePending: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        return other is StoredBudgetWindow &&
            id == other.id &&
            domain == other.domain &&
            startEpochMillis == other.startEpochMillis &&
            date == other.date &&
            lengthMinutes == other.lengthMinutes &&
            appliedLimit == other.appliedLimit &&
            closed == other.closed &&
            workspaceId.contentEquals(other.workspaceId) &&
            openPending == other.openPending &&
            closePending == other.closePending
    }

    override fun hashCode(): Int {
        return 31 * id.hashCode() + startEpochMillis.hashCode()
    }

    override fun toString(): String {
        return "StoredBudgetWindow(redacted)"
    }
}

/** The stored windows in the order they are kept, the workspace's first, as windows that admission has decided. */
internal fun List<StoredBudgetWindow>.admitted(): List<BudgetWindow> {
    return admitBudgetWindows(
        map { window ->
            BudgetWindow(
                window.id,
                websiteKey(window.domain),
                window.startEpochMillis,
                window.date,
                window.lengthMinutes,
                window.appliedLimit.minutes,
                admitted = false,
                closed = window.closed,
            )
        },
    )
}

/**
 * The budget windows of this device (TARGETS-015): the workspace's in its total order, then those asked for here
 * and not yet received back, in the order they were asked for. Every change announces itself through [revision].
 */
@Inject
@SingleIn(AppScope::class)
internal class SqlBudgetWindowStore(
    private val database: PosatoDatabase,
    @Named("database") private val databaseDispatcher: CoroutineDispatcher,
) {
    private val changes = MutableStateFlow(0L)

    /** Grows at every change, so observers read again. */
    val revision: StateFlow<Long>
        get() = changes

    suspend fun read(): List<StoredBudgetWindow> {
        return read(onlyAskedHere = false)
    }

    /**
     * The windows that may have been asked for here: those that never came from the workspace or name the one they
     * waited in. A received window closed here is among them, already closed.
     */
    suspend fun askedHere(): List<StoredBudgetWindow> {
        return read(onlyAskedHere = true)
    }

    private suspend fun read(onlyAskedHere: Boolean): List<StoredBudgetWindow> {
        return withContext(databaseDispatcher) {
            val rows = database.localExactDomainPolicyQueries.selectBudgetWindows(MAX_STORED_WINDOWS).awaitAsList()
            rows.filter { row -> !onlyAskedHere || row.synced_rank == null || row.workspace_id != null }.map { row ->
                StoredBudgetWindow(
                    SyncIdentifier.fromExactBytes(row.window_id) ?: fail(LocalPolicyFailure.CORRUPTION),
                    row.canonical_domain,
                    row.start_epoch_millis,
                    row.local_date.toInt(),
                    row.length_minutes.toInt(),
                    restoreLimit(row.applied_minutes),
                    row.closed == 1L,
                    row.workspace_id,
                    row.open_pending == 1L,
                    row.close_pending == 1L,
                )
            }
        }
    }

    suspend fun open(window: StoredBudgetWindow) {
        write {
            insertBudgetWindow(
                window.id.copyBytes(),
                window.domain,
                window.startEpochMillis,
                window.date.toLong(),
                window.lengthMinutes.toLong(),
                window.appliedLimit.minutes.toLong(),
                if (window.closed) 1L else 0L,
                null,
                window.workspaceId,
                if (window.openPending) 1L else 0L,
                if (window.closePending) 1L else 0L,
            )
        }
    }

    /**
     * Closes an open window. While a workspace is linked the close waits to be authored in it: in the window's own
     * workspace when it was asked for here, else in [workspaceId], the one linked now, as for a received window.
     */
    suspend fun close(
        windowId: SyncIdentifier,
        workspaceId: ByteArray?,
    ) {
        val workspace = read().firstOrNull { window -> window.id == windowId }?.workspaceId ?: workspaceId
        write { closeBudgetWindow(workspace, if (workspace != null) 1L else 0L, windowId.copyBytes()) }
    }

    /** What waited for [windowId] was authored, or can never be. */
    suspend fun authored(windowId: SyncIdentifier) {
        write { clearBudgetWindowPending(windowId.copyBytes()) }
    }

    /** The opening of [windowId] was authored; a close that waits for it still does. */
    suspend fun openAuthored(windowId: SyncIdentifier) {
        write { clearBudgetWindowOpenPending(windowId.copyBytes()) }
    }

    /** A window the writer refused never opens and counts nothing. */
    suspend fun forget(windowId: SyncIdentifier) {
        write { deleteBudgetWindow(windowId.copyBytes()) }
    }

    /** Deletes the windows dated before [firstKeptDate], the local date minus two; a store with none stays as it is. */
    suspend fun prune(firstKeptDate: Int) {
        if (read().any { window -> window.date < firstKeptDate }) {
            write { deleteBudgetWindowsBefore(firstKeptDate.toLong()) }
        }
    }

    /**
     * Takes the workspace's [windows] in total order: each is kept at its rank, closed when either side closed it,
     * and no longer waits to be authored; a received window the workspace no longer holds is deleted.
     */
    suspend fun materialize(windows: List<BudgetWindow>) {
        val held = read().associateBy(StoredBudgetWindow::id)
        val kept = windows.mapTo(mutableSetOf(), BudgetWindow::id)
        write {
            // One delete per window rather than one NOT IN list: older SQLite binds at most 999 values.
            selectSyncedBudgetWindowIds().awaitAsList().filter { id -> SyncIdentifier.fromExactBytes(id) !in kept }.forEach { id ->
                deleteBudgetWindow(id)
            }
            windows.forEachIndexed { rank, window ->
                val closed = if (window.closed) 1L else 0L
                if (window.id in held) {
                    updateSyncedBudgetWindow(rank.toLong(), closed, window.id.copyBytes())
                } else {
                    insertBudgetWindow(
                        window.id.copyBytes(),
                        window.key,
                        window.startEpochMillis,
                        window.date.toLong(),
                        window.lengthMinutes.toLong(),
                        window.appliedMinutes.toLong(),
                        closed,
                        rank.toLong(),
                        null,
                        0L,
                        0L,
                    )
                }
            }
        }
    }

    private suspend fun write(block: suspend LocalExactDomainPolicyQueries.() -> Unit) {
        withContext(databaseDispatcher) {
            database.transaction {
                database.localExactDomainPolicyQueries.block()
            }
        }
        changes.update { it + 1 }
    }
}

/** More windows than two days of every website's limit could hold. */
private const val MAX_STORED_WINDOWS: Long = 100_000L
