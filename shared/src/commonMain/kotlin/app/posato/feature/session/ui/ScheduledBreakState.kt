package app.posato.feature.session.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.posato.core.designsystem.platformUsesCupertinoChrome
import app.posato.feature.presence.SessionWindowRequest
import app.posato.feature.schedules.host.BreakStart
import app.posato.feature.schedules.host.ScheduledPause
import app.posato.feature.schedules.host.ScheduledPauses
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Take a break asks for a length; a manual session in the workspace makes it unavailable, also at the press. While a
 * break starts or ends the actions show it and ignore another press; a result that changed nothing stays on screen.
 */
@Stable
internal class ScheduledBreakState(
    private val pauses: () -> ScheduledPauses?,
    private val manualActive: () -> Boolean,
    private val scope: CoroutineScope,
) {
    var choosing by mutableStateOf(false)
    private var pending by mutableStateOf<BreakPending?>(null)
    private var notice by mutableStateOf<BreakNotice?>(null)
    private var lastMinutes: Int? = null

    fun actions(running: Boolean): ScheduledBreakActions {
        return ScheduledBreakActions(
            choosing = choosing && running,
            pending = pending,
            notice = notice.takeIf { running },
            onRequest = {
                notice = null
                choosing = true
            },
            onChoose = { minutes ->
                choosing = false
                start(minutes)
            },
            onCancel = { choosing = false },
            onEnd = ::end,
            onRetry = {
                when (notice) {
                    BreakNotice.START_FAILED -> lastMinutes?.let(::start)
                    BreakNotice.END_FAILED -> end()
                    BreakNotice.UNAVAILABLE, BreakNotice.MANUAL_SESSION, null -> notice = null
                }
            },
        )
    }

    /** A pause that ended takes its notice with it, so the next scheduled pause starts without one. */
    fun pauseEnded() {
        notice = null
    }

    private fun start(minutes: Int) {
        if (pending != null) {
            return
        }
        if (manualActive()) {
            notice = BreakNotice.MANUAL_SESSION
            return
        }
        lastMinutes = minutes
        run(BreakPending.STARTING) { host ->
            when (host.breaks.start(minutes)) {
                BreakStart.STARTED -> {
                    host.settle { it.breakEndEpochMillis != null }
                    null
                }

                // The pause itself says why: the host marks it, and Session shows the reason under Take a break.
                BreakStart.CANNOT_ARM -> {
                    null
                }

                BreakStart.UNAVAILABLE -> {
                    BreakNotice.UNAVAILABLE
                }

                BreakStart.FAILED -> {
                    BreakNotice.START_FAILED
                }
            }
        }
    }

    private fun end() {
        if (pending != null) {
            return
        }
        run(BreakPending.ENDING) { host ->
            when {
                host.breaks.end() -> {
                    host.settle { it.breakEndEpochMillis == null }
                    null
                }

                // A break that already ended by itself needs no word.
                host.pause.value?.breakEndEpochMillis == null -> {
                    null
                }

                else -> {
                    BreakNotice.END_FAILED
                }
            }
        }
    }

    private fun run(
        kind: BreakPending,
        work: suspend (ScheduledPauses) -> BreakNotice?,
    ) {
        val host = pauses() ?: return
        pending = kind
        notice = null
        scope.launch {
            notice = try {
                work(host)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                if (kind == BreakPending.STARTING) BreakNotice.START_FAILED else BreakNotice.END_FAILED
            } finally {
                pending = null
            }
        }
    }
}

/** Waits briefly until the running pause shows the break's change, so the button stays busy until the card changes. */
private suspend fun ScheduledPauses.settle(changed: (ScheduledPause) -> Boolean) {
    withTimeoutOrNull(SETTLE_MILLIS) { pause.first { current -> current == null || changed(current) } }
}

/** A break that is being written. */
internal enum class BreakPending {
    STARTING,
    ENDING,
}

/** What Session says after Take a break or End break changed nothing. */
internal enum class BreakNotice {
    START_FAILED,
    END_FAILED,

    /** No break can be taken now: the pause ended, or a running occurrence used its break meanwhile. */
    UNAVAILABLE,

    /** A manual session started while the length was being chosen. */
    MANUAL_SESSION,
}

/**
 * The menu's request opens setup or the End early confirmation once Session has loaded; Resume restrictions runs the
 * same retry as the notice's button.
 */
@Composable
internal fun WindowRequestEffect(
    windowRequest: SessionWindowRequest?,
    awaitLoaded: suspend () -> Unit,
    onStartSession: () -> Unit,
    onResume: () -> Unit,
    onConsume: () -> Unit,
    onEndEarly: () -> Unit,
) {
    val loaded by rememberUpdatedState(awaitLoaded)
    val consume by rememberUpdatedState(onConsume)
    val startSession by rememberUpdatedState(onStartSession)
    val resume by rememberUpdatedState(onResume)
    val endEarly by rememberUpdatedState(onEndEarly)
    LaunchedEffect(windowRequest) {
        if (windowRequest == null) return@LaunchedEffect
        loaded()
        when (windowRequest) {
            SessionWindowRequest.START_SESSION -> {
                startSession()
            }

            SessionWindowRequest.END_SESSION_EARLY -> {
                endEarly()
            }

            SessionWindowRequest.RESUME_RESTRICTIONS -> {
                resume()
            }

            SessionWindowRequest.SESSION -> {}
        }
        consume()
    }
}

/** The early-end alerts on iOS, where confirmations are alerts, and the break length choice everywhere. */
@Composable
internal fun SessionAlerts(
    state: SessionUiState,
    scheduled: ScheduledPauseView?,
    scheduledEnd: ScheduledEndActions,
    scheduledBreak: ScheduledBreakActions,
    onConfirmEarlyEnd: () -> Unit,
    onCancelEarlyEnd: () -> Unit,
) {
    if (platformUsesCupertinoChrome) {
        SessionEarlyEndAlerts(state, scheduled, scheduledEnd, onConfirmEarlyEnd, onCancelEarlyEnd)
    }
    scheduled?.let { ScheduledBreakAlert(it, scheduledBreak) }
}
