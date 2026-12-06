package app.posato.feature.session.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.presence.SessionWindowRequest
import app.posato.feature.schedules.host.ScheduledPauses
import app.posato.feature.session.domain.LocalSessionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the menu's requests and the enforcement notice's retries left for Session to show. */
internal class SessionRequests(
    val retries: Int,
    val startRefused: Boolean,
    val retryEnforcement: () -> Unit,
    /** The notice a running retry answers, kept on screen while the retry clears and reapplies restrictions. */
    val retrying: EnforcementState.ActionRequired? = null,
)

/** The state Session shows: the retry count, a refused start, and the notice a running retry answers. */
internal fun SessionRequests.shownOn(state: SessionUiState): SessionUiState {
    return state.copy(
        enforcementRetries = retries,
        startRefused = startRefused,
        enforcement = retrying ?: state.enforcement,
    )
}

/**
 * Runs the menu's requests once Session has loaded. Start a session opens setup, and says so when a session started
 * after the menu was drawn; Resume restrictions runs the notice's own retry. Retry and Resume presses are counted
 * while restrictions need attention, so a retry that fails again changes what the notice says; the count starts
 * again once the notice goes.
 */
@Composable
internal fun rememberSessionRequests(
    viewModel: SessionViewModel,
    state: SessionUiState,
    windowRequest: SessionWindowRequest?,
    onConsumeWindowRequest: () -> Unit,
    onEndEarly: () -> Unit,
): SessionRequests {
    var retries by remember { mutableIntStateOf(0) }
    var startRefused by remember { mutableStateOf(false) }
    var retried by remember { mutableStateOf<EnforcementState.ActionRequired?>(null) }
    val busy = state.enforcementBusy
    // A retry clears restrictions before it applies them again, so the state leaves "needs attention" while it runs.
    val retrying = retried.takeIf { busy && state.enforcement !is EnforcementState.ActionRequired }
    val needsAttention = state.enforcement is EnforcementState.ActionRequired || retrying != null
    LaunchedEffect(needsAttention, busy) {
        if (!busy) {
            retried = null
        }
        if (!needsAttention && !busy) {
            retries = 0
        }
    }
    LaunchedEffect(state.status) { startRefused = false }
    val retryEnforcement = {
        retried = viewModel.uiState.value.enforcement as? EnforcementState.ActionRequired
        retries += 1
        viewModel.retryEnforcement()
    }
    WindowRequestEffect(
        windowRequest,
        awaitLoaded = { viewModel.uiState.first { it.status != null } },
        onStartSession = {
            // Any other refusal already shows its notice, such as a session that could not be read.
            startRefused = !viewModel.setSetupVisible(true) && viewModel.uiState.value.status is LocalSessionStatus.Active
        },
        onConsume = onConsumeWindowRequest,
        onEndEarly = onEndEarly,
    )
    return SessionRequests(retries, startRefused, retryEnforcement, retrying)
}

/** A scheduled pause that ended takes its End early and break results with it, so the next one starts without them. */
@Composable
internal fun ForgetEndedPauseResults(
    noPause: Boolean,
    scheduledEnd: ScheduledEndState,
    scheduledBreak: ScheduledBreakState,
) {
    LaunchedEffect(noPause) {
        if (noPause) {
            scheduledEnd.pauseEnded()
            scheduledBreak.pauseEnded()
        }
    }
}

/**
 * Asks before ending a scheduled pause; the menu's End early opens the same question. While the end is written the
 * actions show it and ignore another press; a refused end stays on screen with Retry.
 */
@Stable
internal class ScheduledEndState(
    private val confirmManualEnd: (Boolean) -> Unit,
    private val endManual: () -> Job?,
    /** Ends every occurrence running here; true once the end is written and the pause has moved on. */
    private val endScheduled: suspend () -> Boolean,
    private val scope: CoroutineScope,
) {
    var confirming by mutableStateOf(false)
    private var ending by mutableStateOf(false)
    private var failed by mutableStateOf(false)

    fun actions(restricts: Boolean): ScheduledEndActions {
        return ScheduledEndActions(
            confirming = confirming && restricts,
            ending = ending,
            failed = failed,
            onRequest = {
                confirmManualEnd(true)
                confirming = true
            },
            onConfirm = ::end,
            onCancel = {
                confirming = false
                confirmManualEnd(false)
            },
            onRetry = {
                // The manual session is asked again too, as the first press did; one that already ended is left alone.
                confirmManualEnd(true)
                end()
            },
        )
    }

    /** A pause that ended takes its failure with it, so the next scheduled pause starts without one. */
    fun pauseEnded() {
        failed = false
    }

    private fun end() {
        confirming = false
        if (ending) {
            confirmManualEnd(false)
            return
        }
        ending = true
        failed = false
        // End early ends the manual session too, then every occurrence running here. The scheduled end
        // waits for the manual one: written at once on the desktops, each refused the other (SESSION-012).
        val manual = endManual()
        scope.launch {
            try {
                manual?.join()
                failed = !endScheduled()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                failed = true
            } finally {
                ending = false
            }
        }
    }
}

/** End early for a scheduled pause: it asks first, then ends the manual session and every occurrence running here. */
internal class ScheduledEndActions(
    val confirming: Boolean = false,
    val ending: Boolean = false,
    val failed: Boolean = false,
    val onRequest: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * Ends every occurrence running here, then waits briefly until the pause no longer shows them, so End early stays
 * busy until the card changes instead of until the next evaluation.
 */
internal suspend fun ScheduledPauses.endAndSettle(): Boolean {
    val ending = pause.value?.keys.orEmpty()
    if (!endEarly()) {
        return false
    }
    withTimeoutOrNull(SETTLE_MILLIS) { pause.first { current -> current == null || current.keys.none { it in ending } } }
    return true
}

internal const val SETTLE_MILLIS: Long = 10_000L
