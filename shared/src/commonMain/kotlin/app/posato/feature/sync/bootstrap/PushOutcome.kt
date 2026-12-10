package app.posato.feature.sync.bootstrap

import app.posato.feature.session.ui.SessionTransitionOwner
import kotlinx.coroutines.withTimeoutOrNull

/** What a pass that a push started tells the operating system, which budgets later pushes by it. */
internal enum class PushOutcome {
    NEW_DATA,
    NO_DATA,
    FAILED,
}

/**
 * A CloudKit push said the workspace zone changed (`SYNC-028`): one exchange, then the session transitions it settled,
 * such as applying a pause another device started, all within [deadlineMillis]. A backgrounded iPhone has about 30 s
 * before iOS suspends it again, so a pass still running at the deadline answers [PushOutcome.FAILED] and finishes at
 * the next opportunity.
 */
internal suspend fun AppleSync.exchangeForPush(
    sessionOwner: SessionTransitionOwner,
    deadlineMillis: Long,
): PushOutcome {
    val status = withTimeoutOrNull(deadlineMillis) {
        val ended = syncNowAndWait()
        sessionOwner.awaitTransitions()
        ended
    }
    return when (status) {
        null, SyncStatus.RETRYABLE -> PushOutcome.FAILED
        SyncStatus.COMPLETED -> PushOutcome.NEW_DATA
        else -> PushOutcome.NO_DATA
    }
}
