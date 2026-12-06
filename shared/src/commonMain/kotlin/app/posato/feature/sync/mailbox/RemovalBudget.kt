package app.posato.feature.sync.mailbox

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** How much bounded work one removal or sweep call may chain: a **Remove workspace** press or a fresh link. */
internal sealed interface RemovalBudget {
    /**
     * Keep resuming while every checkpoint is new within the call, end after [NO_PROGRESS_LIMIT] passes in a row
     * without progress or once [ceiling] has passed since the first pass.
     */
    data class WhileProgressing(
        val ceiling: Duration = DEFAULT_CEILING,
        val timeSource: TimeSource = TimeSource.Monotonic,
    ) : RemovalBudget

    companion object {
        const val NO_PROGRESS_LIMIT: Int = 3
        val DEFAULT_CEILING: Duration = 20.minutes
    }
}
