package app.posato.feature.session.ui

import app.posato.feature.enforcement.EnforcedSet
import app.posato.feature.enforcement.EnforcementActionKind
import app.posato.feature.enforcement.EnforcementApplyReport
import app.posato.feature.enforcement.EnforcementOutcome
import app.posato.feature.enforcement.EnforcementPort
import app.posato.feature.enforcement.EnforcementRequest
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.enforcement.reconciliationId
import app.posato.feature.schedules.host.ScheduleStartGate
import app.posato.feature.session.data.LocalSessionFailure
import app.posato.feature.session.data.LocalSessionResult
import app.posato.feature.session.data.LocalSessionSyncStore
import app.posato.feature.session.data.SessionExchangeObserver
import app.posato.feature.session.data.SessionSyncTriggers
import app.posato.feature.session.data.SessionWorkspaceCapture
import app.posato.feature.session.domain.FrozenStartSet
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionEndKind
import app.posato.feature.session.domain.SessionRecord
import app.posato.feature.sync.bootstrap.EstablishedWorkspace
import app.posato.feature.sync.bootstrap.SessionReconcileResult
import app.posato.feature.sync.bootstrap.SessionReconciler
import app.posato.feature.sync.bootstrap.SessionSyncAuthoring
import app.posato.feature.sync.bootstrap.SyncStatus
import app.posato.feature.sync.bootstrap.reconcileSessionTime
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.domain.SessionReplicaSnapshot
import app.posato.feature.sync.domain.SyncWriter
import app.posato.feature.sync.mailbox.PauseSignal
import app.posato.feature.targets.data.ApplicationChoiceSet
import app.posato.feature.targets.data.LocalApplicationMappings
import app.posato.feature.targets.data.LocalApplicationMappingsLoadFailure
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.choiceSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Suppress("TooManyFunctions")
internal class SessionTransitionOwner(
    backgroundDispatcher: CoroutineDispatcher,
    private val store: LocalSessionSyncStore,
    private val clock: SessionClock,
    private val enforcement: EnforcementPort,
    private val loadTargets: suspend (PauseSetId) -> SessionTargetsState,
    private val triggers: SessionSyncTriggers,
    private val composition: SessionComposition? = null,
    private val automaticApply: ScheduleStartGate? = null,
) : SessionExchangeObserver {
    private val scope = CoroutineScope(SupervisorJob() + backgroundDispatcher)
    private val stateMutex = Mutex()
    private val portMutex = Mutex()
    private val reconciler = SessionReconciler(store)
    private val signals = PauseSignalTracker() // Used only under [stateMutex], also by the drain in onExchange.
    private val authoring = SessionSyncAuthoring(store, signals::onAuthored)
    private val mutableView = MutableStateFlow(EnforcementViewState())
    private val mutableStatus = MutableStateFlow<LocalSessionStatus?>(null)
    private val transitions = Channel<Unit>(Channel.CONFLATED)
    private val pacer = SessionTickPacer(mutableStatus, clock) { stateMutex.withLock { replicaSnapshot } }
    private val drainJob = scope.launch(start = CoroutineStart.LAZY) {
        for (ignored in transitions) {
            executeWork()
        }
    }
    private var actionTag: SessionTag? = null
    private var tickingJob: Job? = null
    private var replicaSnapshot: SessionReplicaSnapshot? = null
    private var tickCounter = 0L
    private var unknownStreak = 0
    private var frozenStartSet: FrozenStartSet? = null
    private var enforcedIdentity: SessionTag? = null
    private var confirmedClear = false
    private var lastSettledTag: SessionTag? = null
    private var lastSettledActive: Boolean = false
    private var hasSettled = false
    private var pendingNativeExpiry: SessionTag? = null
    private val halt = RetryableHalt(mutableView)
    private val recovery = SessionAutomaticRecovery(scope, automaticApply, clock, mutableView) { tag ->
        (stateMutex.withLock { readDesiredLocked(clock.currentEpochMillis()) } as? LocalSessionStatus.Active)?.let { SessionTag(it.record) } == tag
    }

    val view: StateFlow<EnforcementViewState> = mutableView.asStateFlow()
    val status: StateFlow<LocalSessionStatus?> = mutableStatus.asStateFlow()

    /** Setup that asks for approval or a password waits while a session is active or enforcement is changing. */
    fun blockingSetup(): Flow<Boolean> {
        return combine(status, view) { current, enforcement -> current is LocalSessionStatus.Active || enforcement.busy }
    }

    override suspend fun onReplicaSnapshot(snapshot: SessionReplicaSnapshot?) {
        stateMutex.withLock {
            val previous = replicaSnapshot
            if (snapshot != null && previous != null) {
                if (previous.context == snapshot.context && snapshot.revision < previous.revision) return@withLock
            }
            replicaSnapshot = snapshot
        }
        pacer.wake()
    }

    suspend fun runWhileHosted(idleRecheckMillis: Long? = null) {
        val running = currentCoroutineContext().job
        check(tickingJob?.isActive != true)
        tickingJob = running
        try {
            triggers.restoreSessions()
            while (currentCoroutineContext().isActive) {
                onTick(clock.currentEpochMillis())
                pacer.pause(idleRecheckMillis, SESSION_TICK_MILLIS)
            }
        } finally {
            if (tickingJob === running) tickingJob = null
        }
    }

    override suspend fun onExchange(
        writer: SyncWriter,
        workspace: EstablishedWorkspace,
    ): SyncStatus? {
        val now = clock.currentEpochMillis()
        val result = stateMutex.withLock {
            val reconciled = reconciler.reconcile(writer, workspace, now, authoring, ::captureFrozen)
            replicaSnapshot = writer.sessionSnapshot
            reconciled
        }
        return when (result) {
            is SessionReconcileResult.Completed -> {
                settle(result.status)
                null
            }

            is SessionReconcileResult.Halted -> {
                result.status
            }
        }
    }

    override suspend fun takePauseSignal(): PauseSignal? = stateMutex.withLock { signals.take(clock.currentEpochMillis(), mutableStatus.value) }

    suspend fun settle(status: LocalSessionStatus) {
        stateMutex.withLock { settleLocked(status) }
    }

    fun onForeground() {
        scope.launch {
            onTick(clock.currentEpochMillis())
        }
    }

    suspend fun onTick(nowEpochMillis: Long) {
        val status = stateMutex.withLock { readDesiredLocked(nowEpochMillis) } ?: return
        val active = status as? LocalSessionStatus.Active
        if (!hasSettled || tagOf(status) != lastSettledTag || (active != null) != lastSettledActive) {
            settle(status)
        }
        if (active != null) {
            tickCounter += 1
            if (tickCounter % STATUS_POLL_TICKS == 0L) {
                pollNow(active.record)
            }
        }
    }

    suspend fun refresh(): LocalSessionResult<LocalSessionStatus> {
        return stateMutex.withLock {
            readAndSettleLocked()
        }
    }

    suspend fun startSession(
        sessionId: SessionId,
        startEpochMillis: Long,
        endEpochMillis: Long,
        frozen: FrozenStartSet,
        setId: PauseSetId = PauseSetId.FIRST,
    ): LocalSessionResult<LocalSessionStatus> {
        val capture = stateMutex.withLock { triggers.captureWorkspace() }
        val workspaceId = (capture as? SessionWorkspaceCapture.Linked)?.workspaceId?.copyOf()
        val committed = stateMutex.withLock {
            store.start(sessionId, startEpochMillis, endEpochMillis, startEpochMillis, frozen, workspaceId, setId)
                .also { signals.noteCommitted(it, clock.currentEpochMillis(), capture) }
        }
        if (committed is LocalSessionResult.Failure) {
            return committed
        }
        val active = (committed as? LocalSessionResult.Success)?.value as? LocalSessionStatus.Active
        if (active != null && (workspaceId != null || capture is SessionWorkspaceCapture.Unknown)) {
            triggers.requestSync()
        }
        val overByCommit = active != null && clock.currentEpochMillis() >= active.record.endEpochMillis
        if (overByCommit) {
            stateMutex.withLock { store.markExpired(sessionId) }
        }
        if (active != null && !overByCommit) {
            applyAfterStart(active.record, SessionTag(active.record))
        }
        return stateMutex.withLock {
            readAndSettleLocked()
        }
    }

    suspend fun endEarly(expectedSessionId: SessionId): LocalSessionResult<LocalSessionStatus> {
        val capture = stateMutex.withLock { triggers.captureWorkspace() }
        val workspaceId = (capture as? SessionWorkspaceCapture.Linked)?.workspaceId?.copyOf()
        val committed = stateMutex.withLock {
            val current = store.read(clock.currentEpochMillis())
            val currentActive = (current as? LocalSessionResult.Success)?.value as? LocalSessionStatus.Active
            if (currentActive != null && currentActive.record.sessionId != expectedSessionId) {
                return@withLock current
            }
            store.endEarly(clock.currentEpochMillis(), workspaceId)
                .also { signals.noteCommitted(it, clock.currentEpochMillis(), capture) }
        }
        if (committed is LocalSessionResult.Failure) {
            return committed
        }
        val ended = (committed as? LocalSessionResult.Success)?.value as? LocalSessionStatus.Ended
        if (ended != null && (workspaceId != null || capture is SessionWorkspaceCapture.Unknown)) {
            triggers.requestSync()
        }
        return stateMutex.withLock {
            readAndSettleLocked()
        }
    }

    /**
     * Applies the running session again. [clearFirst] false keeps what the platform holds while the new
     * request replaces it, which a set edit needs: on iPhone that store is the record of what the session holds.
     */
    fun retry(clearFirst: Boolean = true) {
        if (mutableView.value.busy) {
            return
        }
        recovery.cancel()
        mutableView.update { view -> view.copy(busy = true) }
        scope.launch {
            try {
                val fresh = stateMutex.withLock {
                    // Retry converges itself; a released halt must not start a second convergence beside it.
                    halt.forget()
                    readDesiredLocked(clock.currentEpochMillis())
                }
                if (fresh == null) return@launch
                val active = fresh as? LocalSessionStatus.Active
                if (active != null && pendingNativeExpiry == SessionTag(active.record)) {
                    reconcile(SessionTag(active.record), active.record, frozenStartSet)
                } else if (active != null) {
                    reapplyCurrent(active.record, SessionTag(active.record), frozenStartSet, clearFirst)
                } else {
                    clearAfterEnd(tagOf(fresh))
                }
            } catch (expectedCancellation: CancellationException) {
                throw expectedCancellation
            } catch (_: Exception) {
                mutableView.update { view -> view.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt)) }
            } finally {
                mutableView.update { view -> view.copy(busy = false) }
            }
        }
    }

    private suspend fun bankObservedExpiry(
        tag: SessionTag,
        record: SessionRecord,
        sessionId: String,
    ) {
        val banked = stateMutex.withLock { store.markExpired(record.sessionId) }
        when (banked) {
            is LocalSessionResult.Success -> {
                pendingNativeExpiry = null
                acknowledgeExpired(enforcement, sessionId)
                clearAfterEnd(tag, acknowledged = true)
                settle(banked.value)
            }

            is LocalSessionResult.Failure if banked.reason == LocalSessionFailure.SESSION_NOT_ACTIVE -> {
                pendingNativeExpiry = null
                if (store.retainExpiryMarker(tag.sessionId) is LocalSessionResult.Success) {
                    acknowledgeExpired(enforcement, sessionId)
                }
                settleForTag()
            }

            is LocalSessionResult.Failure -> {
                pendingNativeExpiry = tag
                actionTag = tag
                mutableView.update { view ->
                    view.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt))
                }
            }
        }
    }

    fun pollNow(record: SessionRecord) {
        if (mutableView.value.busy || mutableView.value.state !is EnforcementState.Active) return
        scope.launch { onTickSecond(record, SessionTag(record)) }
    }

    suspend fun captureFrozen(setId: PauseSetId): FrozenStartSet {
        return loadTargets(setId).toFrozenStartSet()
    }

    suspend fun close() {
        tickingJob?.cancel()
        scope.cancel()
    }

    private suspend fun readAndSettleLocked(): LocalSessionResult<LocalSessionStatus> {
        return when (val fresh = store.read(clock.currentEpochMillis())) {
            is LocalSessionResult.Failure -> {
                fresh
            }

            is LocalSessionResult.Success -> {
                settleLocked(fresh.value)
                fresh
            }
        }
    }

    private suspend fun readDesiredLocked(nowEpochMillis: Long): LocalSessionStatus? {
        val snapshot = replicaSnapshot
        val capture = if (snapshot != null) triggers.captureWorkspace() else null
        val matchesWorkspace = capture is SessionWorkspaceCapture.Linked &&
            capture.workspaceId.contentEquals(snapshot?.context?.workspaceId?.value?.copyBytes())
        return if (snapshot != null && matchesWorkspace) {
            when (val result = reconcileSessionTime(store, snapshot, nowEpochMillis, ::captureFrozen)) {
                is SessionReconcileResult.Completed -> {
                    if (halt.release(actionTag, enforcedIdentity)) {
                        // The notice no longer counts as settled, so the next tick converges with no Retry.
                        actionTag = null
                        hasSettled = false
                    }
                    result.status
                }

                is SessionReconcileResult.Halted -> {
                    val current = store.readStatus(nowEpochMillis)
                    if (current is LocalSessionStatus.Active) {
                        actionTag = SessionTag(current.record)
                        halt.show(SessionTag(current.record), result.status == SyncStatus.RETRYABLE, enforcement.reapplyRequiresPrompt)
                    }
                    current?.takeIf { it is LocalSessionStatus.Ended }
                }
            }
        } else {
            store.readStatus(nowEpochMillis)
        }
    }

    private fun settleLocked(status: LocalSessionStatus) {
        lastSettledTag = tagOf(status)
        lastSettledActive = status is LocalSessionStatus.Active
        hasSettled = true
        mutableStatus.value = status
        frozenStartSet = (status as? LocalSessionStatus.Active)?.frozenStartSet
        if (isTransitionConverged(status, enforcedIdentity, mutableView.value.state, actionTag, confirmedClear)) {
            return
        }
        drainJob.start()
        transitions.trySend(Unit)
    }

    private suspend fun executeWork() {
        val current = stateMutex.withLock { readDesiredLocked(clock.currentEpochMillis()) } ?: return
        if (isTransitionConverged(current, enforcedIdentity, mutableView.value.state, actionTag, confirmedClear)) {
            return
        }
        when (current) {
            is LocalSessionStatus.Active -> {
                runReconcile(SessionTag(current.record), current.record, current.frozenStartSet)
            }

            is LocalSessionStatus.Ended -> {
                runClear(SessionTag(current.record))
            }

            LocalSessionStatus.Inactive -> {
                return
            }
        }
    }

    private suspend fun runReconcile(
        tag: SessionTag,
        record: SessionRecord,
        frozen: FrozenStartSet?,
    ) {
        try {
            reconcile(tag, record, frozen)
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            actionTag = tag
            if (mutableView.value.state !is EnforcementState.Inactive) return
            askOrRecover(record, tag, frozen, EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt))
        }
    }

    private suspend fun runClear(tag: SessionTag) {
        try {
            clearAfterEnd(tag)
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            actionTag = tag
            mutableView.update { view -> view.copy(state = EnforcementActionKind.CLEAR_FAILED.toAction(enforcement.reapplyRequiresPrompt)) }
        }
    }

    private suspend fun applyAfterStart(
        record: SessionRecord,
        tag: SessionTag,
    ) {
        val entering = mutableView.value.state
        mutableView.update { view -> view.copy(busy = true) }
        try {
            val targets = composition.targetsFor(record, loadTargets)
            val frozen = targets.toFrozenStartSet()
            frozenStartSet = frozen
            if (!ensureApplicableBeforeApply(stateMutex, store, clock, tag, record, ::settleForTag)) {
                return
            }
            val requested = targets.toEnforcedSet()
            portMutex.withLock {
                val needsClear = entering is EnforcementState.ActionRequired && entering.kind == EnforcementActionKind.CLEAR_FAILED
                if (!prepareApply(record, tag, needsClear)) {
                    null
                } else {
                    confirmedClear = false
                    enforcement.apply(record.toEnforcementRequest(requested, targets)).also { recordApply(tag, it, requested) }
                }
            } ?: return
            settleForTag()
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            actionTag = tag
            val enforced = loadTargets(record.setId).toEnforcedSet()
            val failed = EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt)
            mutableView.update { it.copy(state = failed, enforced = enforced) }
        } finally {
            mutableView.update { view -> view.copy(busy = false) }
        }
    }

    /**
     * Clears what an ended session held. Once nothing is held, it acknowledges the expiry a helper reports for that
     * session, unless the caller already has: a helper that ended the pause by itself, while Posato was closed or just
     * before this clear, reports it until then (`SESSION-011`).
     */
    private suspend fun clearAfterEnd(
        expected: SessionTag?,
        acknowledged: Boolean = false,
    ) {
        mutableView.update { it.copy(busy = true) }
        try {
            val cleared = portMutex.withLock {
                val current = stateMutex.withLock { readDesiredLocked(clock.currentEpochMillis()) }
                if (current == null || current is LocalSessionStatus.Active || tagOf(current) != expected) return@withLock false
                if (confirmedClear && enforcedIdentity == null) {
                    // SESSION-009: a received pause that ended unresumed held nothing; its notice goes too.
                    actionTag = null
                    mutableView.update { it.copy(state = EnforcementState.Inactive) }
                    return@withLock true
                }
                if (mutableView.value.state is EnforcementState.Inactive && enforcement.status() == EnforcementOutcome.CLEARED) {
                    confirmedClear = true
                    return@withLock true
                }
                clearForReplacement(expected)
            }
            if (cleared && !acknowledged) expected?.let { acknowledgeReportedExpiry(enforcement, it.sessionId.reconciliationId()) }
            settleForTag()
        } finally {
            mutableView.update { it.copy(busy = false) }
        }
    }

    private suspend fun reconcile(
        tag: SessionTag,
        record: SessionRecord,
        frozen: FrozenStartSet?,
        automatic: Boolean = false,
    ) {
        val sessionId = record.sessionId.reconciliationId()
        if (pendingNativeExpiry != null && pendingNativeExpiry != tag) {
            pendingNativeExpiry = null
        }
        val observed = try {
            enforcement.peekSuspendedExpiry(sessionId)
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            false
        } || pendingNativeExpiry == tag
        if (observed) {
            bankObservedExpiry(tag, record, sessionId)
            return
        }
        val (outcome, held) = portMutex.withLock { enforcement.statusAndHeld(sessionId, enforcedHere = enforcedIdentity == tag) }
        val current = stateMutex.withLock { readDesiredLocked(clock.currentEpochMillis()) }
        if (current !is LocalSessionStatus.Active || SessionTag(current.record) != tag) {
            settleForTag()
            return
        }
        if (outcome == EnforcementOutcome.APPLIED && enforcedIdentity == tag) {
            actionTag = null
            mutableView.update { view -> view.copy(state = EnforcementState.Active(false)) }
        } else if (held) {
            adoptHeld(tag, enforcement.adoptSession(record, frozen, composition.targetsFor(record, loadTargets)))
        } else if (enforcement.reapplyRequiresPrompt && !automatic) {
            askOrRecover(record, tag, frozen, EnforcementActionKind.RESUME_REQUIRED.toAction(true))
        } else {
            reapplyCurrent(record, tag, frozen, grantOnly = automatic)
        }
    }

    private fun adoptHeld(
        tag: SessionTag,
        displayed: EnforcedSet,
    ) {
        unknownStreak = 0
        enforcedIdentity = tag
        actionTag = null
        mutableView.update { it.copy(state = EnforcementState.Active(false), enforced = displayed) }
    }

    private fun askOrRecover(
        record: SessionRecord,
        tag: SessionTag,
        frozen: FrozenStartSet?,
        notice: EnforcementState.ActionRequired,
    ) {
        actionTag = tag
        recovery.askOrRecover(tag, notice, frozen?.toEnforcedSet()) { reconcile(tag, record, frozen, automatic = true) }
    }

    private suspend fun reapplyCurrent(
        record: SessionRecord,
        tag: SessionTag,
        frozen: FrozenStartSet?,
        clearFirst: Boolean = true,
        grantOnly: Boolean = false,
    ) {
        if (!ensureApplicableBeforeApply(stateMutex, store, clock, tag, record, ::settleForTag)) {
            return
        }
        val targets = composition.targetsFor(record, loadTargets)
        val requested = targets.toEnforcedSet()
        portMutex.withLock {
            if (!prepareApply(record, tag, clear = clearFirst)) {
                null
            } else {
                confirmedClear = false
                enforcement.apply(record.toEnforcementRequest(requested, targets).let { if (grantOnly) it.withGrantOnly() else it }).also {
                    recordApply(tag, it, frozen?.toEnforcedSet() ?: requested)
                }
            }
        } ?: return
        settleForTag()
    }

    private fun recordApply(
        tag: SessionTag,
        report: EnforcementApplyReport,
        displayed: EnforcedSet
    ) {
        mutableView.update { it.copy(state = report.toActiveState(), enforced = displayed) }
        if (report.outcome == EnforcementOutcome.APPLIED || report.outcome == EnforcementOutcome.NOTHING_TO_ENFORCE) {
            unknownStreak = 0
            enforcedIdentity = tag
            actionTag = null
        } else {
            enforcedIdentity = null
            actionTag = tag
        }
    }

    private suspend fun clearForReplacement(tag: SessionTag?): Boolean {
        if (enforcement.clear() == EnforcementOutcome.CLEARED) {
            confirmedClear = true
            enforcedIdentity = null
            actionTag = null
            mutableView.update { it.copy(state = EnforcementState.Inactive) }
            return true
        }
        actionTag = tag
        mutableView.update { it.copy(state = EnforcementActionKind.CLEAR_FAILED.toAction(enforcement.reapplyRequiresPrompt)) }
        return false
    }

    private suspend fun persistDisplacement(tag: SessionTag): Boolean {
        if (persistDisplacedExpiry(enforcement, store, tag.sessionId.reconciliationId())) {
            return true
        }
        actionTag = tag
        mutableView.update { it.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt)) }
        return false
    }

    private suspend fun prepareApply(
        record: SessionRecord,
        tag: SessionTag,
        clear: Boolean,
    ): Boolean {
        if (!ensureDesiredApplicable(record, tag) || !persistDisplacement(tag)) return false
        if (clear && !clearForReplacement(tag)) return false
        return ensureDesiredApplicable(record, tag)
    }

    private suspend fun ensureDesiredApplicable(
        record: SessionRecord,
        tag: SessionTag
    ): Boolean {
        val current = stateMutex.withLock { readDesiredLocked(clock.currentEpochMillis()) }
        if (current !is LocalSessionStatus.Active || SessionTag(current.record) != tag) {
            if (current != null) settle(current)
            return false
        }
        return ensureApplicableBeforeApply(stateMutex, store, clock, tag, record, ::settleForTag)
    }

    private suspend fun onTickSecond(
        record: SessionRecord,
        tag: SessionTag,
    ) {
        if (mutableView.value.busy || mutableView.value.state !is EnforcementState.Active) {
            return
        }
        val outcome: EnforcementOutcome
        try {
            outcome = enforcement.status()
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            if (enforcement.reapplyRequiresPrompt) askOrRecover(record, tag, frozenStartSet, EnforcementActionKind.APPLY_FAILED.toAction(true))
            if (!enforcement.reapplyRequiresPrompt) mutableView.update { it.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(false)) }
            return
        }
        if (mutableView.value.busy || mutableView.value.state !is EnforcementState.Active) {
            return
        }
        val current = stateMutex.withLock { tagOf(store.read(clock.currentEpochMillis())) }
        if (current != tag) {
            settleForTag()
            return
        }
        when (outcome) {
            EnforcementOutcome.APPLIED -> {
                unknownStreak = 0
            }

            EnforcementOutcome.CLEARED -> {
                unknownStreak = 0
                handlePollLoss(record, tag)
            }

            else -> {
                unknownStreak += 1
                if (unknownStreak >= CONSECUTIVE_UNKNOWN_LIMIT) {
                    unknownStreak = 0
                    handlePollLoss(record, tag)
                }
            }
        }
    }

    private suspend fun settleForTag() {
        val fresh = stateMutex.withLock {
            readDesiredLocked(clock.currentEpochMillis())
        } ?: return
        settle(fresh)
    }

    private suspend fun handlePollLoss(
        record: SessionRecord,
        tag: SessionTag,
    ) {
        try {
            if (enforcement.reapplyRequiresPrompt) {
                askOrRecover(record, tag, frozenStartSet, EnforcementActionKind.APPLY_FAILED.toAction(true))
            } else {
                reapplyCurrent(record, tag, frozenStartSet)
            }
        } catch (expectedCancellation: CancellationException) {
            throw expectedCancellation
        } catch (_: Exception) {
            mutableView.update { view -> view.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(enforcement.reapplyRequiresPrompt)) }
        }
    }
}

internal fun tagOf(result: LocalSessionResult<LocalSessionStatus>): SessionTag? {
    return (result as? LocalSessionResult.Success)?.let { tagOf(it.value) }
}

internal fun tagOf(status: LocalSessionStatus): SessionTag? {
    return when (status) {
        is LocalSessionStatus.Active -> SessionTag(status.record)
        is LocalSessionStatus.Ended -> SessionTag(status.record)
        is LocalSessionStatus.Inactive -> null
    }
}

internal data class SessionTag(
    val sessionId: SessionId,
    val endEpochMillis: Long,
) {
    constructor(record: SessionRecord) : this(record.sessionId, record.endEpochMillis)

    override fun toString(): String {
        return "SessionTag(redacted)"
    }
}

internal fun FrozenStartSet.toEnforcedSet(): EnforcedSet {
    return EnforcedSet(domains = domains, applicationCount = applicationCount)
}

internal fun SessionRecord.toEnforcementRequest(
    frozen: EnforcedSet,
    targets: SessionTargetsState,
): EnforcementRequest {
    val mappingIds = if (frozen.applicationCount != null) {
        val mappings = targets.mappings as? LocalApplicationMappingsLoadResult.Success
        mappings?.snapshot?.mappings?.map { mapping -> mapping.id.canonicalValue }.orEmpty()
    } else {
        emptyList()
    }
    return EnforcementRequest(
        domains = frozen.domains,
        mappingIds = mappingIds,
        sessionId = sessionId.reconciliationId(),
        sessionStartEpochMillis = startEpochMillis,
        sessionEndEpochMillis = endEpochMillis,
        windows = targets.windows,
        pageMinutes = targets.pageMinutes,
    )
}

internal fun EnforcementApplyReport.toActiveState(): EnforcementState {
    return when (outcome) {
        EnforcementOutcome.APPLIED -> EnforcementState.Active(belowPlatformMinimum)
        EnforcementOutcome.NOTHING_TO_ENFORCE -> EnforcementState.Active(false)
        else -> EnforcementState.ActionRequired(EnforcementActionKind.APPLY_FAILED, repeatsSystemPrompt)
    }
}

internal fun EnforcementActionKind.toAction(repeatsSystemPrompt: Boolean): EnforcementState.ActionRequired {
    return EnforcementState.ActionRequired(this, repeatsSystemPrompt)
}

internal fun EnforcementState.isApplyFailure(): Boolean {
    return this is EnforcementState.ActionRequired && kind == EnforcementActionKind.APPLY_FAILED
}

private suspend fun LocalSessionSyncStore.readStatus(nowEpochMillis: Long): LocalSessionStatus? {
    return when (val read = read(nowEpochMillis)) {
        is LocalSessionResult.Failure -> null
        is LocalSessionResult.Success -> read.value
    }
}

private const val STATUS_POLL_TICKS: Long = 15L
private const val CONSECUTIVE_UNKNOWN_LIMIT: Int = 3

private const val SESSION_TICK_MILLIS: Long = 1_000L

/**
 * Notes a committed manual start or early end of a shared workspace in the commit's own lock, so a pass that authors
 * its intent next already finds it (`SYNC-028`).
 */
private fun PauseSignalTracker.noteCommitted(
    result: LocalSessionResult<LocalSessionStatus>,
    nowEpochMillis: Long,
    capture: SessionWorkspaceCapture,
) {
    if (capture !is SessionWorkspaceCapture.Linked && capture !is SessionWorkspaceCapture.Unknown) return
    when (val status = (result as? LocalSessionResult.Success)?.value) {
        is LocalSessionStatus.Active -> onLocalStart(status.record.sessionId, nowEpochMillis)
        is LocalSessionStatus.Ended -> onLocalEnd(status.record.sessionId, nowEpochMillis)
        else -> Unit
    }
}
