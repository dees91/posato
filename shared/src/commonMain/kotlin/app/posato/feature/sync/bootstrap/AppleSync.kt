package app.posato.feature.sync.bootstrap

import app.posato.feature.session.data.SessionExchangeObserver
import app.posato.feature.session.data.SessionSyncTriggers
import app.posato.feature.session.data.SessionWorkspaceCapture
import app.posato.feature.sync.data.SyncCryptoProvider
import app.posato.feature.sync.domain.CompactionPolicy
import app.posato.feature.sync.domain.LocalMutationResult
import app.posato.feature.sync.domain.LocalSyncMutation
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.MailboxPort
import app.posato.feature.sync.mailbox.PauseAlertPort
import app.posato.feature.sync.mailbox.PauseSignalPort
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalPolicySyncStore
import app.posato.feature.targets.domain.PolicySyncBase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class SyncStatus {
    LOCAL_ONLY,
    PENDING,
    SYNCING,
    COMPLETED,
    RETRYABLE,
    WAITING_FOR_KEY,
    ACTION_REQUIRED,
}

internal enum class SyncAttentionReason {
    LOCAL_CAPACITY,
    SHARED_CAPACITY,
    SCHEDULE_CAPACITY,
    SET_CAPACITY,
}

internal data class AppleSyncState(
    val status: SyncStatus = SyncStatus.LOCAL_ONLY,
    val linked: Boolean = false,
    val joinPending: Boolean = false,
    val checkingJoin: Boolean = false,
    val reason: SyncAttentionReason? = null,
    /** The sets the workspace removed, as of the last exchange, so a schedule naming one can say so. */
    val removedPauseSets: Set<PauseSetId> = emptySet(),
    /** A **Remove workspace** press is running; a second press is ignored. */
    val removing: Boolean = false,
    /** When this device last completed an exchange with the linked workspace; kept on the device, never synchronized. */
    val lastSyncedEpochMillis: Long? = null,
    /** The chosen folder or zone holds a workspace this device removed, so retrying it can never link. */
    val removedWorkspaceCopy: Boolean = false,
    /** Why the latest pass is [SyncStatus.RETRYABLE], so the section can name it; null otherwise. */
    val failure: SyncFailureCause? = null,
)

/** The class of a retryable failure, as far as the transport's results tell it. */
internal enum class SyncFailureCause {
    /** iCloud or the shared folder could not be reached or answered without an outcome. */
    CONNECTION,

    /** The iCloud account changed, or the folder no longer holds this workspace. */
    ACCOUNT,

    /** A failure on this device, such as its own storage. */
    OTHER,
}

internal class AppleSync(
    private val coordinator: BootstrapCoordinator,
    internal val core: SyncOperationCore,
    mailbox: MailboxPort,
    keys: BootstrapKeyPort,
    store: BootstrapStore,
    private val policySync: LocalPolicySyncStore,
    crypto: SyncCryptoProvider,
    internal val backgroundDispatcher: CoroutineDispatcher,
    private val onWorkspaceRemoved: suspend () -> Unit = {},
    private val scheduleSync: ScheduleSync? = null,
    private val backgroundTime: SyncBackgroundTime = SyncBackgroundTime.None,
    /** Keeps this device's app choices to the surviving sets when a received change removed others. */
    onSetsRemoved: suspend (Set<PauseSetId>) -> Unit = {},
    lastSyncStore: LastSyncStore = LastSyncStore.None,
    /** Device-local state of checkpoint writing (bounded join phase 2b); without it nothing is written. */
    checkpointWritingStore: CheckpointWritingStore = CheckpointWritingStore.None,
    /** The release gate, [CheckpointWritingGate.allows] for this process. */
    checkpointWritingAllowed: Boolean = false,
    /**
     * Receives the diagnostic line of checkpoint writing ([AppleCheckpointWriting]) and of local compaction after a
     * completed pass; the platform's system log, or nothing.
     */
    private val checkpointWritingDiagnostics: (String) -> Unit = {},
    /** Local compaction after a completed pass (bounded join phase 3); the verification policy only when switched on. */
    private val compactionPolicy: CompactionPolicy = CompactionPolicy.DEFAULT,
    /** Writes the content-free pause signal after a completed pass (`SYNC-028`); a folder has none. */
    private val pauseSignals: PauseSignalPort = PauseSignalPort.None,
    /** Lets an iPhone receive the notices of other devices' signals while it is linked (`SYNC-028`). */
    private val pauseAlerts: PauseAlertPort = PauseAlertPort.None,
    /** Authors the budget windows asked for here and keeps the workspace's on this device (TARGETS-015). */
    private val budgetWindowSync: BudgetWindowSync? = null,
) {
    internal val bootstrap = AppleBootstrap(coordinator, backgroundDispatcher)
    private val reconciler = PolicyReconciler(policySync, onSetsRemoved)
    private val scope = CoroutineScope(SupervisorJob() + backgroundDispatcher)
    private val opportunities = Channel<Unit>(Channel.CONFLATED)

    /** Keeps this device checking the workspace every few seconds while it is in use (`SYNC-027`). */
    val live = LiveDevice()
    private val mutableState = MutableStateFlow(AppleSyncState())

    /** The cause the transport gave for the failure this pass is about to publish; read once by [publish]. */
    private val failureCause = MutableStateFlow<SyncFailureCause?>(null)
    private val publish: (SyncStatus) -> Unit = { status ->
        val cause = failureCause.getAndUpdate { null }
        val failure = if (status == SyncStatus.RETRYABLE) cause ?: SyncFailureCause.OTHER else null
        mutableState.update { it.copy(status = status, reason = null, removedWorkspaceCopy = false, failure = failure) }
        // A pass stopped by the account, the key, or an unlinked workspace stops the notices until a pass completes.
        if (status in UNLINKED_STATUSES) scope.launch { pauseAlerts.unlinked() }
    }

    /** Presses of **Sync now** waiting for the next pass to end; that pass answers every one with its outcome. */
    internal val presses = SyncNowPresses { syncNow() }
    private val lastSync = LastSyncTracker(lastSyncStore, core.wallClock, mutableState)
    private val writers = AppleSyncWriter(coordinator, core, publish)
    private val authoring = AppleSyncAuthoring(store, policySync, publish)
    private val exchange = AppleMailboxExchange(mailbox, crypto) { cause -> failureCause.value = cause }
    private val removal = AppleWorkspaceRemoval(mailbox, keys, store, pauseSignals)
    private val pauseSignalUpkeep = PauseSignalUpkeep(pauseSignals, pauseAlerts)
    private val checkpointWriting = AppleCheckpointWriting(
        mailbox,
        checkpointWritingStore,
        core.wallClock,
        checkpointWritingAllowed,
        checkpointWritingDiagnostics,
    )

    /** The checkpoint seal of the verification seam. */
    internal val checkpointSeam = AppleCheckpointSeam(coordinator, writers, exchange, mailbox, backgroundDispatcher)

    /** Whether this device removed a workspace, so a folder holding a copy of it cannot link. Nothing is written. */
    internal val removedWorkspaces = RemovedWorkspaces(store)
    internal val sessionTriggers: SessionSyncTriggers = object : SessionSyncTriggers {
        override suspend fun captureWorkspace(): SessionWorkspaceCapture {
            return when (val captured = this@AppleSync.captureWorkspace()) {
                is BootstrapStoreResult.Failure -> {
                    SessionWorkspaceCapture.Unknown
                }

                is BootstrapStoreResult.Success -> {
                    val workspace = captured.value
                    if (workspace == null) {
                        SessionWorkspaceCapture.Unlinked
                    } else {
                        SessionWorkspaceCapture.Linked(workspace.context.workspaceId.value.copyBytes())
                    }
                }
            }
        }

        override fun restoreSessions() {
            scope.launch {
                guarded {
                    if (sessionTriggers.captureWorkspace() !is SessionWorkspaceCapture.Linked) return@guarded
                    val writer = writers.open()
                    sessionObserver?.onReplicaSnapshot(writer?.sessionSnapshot)
                }
            }
        }

        override fun requestSync() {
            syncNow()
        }
    }
    internal var sessionObserver: SessionExchangeObserver? = null
    private val joinFlight = Mutex()
    private val worker = scope.launch(start = CoroutineStart.LAZY) {
        ExchangeLoop(opportunities, backgroundTime, live.holders).run { start ->
            // A press that arrives while this pass runs sent its own opportunity, so the next pass answers it.
            val answering = presses.take()
            var outcome = SyncStatus.RETRYABLE
            var opened = false
            try {
                guarded {
                    failureCause.value = null
                    mutableState.refreshLinked(coordinator, lastSync)
                    val writer = writers.open()
                    if (writer != null) {
                        opened = true
                        sessionObserver?.onReplicaSnapshot(writer.sessionSnapshot)
                        // A timed check that finds nothing new ends after one change fetch; anything else runs the
                        // full pass. A pass no person waits for keeps the shown status until it has an outcome.
                        // The workspace comes from the local store, without asking the account or the cloud.
                        // Only after a pass that exchanged: a retrying or halted device needs the full pass to recover.
                        val cheap = start.check && answering.isEmpty && mutableState.value.exchanged()
                        val stored = if (cheap) captureWorkspace() else null
                        val unchanged = (stored as? BootstrapStoreResult.Success)?.value
                            ?.let { exchange.unchangedSince(it, writer) } == true
                        if (!unchanged) runExchange(quiet = start.quiet && answering.isEmpty)
                    }
                    outcome = mutableState.value.status
                }
            } finally {
                // A pass that ends abnormally, or a sync that closes under it, still answers the presses it took.
                answering.answer(outcome)
            }
            PassEnd(
                retryable = outcome == SyncStatus.RETRYABLE,
                // A linked workspace whose writer could not open (no account yet, an unmounted folder) still counts.
                linked = opened || mutableState.value.linked,
                exchanged = opened && mutableState.value.exchanged(),
            )
        }
    }
    val state = mutableState.asStateFlow()

    /**
     * Links or continues a join. A press skips while an attempt runs; [waitForRunning] waits for it instead, so a key
     * a pairing code just stored is used even when a foreground check (the camera opened Posato) is running.
     */
    suspend fun syncWithIcloud(waitForRunning: Boolean = false) {
        scope.async {
            if (waitForRunning) {
                joinFlight.lock()
            } else if (!joinFlight.tryLock()) {
                return@async
            }
            try {
                guarded {
                    if (coordinator.joins.hasPending()) {
                        continueJoin()
                    } else {
                        val result = coordinator.bootstrap()
                        // One update, so an announcement never speaks a passing retry before the removed copy.
                        val status = result.toSyncStatus()
                        mutableState.update {
                            it.copy(
                                status = status,
                                reason = null,
                                removedWorkspaceCopy = result == BootstrapResult.RemovedWorkspace,
                                failure = SyncFailureCause.OTHER.takeIf { status == SyncStatus.RETRYABLE },
                            )
                        }
                        mutableState.refreshLinked(coordinator, lastSync)
                        if (result is BootstrapResult.Ready) syncNow()
                    }
                }
            } finally {
                joinFlight.unlock()
            }
        }.await()
    }

    /**
     * Continues a pending join, else exchanges. The resident desktop's slow [periodic] check exchanges only when the
     * latest pass neither exchanged nor is retrying: the live passes check a healthy workspace, and the retry series
     * keeps its pace.
     */
    suspend fun onForeground(periodic: Boolean = false) {
        withContext(backgroundDispatcher) {
            if (!joinFlight.tryLock()) return@withContext
            try {
                AppleBootstrap.flight.withLock {
                    if (coordinator.joins.hasPending()) {
                        continueJoin()
                    } else {
                        mutableState.refreshLinked(coordinator, lastSync)
                        val settled = state.value.exchanged() || state.value.status == SyncStatus.RETRYABLE
                        if (state.value.linked && !(periodic && settled)) syncNow()
                    }
                }
            } finally {
                joinFlight.unlock()
            }
        }
    }

    private suspend fun continueJoin() {
        mutableState.update { it.copy(checkingJoin = true) }
        try {
            val result = coordinator.joins.recheck()
            mutableState.refreshLinked(coordinator, lastSync)
            when (result) {
                JoinCheckResult.UNCHANGED -> {
                    return
                }

                JoinCheckResult.WAITING -> {
                    publish(SyncStatus.WAITING_FOR_KEY)
                }

                JoinCheckResult.READY -> {
                    publish(SyncStatus.SYNCING)
                    syncNow()
                }

                JoinCheckResult.LOCAL_ONLY -> {
                    publish(SyncStatus.LOCAL_ONLY)
                }

                JoinCheckResult.ACTION_REQUIRED -> {
                    publish(SyncStatus.ACTION_REQUIRED)
                }

                JoinCheckResult.RETRYABLE -> {
                    publish(SyncStatus.RETRYABLE)
                }

                JoinCheckResult.STATE_CHANGED -> {
                    if (state.value.linked) syncNow()
                }
            }
        } finally {
            mutableState.update { it.copy(checkingJoin = false) }
        }
    }

    fun syncNow() {
        worker.start()
        opportunities.trySend(Unit)
    }

    suspend fun removeWorkspace() {
        scope.async {
            // One press at a time: a second press while a long removal runs
            // would otherwise queue behind the lock and start another one.
            if (mutableState.getAndUpdate { it.copy(removing = true) }.removing) return@async
            try {
                guarded {
                    publish(SyncStatus.SYNCING)
                    val result = removal.remove(coordinator.checkEstablished(), writers::close) {
                        sessionObserver?.onReplicaSnapshot(null)
                        onWorkspaceRemoved()
                    }
                    mutableState.refreshLinked(coordinator, lastSync)
                    mutableState.update { it.copy(reason = null) }
                    publish(result)
                }
            } finally {
                mutableState.update { it.copy(removing = false) }
            }
        }.await()
    }

    /** A folder choice changes the transport's binding, so an unfinished link attempt for the old one is dropped. */
    suspend fun discardCandidate() {
        guarded {
            coordinator.discardCandidate()
            mutableState.refreshLinked(coordinator, lastSync)
            if (!state.value.linked) publish(SyncStatus.LOCAL_ONLY)
        }
    }

    suspend fun captureWorkspace(): BootstrapStoreResult<EstablishedWorkspace?> {
        return authoring.captureWorkspace()
    }

    suspend fun close() {
        opportunities.cancel()
        scope.cancel()
        presses.cancel()
        worker.join()
        AppleBootstrap.flight.withLock { writers.close() }
    }

    private suspend fun runExchange(quiet: Boolean) {
        val check = coordinator.checkEstablished()
        if (check.status != EstablishedStatus.READY) {
            // The zone or anchor read could not reach iCloud.
            if (check.status == EstablishedStatus.RETRYABLE) failureCause.value = SyncFailureCause.CONNECTION
            publish(check.status.toSyncStatus())
            if (check.status == EstablishedStatus.LOCAL_ONLY) lastSync.show(null)
            return
        }
        lastSync.show(checkNotNull(check.workspace).context.workspaceId)
        if (!quiet) publish(SyncStatus.SYNCING)
        val active = writers.open()
        if (active == null) {
            return
        }
        // The session phase reconciles converged session intent before policy work.
        // A policy-capacity failure later in this pass must not suppress an accepted
        // session end, which is committed and cleared inside the session phase.
        val workspace = checkNotNull(check.workspace)
        val read = if (enablePauseSetsOrHalt(policySync, workspace, active, publish)) readBaseOrHalt(policySync, publish) else BaseRead.Halted
        if (read is BaseRead.Ready && exchangeLegsOrHalt(read.base, authoring, exchange, workspace, active, publish) {
                sessionObserver?.onReplicaSnapshot(active.sessionSnapshot)
            }
        ) {
            val sessionHalt = sessionObserver?.onExchange(active, workspace)
            if (sessionHalt != null) {
                publish(sessionHalt)
                return
            }
            // Schedules run after sessions and before policies; a halt stops the exchange like the policy phase does.
            val schedules = scheduleSync?.pass(active, workspace) { exchange.publishPending(workspace, active) }
            if (schedules is ScheduleSyncResult.Halted) {
                publish(schedules.status)
                return
            }
            runPolicyPhase(workspace, active, read.base)
            // A refused schedule is reported only when the policy phase has nothing more urgent to say.
            if ((schedules as? ScheduleSyncResult.Done)?.refused == true && mutableState.value.status == SyncStatus.COMPLETED) {
                mutableState.update { it.copy(status = SyncStatus.ACTION_REQUIRED, reason = SyncAttentionReason.SCHEDULE_CAPACITY) }
            }
            if (mutableState.value.status == SyncStatus.COMPLETED) {
                lastSync.record(workspace)
                // After the pass's status is published; writing never changes it (ADR 0006 **Writing**).
                checkpointWriting.afterCompletedPass(workspace, active)
                active.compactQuietly(compactionPolicy, checkpointWritingDiagnostics)
                pauseSignalUpkeep.afterCompletedPass(workspace.binding, sessionObserver)
            }
        }
    }

    private suspend fun runPolicyPhase(
        workspace: EstablishedWorkspace,
        writer: SyncWriter,
        base: PolicySyncBase?,
    ) {
        if (!seedAndDrainOrHalt(base, reconciler, authoring, workspace, writer, publish)) {
            return
        }
        // Schedules left a removed set in the schedule phase, so the removal follows their moves.
        if (!authoring.drain(writer, setRemovals = true)) {
            return
        }
        if (budgetWindowSync?.pass(writer, workspace.context.workspaceId.value.copyBytes()) == false) {
            publish(SyncStatus.ACTION_REQUIRED)
            return
        }
        val republished = exchange.publishPending(workspace, writer)
        if (republished != null) {
            publish(republished)
            return
        }
        // What the drain authored is published above, so apply reads a fresh projection and the
        // base never lags a local change that would then look remote.
        val projection = writer.projection()
        mutableState.update { state -> state.copy(removedPauseSets = projection.removedPauseSetIds) }
        mutableState.publishOutcome(reconciler.apply(projection, base))
    }

    private suspend fun guarded(action: suspend () -> Unit) {
        AppleBootstrap.flight.withLock {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failureCause.value = SyncFailureCause.OTHER
                publish(SyncStatus.RETRYABLE)
            }
        }
    }
}

/** Statuses after which this device is not linked under its account binding, so it stops receiving notices. */
private val UNLINKED_STATUSES = setOf(SyncStatus.LOCAL_ONLY, SyncStatus.WAITING_FOR_KEY, SyncStatus.ACTION_REQUIRED)

private sealed interface BaseRead {
    data class Ready(
        val base: PolicySyncBase?,
    ) : BaseRead

    data object Halted : BaseRead
}

private suspend fun readBaseOrHalt(
    policies: LocalPolicySyncStore,
    publish: (SyncStatus) -> Unit,
): BaseRead {
    return when (val read = policies.readBase()) {
        is LocalPolicyResult.Success -> {
            BaseRead.Ready(read.value)
        }

        is LocalPolicyResult.Failure -> {
            publish(read.reason.toSyncStatus())
            BaseRead.Halted
        }
    }
}

private suspend fun exchangeLegsOrHalt(
    base: PolicySyncBase?,
    authoring: AppleSyncAuthoring,
    exchange: AppleMailboxExchange,
    workspace: EstablishedWorkspace,
    writer: SyncWriter,
    publish: (SyncStatus) -> Unit,
    acceptedProgress: suspend () -> Unit,
): Boolean {
    if (base != null && !authoring.drain(writer)) {
        return false
    }
    val published = exchange.publishPending(workspace, writer)
    if (published != null) {
        publish(published)
        return false
    }
    val consumed = exchange.consume(workspace, writer, acceptedProgress)
    if (consumed != SyncStatus.COMPLETED) {
        publish(consumed)
    }
    return consumed == SyncStatus.COMPLETED
}

/** A migrated replica marks the workspace once, so devices still on 1.2 stop receiving now rather than at a later edit. */
private suspend fun enablePauseSetsOrHalt(
    policies: LocalPolicySyncStore,
    workspace: EstablishedWorkspace,
    writer: SyncWriter,
    publish: (SyncStatus) -> Unit,
): Boolean {
    val result = policies.enablePauseSetsOnce(workspace.context.workspaceId.value.copyBytes()) {
        writer.mutate(LocalSyncMutation.EnablePauseSets) is LocalMutationResult.Success
    }
    return when (result) {
        is LocalPolicyResult.Success -> result.value.also { recorded -> if (!recorded) publish(SyncStatus.ACTION_REQUIRED) }
        is LocalPolicyResult.Failure -> false.also { publish(result.reason.toSyncStatus()) }
    }
}

private suspend fun seedAndDrainOrHalt(
    base: PolicySyncBase?,
    reconciler: PolicyReconciler,
    authoring: AppleSyncAuthoring,
    workspace: EstablishedWorkspace,
    writer: SyncWriter,
    publish: (SyncStatus) -> Unit,
): Boolean {
    if (base != null) {
        return true
    }
    val seeded = reconciler.seedLocalExtras(workspace.context.workspaceId.value.copyBytes(), writer.projection())
    if (seeded is LocalPolicyResult.Failure) {
        publish(seeded.reason.toSyncStatus())
        return false
    }
    return authoring.drain(writer)
}

private fun MutableStateFlow<AppleSyncState>.publishOutcome(outcome: ReconcileOutcome) {
    when (outcome) {
        ReconcileOutcome.AppliedClean -> {
            update { it.copy(status = SyncStatus.COMPLETED, reason = null, failure = null) }
        }

        ReconcileOutcome.RefusedWorkspaceFull -> {
            update { it.copy(status = SyncStatus.ACTION_REQUIRED, reason = SyncAttentionReason.SHARED_CAPACITY) }
        }

        ReconcileOutcome.RefusedLocalCap -> {
            update { it.copy(status = SyncStatus.ACTION_REQUIRED, reason = SyncAttentionReason.LOCAL_CAPACITY) }
        }

        ReconcileOutcome.RefusedSetCapacity -> {
            update { it.copy(status = SyncStatus.ACTION_REQUIRED, reason = SyncAttentionReason.SET_CAPACITY) }
        }

        ReconcileOutcome.Corrupt -> {
            update { it.copy(status = SyncStatus.ACTION_REQUIRED, reason = null) }
        }

        ReconcileOutcome.Conflict, ReconcileOutcome.StorageFailure -> {
            update { it.copy(status = SyncStatus.RETRYABLE, reason = null, failure = SyncFailureCause.OTHER) }
        }
    }
}

internal fun EstablishedStatus.toSyncStatus(): SyncStatus {
    return when (this) {
        EstablishedStatus.READY -> SyncStatus.COMPLETED

        EstablishedStatus.LOCAL_ONLY -> SyncStatus.LOCAL_ONLY

        EstablishedStatus.RETRYABLE -> SyncStatus.RETRYABLE

        EstablishedStatus.ZONE_MISSING, EstablishedStatus.ANCHOR_MISSING,
        EstablishedStatus.DIFFERENT_ANCHOR,
        EstablishedStatus.ACTION_REQUIRED -> SyncStatus.ACTION_REQUIRED
    }
}

private fun BootstrapResult.toSyncStatus(): SyncStatus {
    return when (this) {
        is BootstrapResult.Ready -> SyncStatus.SYNCING
        BootstrapResult.WaitingForWorkspaceKey -> SyncStatus.WAITING_FOR_KEY
        BootstrapResult.Retryable, BootstrapResult.RemovedWorkspace -> SyncStatus.RETRYABLE
        BootstrapResult.ActionRequired -> SyncStatus.ACTION_REQUIRED
    }
}

/**
 * Whether the pass exchanged with a linked workspace, so a live device keeps checking it: completed, or refused only
 * for capacity, which a change from another device can clear.
 */
internal fun AppleSyncState.exchanged(): Boolean {
    if (!linked || joinPending || removing) return false
    return status == SyncStatus.COMPLETED || (status == SyncStatus.ACTION_REQUIRED && reason != null)
}

private suspend fun MutableStateFlow<AppleSyncState>.refreshLinked(
    coordinator: BootstrapCoordinator,
    lastSync: LastSyncTracker,
) {
    val context = coordinator.establishedContext()
    val joinPending = coordinator.joins.hasPending()
    update { it.copy(linked = context != null, joinPending = joinPending) }
    // Read from this device, so a restart that cannot reach the workspace still shows the earlier time.
    lastSync.show(context?.workspaceId)
}

/** Reads the list of workspaces this device removed, for the folder section; nothing is written. */
internal class RemovedWorkspaces(
    private val store: BootstrapStore,
) {
    suspend fun contains(workspaceId: WorkspaceId): Boolean {
        return (store.containsRemoved(workspaceId) as? BootstrapStoreResult.Success)?.value == true
    }
}

/**
 * Local compaction never changes the pass's status; an uncertain commit froze the writer for the next pass.
 * [diagnostics] gets one line per pass with the outcome's name only, so a device that never shrinks shows why.
 */
private suspend fun SyncWriter.compactQuietly(
    policy: CompactionPolicy,
    diagnostics: (String) -> Unit,
) {
    val outcome = try {
        checkpoints.compactReplica(policy).name
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        // The rows stay; the next completed pass tries again.
        "FAILED"
    }
    diagnostics("local compaction: $outcome")
}

/**
 * After a completed pass (`SYNC-028`): the pause signal this device owes, then the iPhone's subscriptions and
 * registration. Best effort and after the pass's status, which neither changes.
 */
private class PauseSignalUpkeep(
    private val signals: PauseSignalPort,
    private val alerts: PauseAlertPort,
) {
    suspend fun afterCompletedPass(
        binding: AccountBinding,
        sessions: SessionExchangeObserver?,
    ) {
        // Never changes the published pass: a failure here only means no notice.
        try {
            sessions?.takePauseSignal()?.let { signal -> signals.signal(binding, signal) }
            alerts.linked(binding)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Best effort (`SYNC-028`).
        }
    }
}
