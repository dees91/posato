package app.posato.feature.session.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.data.LocalSessionFailure
import app.posato.feature.session.data.LocalSessionResult
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.LocalSessionStatus.Active
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionIdGenerator
import app.posato.feature.session.domain.SessionLimits
import app.posato.feature.session.domain.SessionReviewDerivation
import app.posato.feature.session.domain.SessionSetup
import app.posato.feature.session.domain.SessionSetupFailure
import app.posato.feature.session.domain.SessionSetupResult
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.targets.data.LocalApplicationMappings
import app.posato.feature.targets.data.LocalApplicationMappingsLoadFailure
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.data.LocalPolicyResult
import app.posato.feature.targets.data.LocalTargetPolicyStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class SessionViewModel(
    private val policyStore: LocalTargetPolicyStore,
    private val applicationMappings: LocalApplicationMappings,
    private val sessionIds: SessionIdGenerator,
    private val clock: SessionClock,
    private val timeFormat: SessionTimeFormat,
    private val owner: SessionTransitionOwner,
    private val zone: ScheduleZone,
) : ViewModel() {
    private val targetsRefreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val sessionLoad = MutableStateFlow(SessionLoadState())
    private val setupDraft = MutableStateFlow(SessionSetupDraft())
    private val targetsState = MutableStateFlow(SessionTargetsState())
    private val command = MutableStateFlow<SessionCommand?>(null)
    private val confirmingEarlyEnd = MutableStateFlow(false)
    private val confirmingSession = MutableStateFlow<SessionId?>(null)
    private val earlyEndChanged = MutableStateFlow(false)
    private val ownerStatuses: Flow<Unit> = owner.status.transform { status ->
        sessionLoad.update { load -> SessionLoadState(status = status, failure = load.endFailureFor(status)) }
        if (shownSetIdOf(sessionLoad.value, setupDraft.value) != targetsState.value.setId) {
            targetsRefreshRequests.tryEmit(Unit)
        }
        emit(Unit)
    }
    private val ticker = observeSessionTicks(clock)
    private val targetsReadLifecycle: Flow<Unit> = merge(
        targetsRefreshRequests.onStart { emit(Unit) },
        policyStore.policyChanges,
    ).transform {
        emit(Unit)
        targetsState.update { loadSessionTargets(policyStore, applicationMappings, shownSetIdOf(sessionLoad.value, setupDraft.value)) }
    }

    val uiState: StateFlow<SessionUiState> = combine(
        combine(sessionLoad, setupDraft, targetsState) { load, draft, targets ->
            Triple(load, draft, targets)
        },
        combine(command, confirmingEarlyEnd, ticker) { activeCommand, confirming, nowMillis ->
            Triple(activeCommand, confirming, nowMillis)
        },
        ownerStatuses,
        targetsReadLifecycle,
        owner.view,
    ) { left, right, _, _, enforcementView ->
        createSessionUiState(
            left.first,
            left.second,
            left.third,
            right.first,
            right.second,
            right.third,
            timeFormat,
            enforcementView,
            zone,
        )
    }.combine(earlyEndChanged) { state, changed -> state.copy(earlyEndChanged = changed) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionUiState())

    /** Opens or closes setup; false when setup cannot open now, such as while a pause runs. */
    fun setSetupVisible(visible: Boolean): Boolean {
        if (visible) {
            val current = createSessionUiState(
                sessionLoad.value,
                setupDraft.value,
                targetsState.value,
                command.value,
                confirmingEarlyEnd.value,
                clock.currentEpochMillis(),
                timeFormat,
                owner.view.value,
            )
            if (!current.canEnterSetup()) {
                return current.isSettingUp
            }
            earlyEndChanged.update { false }
            setupDraft.update { draft -> draft.copy(isSettingUp = true, failure = null) }
        } else {
            setupDraft.update { SessionSetupDraft() }
            targetsRefreshRequests.tryEmit(Unit)
        }
        return true
    }

    fun choosePauseSet(setId: PauseSetId) {
        setupDraft.update { draft -> draft.copy(setId = setId) }
        targetsRefreshRequests.tryEmit(Unit)
    }

    fun chooseDuration(choice: SessionDurationChoice) {
        when (choice) {
            is SessionDurationChoice.Length -> {
                if (choice.minutes !in SessionLimits.MIN_DURATION_MINUTES..SessionLimits.MAX_DURATION_MINUTES) {
                    return
                }
                setupDraft.update { draft -> draft.copy(durationMinutes = choice.minutes, chosenEndOfDay = null, failure = null) }
            }

            SessionDurationChoice.EndOfDay -> {
                val now = clock.currentEpochMillis()
                val end = SessionSetup.endOfDay(now, zone) ?: return
                setupDraft.update { draft -> draft.copy(durationMinutes = minutesUntil(end, now), chosenEndOfDay = end, failure = null) }
            }
        }
    }

    fun onScreenEntered() {
        targetsRefreshRequests.tryEmit(Unit)
        viewModelScope.launch {
            when (val result = owner.refresh()) {
                is LocalSessionResult.Success -> {
                    sessionLoad.update { SessionLoadState(status = result.value) }
                }

                is LocalSessionResult.Failure -> {
                    sessionLoad.update { SessionLoadState(failure = result.reason.toLoadFailure()) }
                }
            }
        }
    }

    fun submitDurationMinutes(input: String) {
        val minutes = input.trim().toIntOrNull()
        setupDraft.update { draft ->
            when {
                minutes == null || minutes < SessionLimits.MIN_DURATION_MINUTES -> {
                    draft.copy(failure = SessionSetupFailure.TOO_SHORT)
                }

                minutes > SessionLimits.MAX_DURATION_MINUTES -> {
                    draft.copy(failure = SessionSetupFailure.TOO_LONG)
                }

                else -> {
                    draft.copy(durationMinutes = minutes, failure = null)
                }
            }
        }
    }

    fun setReviewVisible(visible: Boolean) {
        if (visible) {
            val draft = setupDraft.value
            if (!draft.isSettingUp || draft.isReviewing) {
                return
            }
            val now = clock.currentEpochMillis()
            if (draft.withoutStaleEndOfDay(now, zone) != draft) {
                setupDraft.update { state -> state.withoutStaleEndOfDay(now, zone) }
                return
            }
            when (val validation = SessionSetup.validateChoice(draft.chosenEndOfDay, draft.durationMinutes, now)) {
                is SessionSetupResult.Invalid -> {
                    setupDraft.update { state -> state.copy(failure = validation.reason) }
                }

                is SessionSetupResult.Valid -> {
                    setupDraft.update { state ->
                        state.copy(isReviewing = true, failure = null, resolvedReviewEnd = validation.endEpochMillis)
                    }
                    targetsRefreshRequests.tryEmit(Unit)
                }
            }
        } else {
            setupDraft.update { draft -> draft.copy(isReviewing = false, resolvedReviewEnd = null) }
        }
    }

    fun startSession() {
        val draft = setupDraft.value
        if (!draft.isSettingUp || !draft.isReviewing || command.value != null) {
            return
        }
        val now = clock.currentEpochMillis()
        val end = when (val validation = SessionSetup.validateChoice(draft.chosenEndOfDay, draft.durationMinutes, now)) {
            is SessionSetupResult.Invalid -> {
                setupDraft.update { state -> state.refused(validation.reason) }
                return
            }

            is SessionSetupResult.Valid -> {
                validation.endEpochMillis
            }
        }
        command.update { SessionCommand.STARTING }
        viewModelScope.launch {
            try {
                val targets = loadSessionTargets(policyStore, applicationMappings, draft.setId)
                targetsState.update { targets }
                val setId = startableSetId(targets) {
                    sessionLoad.update { state -> state.copy(failure = SessionOperationFailure.START_FAILED) }
                } ?: return@launch
                when (val result = owner.startSession(sessionIds.create(), now, end, targets.toFrozenStartSet(), setId)) {
                    is LocalSessionResult.Success -> {
                        sessionLoad.update { SessionLoadState(status = result.value) }
                        setupDraft.update { SessionSetupDraft() }
                    }

                    is LocalSessionResult.Failure -> {
                        if (result.reason == LocalSessionFailure.ALREADY_ACTIVE) {
                            sessionLoad.update { SessionLoadState() }
                            viewModelScope.refreshSession(owner, sessionLoad)
                        } else {
                            sessionLoad.update { state -> state.copy(failure = SessionOperationFailure.START_FAILED) }
                        }
                    }
                }
            } catch (expectedCancellation: CancellationException) {
                throw expectedCancellation
            } catch (_: Exception) {
                sessionLoad.update { state -> state.copy(failure = SessionOperationFailure.START_FAILED) }
            } finally {
                command.update { state -> if (state == SessionCommand.STARTING) null else state }
            }
        }
    }

    fun setEarlyEndConfirmation(visible: Boolean) {
        earlyEndChanged.update { false }
        if (visible) {
            val current = createSessionUiState(
                sessionLoad.value,
                setupDraft.value,
                targetsState.value,
                command.value,
                confirmingEarlyEnd.value,
                clock.currentEpochMillis(),
                timeFormat,
                owner.view.value,
            )
            if (current.canRequestEarlyEnd()) {
                // The confirmation belongs to the session on screen now, not to
                // whichever session later occupies the row.
                confirmingSession.update { (sessionLoad.value.status as? Active)?.record?.sessionId }
                confirmingEarlyEnd.update { true }
            }
        } else {
            confirmingEarlyEnd.update { false }
            confirmingSession.update { null }
        }
    }

    /** Ends the confirmed session early; the returned job finishes once the end is written or refused. */
    fun confirmEarlyEnd(): Job? {
        val status = sessionLoad.value.status
        if (status !is Active || command.value != null) {
            return null
        }
        val confirmed = confirmingSession.value
        if (confirmed == null || confirmed != status.record.sessionId) {
            // The row moved on (or nothing was captured) while the dialog was
            // open: never end the wrong session; close, say so, and re-derive instead.
            confirmingEarlyEnd.update { false }
            confirmingSession.update { null }
            earlyEndChanged.update { confirmed != null }
            viewModelScope.refreshSession(owner, sessionLoad)
            return null
        }
        confirmingEarlyEnd.update { false }
        confirmingSession.update { null }
        command.update { SessionCommand.ENDING }
        return viewModelScope.launch {
            try {
                when (val result = owner.endEarly(confirmed)) {
                    is LocalSessionResult.Success -> {
                        sessionLoad.update { SessionLoadState(status = result.value) }
                    }

                    is LocalSessionResult.Failure -> {
                        sessionLoad.update { state -> state.copy(failure = SessionOperationFailure.END_FAILED) }
                    }
                }
            } catch (expectedCancellation: CancellationException) {
                throw expectedCancellation
            } catch (_: Exception) {
                sessionLoad.update { load -> load.copy(failure = SessionOperationFailure.END_FAILED) }
            } finally {
                command.update { active -> if (active == SessionCommand.ENDING) null else active }
            }
        }
    }

    fun retry() {
        earlyEndChanged.update { false }
        sessionLoad.update { SessionLoadState() }
        viewModelScope.refreshSession(owner, sessionLoad)
        targetsRefreshRequests.tryEmit(Unit)
    }

    fun retryEnforcement() {
        owner.retry()
    }
}

/**
 * A refused early end stays on screen while the same session still runs: End early on a scheduled pause settles
 * the session again, and that status replaced the failure, so a manual pause kept running with nothing said
 * (`SESSION-012`).
 */
private fun SessionLoadState.endFailureFor(status: LocalSessionStatus?): SessionOperationFailure? {
    val running = (status as? Active)?.record?.sessionId ?: return null
    return failure.takeIf { it == SessionOperationFailure.END_FAILED && (this.status as? Active)?.record?.sessionId == running }
}

/** The set the screen shows: a running session's own set, else the one being chosen, else the default. */
private fun shownSetIdOf(
    load: SessionLoadState,
    draft: SessionSetupDraft,
): PauseSetId? {
    return (load.status as? Active)?.record?.setId ?: draft.setId
}

private fun CoroutineScope.refreshSession(
    owner: SessionTransitionOwner,
    sessionLoad: MutableStateFlow<SessionLoadState>,
) {
    launch {
        when (val result = owner.refresh()) {
            is LocalSessionResult.Success -> {
                sessionLoad.update { SessionLoadState(status = result.value) }
            }

            is LocalSessionResult.Failure -> {
                sessionLoad.update { SessionLoadState(failure = result.reason.toLoadFailure()) }
            }
        }
    }
}

private fun LocalSessionFailure.toLoadFailure(): SessionOperationFailure {
    return if (this == LocalSessionFailure.CORRUPTION) SessionOperationFailure.CORRUPTED_SESSION else SessionOperationFailure.LOAD_FAILED
}

internal fun observeSessionTicks(clock: SessionClock): Flow<Long> = flow {
    while (true) {
        emit(clock.currentEpochMillis())
        delay(TICK_MILLIS)
    }
}

private const val TICK_MILLIS: Long = 1_000L

/**
 * The set a start uses, or null when nothing starts. A set or items that could not be read at the press call
 * [onUnreadable], so the notice offers Retry; items that block a start are already explained on Review.
 */
private fun startableSetId(
    targets: SessionTargetsState,
    onUnreadable: () -> Unit,
): PauseSetId? {
    val setId = targets.setId
    if (setId == null || targets.policy == null || targets.mappings == null) {
        onUnreadable()
        return null
    }
    return setId.takeUnless { isStartBlocked(targets) }
}

private fun isStartBlocked(targets: SessionTargetsState): Boolean {
    val policy = targets.policy
    val mappings = targets.mappings
    if (policy == null || mappings == null) {
        return true
    }
    return SessionReviewDerivation.derive(policy, mappings).actionRequired?.blocksStart == true
}
