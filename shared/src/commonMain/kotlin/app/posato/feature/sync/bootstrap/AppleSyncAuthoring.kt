package app.posato.feature.sync.bootstrap

import app.posato.feature.sync.domain.LocalMutationResult
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.domain.PauseSetStatus
import app.posato.feature.sync.domain.SyncProjection
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.targets.data.LocalPolicyFailure
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalPolicySyncStore
import app.posato.feature.targets.data.setIdOf
import app.posato.feature.targets.domain.SequencedPolicyIntent
import app.posato.feature.targets.domain.StoredPolicyIntent
import kotlinx.coroutines.CancellationException

internal sealed interface DrainStep {
    data object Continue : DrainStep

    data class Halt(
        val ok: Boolean
    ) : DrainStep
}

internal class AppleSyncAuthoring(
    private val bootstrap: BootstrapStore,
    private val intents: LocalPolicySyncStore,
    private val publish: (SyncStatus) -> Unit,
) {
    suspend fun captureWorkspace(): BootstrapStoreResult<EstablishedWorkspace?> {
        return when (val read = bootstrap.read()) {
            is BootstrapStoreResult.Failure -> read
            is BootstrapStoreResult.Success -> BootstrapStoreResult.Success((read.value as? BootstrapState.Established)?.workspace)
        }
    }

    /**
     * Authors this device's queued changes. Set removals wait for [setRemovals], which the policy phase runs
     * after schedules have moved away from the set.
     */
    suspend fun drain(
        writer: SyncWriter,
        setRemovals: Boolean = false,
    ): Boolean {
        return when (val captured = captureWorkspace()) {
            is BootstrapStoreResult.Failure -> fail()
            is BootstrapStoreResult.Success -> drainEstablished(writer, captured.value, setRemovals)
        }
    }

    private suspend fun drainEstablished(
        writer: SyncWriter,
        workspace: EstablishedWorkspace?,
        setRemovals: Boolean,
    ): Boolean {
        if (workspace == null) {
            return clearOrFail()
        }
        val workspaceId = workspace.context.workspaceId.value.copyBytes()
        var step: DrainStep = DrainStep.Continue
        while (step is DrainStep.Continue) {
            step = nextStep(writer, workspaceId, setRemovals)
        }
        return (step as DrainStep.Halt).ok
    }

    private suspend fun nextStep(
        writer: SyncWriter,
        workspaceId: ByteArray,
        setRemovals: Boolean,
    ): DrainStep {
        return when (val read = intents.readIntents()) {
            is LocalPolicyResult.Failure -> DrainStep.Halt(failWith(read.reason))

            is LocalPolicyResult.Success -> stepForRow(
                writer,
                workspaceId,
                read.value.filter { row ->
                    (row.intent is StoredPolicyIntent.RemoveSet) ==
                        setRemovals
                },
            )
        }
    }

    private suspend fun stepForRow(
        writer: SyncWriter,
        workspaceId: ByteArray,
        rows: List<SequencedPolicyIntent>,
    ): DrainStep {
        val row = rows.firstOrNull()
        return if (row == null) {
            DrainStep.Halt(true)
        } else if (!row.workspaceId.contentEquals(workspaceId)) {
            discard(row.sequence)
        } else if (isSkipped(writer, row)) {
            discard(row.sequence)
        } else {
            author(writer, row)
        }
    }

    private suspend fun discard(sequence: Long): DrainStep {
        return if (intents.deleteIntent(sequence) is LocalPolicyResult.Failure) {
            DrainStep.Halt(fail())
        } else {
            DrainStep.Continue
        }
    }

    private suspend fun author(
        writer: SyncWriter,
        row: SequencedPolicyIntent,
    ): DrainStep {
        return try {
            authorOnce(writer, row)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            DrainStep.Halt(fail())
        }
    }

    private suspend fun authorOnce(
        writer: SyncWriter,
        row: SequencedPolicyIntent,
    ): DrainStep {
        val mutation = when (val intent = row.intent) {
            is StoredPolicyIntent.PresentDomain -> LocalSyncMutation.PresentDomain(intent.domain, intent.setId)
            is StoredPolicyIntent.RemoveDomain -> LocalSyncMutation.RemoveDomain(intent.domain, intent.setId)
            is StoredPolicyIntent.PutSet -> LocalSyncMutation.PutPauseSet(intent.setId, intent.name)
            is StoredPolicyIntent.RemoveSet -> LocalSyncMutation.RemovePauseSet(intent.setId)
            is StoredPolicyIntent.ChooseDefault -> LocalSyncMutation.ChoosePauseSetDefault(intent.setId)
            is StoredPolicyIntent.SetWindow -> LocalSyncMutation.SetDomainWindow(intent.domain, intent.setId, intent.window)
            is StoredPolicyIntent.SetBudget -> LocalSyncMutation.SetDomainBudget(intent.domain, intent.setId, intent.limit)
        }
        if (writer.mutate(mutation) is LocalMutationResult.Failure) {
            return DrainStep.Halt(fail())
        }
        publish(SyncStatus.PENDING)
        return discard(row.sequence)
    }

    private suspend fun clearOrFail(): Boolean {
        return when (intents.clearIntents()) {
            is LocalPolicyResult.Success -> true
            is LocalPolicyResult.Failure -> fail()
        }
    }

    private fun failWith(reason: LocalPolicyFailure): Boolean {
        publish(reason.toSyncStatus())
        return false
    }

    private fun fail(): Boolean {
        publish(SyncStatus.ACTION_REQUIRED)
        return false
    }
}

private fun isSkipped(
    writer: SyncWriter,
    row: SequencedPolicyIntent,
): Boolean {
    val projection = writer.projection()
    val intent = row.intent
    // A change to a set another device removed can never apply, so it is discarded rather than authored.
    val status = projection.pauseSetStatus(intent.setIdOf())
    if (status == PauseSetStatus.REMOVED) {
        return true
    }
    // Only a live set shows its websites; a refused or not yet received set shows none, so its changes are
    // authored and apply once it becomes live.
    val live = status == PauseSetStatus.LIVE
    return when (intent) {
        is StoredPolicyIntent.PresentDomain -> {
            live && intent.domain in projection.pauseSetDomains(intent.setId)
        }

        is StoredPolicyIntent.RemoveDomain -> {
            live && intent.domain !in projection.pauseSetDomains(intent.setId)
        }

        is StoredPolicyIntent.PutSet -> {
            projection.pauseSets.any { set -> set.setId == intent.setId && set.name == intent.name }
        }

        is StoredPolicyIntent.RemoveSet -> {
            false
        }

        is StoredPolicyIntent.ChooseDefault -> {
            projection.defaultPauseSetId == intent.setId
        }

        is StoredPolicyIntent.SetWindow,
        is StoredPolicyIntent.SetBudget -> {
            isRuleSkipped(projection, intent)
        }
    }
}

/**
 * The writer authors a rule or a limit only for a website in a live set; one that can never apply is discarded. A
 * limit shares the rule's register, so one already projected, or a clearing of a kind not projected, authors nothing.
 */
private fun isRuleSkipped(
    projection: SyncProjection,
    intent: StoredPolicyIntent,
): Boolean {
    val set = projection.pauseSets.firstOrNull { live -> live.setId == intent.setIdOf() }
    val domain = (intent as? StoredPolicyIntent.SetWindow)?.domain ?: (intent as? StoredPolicyIntent.SetBudget)?.domain
    return when {
        set == null || domain !in set.domains -> true
        intent is StoredPolicyIntent.SetWindow -> set.windows[domain] == intent.window
        intent is StoredPolicyIntent.SetBudget -> set.budgets[domain] == intent.limit
        else -> false
    }
}
