package app.posato.feature.session.ui

import app.posato.feature.enforcement.EnforcementActionKind
import app.posato.feature.enforcement.EnforcementOutcome
import app.posato.feature.enforcement.EnforcementPort
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.enforcement.ExpiryDisplacementOutcome
import app.posato.feature.enforcement.sessionIdFromReconciliationId
import app.posato.feature.session.data.LocalSessionResult
import app.posato.feature.session.data.LocalSessionSyncStore
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionRecord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Explicit drain termination condition: the desired state counts as converged
 * when the port outcome is confirmed (the enforced identity matches an active
 * row), when the view already carries this session's action outcome, or when
 * a row with nothing left to enforce shows the inactive view. A live active
 * row with no enforcement and no rendered outcome still needs its reconcile
 * pass, so a bare inactive view converges only non-active rows. An ended row
 * converges on a rendered clear outcome only: a stale apply failure from the
 * start episode must still run its end cleanup instead of settling as clean.
 */
internal fun isTransitionConverged(
    status: LocalSessionStatus,
    enforcedIdentity: SessionTag?,
    viewState: EnforcementState,
    actionTag: SessionTag?,
    confirmedClear: Boolean,
): Boolean {
    val tag = tagOf(status)
    if (status is LocalSessionStatus.Active && enforcedIdentity == tag) {
        return true
    }
    if (viewState is EnforcementState.ActionRequired) {
        if (status is LocalSessionStatus.Active) {
            return actionTag == tag
        }
        return viewState.kind == EnforcementActionKind.CLEAR_FAILED && actionTag == tag
    }
    return status !is LocalSessionStatus.Active && enforcedIdentity == null && (status is LocalSessionStatus.Inactive || confirmedClear)
}

/**
 * Pre-apply liveness boundary shared by the command and re-apply paths. The
 * owner keeps single serialized responsibility for transitions; this helper
 * only needs its mutex, store, and clock plus a converge callback so the
 * class itself stays small. A spent or replaced session is recorded terminal
 * without ever applying; its deadline never moves. markExpired is
 * identity-bound and idempotent, so a replaced row or an already-banked
 * expiry is safe here. A failed read proves nothing: the apply is skipped
 * without inventing a terminal fact.
 */
internal suspend fun ensureApplicableBeforeApply(
    stateMutex: Mutex,
    store: LocalSessionSyncStore,
    clock: SessionClock,
    tag: SessionTag,
    record: SessionRecord,
    converge: suspend () -> Unit,
): Boolean {
    val applicable = stateMutex.withLock {
        when (val read = store.read(clock.currentEpochMillis())) {
            is LocalSessionResult.Failure -> {
                null
            }

            is LocalSessionResult.Success -> {
                val active = read.value as? LocalSessionStatus.Active
                active != null && SessionTag(active.record) == tag && clock.currentEpochMillis() < active.record.endEpochMillis
            }
        }
    }
    if (applicable == true) {
        return true
    }
    if (applicable == false) {
        // A Success read proved the session spent or replaced: record the
        // terminal fact without ever applying; the deadline never moves.
        // markExpired is identity-bound and idempotent, so a replaced row
        // or an already-banked expiry is safe here.
        stateMutex.withLock { store.markExpired(record.sessionId) }
    }
    // A failed read proved nothing: skip the apply without inventing a
    // terminal fact, and converge whatever is current instead.
    converge()
    return false
}

/** The port's status, and whether it holds [sessionId] when it applies a session this owner has not [enforcedHere]. */
internal suspend fun EnforcementPort.statusAndHeld(
    sessionId: String,
    enforcedHere: Boolean,
): Pair<EnforcementOutcome, Boolean> {
    val status = status()
    if (status != EnforcementOutcome.APPLIED || enforcedHere) {
        return status to false
    }
    return status to holdsSession(sessionId)
}

internal suspend fun acknowledgeExpired(
    enforcement: EnforcementPort,
    sessionId: String,
): Boolean {
    // Best effort: a failed acknowledgement only repeats an idempotent
    // bank on the next observation; the row is already terminal, and a
    // later observations retry acknowledgement.
    return try {
        enforcement.acknowledgeSuspendedExpiry(sessionId)
    } catch (expectedCancellation: CancellationException) {
        throw expectedCancellation
    } catch (_: Exception) {
        false
    }
}

/** Acknowledges the expiry the helper reports for [sessionId], if it reports one; a failed peek proves nothing. */
internal suspend fun acknowledgeReportedExpiry(
    enforcement: EnforcementPort,
    sessionId: String,
) {
    val reported = try {
        enforcement.peekSuspendedExpiry(sessionId)
    } catch (expectedCancellation: CancellationException) {
        throw expectedCancellation
    } catch (_: Exception) {
        false
    }
    if (reported) acknowledgeExpired(enforcement, sessionId)
}

internal suspend fun persistDisplacedExpiry(
    enforcement: EnforcementPort,
    store: LocalSessionSyncStore,
    currentSessionId: String,
): Boolean {
    return try {
        val displaced = enforcement.displacedSuspendedExpiry(currentSessionId)
        when (displaced.outcome) {
            ExpiryDisplacementOutcome.ABSENT -> {
                true
            }

            ExpiryDisplacementOutcome.FAILED -> {
                false
            }

            ExpiryDisplacementOutcome.PRESENT -> {
                val displacedId = displaced.sessionId?.let(::sessionIdFromReconciliationId) ?: return false
                if (store.retainExpiryMarker(displacedId) is LocalSessionResult.Failure) {
                    false
                } else {
                    acknowledgeExpired(enforcement, checkNotNull(displaced.sessionId))
                    true
                }
            }
        }
    } catch (expectedCancellation: CancellationException) {
        throw expectedCancellation
    } catch (_: Exception) {
        false
    }
}

/**
 * The Retry notice of a halted session reconcile. A halt that may pass, such as a read SQLite refused on the
 * desktops while another connection wrote (`SESSION-012`), is released by the next completed reconcile: an
 * enforced pause gets back the state it showed, and one not yet enforced converges with no Retry. A halt that
 * keeps failing keeps its notice.
 */
internal class RetryableHalt(
    private val view: MutableStateFlow<EnforcementViewState>,
) {
    private var tag: SessionTag? = null

    /** What the view showed when this run of halts began; null when it already showed a real failure. */
    private var before: EnforcementState? = null

    fun show(
        halted: SessionTag,
        retryable: Boolean,
        repeatsSystemPrompt: Boolean,
    ) {
        val current = view.value.state
        if (tag != halted) before = current.takeIf { !it.isApplyFailure() }
        tag = halted.takeIf { retryable }
        view.update { it.copy(state = EnforcementActionKind.APPLY_FAILED.toAction(repeatsSystemPrompt)) }
    }

    /** True once, after a halt that may pass, while the notice it raised itself for [actionTag] is still shown. */
    fun release(
        actionTag: SessionTag?,
        enforced: SessionTag?,
    ): Boolean {
        val halted = tag ?: return false
        val shown = before
        tag = null
        before = null
        if (shown == null || actionTag != halted || !view.value.state.isApplyFailure()) return false
        if (enforced == halted) view.update { it.copy(state = shown) }
        return true
    }

    fun forget() {
        tag = null
        before = null
    }
}
