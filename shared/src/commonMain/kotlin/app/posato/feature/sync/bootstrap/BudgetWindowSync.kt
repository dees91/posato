package app.posato.feature.sync.bootstrap

import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.LocalMutationFailure
import app.posato.feature.sync.domain.LocalMutationResult
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.targets.data.BudgetCloseRegistrar
import app.posato.feature.targets.data.DAYS_KEPT
import app.posato.feature.targets.data.DailyBudgets
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.StoredBudgetWindow
import app.posato.feature.targets.domain.ExactDomain

/**
 * Budget windows in a sync pass (TARGETS-015): a window asked for here is authored as kind 24 under its own
 * identifier, a close as kind 25, then the workspace's windows replace the received ones in the store, and windows
 * dated before the local date minus two are deleted. A window the writer refuses never opens and counts nothing; a
 * close it refuses has nothing left to close.
 */
internal class BudgetWindowSync(
    private val store: SqlBudgetWindowStore,
    private val localDate: () -> Int,
) {
    /** Whether the pass finished; false when the writer stopped, which leaves what waits for the next pass. */
    suspend fun pass(
        writer: SyncWriter,
        workspaceId: ByteArray,
    ): Boolean {
        store.prune(localDate() - DAYS_KEPT)
        store.read().filter { window -> window.openPending || window.closePending }.forEach { window ->
            // A window asked for in another workspace stays on this device only.
            if (!window.workspaceId.contentEquals(workspaceId)) {
                store.authored(window.id)
            } else if (!author(writer, window)) {
                return false
            }
        }
        store.materialize(writer.projection().budgetWindows)
        return true
    }

    private suspend fun author(
        writer: SyncWriter,
        window: StoredBudgetWindow,
    ): Boolean {
        val opened = if (window.openPending) authorOpen(writer, window) else Refusal.NONE
        if (opened != Refusal.NONE || !window.closePending) {
            return opened != Refusal.STOPPED
        }
        val closed = writer.mutate(LocalSyncMutation.CloseBudgetWindow(BundleId(window.id))).refusal()
        if (closed != Refusal.STOPPED) {
            store.authored(window.id)
        }
        return closed != Refusal.STOPPED
    }

    private suspend fun authorOpen(
        writer: SyncWriter,
        window: StoredBudgetWindow,
    ): Refusal {
        val open = ExactDomain.restore(window.domain)?.let { domain ->
            LocalSyncMutation.OpenBudgetWindow(window.id, domain, window.startEpochMillis, window.date, window.lengthMinutes, window.appliedLimit)
        }
        val refusal = open?.let { writer.mutate(it) }.refusal()
        when (refusal) {
            // A close pressed while the opening was being authored keeps waiting for its own operation.
            Refusal.NONE -> {
                store.openAuthored(window.id)
            }

            Refusal.INVALID -> {
                store.forget(window.id)
            }

            Refusal.STOPPED -> {}
        }
        return refusal
    }
}

private enum class Refusal { NONE, INVALID, STOPPED }

private fun LocalMutationResult?.refusal(): Refusal {
    return when {
        this == null -> Refusal.INVALID
        this is LocalMutationResult.Success -> Refusal.NONE
        (this as LocalMutationResult.Failure).reason == LocalMutationFailure.INVALID_MUTATION -> Refusal.INVALID
        else -> Refusal.STOPPED
    }
}

/**
 * The daily-limit actions of an application graph: a window asked for while a workspace is linked waits to be authored
 * in it, and every window or close asks for a pass at once, so the other devices apply it soon.
 */
internal fun AppleSync.dailyBudgets(
    policies: LocalTargetPolicyStore,
    windows: SqlBudgetWindowStore,
    zone: ScheduleZone,
    clock: SessionClock,
    closes: BudgetCloseRegistrar,
): DailyBudgets {
    return DailyBudgets(
        policies,
        windows,
        zone,
        clock::currentEpochMillis,
        workspaceId = { (captureWorkspace() as? BootstrapStoreResult.Success)?.value?.context?.workspaceId?.value?.copyBytes() },
        onChanged = ::syncNow,
        reserveClose = closes::register,
    )
}
